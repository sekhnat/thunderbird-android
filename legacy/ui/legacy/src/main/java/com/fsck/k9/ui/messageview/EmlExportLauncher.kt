package com.fsck.k9.ui.messageview

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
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
import net.thunderbird.core.android.common.activity.CreateDocumentResultContract
import net.thunderbird.core.featureflag.FeatureFlagProvider
import net.thunderbird.core.featureflag.keys.GeneratedFeatureFlagKey
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.preference.download.DownloadSettingsPreferenceManager
import org.koin.android.ext.android.inject
import org.koin.core.qualifier.named

private const val STATE_KEY = "emlExport"
private const val STATE_REFERENCES = "references"
private const val STATE_IS_THREADS = "isThreads"
private const val STATE_IS_SINGLE_FILE = "isSingleFile"
private const val DEFAULT_FILE_NAME = "message.eml"

internal fun FeatureFlagProvider.isEmlExportEnabled(): Boolean {
    return provide(GeneratedFeatureFlagKey.MESSAGE_VIEW_ACTION_EXPORT_EML).isEnabled()
}

/**
 * Exports emails to the folder from the settings, or lets the user choose where to save them. Must be created together
 * with the fragment.
 *
 * The export continues when the user leaves the fragment. Selected emails are exported in the background, so that also
 * works if the app is closed.
 */
internal class EmlExportLauncher(private val fragment: Fragment) {
    private val exporter: EmlExporter by fragment.inject()
    private val exportManager: EmlExportManager by fragment.inject()
    private val fileSaver: FileSaver by fragment.inject()
    private val downloadSettingsPreferenceManager: DownloadSettingsPreferenceManager by fragment.inject()
    private val appCoroutineScope: CoroutineScope by fragment.inject(named("AppCoroutineScope"))

    /** What to export when the user has chosen a location. */
    private var pendingSelection: Selection? = null

    private val createDocumentLauncher =
        fragment.registerForActivityResult(CreateDocumentResultContract()) { uri ->
            val selection = takePendingSelection()
            if (uri != null && selection != null) exportToFile(selection.references.first(), uri)
        }
    private val openDocumentTreeLauncher =
        fragment.registerForActivityResult(OpenDocumentTree()) { uri ->
            val selection = takePendingSelection()
            if (uri != null && selection != null) exportToFolder(selection, SaveLocation.Folder(uri.toKmpUri()))
        }

    init {
        // The app can be closed while the user chooses a location.
        fragment.lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onCreate(owner: LifecycleOwner) {
                    val registry = fragment.savedStateRegistry
                    pendingSelection = registry.consumeRestoredStateForKey(STATE_KEY)?.toSelection()
                    registry.registerSavedStateProvider(STATE_KEY) { pendingSelection?.toBundle() ?: Bundle() }
                }
            },
        )
    }

    /** Exports the email the user is reading. */
    fun exportMessage(reference: MessageReference) {
        export(Selection(listOf(reference), isThreads = false, isSingleFile = true))
    }

    /**
     * Exports emails that are selected in a list.
     *
     * @param isThreads Whether the list shows conversations. All of their emails are exported then.
     */
    fun exportMessages(references: List<MessageReference>, isThreads: Boolean) {
        if (references.isNotEmpty()) export(Selection(references, isThreads, isSingleFile = false))
    }

    private fun export(selection: Selection) {
        val location = downloadSettingsPreferenceManager.getConfig().toSaveLocation(fileSaver)
        fragment.lifecycleScope.launch {
            when {
                location == null -> chooseLocation(selection)

                exporter.isAvailable(location) -> exportToFolder(selection, location)

                else -> {
                    fragment.requireContext().showToast(R.string.message_view_save_folder_unavailable)
                    chooseLocation(selection)
                }
            }
        }
    }

    private suspend fun chooseLocation(selection: Selection) {
        // The email could have been deleted in the meantime. Any name is fine then, because the export will fail.
        val fileName = exporter.suggestFileName(selection.references.first()) ?: DEFAULT_FILE_NAME
        try {
            pendingSelection = selection
            if (selection.isSingleFile) {
                createDocumentLauncher.launch(CreateDocumentResultContract.Input(fileName, EML_MIME_TYPE))
            } else {
                openDocumentTreeLauncher.launch(null)
            }
        } catch (_: ActivityNotFoundException) {
            pendingSelection = null
            fragment.requireContext().showToast(R.string.error_activity_not_found)
        }
    }

    private fun takePendingSelection() = pendingSelection.also { pendingSelection = null }

    private fun exportToFile(reference: MessageReference, uri: Uri) = exportNow(reference) { exporter, messages ->
        messages.getProblems(exporter.exportTo(uri.toKmpUri(), reference))
    }

    private fun exportToFolder(selection: Selection, location: SaveLocation) {
        if (selection.isSingleFile) {
            val reference = selection.references.first()
            exportNow(reference) { exporter, messages ->
                messages.getSummary(exporter.export(reference, location), location)
            }
        } else {
            val exportManager = exportManager
            appCoroutineScope.launch { exportManager.start(selection.references, selection.isThreads, location) }
        }
    }

    /**
     * @param export Returns the messages to show. Must not use the fragment, because it can be destroyed before the
     *   export is finished.
     */
    private fun exportNow(
        reference: MessageReference,
        export: suspend (EmlExporter, EmlExportMessages) -> List<String>,
    ) {
        val applicationContext = fragment.requireContext().applicationContext
        val messages = EmlExportMessages(fragment.resources, SaveResultMessages(fragment.resources, fileSaver))
        val exporter = exporter
        appCoroutineScope.launch(Dispatchers.Main) {
            exporter.download(listOf(reference)) { applicationContext.showToast(R.string.eml_export_downloading) }
            export(exporter, messages).forEach { message ->
                Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun Context.showToast(messageResId: Int) = Toast.makeText(this, messageResId, Toast.LENGTH_LONG).show()

    private class Selection(
        val references: List<MessageReference>,
        val isThreads: Boolean,
        val isSingleFile: Boolean,
    ) {
        fun toBundle() = Bundle().apply {
            putStringArray(STATE_REFERENCES, references.map { it.toIdentityString() }.toTypedArray())
            putBoolean(STATE_IS_THREADS, isThreads)
            putBoolean(STATE_IS_SINGLE_FILE, isSingleFile)
        }
    }

    private fun Bundle.toSelection(): Selection? {
        val references = getStringArray(STATE_REFERENCES)?.mapNotNull(MessageReference::parse)
        if (references.isNullOrEmpty()) return null

        return Selection(references, getBoolean(STATE_IS_THREADS), getBoolean(STATE_IS_SINGLE_FILE))
    }
}
