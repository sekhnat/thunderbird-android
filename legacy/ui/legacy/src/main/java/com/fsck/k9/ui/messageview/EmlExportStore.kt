package com.fsck.k9.ui.messageview

import android.util.AtomicFile
import androidx.core.util.readText
import androidx.core.util.writeText
import java.io.File
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import net.thunderbird.components.core.logging.Logger

private const val TAG = "EmlExportStore"
private const val EXPORT_FILE = "export.json"
private const val PROGRESS_FILE = "progress.json"

/**
 * An export of several emails.
 *
 * @property references The identity strings of the emails.
 * @property isThreads Whether to export all emails of the conversations that [references] belong to.
 * @property folderUri The folder to save files in, or `null` for the downloads of the device.
 */
@Serializable
internal data class EmlExport(
    val references: List<String>,
    val isThreads: Boolean,
    val folderUri: String?,
)

/**
 * @property attemptCount How often the export of the next email was started.
 */
@Serializable
internal data class EmlExportProgress(
    val result: EmlExportResult = EmlExportResult(),
    val attemptCount: Int = 0,
)

/**
 * Remembers unfinished exports, so they can be continued after the app was closed.
 */
internal interface EmlExportStore {
    /** @return `null` if the export was finished or canceled. */
    fun load(id: String): EmlExport?

    fun save(id: String, export: EmlExport)

    fun loadProgress(id: String): EmlExportProgress

    /** Does nothing if the export was canceled in the meantime. */
    fun saveProgress(id: String, progress: EmlExportProgress)

    fun delete(id: String)

    fun isFolderInUse(folderUri: String): Boolean
}

/**
 * Uses a directory for each export. The progress has its own file, because it changes with each email.
 */
internal class FileEmlExportStore(private val directory: File, private val logger: Logger) : EmlExportStore {
    private val json = Json { ignoreUnknownKeys = true }

    override fun load(id: String): EmlExport? = read<EmlExport>(getFile(id, EXPORT_FILE))

    override fun save(id: String, export: EmlExport) = write(getFile(id, EXPORT_FILE), export)

    override fun loadProgress(id: String): EmlExportProgress {
        return read<EmlExportProgress>(getFile(id, PROGRESS_FILE)) ?: EmlExportProgress()
    }

    override fun saveProgress(id: String, progress: EmlExportProgress) {
        if (getFile(id, EXPORT_FILE).exists()) write(getFile(id, PROGRESS_FILE), progress)
    }

    override fun delete(id: String) {
        File(directory, id).deleteRecursively()
    }

    override fun isFolderInUse(folderUri: String): Boolean {
        return directory.list().orEmpty().any { id -> load(id)?.folderUri == folderUri }
    }

    private fun getFile(id: String, name: String) = File(File(directory, id), name)

    private inline fun <reified T> read(file: File): T? = try {
        if (file.exists()) json.decodeFromString<T>(AtomicFile(file).readText()) else null
    } catch (e: IOException) {
        logger.warn(TAG, e) { "Failed to read the state of an export" }
        null
    } catch (e: SerializationException) {
        logger.warn(TAG, e) { "Failed to read the state of an export" }
        null
    }

    private inline fun <reified T> write(file: File, value: T) {
        file.parentFile?.mkdirs()
        AtomicFile(file).writeText(json.encodeToString(value))
    }
}
