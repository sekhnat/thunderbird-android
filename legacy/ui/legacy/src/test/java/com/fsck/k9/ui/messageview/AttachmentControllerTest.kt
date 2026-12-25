package com.fsck.k9.ui.messageview

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import app.k9mail.legacy.message.controller.MessagingListener
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import com.fsck.k9.mail.Part
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mailstore.AttachmentViewInfo
import com.fsck.k9.mailstore.LocalBodyPart
import com.fsck.k9.provider.AttachmentTempFileProvider
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.core.common.appConfig.PlatformConfigProvider
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.file.FileSaveError
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile
import net.thunderbird.core.preference.GeneralSettings
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.feature.account.AccountIdFactory
import org.junit.After
import org.junit.Before
import org.koin.core.context.GlobalContext.stopKoin
import org.koin.core.context.startKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

class AttachmentControllerTest : RobolectricTest() {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val logger = TestLogger()

    private val displayName = "document.pdf"
    private val mimeType = "application/pdf"
    private val part = LocalBodyPart(
        AccountIdFactory.of("00000000-0000-4000-0000-000000000000"),
        null,
        1L,
        42L,
    )

    @Before
    fun setUp() {
        startKoin {
            modules(
                module {
                    single<GeneralSettingsManager> { FakeGeneralSettingsManager() }
                    single<Logger> { this@AttachmentControllerTest.logger }
                },
            )
        }
        initializeAttachmentTempFileProvider()
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `attachment content is set available if download is success`() = runTest {
        // Arrange
        val fakeAttachment = AttachmentViewInfo(
            mimeType = mimeType,
            displayName = displayName,
            size = 42L,
            internalUri = "content://internal/path".toUri(),
            inlineAttachment = false,
            part = part,
            isContentAvailable = false,
        )

        val fakeAttachmentController = AttachmentController(
            context = context,
            controller = FakeAttachmentLoadingController(),
            attachmentDisplayController = FakeAttachmentDisplayController(),
            messageFileLauncher = FakeMessageFileLauncher(),
            attachment = fakeAttachment,
            ioDispatcher = UnconfinedTestDispatcher(),
            logger = logger,
        )
        val fileContent = "This is test data".toByteArray()
        val inputStream = ByteArrayInputStream(fileContent)
        val contentResolverShadow = shadowOf(context.contentResolver)

        contentResolverShadow.registerInputStream("content://internal/path".toUri(), inputStream)

        // Act
        fakeAttachmentController.viewAttachment(this)
        advanceUntilIdle()

        // Assert
        assertThat(fakeAttachment.isContentAvailable).isTrue()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `saveAttachmentTo should write internal URI data into document URI`() = runTest {
        // Arrange
        val internalUri = "content://internal/path".toUri()
        val documentUri = "content://document/path".toUri()

        val thisAttachment = AttachmentViewInfo(
            mimeType = mimeType,
            displayName = displayName,
            size = 42L,
            internalUri = internalUri,
            inlineAttachment = false,
            part = part,
            isContentAvailable = true,
        )

        val controller = AttachmentController(
            context = context,
            controller = FakeAttachmentLoadingController(),
            attachmentDisplayController = FakeAttachmentDisplayController(),
            messageFileLauncher = FakeMessageFileLauncher(),
            attachment = thisAttachment,
            ioDispatcher = UnconfinedTestDispatcher(),
            logger = logger,
        )

        val fileContent = "This is test data".toByteArray()
        val inputStream = ByteArrayInputStream(fileContent)
        val outputStream = ByteArrayOutputStream()

        val contentResolverShadow = shadowOf(context.contentResolver)
        contentResolverShadow.registerInputStream(internalUri, inputStream)
        contentResolverShadow.registerOutputStream(documentUri, outputStream)

        // Act
        controller.saveAttachmentTo(this, documentUri)
        advanceUntilIdle()

        // Assert
        val writtenBytes = outputStream.toByteArray()
        assertThat(writtenBytes).isEqualTo(fileContent)
    }

    @Test
    fun `saveAttachment should download and write the attachment`() = runTest {
        // Arrange
        val attachment = createAttachment(isContentAvailable = false)
        val fileContent = "This is test data".toByteArray()
        val outputStream = ByteArrayOutputStream()
        val contentResolverShadow = shadowOf(context.contentResolver)
        contentResolverShadow.registerInputStream(attachment.internalUri, ByteArrayInputStream(fileContent))
        contentResolverShadow.registerOutputStream("content://document/path".toUri(), outputStream)
        val fileSaver = FakeFileSaver()

        // Act
        val result = createAttachmentController(attachment, FakeAttachmentLoadingController())
            .saveAttachment(fileSaver, SaveLocation.Downloads, displayName)

        // Assert
        assertThat(result).isEqualTo(Outcome.Success(SavedFile(displayName)))
        assertThat(outputStream.toByteArray()).isEqualTo(fileContent)
        assertThat(fileSaver.mimeTypes).containsExactly("application/pdf")
    }

    @Test
    fun `saveAttachment should not create a file if the download fails`() = runTest {
        // Arrange
        val fileSaver = FakeFileSaver()
        val loadingController = object : AttachmentLoadingController {
            override fun loadAttachment(part: Part?, listener: MessagingListener) {
                listener.loadAttachmentFailed(AccountIdFactory.create(), MimeMessage(), checkNotNull(part), "")
            }
        }

        // Act
        val result = createAttachmentController(createAttachment(isContentAvailable = false), loadingController)
            .saveAttachment(fileSaver, SaveLocation.Downloads, displayName)

        // Assert
        assertThat(result).isEqualTo(Outcome.Failure(FileSaveError.WriteFailed))
        assertThat(fileSaver.mimeTypes).isEmpty()
    }

    private fun createAttachment(isContentAvailable: Boolean) = AttachmentViewInfo(
        mimeType = "application/octet-stream",
        displayName = displayName,
        size = 42L,
        internalUri = "content://internal/path".toUri(),
        inlineAttachment = false,
        part = part,
        isContentAvailable = isContentAvailable,
    )

    private fun createAttachmentController(
        attachment: AttachmentViewInfo,
        loadingController: AttachmentLoadingController,
    ) = AttachmentController(
        context = context,
        controller = loadingController,
        attachmentDisplayController = FakeAttachmentDisplayController(),
        messageFileLauncher = FakeMessageFileLauncher(),
        attachment = attachment,
        logger = logger,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `viewing attachment should an appropriate activity with ACTION intent`() = runTest {
        // Arrange
        val application = ApplicationProvider.getApplicationContext<Application>()
        val shadowApplication = shadowOf(application)
        val contentResolverShadow = shadowOf(context.contentResolver)
        val internalUri = "content://internal/path".toUri()

        val thisAttachment = AttachmentViewInfo(
            mimeType = mimeType,
            displayName = displayName,
            size = 42L,
            internalUri = internalUri,
            inlineAttachment = false,
            part = part,
            isContentAvailable = true,
        )

        val controller = AttachmentController(
            context = context,
            controller = FakeAttachmentLoadingController(),
            attachmentDisplayController = FakeAttachmentDisplayController(),
            messageFileLauncher = FakeMessageFileLauncher(),
            attachment = thisAttachment,
            ioDispatcher = UnconfinedTestDispatcher(),
            logger = logger,
        )

        val fileContent = "This is test data".toByteArray()
        val inputStream = ByteArrayInputStream(fileContent)
        contentResolverShadow.registerInputStream(internalUri, inputStream)

        // Act
        controller.viewAttachment(this)
        advanceUntilIdle()

        // Assert
        val intent = shadowApplication.nextStartedActivity
        assertThat(intent).isNotNull()
        assertThat(intent.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(intent.type).isEqualTo("application/octet-stream")
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `viewing an attached email should open it in this app`() = runTest {
        // Arrange
        val application = ApplicationProvider.getApplicationContext<Application>()
        val internalUri = "content://internal/email".toUri()
        val emailAttachment = AttachmentViewInfo(
            mimeType = "application/octet-stream",
            displayName = "message.eml",
            size = 42L,
            internalUri = internalUri,
            inlineAttachment = false,
            part = part,
            isContentAvailable = true,
        )
        val testSubject = AttachmentController(
            context = context,
            controller = FakeAttachmentLoadingController(),
            attachmentDisplayController = FakeAttachmentDisplayController(),
            messageFileLauncher = FakeMessageFileLauncher(),
            attachment = emailAttachment,
            ioDispatcher = UnconfinedTestDispatcher(),
            logger = logger,
        )
        shadowOf(context.contentResolver)
            .registerInputStream(internalUri, ByteArrayInputStream("Subject: Test".toByteArray()))

        // Act
        testSubject.viewAttachment(this)
        advanceUntilIdle()

        // Assert
        val intent = shadowOf(application).nextStartedActivity
        assertThat(intent.action).isEqualTo(ACTION_OPEN_MESSAGE_FILE)
        assertThat(intent.data?.authority).isEqualTo("${context.packageName}.tempfileprovider")
    }

    private fun initializeAttachmentTempFileProvider() {
        val attachmentTempFileProviderAuthority = "${context.packageName}.tempfileprovider"

        val info = ProviderInfo().apply {
            authority = attachmentTempFileProviderAuthority
            grantUriPermissions = true
        }
        Robolectric.buildContentProvider(AttachmentTempFileProvider::class.java).create(info)
    }

    class FakeAttachmentDisplayController : AttachmentDisplayController {
        override fun showAttachmentLoadingDialog() = Unit

        override fun hideAttachmentLoadingDialogOnMainThread() = Unit

        override fun refreshAttachmentThumbnail(attachment: AttachmentViewInfo) = Unit
    }

    class FakeAttachmentLoadingController : AttachmentLoadingController {
        override fun loadAttachment(
            part: Part?,
            listener: MessagingListener,
        ) {
            listener.loadAttachmentFinished(AccountIdFactory.create(), MimeMessage(), checkNotNull(part))
        }
    }

    private class FakeGeneralSettingsManager : GeneralSettingsManager {
        override fun getSettings(): GeneralSettings = getConfig()
        override fun getSettingsFlow(): Flow<GeneralSettings> = getConfigFlow()
        override fun getConfig(): GeneralSettings = GeneralSettings(
            platformConfigProvider = object : PlatformConfigProvider {
                override val isDebug: Boolean = true
            },
        )

        override fun getConfigFlow(): Flow<GeneralSettings> = flowOf(getConfig())
        override fun save(config: GeneralSettings) = Unit
    }
}
