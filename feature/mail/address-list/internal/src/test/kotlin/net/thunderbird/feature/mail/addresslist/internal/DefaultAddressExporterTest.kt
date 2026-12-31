package net.thunderbird.feature.mail.addresslist.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.eygraber.uri.Uri
import kotlin.test.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.readString
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.file.FileSystemManager
import net.thunderbird.core.file.WriteMode
import net.thunderbird.feature.mail.addresslist.KnownAddress

private const val FILE_URI = "content://files/1"
private val ALICE = KnownAddress("alice@domain.example", "Alice")
private val SHOP = KnownAddress("no-reply@shop.example")

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultAddressExporterTest {
    private val fileSystemManager = FakeFileSystemManager()
    private val testSubject = DefaultAddressExporter(
        addressList = FakeAddressList(listOf(ALICE), automatedAddresses = listOf(SHOP)),
        fileSystemManager = fileSystemManager,
        logger = TestLogger(),
        ioDispatcher = UnconfinedTestDispatcher(),
    )

    @Test
    fun `should write the addresses without automated senders`() = runTest {
        // Act
        val result = testSubject.export(FILE_URI, AddressExportOptions(AddressExportFormat.CSV))

        // Assert
        assertThat(result).isEqualTo(AddressExportResult.Success(addressCount = 1))
        assertThat(fileSystemManager.uri).isEqualTo(Uri.parse(FILE_URI))
        assertThat(fileSystemManager.mode).isEqualTo(WriteMode.Truncate)
        assertThat(fileSystemManager.file.readString()).isEqualTo(AddressExportFormat.CSV.format(listOf(ALICE)))
    }

    @Test
    fun `should write the addresses with automated senders`() = runTest {
        // Act
        val result = testSubject.export(
            FILE_URI,
            AddressExportOptions(AddressExportFormat.VCARD, includeAutomated = true),
        )

        // Assert
        assertThat(result).isEqualTo(AddressExportResult.Success(addressCount = 2))
        assertThat(fileSystemManager.file.readString())
            .isEqualTo(AddressExportFormat.VCARD.format(listOf(ALICE, SHOP)))
    }

    @Test
    fun `should fail if the file is not available`() = runTest {
        // Arrange
        fileSystemManager.onOpen = { null }

        // Act + Assert
        assertThat(testSubject.export(FILE_URI, AddressExportOptions())).isEqualTo(AddressExportResult.Failure)
    }

    @Test
    fun `should fail if there is no access to the file`() = runTest {
        // Arrange
        fileSystemManager.onOpen = { throw SecurityException() }

        // Act + Assert
        assertThat(testSubject.export(FILE_URI, AddressExportOptions())).isEqualTo(AddressExportResult.Failure)
    }

    @Test
    fun `should fail if the file can't be written`() = runTest {
        // Arrange
        fileSystemManager.onOpen = { FailingSink() }

        // Act + Assert
        assertThat(testSubject.export(FILE_URI, AddressExportOptions())).isEqualTo(AddressExportResult.Failure)
    }
}

private class FakeFileSystemManager : FileSystemManager {
    val file = Buffer()
    var onOpen: () -> RawSink? = { file }
    var uri: Uri? = null
    var mode: WriteMode? = null

    override fun openSink(uri: Uri, mode: WriteMode): RawSink? {
        this.uri = uri
        this.mode = mode
        return onOpen()
    }

    override fun openSource(uri: Uri): RawSource = error("not needed")
    override fun delete(uri: Uri) = error("not needed")
    override fun createDirectories(uri: Uri) = error("not needed")
}

/**
 * Behaves like a device without free space.
 */
private class FailingSink : RawSink {
    override fun write(source: Buffer, byteCount: Long) = throw IOException()
    override fun flush() = Unit
    override fun close() = Unit
}
