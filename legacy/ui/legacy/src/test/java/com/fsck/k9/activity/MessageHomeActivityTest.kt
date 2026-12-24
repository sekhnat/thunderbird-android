package com.fsck.k9.activity

import android.app.SearchManager
import android.content.Intent
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import assertk.assertions.prop
import com.fsck.k9.activity.MessageHomeActivity.DisplayMode
import com.fsck.k9.ui.messagelist.SearchFolder
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.search.legacy.LocalMessageSearch
import net.thunderbird.feature.search.legacy.api.MessageSearchField
import net.thunderbird.feature.search.legacy.serialization.LocalMessageSearchSerializer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class MessageHomeActivityTest {
    @Test
    fun `funding URL includes the package name in the source parameter`() {
        // Arrange
        val context = RuntimeEnvironment.getApplication()

        // Act
        val testSubject = MessageHomeActivity.getFundingUrl(context)

        // Assert
        assertThat(testSubject).isEqualTo(
            "https://www.thunderbird.net/donate/mobile/?form=tfa&" +
                "utm_source=${context.packageName}&utm_medium=android_app&utm_campaign=inapp_appeal_v2",
        )
    }

    @Test
    fun `first launch with message reference shows message view`() {
        // Act
        val testSubject = MessageHomeActivity.resolveDisplayMode(
            savedMode = null,
            isRestoring = false,
            hasMessageView = false,
            hasMessageReference = true,
        )

        // Assert
        assertThat(testSubject).isEqualTo(DisplayMode.MESSAGE_VIEW)
    }

    @Test
    fun `first launch without message reference shows message list`() {
        // Act
        val testSubject = MessageHomeActivity.resolveDisplayMode(
            savedMode = null,
            isRestoring = false,
            hasMessageView = false,
            hasMessageReference = false,
        )

        // Assert
        assertThat(testSubject).isEqualTo(DisplayMode.MESSAGE_LIST)
    }

    @Test
    fun `restored message view falls back to message list when message view is missing`() {
        // Act
        val testSubject = MessageHomeActivity.resolveDisplayMode(
            savedMode = DisplayMode.MESSAGE_VIEW,
            isRestoring = true,
            hasMessageView = false,
            hasMessageReference = true,
        )

        // Assert
        assertThat(testSubject).isEqualTo(DisplayMode.MESSAGE_LIST)
    }

    @Test
    fun `restored message view remains selected when message view exists`() {
        // Act
        val testSubject = MessageHomeActivity.resolveDisplayMode(
            savedMode = DisplayMode.MESSAGE_VIEW,
            isRestoring = true,
            hasMessageView = true,
            hasMessageReference = false,
        )

        // Assert
        assertThat(testSubject).isEqualTo(DisplayMode.MESSAGE_VIEW)
    }

    @Test
    fun `restored message list remains selected when message view exists`() {
        // Act
        val testSubject = MessageHomeActivity.resolveDisplayMode(
            savedMode = DisplayMode.MESSAGE_LIST,
            isRestoring = true,
            hasMessageView = true,
            hasMessageReference = true,
        )

        // Assert
        assertThat(testSubject).isEqualTo(DisplayMode.MESSAGE_LIST)
    }

    @Test
    fun `restored split view ignores intent message reference when message view is missing`() {
        // Act
        val testSubject = MessageHomeActivity.resolveDisplayMode(
            savedMode = DisplayMode.SPLIT_VIEW,
            isRestoring = true,
            hasMessageView = false,
            hasMessageReference = true,
        )

        // Assert
        assertThat(testSubject).isEqualTo(DisplayMode.MESSAGE_LIST)
    }

    @Test
    fun `restored split view shows message view when message view exists`() {
        // Act
        val testSubject = MessageHomeActivity.resolveDisplayMode(
            savedMode = DisplayMode.SPLIT_VIEW,
            isRestoring = true,
            hasMessageView = true,
            hasMessageReference = false,
        )

        // Assert
        assertThat(testSubject).isEqualTo(DisplayMode.MESSAGE_VIEW)
    }

    @Test
    fun `recreating the message list keeps the current search in a clean task`() {
        // Arrange
        val context = RuntimeEnvironment.getApplication()
        val accountId = AccountIdFactory.create()
        val folderId = FolderIdFactory.create()
        val search = LocalMessageSearch().apply {
            addAccountId(accountId)
            addAllowedFolder(folderId)
        }

        // Act
        MessageHomeActivity.recreateMessageList(context, search, noThreading = true)
        val testSubject = shadowOf(context).nextStartedActivity

        // Assert
        val cleanTaskFlags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        assertThat(testSubject.flags and cleanTaskFlags).isEqualTo(cleanTaskFlags)
        assertThat(testSubject.getBooleanExtra("no_threading", false)).isTrue()
        assertThat(testSubject.getByteArrayExtra("search_bytes"))
            .isNotNull()
            .transform { LocalMessageSearchSerializer.deserialize(it) }
            .given { restored ->
                assertThat(restored).prop(LocalMessageSearch::folderIds).isEqualTo(listOf(folderId))
                assertThat(restored).prop(LocalMessageSearch::accountIds).isEqualTo(setOf(accountId))
            }
    }

    @Test
    fun `search intent keeps the field and folder`() {
        // Arrange
        val accountId = AccountIdFactory.create()
        val folderId = FolderIdFactory.create()

        // Act
        val testSubject = MessageHomeActivity.createSearchIntent(
            context = RuntimeEnvironment.getApplication(),
            query = "invoice",
            field = MessageSearchField.TEXT_IN_SUBJECT,
            folder = SearchFolder(accountId, folderId),
            startedFrom = null,
        )

        // Assert
        assertThat(testSubject.action).isEqualTo(Intent.ACTION_SEARCH)
        assertThat(testSubject.getStringExtra(SearchManager.QUERY)).isEqualTo("invoice")
        assertThat(testSubject.getStringExtra("com.fsck.k9.search_field")).isEqualTo("TEXT_IN_SUBJECT")
        assertThat(testSubject.getBundleExtra(SearchManager.APP_DATA)).isNotNull().given { appData ->
            assertThat(appData.getString("com.fsck.k9.search_account")).isEqualTo(accountId.toString())
            assertThat(appData.getString("com.fsck.k9.search_folder")).isEqualTo(folderId.toString())
        }
        assertThat(MessageHomeActivity.getSearchStartedFrom(testSubject)).isNull()
    }

    @Test
    fun `search intent for all folders only keeps where the search was started`() {
        // Arrange
        val startedFrom = SearchFolder(AccountIdFactory.create(), FolderIdFactory.create())

        // Act
        val testSubject = MessageHomeActivity.createSearchIntent(
            context = RuntimeEnvironment.getApplication(),
            query = "invoice",
            field = MessageSearchField.ANY_TEXT,
            folder = null,
            startedFrom = startedFrom,
        )

        // Assert
        assertThat(testSubject.getBundleExtra(SearchManager.APP_DATA)).isNull()
        assertThat(MessageHomeActivity.getSearchStartedFrom(testSubject)).isEqualTo(startedFrom)
    }
}
