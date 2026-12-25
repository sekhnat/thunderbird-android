package com.fsck.k9.ui.messageview

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Message.RecipientType
import com.fsck.k9.mail.Part
import com.fsck.k9.mailstore.AttachmentViewInfo
import com.fsck.k9.mailstore.MessageViewInfo
import com.fsck.k9.ui.R
import com.fsck.k9.ui.helper.SizeFormatter
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CoroutineScope
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextTitleSmall
import net.thunderbird.components.ui.bolt.organism.ModalBottomSheet
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.core.android.common.activity.CreateDocumentResultContract
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.preference.download.DownloadSettingsPreferenceManager
import net.thunderbird.core.ui.theme.api.ThemeManager
import net.thunderbird.feature.mail.message.reader.api.ui.MessageReaderViewContract
import net.thunderbird.feature.mail.messagefile.MessageFileLauncher
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private const val DATE_FORMAT_FLAGS = DateUtils.FORMAT_SHOW_DATE or
    DateUtils.FORMAT_SHOW_TIME or
    DateUtils.FORMAT_SHOW_YEAR or
    DateUtils.FORMAT_SHOW_WEEKDAY

/**
 * Displays a message that isn't part of a folder. If it couldn't be decrypted, only the header is displayed.
 */
@Composable
fun MessageFileView(
    messageViewInfo: MessageViewInfo,
    modifier: Modifier = Modifier,
    themeManager: ThemeManager = koinInject(),
    readerViewModel: MessageReaderViewContract.ViewModel<Part> =
        koinViewModel<MessageReaderViewContract.ViewModel<Part>>(),
) {
    var isShowingDetails by rememberSaveable { mutableStateOf(false) }
    var isShowingAttachments by rememberSaveable { mutableStateOf(false) }
    val attachmentHandler = rememberAttachmentHandler(messageViewInfo)

    AndroidView(
        factory = { context ->
            val themedContext = ContextThemeWrapper(context, themeManager.messageViewThemeResourceId)
            val view = LayoutInflater.from(themedContext).inflate(R.layout.message, null) as MessageTopView
            view.setAttachmentCallback(attachmentHandler)
            view.setMessageReaderViewModel(readerViewModel)
            view.setMessageHeaderClickListener(
                HeaderClickListener(
                    onDetailsClick = { isShowingDetails = true },
                    onAttachmentsClick = { isShowingAttachments = true },
                ),
            )
            view.show(messageViewInfo)
            view
        },
        modifier = modifier,
    )

    if (isShowingDetails) {
        DetailsSheet(messageViewInfo.message, onDismiss = { isShowingDetails = false })
    }
    if (isShowingAttachments) {
        AttachmentsSheet(attachmentHandler, onDismiss = { isShowingAttachments = false })
    }
}

private fun MessageTopView.show(messageViewInfo: MessageViewInfo) {
    setHeaders(messageViewInfo.message, account = null, showStar = false)
    messageHeaderView.hideCryptoStatus()
    setSubject(
        messageViewInfo.message.subject.orEmpty().ifEmpty { context.getString(R.string.general_no_subject) },
    )
    if (messageViewInfo.attachmentResolver != null) showMessageFromFile(messageViewInfo)
}

@Composable
private fun AttachmentsSheet(attachmentHandler: FileAttachmentHandler, onDismiss: () -> Unit) {
    val resources = LocalResources.current
    AttachmentListModalBottomSheet(
        attachments = attachmentHandler.attachments
            .filter { !it.inlineAttachment }
            .map { AttachmentListItemModel(it, isLocked = false) }
            .toPersistentList(),
        sizeFormatter = remember(resources) { SizeFormatter(resources) },
        onDismissRequest = onDismiss,
        onAttachmentClick = { attachment ->
            onDismiss()
            attachmentHandler.onViewAttachment(attachment)
        },
        onSaveClick = attachmentHandler::onSaveAttachment,
        onSaveAllClick = attachmentHandler::saveAll,
    )
}

