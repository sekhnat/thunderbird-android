package com.fsck.k9.ui.messageview

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.k9mail.legacy.message.controller.MessageReference
import com.eygraber.uri.toKmpUri
import com.fsck.k9.ui.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.android.common.activity.CreateDocumentResultContract
import net.thunderbird.core.featureflag.FeatureFlagProvider
import net.thunderbird.core.featureflag.keys.GeneratedFeatureFlagKey
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.preference.download.DownloadSettingsPreferenceManager
import org.koin.android.ext.android.inject
import org.koin.core.qualifier.named

private const val STATE_KEY = "emlExport"
private const val STATE_REFERENCE = "reference"

internal fun FeatureFlagProvider.isEmlExportEnabled(): Boolean {
    return provide(GeneratedFeatureFlagKey.MESSAGE_VIEW_ACTION_EXPORT_EML).isEnabled()
}

/**
 * Exports an email to the folder from the settings, or lets the user choose where to save it. Must be created together
 * with the fragment.
 *
 * The export continues when the user leaves the fragment.
 */
internal class EmlExportLauncher(private val fragment: Fragment) {
    private val exporter: EmlExporter by fragment.inject()
    private val fileSaver: FileSaver by fragment.inject()
    private val downloadSettingsPreferenceManager: DownloadSettingsPreferenceManager by fragment.inject()
    private val appCoroutineScope: CoroutineScope by fragment.inject(named("AppCoroutineScope"))

    /** What to export when the user has chosen a location. */
    private var pendingReference: MessageReference? = null

    private val createDocumentLauncher =
        fragment.registerForActivityResult(CreateDocumentResultContract()) { uri ->
            val reference = pendingReference
            pendingReference = null
            if (uri != null && reference != null) exportToFile(reference, uri)
        }

    init {
        // The app can be closed while the user chooses a location.
        fragment.lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onCreate(owner: LifecycleOwner) {
                    val registry = fragment.savedStateRegistry
                    val state = registry.consumeRestoredStateForKey(STATE_KEY)
                    pendingReference = MessageReference.parse(state?.getString(STATE_REFERENCE))
                    registry.registerSavedStateProvider(STATE_KEY) {
                        Bundle().apply { putString(STATE_REFERENCE, pendingReference?.toIdentityString()) }
                    }
                }
            },
        )
    }

    fun exportMessage(reference: MessageReference) {
        val location = downloadSettingsPreferenceManager.getConfig().toSaveLocation(fileSaver)
        fragment.lifecycleScope.launch {
            when {
                location == null -> chooseFile(reference)

                exporter.isAvailable(location) -> exportToFolder(reference, location)

                else -> {
                    fragment.requireContext().showToast(R.string.message_view_save_folder_unavailable)
                    chooseFile(reference)
                }
            }
        }
    }

    private suspend fun chooseFile(reference: MessageReference) {
        val context = fragment.requireContext()
        val fileName = exporter.suggestFileName(reference)
        if (fileName == null) {
            context.showToast(R.string.message_view_status_attachment_not_saved)
            return
        }

        try {
            pendingReference = reference
            createDocumentLauncher.launch(CreateDocumentResultContract.Input(fileName, EML_MIME_TYPE))
        } catch (_: ActivityNotFoundException) {
            pendingReference = null
            context.showToast(R.string.error_activity_not_found)
        }
    }

    private fun exportToFile(reference: MessageReference, uri: Uri) = startExport { exporter ->
        if (exporter.exportTo(uri.toKmpUri(), reference)) null else getFailedMessage(failedCount = 1)
    }

    private fun exportToFolder(reference: MessageReference, location: SaveLocation) = startExport { exporter ->
        when (val outcome = exporter.export(reference, location)) {
            is Outcome.Success -> getMessage(outcome.data, location)
            is Outcome.Failure -> getFailedMessage(failedCount = 1)
        }
    }

    /**
     * @param export Returns the message to show. Must not use the fragment, because it can be destroyed before the
     *   export is finished.
     */
    private fun startExport(export: suspend SaveResultMessages.(EmlExporter) -> String?) {
        val applicationContext = fragment.requireContext().applicationContext
        val messages = SaveResultMessages(fragment.resources, fileSaver)
        val exporter = exporter
        appCoroutineScope.launch(Dispatchers.Main) {
            val message = messages.export(exporter)
            if (message != null) Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun Context.showToast(messageResId: Int) = Toast.makeText(this, messageResId, Toast.LENGTH_LONG).show()
}
