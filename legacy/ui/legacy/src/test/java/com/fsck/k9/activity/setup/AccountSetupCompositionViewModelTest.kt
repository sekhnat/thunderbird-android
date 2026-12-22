package com.fsck.k9.activity.setup

import assertk.all
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import assertk.assertions.prop
import com.fsck.k9.EmailAddressValidator
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.activity.account.identity.FakeRichTextHtmlConverter
import com.fsck.k9.activity.account.identity.LegacyIdentitySignatureWebViewConfigurator
import com.fsck.k9.activity.account.identity.SignatureEditMode
import com.fsck.k9.activity.account.identity.SignatureFormatter
import com.fsck.k9.activity.setup.AccountSetupCompositionContract.Event
import com.fsck.k9.activity.setup.AccountSetupCompositionContract.State
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import net.thunderbird.core.android.account.Identity
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.core.common.resources.StringsResourceManager
import net.thunderbird.core.featureflag.FeatureFlagResult
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock

@OptIn(ExperimentalCoroutinesApi::class)
class AccountSetupCompositionViewModelTest {
    private val account = FakeLegacyAccount.create(
        identities = listOf(
            Identity(name = "Old name", email = "old@example.com", signature = "Old signature"),
            Identity(name = "Alias", email = "alias@example.com"),
        ),
    )
    private val accountManager = FakeLegacyAccountManager(listOf(account))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `saving should store sender name, email and signature in the first identity`() {
        // Arrange
        val testSubject = createTestSubject(isFormattingAvailable = false)
        testSubject.event(Event.SenderNameChange("New name"))
        testSubject.event(Event.SenderEmailChange("new@example.com"))
        testSubject.event(Event.UseSignatureChange(true))
        testSubject.event(Event.SignatureChange("New signature"))
        testSubject.event(Event.OnFormatSignatureAsHtmlCheck(true))

        // Act
        testSubject.event(Event.SavePressed)

        // Assert
        val savedAccount = accountManager.findById(account.id)
        assertThat(savedAccount).isNotNull().prop(LegacyAccount::identities).isEqualTo(
            listOf(
                Identity(
                    name = "New name",
                    email = "new@example.com",
                    signature = "New signature",
                    signatureUse = true,
                    signatureIsHtml = true,
                ),
                Identity(name = "Alias", email = "alias@example.com"),
            ),
        )
    }

    @Test
    fun `saving should keep account changes made elsewhere after the screen was opened`() {
        // Arrange
        val testSubject = createTestSubject()
        accountManager.updateSync(account.id) { it.copy(oAuthState = "refreshed") }
        testSubject.event(Event.BccEmailChange("bcc@example.com"))
        testSubject.event(Event.AlwaysBccSelfChange(true))
        testSubject.event(Event.SignatureLocationChange(1 to "Before quoted text"))

        // Act
        testSubject.event(Event.SavePressed)

        // Assert
        assertThat(accountManager.findById(account.id)).isNotNull().all {
            prop(LegacyAccount::oAuthState).isEqualTo("refreshed")
            prop(LegacyAccount::alwaysBcc).isEqualTo("bcc@example.com")
            prop(LegacyAccount::isAlwaysBccSelf).isTrue()
            prop(LegacyAccount::isSignatureBeforeQuotedText).isTrue()
        }
    }

    @Test
    fun `switching to HTML should convert the signature and use the formatted editor`() {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        testSubject.event(Event.OnFormatSignatureAsHtmlCheck(true))

        // Assert
        assertThat(testSubject.state.value).all {
            prop(State::signature).isEqualTo("html(Old signature)")
            prop(State::signatureEditMode).isEqualTo(SignatureEditMode.FORMATTED)
        }
    }

    @Test
    fun `switching to HTML should not change the signature when formatting is not available`() {
        // Arrange
        val testSubject = createTestSubject(isFormattingAvailable = false)

        // Act
        testSubject.event(Event.OnFormatSignatureAsHtmlCheck(true))

        // Assert
        assertThat(testSubject.state.value).all {
            prop(State::signature).isEqualTo("Old signature")
            prop(State::signatureEditMode).isEqualTo(SignatureEditMode.HTML_SOURCE)
        }
    }

    @Test
    fun `should switch between the formatted editor and the HTML source`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.OnFormatSignatureAsHtmlCheck(true))

        // Act
        testSubject.event(Event.SignatureEditModeClick)
        val firstMode = testSubject.state.value.signatureEditMode
        testSubject.event(Event.SignatureEditModeClick)
        val secondMode = testSubject.state.value.signatureEditMode

        // Assert
        assertThat(firstMode).isEqualTo(SignatureEditMode.HTML_SOURCE)
        assertThat(secondMode).isEqualTo(SignatureEditMode.FORMATTED)
    }

    @Test
    fun `should not offer the formatted editor for HTML it would change`() {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.OnFormatSignatureAsHtmlCheck(true))
        testSubject.event(Event.SignatureEditModeClick)

        // Act
        testSubject.event(Event.SignatureChange("<table></table>"))
        testSubject.event(Event.SignatureEditModeClick)

        // Assert
        assertThat(testSubject.state.value).all {
            prop(State::canFormatSignature).isFalse()
            prop(State::signatureEditMode).isEqualTo(SignatureEditMode.HTML_SOURCE)
        }
    }

    private fun createTestSubject(isFormattingAvailable: Boolean = true) = AccountSetupCompositionViewModel(
        legacyAccountManager = accountManager,
        resources = FakeStringsResourceManager(),
        emailAddressValidator = EmailAddressValidator(),
        legacyIdentitySignatureWebViewConfigurator = mock<LegacyIdentitySignatureWebViewConfigurator>(),
        accountUuid = account.id.toString(),
        signatureFormatter = SignatureFormatter(FakeRichTextHtmlConverter()),
        featureFlagProvider = { if (isFormattingAvailable) FeatureFlagResult.Enabled else FeatureFlagResult.Disabled },
    )

    private class FakeStringsResourceManager : StringsResourceManager {
        override fun stringResource(resourceId: Int): String = ""
        override fun stringResource(resourceId: Int, vararg formatArgs: Any?): String = ""
    }
}
