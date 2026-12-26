package app.k9mail.feature.account.setup.ui.autodiscovery

import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import app.k9mail.core.ui.compose.testing.ComposeTest
import app.k9mail.core.ui.compose.testing.setContentWithTheme
import app.k9mail.feature.account.common.domain.entity.IncomingProtocolType
import app.k9mail.feature.account.setup.ui.FakeBrandNameProvider
import app.k9mail.feature.account.setup.ui.autodiscovery.AccountAutoDiscoveryContract.Effect
import app.k9mail.feature.account.setup.ui.autodiscovery.AccountAutoDiscoveryContract.State
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.coroutines.test.runTest
import net.thunderbird.core.validation.input.StringInputField
import org.junit.Test

class AccountAutoDiscoveryScreenKtTest : ComposeTest() {

    @Test
    fun `should delegate navigation effects`() = runTest {
        val initialState = State()
        val viewModel = FakeAccountAutoDiscoveryViewModel(initialState)
        var onNextCounter = 0
        var onBackCounter = 0
        var onScanQrCodeClick = 0

        setContentWithTheme {
            AccountAutoDiscoveryScreen(
                onNext = { onNextCounter++ },
                onBack = { onBackCounter++ },
                onScanQrCodeClick = { onScanQrCodeClick++ },
                viewModel = viewModel,
                brandNameProvider = FakeBrandNameProvider,
            )
        }

        assertThat(onNextCounter).isEqualTo(0)
        assertThat(onBackCounter).isEqualTo(0)

        viewModel.effect(
            Effect.NavigateNext(
                result = AccountAutoDiscoveryContract.AutoDiscoveryUiResult(
                    isAutomaticConfig = false,
                    incomingProtocolType = IncomingProtocolType.IMAP,
                ),
            ),
        )

        assertThat(onNextCounter).isEqualTo(1)
        assertThat(onBackCounter).isEqualTo(0)
        assertThat(onScanQrCodeClick).isEqualTo(0)

        viewModel.effect(Effect.NavigateBack)

        assertThat(onNextCounter).isEqualTo(1)
        assertThat(onBackCounter).isEqualTo(1)
        assertThat(onScanQrCodeClick).isEqualTo(0)
    }

    @Test
    fun `should call onScanQrCodeClick when the QR code button is clicked`() = runTest {
        // Arrange
        val viewModel = FakeAccountAutoDiscoveryViewModel(State())
        var scanQrCodeClicks = 0
        setContentWithTheme {
            AccountAutoDiscoveryScreen(
                onNext = {},
                onBack = {},
                onScanQrCodeClick = { scanQrCodeClicks++ },
                viewModel = viewModel,
                brandNameProvider = FakeBrandNameProvider,
            )
        }

        // Act
        composeTestRule.onNodeWithTag("account_setup_scan_qr_code_button").performClick()

        // Assert
        assertThat(scanQrCodeClicks).isEqualTo(1)
    }

    @Test
    fun `should hide the QR code button when an email address was entered`() = runTest {
        // Arrange
        val viewModel = FakeAccountAutoDiscoveryViewModel(
            State(emailAddress = StringInputField(value = "test@example.com")),
        )

        // Act
        setContentWithTheme {
            AccountAutoDiscoveryScreen(
                onNext = {},
                onBack = {},
                onScanQrCodeClick = {},
                viewModel = viewModel,
                brandNameProvider = FakeBrandNameProvider,
            )
        }

        // Assert
        composeTestRule.onNodeWithTag("account_setup_scan_qr_code_button").assertDoesNotExist()
    }
}
