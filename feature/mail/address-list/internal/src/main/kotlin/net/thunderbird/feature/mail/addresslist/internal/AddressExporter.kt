package net.thunderbird.feature.mail.addresslist.internal

import com.eygraber.uri.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.writeString
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.file.FileSystemManager
import net.thunderbird.feature.mail.addresslist.AddressList

private const val TAG = "AddressExporter"

/**
 * Writes the collected addresses to a file the user has chosen.
 */
internal interface AddressExporter {
    /**
     * Replaces the content of the file.
     *
     * This continues when the coroutine is cancelled, so there are no incomplete files.
     */
    suspend fun export(fileUri: String, options: AddressExportOptions): AddressExportResult
}

/**
 * @property includeAutomated Whether to include addresses that usually don't accept messages, like `no-reply@`.
 */
internal data class AddressExportOptions(
    val format: AddressExportFormat = AddressExportFormat.CSV,
    val includeAutomated: Boolean = false,
)

internal sealed interface AddressExportResult {
    data class Success(val addressCount: Int) : AddressExportResult
    data object Failure : AddressExportResult
}

internal class DefaultAddressExporter(
    private val addressList: AddressList,
    private val fileSystemManager: FileSystemManager,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AddressExporter {
    override suspend fun export(fileUri: String, options: AddressExportOptions): AddressExportResult {
        return withContext(NonCancellable + ioDispatcher) {
            val addresses = addressList.getAddresses(query = "", includeAutomated = options.includeAutomated)
            if (write(fileUri, options.format.format(addresses))) {
                AddressExportResult.Success(addresses.size)
            } else {
                AddressExportResult.Failure
            }
        }
    }

    /**
     * The messages of exceptions can contain the name of the file, so only the type is logged.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun write(fileUri: String, content: String): Boolean {
        val exception = try {
            val sink = fileSystemManager.openSink(Uri.parse(fileUri))
            sink?.buffered()?.use { it.writeString(content) }
            if (sink == null) logger.warn(TAG) { "The file is not available" }
            return sink != null
        } catch (e: IOException) {
            e
        } catch (e: RuntimeException) {
            // Depends on the app providing the file.
            e
        }
        logger.warn(TAG) { "Failed to write the file: ${exception::class.simpleName}" }
        return false
    }
}
