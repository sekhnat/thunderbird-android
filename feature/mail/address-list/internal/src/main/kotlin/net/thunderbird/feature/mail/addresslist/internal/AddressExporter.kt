package net.thunderbird.feature.mail.addresslist.internal

import com.eygraber.uri.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.io.Sink
import kotlinx.io.asOutputStream
import kotlinx.io.buffered
import kotlinx.io.writeString
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.file.FileSystemManager
import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.addresslist.KnownAddress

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
    suspend fun export(
        fileUri: String,
        options: AddressExportOptions,
        onProgress: (AddressExportProgress) -> Unit = {},
    ): AddressExportResult
}

/**
 * @property includeAutomated Whether to include addresses that usually don't accept messages, like `no-reply@`.
 */
internal data class AddressExportOptions(
    val format: AddressExportFormat = AddressExportFormat.CSV,
    val includeAutomated: Boolean = false,
)

internal data class AddressExportProgress(val processedCount: Int, val totalCount: Int)

internal sealed interface AddressExportResult {
    data class Success(val addressCount: Int) : AddressExportResult

    /**
     * @property missingCount The number of addresses without an email.
     */
    data class EmailsExported(val emailCount: Int, val missingCount: Int) : AddressExportResult
    data object Failure : AddressExportResult
}

internal class DefaultAddressExporter(
    private val addressList: AddressList,
    private val contactEmailExporter: ContactEmailExporter,
    private val fileSystemManager: FileSystemManager,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AddressExporter {
    override suspend fun export(
        fileUri: String,
        options: AddressExportOptions,
        onProgress: (AddressExportProgress) -> Unit,
    ): AddressExportResult = withContext(NonCancellable + ioDispatcher) {
        val addresses = addressList.getAddresses(query = "", includeAutomated = options.includeAutomated)
        write(fileUri) { sink -> sink.write(addresses, options.format, onProgress) } ?: AddressExportResult.Failure
    }

    private fun Sink.write(
        addresses: List<KnownAddress>,
        format: AddressExportFormat,
        onProgress: (AddressExportProgress) -> Unit,
    ): AddressExportResult = when (format) {
        AddressExportFormat.CSV -> {
            writeString(addresses.toCsv())
            AddressExportResult.Success(addresses.size)
        }

        AddressExportFormat.VCARD -> {
            writeString(addresses.toVCard())
            AddressExportResult.Success(addresses.size)
        }

        AddressExportFormat.EMAILS -> {
            val emailCount = contactEmailExporter.export(addresses, asOutputStream(), onProgress)
            AddressExportResult.EmailsExported(emailCount, missingCount = addresses.size - emailCount)
        }
    }

    /**
     * The messages of exceptions can contain the name of the file, so only the type is logged.
     *
     * @return The result of [block], or `null` if the file can't be written.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun <T : Any> write(fileUri: String, block: (Sink) -> T): T? {
        val exception = try {
            val sink = fileSystemManager.openSink(Uri.parse(fileUri))
            if (sink == null) logger.warn(TAG) { "The file is not available" }
            return sink?.buffered()?.use(block)
        } catch (e: IOException) {
            e
        } catch (e: RuntimeException) {
            // Depends on the app providing the file.
            e
        }
        logger.warn(TAG) { "Failed to write the file: ${exception::class.simpleName}" }
        return null
    }
}