@Composable
private fun DetailsSheet(message: Message, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(BoltTheme.spacings.double),
                verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
            ) {
                message.sentDate?.let { date ->
                    TextBodyLarge(text = DateUtils.formatDateTime(LocalContext.current, date.time, DATE_FORMAT_FLAGS))
                }
                val sections = listOf(
                    R.string.message_details_from_section_title to message.from,
                    R.string.message_details_replyto_section_title to message.replyTo,
                    R.string.message_details_to_section_title to message.getRecipients(RecipientType.TO),
                    R.string.message_details_cc_section_title to message.getRecipients(RecipientType.CC),
                    R.string.message_details_bcc_section_title to message.getRecipients(RecipientType.BCC),
                )
                sections.forEach { (title, addresses) ->
                    if (addresses.isNotEmpty()) {
                        TextTitleSmall(text = stringResource(title))
                        TextBodyLarge(text = addresses.joinToString("\n") { it.toDisplayText() })
                    }
                }
            }
        }
    }
}

private fun Address.toDisplayText(): String {
    return if (personal.isNullOrBlank()) address else "$personal <$address>"
}

@Composable
private fun rememberAttachmentHandler(messageViewInfo: MessageViewInfo): FileAttachmentHandler {
    val attachments = messageViewInfo.attachments.orEmpty()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fileSaver = koinInject<FileSaver>()
    val downloadSettings = koinInject<DownloadSettingsPreferenceManager>()
    val messageFileLauncher = koinInject<MessageFileLauncher>()
    val logger = koinInject<Logger>()

    // The handler and the launchers need each other.
    val holder = remember { arrayOfNulls<FileAttachmentHandler>(1) }
    val fileLauncher = rememberLauncherForActivityResult(CreateDocumentResultContract()) { uri ->
        if (uri != null) holder[0]?.saver?.onFileChosen(uri)
    }
    val folderLauncher = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) holder[0]?.saver?.onFolderChosen(uri, attachments)
    }
    return remember(attachments) {
        FileAttachmentHandler(
            attachments = attachments,
            context = context,
            scope = scope,
            messageFileLauncher = messageFileLauncher,
            logger = logger,
            createSaver = { createController ->
                AttachmentSaver(
                    context = context,
                    scope = scope,
                    fileSaver = fileSaver,
                    downloadSettingsPreferenceManager = downloadSettings,
                    createController = createController,
                    chooseFile = fileLauncher::launch,
                    chooseFolder = folderLauncher::chooseFolder,
                )
            },
        ).also { holder[0] = it }
    }
}

private fun ManagedActivityResultLauncher<Uri?, Uri?>.chooseFolder() = launch(null)

/**
 * The contents of the attachments are always available, so nothing is downloaded.
 */
private class FileAttachmentHandler(
    val attachments: List<AttachmentViewInfo>,
    private val context: Context,
    private val scope: CoroutineScope,
    private val messageFileLauncher: MessageFileLauncher,
    private val logger: Logger,
    createSaver: (createController: (AttachmentViewInfo) -> AttachmentController) -> AttachmentSaver,
) : AttachmentViewCallback, AttachmentDisplayController {
    val saver = createSaver(::createController)

    override fun onViewAttachment(attachment: AttachmentViewInfo) = createController(attachment).viewAttachment(scope)

    override fun onSaveAttachment(attachment: AttachmentViewInfo) = saver.save(attachment)

    fun saveAll() = saver.saveAll(attachments)

    override fun showAttachmentLoadingDialog() = Unit

    override fun hideAttachmentLoadingDialogOnMainThread() = Unit

    override fun refreshAttachmentThumbnail(attachment: AttachmentViewInfo) = Unit

    private fun createController(attachment: AttachmentViewInfo) = AttachmentController(
        context = context,
        controller = { _, _ -> error("Attachments of a file don't have to be downloaded") },
        attachmentDisplayController = this,
        attachment = attachment,
        messageFileLauncher = messageFileLauncher,
        logger = logger,
    )
}

private class HeaderClickListener(
    private val onDetailsClick: () -> Unit,
    private val onAttachmentsClick: () -> Unit,
) : MessageHeaderClickListener {
    override fun onParticipantsContainerClick() = onDetailsClick()

    /** There is no menu, because it belongs to messages of an account. */
    override fun onMenuItemClick(itemId: Int) = Unit

    override fun onViewAllAttachmentsClick() = onAttachmentsClick()
}
