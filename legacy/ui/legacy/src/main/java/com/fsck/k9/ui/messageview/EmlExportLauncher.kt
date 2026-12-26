package com.fsck.k9.ui.messageview

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.res.Resources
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

internal fun FeatureFlagProvider.isEmlExportEnabled(): Boolean {
    return provide(GeneratedFeatureFlagKey.MESSAGE_VIEW_ACTION_EXPORT_EML).isEnabled()
}

/**
 * Exports emails to the folder from the settings, or lets the user choose where to save them. Must be created together
 * with the fragment.
 *
 * The export continues when the user leaves the fragment.
 */
@Suppress("TooManyFunctions")
internal class EmlExportLauncher(private val fragment: Fragment) {
    private val exporter: EmlExporter by fragment.inject()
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
        export(Selection(listOf(reference), isThreads = false), ::chooseFile)
    }

    /**
     * Exports emails that are selected in a list.
     *
     * @param isThreads Whether the list shows conversations. All of their emails are exported then.
     */
    fun exportMessages(references: List<MessageReference>, isThreads: Boolean) {
        if (references.isNotEmpty()) export(Selection(references, isThreads), ::chooseFolder)
    }

    private fun export(selection: Selection, chooseLocation: suspend (Selection) -> Unit) {
        val location = downloadSettingsPreferenceManager.getConfig().toSaveLocation(fileSaver)
        fragment.lifecycleScope.launch {
            when {
                location == null -> chooseLocation(selection)

                exporter.isAvailable(location) -> exportToFolder(selection, location)

                else -> {
                    showToast(fragment.getString(R.string.message_view_save_folder_unavailable))
                    chooseLocation(selection)
                }
            }
        }
    }

    private suspend fun chooseFile(selection: Selection) {
        val fileName = exporter.suggestFileName(selection.references.first())
        if (fileName == null) {
            showToast(SaveResultMessages(fragment.resources, fileSaver).getFailedMessage(failedCount = 1))
        } else {
            chooseLocation(selection) {
                createDocumentLauncher.launch(CreateDocumentResultContract.Input(fileName, EML_MIME_TYPE))
            }
        }
    }

    private fun chooseFolder(selection: Selection) {
        chooseLocation(selection) { openDocumentTreeLauncher.launch(null) }
    }

    private fun chooseLocation(selection: Selection, startActivity: () -> Unit) = try {
        pendingSelection = selection
        startActivity()
    } catch (_: ActivityNotFoundException) {
        pendingSelection = null
        showToast(fragment.getString(R.string.error_activity_not_found))
    }

    private fun takePendingSelection() = pendingSelection.also { pendingSelection = null }

    private fun exportToFile(reference: MessageReference, uri: Uri) = startExport { exporter, messages, showToast ->
        val result = exporter.exportTo(uri.toKmpUri(), reference, onDownload = { showToast(messages.downloading) })
        messages.getProblems(result)?.let(showToast)
    }

    private fun exportToFolder(selection: Selection, location: SaveLocation) =
        startExport { exporter, messages, showToast ->
            val result = exporter.export(
                references = selection.references,
                isThreads = selection.isThreads,
                location = location,
                onDownload = { showToast(messages.downloading) },
            )
            showToast(messages.getSummary(result, location))
        }

    /**
     * @param export Must not use the fragment, because it can be destroyed before the export is finished.
     */
    private fun startExport(
        export: suspend (EmlExporter, EmlExportMessages, showToast: (String) -> Unit) -> Unit,
    ) {
        val applicationContext = fragment.requireContext().applicationContext
        val messages = EmlExportMessages(fragment.resources, SaveResultMessages(fragment.resources, fileSaver))
        val exporter = exporter
        appCoroutineScope.launch(Dispatchers.Main) {
            export(exporter, messages) { applicationContext.showToast(it) }
        }
    }

    private fun showToast(message: String) = fragment.requireContext().showToast(message)

    private fun Context.showToast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private class Selection(val references: List<MessageReference>, val isThreads: Boolean) {
        fun toBundle() = Bundle().apply {
            putStringArray(STATE_REFERENCES, references.map { it.toIdentityString() }.toTypedArray())
            putBoolean(STATE_IS_THREADS, isThreads)
        }
    }

    private fun Bundle.toSelection(): Selection? {
        val references = getStringArray(STATE_REFERENCES)?.mapNotNull(MessageReference::parse)
        return if (references.isNullOrEmpty()) null else Selection(references, getBoolean(STATE_IS_THREADS))
    }
}

/**
 * Creates the messages that tell the user about the state of an export.
 */
internal class EmlExportMessages(
    private val resources: Resources,
    private val saveResultMessages: SaveResultMessages,
) {
    val downloading: String
        get() = resources.getString(R.string.eml_export_downloading)

    suspend fun getSummary(result: EmlExportResult, location: SaveLocation): String {
        val savedFile = result.savedFile
        val savedMessage = if (savedFile != null && result.files.failedCount == 0) {
            saveResultMessages.getMessage(savedFile, location)
        } else {
            saveResultMessages.getMessage(result.files, location)
        }
        return listOfNotNull(savedMessage, getIncompleteMessage(result)).joinToString("\n")
    }

    /**
     * @return `null` if everything was exported.
     */
    fun getProblems(result: EmlExportResult): String? {
        val failedCount = result.files.failedCount
        return if (failedCount > 0) saveResultMessages.getFailedMessage(failedCount) else getIncompleteMessage(result)
    }

    private fun getIncompleteMessage(result: EmlExportResult): String? {
        val count = result.incompleteCount
        return if (count == 0) null else resources.getQuantityString(R.plurals.eml_export_incomplete, count, count)
    }
}
