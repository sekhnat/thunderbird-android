package net.thunderbird.feature.mail.addresslist.internal.ui

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.internal.AddressExportFormat
import net.thunderbird.feature.mail.addresslist.internal.AddressExportOptions
import net.thunderbird.feature.mail.addresslist.internal.AddressExportProgress
import net.thunderbird.feature.mail.addresslist.internal.AddressExportResult
import net.thunderbird.feature.mail.addresslist.internal.AddressExporter
import net.thunderbird.feature.mail.addresslist.internal.FakeAddressList
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.Effect
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.Event

private const val FILE_URI = "content://files/1"
private val VCARD_OPTIONS = AddressExportOptions(AddressExportFormat.VCARD, includeAutomated = true)

@OptIn(ExperimentalCoroutinesApi::class)
class AddressListViewModelTest {
    private val defaultTimeZone = TimeZone.getDefault()
    private val testDispatcher = UnconfinedTestDispatcher()
    private val addressList = FakeAddressList(
        addresses = listOf(KnownAddress("alice@domain.example")),
        automatedAddresses = emptyList(),
    )
    private val addressExporter = FakeAddressExporter()
    private val testSubject by lazy {
        AddressListViewModel(
            addressList = addressList,
            addressExporter = addressExporter,
            clock = object : Clock {
                override fun now() = Instant.parse("2026-01-31T23:30:00Z")
            },
        )
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+1"))
    }

    @AfterTest
    fun tearDown() {
        TimeZone.setDefault(defaultTimeZone)
        Dispatchers.resetMain()
    }

    @Test
    fun `should suggest a table without automated senders`() {
        // Act
        testSubject.event(Event.OnExportClick)

        // Assert
        assertThat(testSubject.state.value.exportOptions)
            .isEqualTo(AddressExportOptions(AddressExportFormat.CSV, includeAutomated = false))
    }

    @Test
    fun `should ask for a file with the local date after choosing the options`() = runTest(testDispatcher) {
        testSubject.effect.test {
            // Act
            testSubject.event(Event.OnExportClick)
            testSubject.event(Event.OnExportOptionsChange(VCARD_OPTIONS))
            testSubject.event(Event.OnExportConfirmed)

            // Assert
            assertThat(awaitItem())
                .isEqualTo(Effect.ChooseExportFile("email-addresses-2026-02-01.vcf", VCARD_OPTIONS))
            assertThat(testSubject.state.value.exportOptions).isNull()
            assertThat(addressExporter.exports).isEmpty()
        }
    }

    @Test
    fun `should not ask for a file after cancelling`() = runTest(testDispatcher) {
        testSubject.effect.test {
            // Act
            testSubject.event(Event.OnExportClick)
            testSubject.event(Event.OnExportDismissed)
            testSubject.event(Event.OnExportConfirmed)

            // Assert
            assertThat(testSubject.state.value.exportOptions).isNull()
            expectNoEvents()
        }
    }

    @Test
    fun `should export with the options that belong to the file`() {
        // Act
        testSubject.event(Event.OnExportFileChosen(FILE_URI, VCARD_OPTIONS))

        // Assert
        assertThat(addressExporter.exports).containsExactly(FILE_URI to VCARD_OPTIONS)
    }

    @Test
    fun `should display the result once`() {
        // Arrange
        addressExporter.result.complete(AddressExportResult.Failure)

        // Act
        testSubject.event(Event.OnExportFileChosen(FILE_URI, AddressExportOptions()))
        val result = testSubject.state.value.exportResult
        testSubject.event(Event.OnExportResultShown)

        // Assert
        assertThat(result).isEqualTo(AddressExportResult.Failure)
        assertThat(testSubject.state.value.exportResult).isNull()
    }

    @Test
    fun `should display the progress until the export is finished`() {
        // Act
        testSubject.event(Event.OnExportFileChosen(FILE_URI, AddressExportOptions(AddressExportFormat.EMAILS)))
        addressExporter.onProgress(AddressExportProgress(processedCount = 1, totalCount = 2))
        val progress = testSubject.state.value.exportProgress
        addressExporter.result.complete(AddressExportResult.EmailsExported(emailCount = 2, missingCount = 0))

        // Assert
        assertThat(progress).isEqualTo(AddressExportProgress(processedCount = 1, totalCount = 2))
        assertThat(testSubject.state.value.exportProgress).isNull()
    }

    @Test
    fun `should not start another export while one is running`() {
        // Act
        testSubject.event(Event.OnExportFileChosen(FILE_URI, AddressExportOptions()))
        testSubject.event(Event.OnExportClick)
        testSubject.event(Event.OnExportFileChosen(FILE_URI, AddressExportOptions()))
        val stateWhileExporting = testSubject.state.value
        addressExporter.result.complete(AddressExportResult.Success(addressCount = 1))

        // Assert
        assertThat(addressExporter.exports.size).isEqualTo(1)
        assertThat(stateWhileExporting.canExport).isFalse()
        assertThat(stateWhileExporting.exportOptions).isNull()
        assertThat(testSubject.state.value.canExport).isTrue()
        assertThat(testSubject.state.value.exportResult).isEqualTo(AddressExportResult.Success(addressCount = 1))
    }

    @Test
    fun `should only export a list that is complete and not empty`() {
        // Act
        val canExport = testSubject.state.value.canExport
        addressList.state.update { it.copy(isUpdating = true) }
        val canExportWhileUpdating = testSubject.state.value.canExport
        addressList.state.update { it.copy(isUpdating = false, isEnabled = false) }
        val canExportWhileDisabled = testSubject.state.value.canExport
        addressList.state.update { it.copy(isEnabled = true, addressCount = 0) }
        testSubject.event(Event.OnExportClick)

        // Assert
        assertThat(canExport).isTrue()
        assertThat(canExportWhileUpdating).isFalse()
        assertThat(canExportWhileDisabled).isFalse()
        assertThat(testSubject.state.value.canExport).isFalse()
        assertThat(testSubject.state.value.exportOptions).isNull()
    }
}

private class FakeAddressExporter : AddressExporter {
    val exports = mutableListOf<Pair<String, AddressExportOptions>>()
    val result = CompletableDeferred<AddressExportResult>()
    var onProgress: (AddressExportProgress) -> Unit = {}

    override suspend fun export(
        fileUri: String,
        options: AddressExportOptions,
        onProgress: (AddressExportProgress) -> Unit,
    ): AddressExportResult {
        this.onProgress = onProgress
        exports += fileUri to options
        return result.await()
    }
}
