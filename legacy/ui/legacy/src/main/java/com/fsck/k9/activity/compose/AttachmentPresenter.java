package com.fsck.k9.activity.compose;


import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;

import androidx.annotation.Nullable;
import androidx.core.os.BundleCompat;
import androidx.loader.app.LoaderManager;
import androidx.loader.content.Loader;
import com.fsck.k9.activity.compose.ComposeCryptoStatus.AttachErrorState;
import com.fsck.k9.activity.loader.AttachmentContentLoader;
import com.fsck.k9.activity.loader.AttachmentInfoLoader;
import com.fsck.k9.activity.misc.Attachment;
import com.fsck.k9.activity.misc.InlineAttachment;
import app.k9mail.legacy.message.controller.MessageReference;
import net.thunderbird.components.core.logging.Logger;
import net.thunderbird.core.common.exception.MessagingException;
import com.fsck.k9.mailstore.AttachmentViewInfo;
import com.fsck.k9.mailstore.LocalMessage;
import com.fsck.k9.mailstore.MessageViewInfo;
import com.fsck.k9.message.Attachment.LoadingState;
import com.fsck.k9.provider.RawMessageProvider;
import net.thunderbird.feature.mail.message.composer.picture.PictureFile;


public class AttachmentPresenter {
    private static final String STATE_KEY_ATTACHMENTS = "com.fsck.k9.activity.MessageCompose.attachments";
    private static final String STATE_KEY_INLINE_ATTACHMENTS = "inlineAttachments";
    private static final String STATE_KEY_PICTURE_IDS = "pictureIds";
    private static final String STATE_KEY_WAITING_FOR_ATTACHMENTS = "waitingForAttachments";
    private static final String STATE_KEY_NEXT_LOADER_ID = "nextLoaderId";
    private static final String STATE_KEY_COMPLETE_MESSAGE_DOWNLOAD = "completeMessageDownload";

    private static final String LOADER_ARG_ATTACHMENT = "attachment";
    private static final int LOADER_ID_MASK = 1 << 16;
    private static final int MAX_TOTAL_LOADERS = LOADER_ID_MASK - 1;
    public static final int REQUEST_CODE_ATTACHMENT_URI = 1;


    // injected state
    private final Context context;
    private final AttachmentMvpView attachmentMvpView;
    private final LoaderManager loaderManager;
    private final AttachmentsChangedListener listener;
    private final Logger logger;

    // persistent state
    private final LinkedHashMap<Uri, Attachment> attachments;
    private final LinkedHashMap<Uri, InlineAttachment> inlineAttachments;
    /** The content IDs of all pictures that are or were in the text. The other ones belong to the quoted message. */
    private final LinkedHashSet<String> pictureIds = new LinkedHashSet<>();
    private int nextLoaderId = 0;
    private WaitingAction actionToPerformAfterWaiting = WaitingAction.NONE;
    private CompleteMessageDownload completeMessageDownload = CompleteMessageDownload.NONE;


    public AttachmentPresenter(Context context, AttachmentMvpView attachmentMvpView, LoaderManager loaderManager,
                               AttachmentsChangedListener listener, Logger logger) {
        this.context = context;
        this.logger = logger;
        this.attachmentMvpView = attachmentMvpView;
        this.loaderManager = loaderManager;
        this.listener = listener;

        attachments = new LinkedHashMap<>();
        inlineAttachments = new LinkedHashMap<>();
    }

    public void onSaveInstanceState(Bundle outState) {
        outState.putString(STATE_KEY_WAITING_FOR_ATTACHMENTS, actionToPerformAfterWaiting.name());
        outState.putParcelableArrayList(STATE_KEY_ATTACHMENTS, createAttachmentList());
        outState.putParcelableArrayList(STATE_KEY_INLINE_ATTACHMENTS, new ArrayList<>(inlineAttachments.values()));
        outState.putStringArrayList(STATE_KEY_PICTURE_IDS, new ArrayList<>(pictureIds));
        outState.putInt(STATE_KEY_NEXT_LOADER_ID, nextLoaderId);
        outState.putString(STATE_KEY_COMPLETE_MESSAGE_DOWNLOAD, completeMessageDownload.name());
    }

    public void onRestoreInstanceState(Bundle savedInstanceState) {
        actionToPerformAfterWaiting = WaitingAction.valueOf(
                savedInstanceState.getString(STATE_KEY_WAITING_FOR_ATTACHMENTS));
        nextLoaderId = savedInstanceState.getInt(STATE_KEY_NEXT_LOADER_ID);
        completeMessageDownload = CompleteMessageDownload.valueOf(savedInstanceState.getString(
                STATE_KEY_COMPLETE_MESSAGE_DOWNLOAD, CompleteMessageDownload.NONE.name()));

        ArrayList<Attachment> attachmentList = savedInstanceState.getParcelableArrayList(STATE_KEY_ATTACHMENTS);
        // noinspection ConstantConditions, we know this is set in onSaveInstanceState
        for (Attachment attachment : attachmentList) {
            attachments.put(attachment.uri, attachment);
            attachmentMvpView.addAttachmentView(attachment);

            if (attachment.getState() == LoadingState.URI_ONLY) {
                initAttachmentInfoLoader(attachment);
            } else if (attachment.getState() == LoadingState.METADATA) {
                initAttachmentContentLoader(attachment);
            }
        }

        ArrayList<InlineAttachment> inlineAttachmentList = BundleCompat.getParcelableArrayList(
                savedInstanceState, STATE_KEY_INLINE_ATTACHMENTS, InlineAttachment.class);
        if (inlineAttachmentList != null) {
            for (InlineAttachment inlineAttachment : inlineAttachmentList) {
                Attachment attachment = inlineAttachment.getAttachment();
                inlineAttachments.put(attachment.uri, inlineAttachment);
                if (attachment.getState() == LoadingState.METADATA) {
                    initInlineAttachmentContentLoader(attachment);
                }
            }
        }
        ArrayList<String> pictureIdList = savedInstanceState.getStringArrayList(STATE_KEY_PICTURE_IDS);
        if (pictureIdList != null) {
            pictureIds.addAll(pictureIdList);
        }

        if (completeMessageDownload == CompleteMessageDownload.IN_PROGRESS) {
            // The result of the download would have gone to the previous activity instance, so ask again.
            attachmentMvpView.downloadCompleteMessage();
        }
    }

    public boolean checkOkForSendingOrDraftSaving(WaitingAction waitingAction) {
        if (actionToPerformAfterWaiting != WaitingAction.NONE) {
            return true;
        }

        if (completeMessageDownload == CompleteMessageDownload.FAILED) {
            completeMessageDownload = CompleteMessageDownload.IN_PROGRESS;
            attachmentMvpView.downloadCompleteMessage();
        }

        if (completeMessageDownload == CompleteMessageDownload.IN_PROGRESS || hasLoadingAttachments()) {
            actionToPerformAfterWaiting = waitingAction;
            attachmentMvpView.showWaitingForAttachmentDialog(actionToPerformAfterWaiting);
            return true;
        }

        return false;
    }

    private boolean hasLoadingAttachments() {
        for (Attachment attachment : attachments.values()) {
            if (isLoading(attachment)) {
                return true;
            }
        }
        for (InlineAttachment inlineAttachment : inlineAttachments.values()) {
            if (isLoading(inlineAttachment.getAttachment())) {
                return true;
            }
        }
        return false;
    }

    private boolean isLoading(Attachment attachment) {
        if (attachment.getState() == LoadingState.COMPLETE) {
            return false;
        }

        Loader loader = loaderManager.getLoader(attachment.loaderId);
        return loader != null && loader.isStarted();
    }

    public ArrayList<Attachment> createAttachmentList() {
        ArrayList<Attachment> result = new ArrayList<>();
        for (Attachment attachment : attachments.values()) {
            result.add(attachment);
        }
        return result;
    }

    public List<com.fsck.k9.message.Attachment> getAttachments() {
        return new ArrayList<>(attachments.values());
    }

    public Map<String, com.fsck.k9.message.Attachment> getInlineAttachments() {
        Map<String, com.fsck.k9.message.Attachment> result = new LinkedHashMap<>();
        for (InlineAttachment attachment : inlineAttachments.values()) {
            result.put(attachment.getContentId(), attachment.getAttachment());
        }
        return result;
    }

    /**
     * The pictures in the text and the quoted message, without the ones that were removed from the text.
     *
     * @param idsInText The content IDs of the pictures in the text.
     */
    public Map<String, com.fsck.k9.message.Attachment> getInlineAttachments(Collection<String> idsInText) {
        Map<String, com.fsck.k9.message.Attachment> result = getInlineAttachments();
        for (String pictureId : pictureIds) {
            if (!idsInText.contains(pictureId)) {
                result.remove(pictureId);
            }
        }
        return result;
    }

    /**
     * The attachments of a message that can't have pictures in the text.
     *
     * @param idsInText The content IDs of the pictures in the text, which are added to the other attachments.
     */
    public List<com.fsck.k9.message.Attachment> getAttachmentsWithPictures(Collection<String> idsInText) {
        List<com.fsck.k9.message.Attachment> result = getAttachments();
        for (String pictureId : new LinkedHashSet<>(idsInText)) {
            InlineAttachment inlineAttachment = getInlineAttachment(pictureId);
            if (inlineAttachment != null) {
                result.add(inlineAttachment.getAttachment());
            }
        }
        return result;
    }

    @Nullable
    public InlineAttachment getInlineAttachment(String contentId) {
        for (InlineAttachment inlineAttachment : inlineAttachments.values()) {
            if (inlineAttachment.getContentId().equals(contentId)) {
                return inlineAttachment;
            }
        }
        return null;
    }

    /**
     * Has to be called with the content IDs of the pictures in the text of a draft.
     */
    public void addPictureIds(Collection<String> contentIds) {
        pictureIds.addAll(contentIds);
    }

    /**
     * Adds a picture that will be put into the text.
     *
     * @param original The picture before it was made smaller.
     */
    public void addPicture(String contentId, PictureFile picture, PictureFile original) {
        pictureIds.add(contentId);

        Uri uri = Uri.fromFile(picture.getFile());
        String name = "image" + pictureIds.size() + "." + picture.getExtension();
        Attachment attachment = Attachment.createAttachment(uri, 0, picture.getMimeType(), false, true)
                .deriveWithMetadataLoaded(picture.getMimeType(), name, picture.getFile().length())
                .deriveWithLoadComplete(picture.getFile().getAbsolutePath());
        inlineAttachments.put(uri, new InlineAttachment(contentId, attachment, original.getFile().getAbsolutePath()));
        listener.onAttachmentAdded();
    }

    /**
     * The number of bytes of all attachments and pictures.
     *
     * @param idsInText The content IDs of the pictures in the text.
     */
    public long getTotalSize(Collection<String> idsInText) {
        long totalSize = 0;
        List<com.fsck.k9.message.Attachment> allAttachments = getAttachments();
        allAttachments.addAll(getInlineAttachments(idsInText).values());
        for (com.fsck.k9.message.Attachment attachment : allAttachments) {
            if (attachment.getFileName() != null) {
                totalSize += new File(attachment.getFileName()).length();
            }
        }
        return totalSize;
    }

    public void onClickAddAttachment(RecipientPresenter recipientPresenter) {
        ComposeCryptoStatus currentCachedCryptoStatus = recipientPresenter.getCurrentCachedCryptoStatus();
        if (currentCachedCryptoStatus == null) {
            return;
        }

        AttachErrorState maybeAttachErrorState = currentCachedCryptoStatus.getAttachErrorStateOrNull();
        if (maybeAttachErrorState != null) {
            recipientPresenter.showPgpAttachError(maybeAttachErrorState);
            return;
        }

        attachmentMvpView.showPickAttachmentDialog(REQUEST_CODE_ATTACHMENT_URI);
    }

    private void addExternalAttachment(Uri uri) {
        addExternalAttachment(uri, null);
    }

    private void addInternalAttachment(AttachmentViewInfo attachmentViewInfo) {
        if (attachments.containsKey(attachmentViewInfo.internalUri)) {
            throw new IllegalStateException("Received the same attachmentViewInfo twice!");
        }

        int loaderId = getNextFreeLoaderId();
        Attachment attachment = Attachment.createAttachment(
                attachmentViewInfo.internalUri, loaderId, attachmentViewInfo.mimeType, true, true);
        attachment = attachment.deriveWithMetadataLoaded(
                attachmentViewInfo.mimeType, attachmentViewInfo.displayName, attachmentViewInfo.size);

        addAttachmentAndStartLoader(attachment);
    }

    public void addExternalAttachment(Uri uri, String contentType) {
        addAttachment(uri, contentType, false, false);
    }

    private void addInlineAttachment(AttachmentViewInfo attachmentViewInfo) {
        if (inlineAttachments.containsKey(attachmentViewInfo.internalUri)) {
            throw new IllegalStateException("Received the same attachmentViewInfo twice!");
        }

        int loaderId = getNextFreeLoaderId();
        Attachment attachment = Attachment.createAttachment(
                attachmentViewInfo.internalUri, loaderId, attachmentViewInfo.mimeType, true, true);
        attachment = attachment.deriveWithMetadataLoaded(
                attachmentViewInfo.mimeType, attachmentViewInfo.displayName, attachmentViewInfo.size);

        inlineAttachments.put(
            attachment.uri, new InlineAttachment(attachmentViewInfo.part.getContentId(), attachment, null));
        initInlineAttachmentContentLoader(attachment);
    }

    private void initInlineAttachmentContentLoader(Attachment attachment) {
        Bundle bundle = new Bundle();
        bundle.putParcelable(LOADER_ARG_ATTACHMENT, attachment.uri);
        loaderManager.initLoader(attachment.loaderId, bundle, mInlineAttachmentContentLoaderCallback);
    }

    private void addInternalAttachment(Uri uri, String contentType, boolean allowMessageType) {
        addAttachment(uri, contentType, allowMessageType, true);
    }

    private void addAttachment(Uri uri, String contentType, boolean allowMessageType, boolean internalAttachment) {
        if (attachments.containsKey(uri)) {
            return;
        }

        int loaderId = getNextFreeLoaderId();
        Attachment attachment = Attachment.createAttachment(uri, loaderId, contentType, allowMessageType, internalAttachment);

        addAttachmentAndStartLoader(attachment);
    }

    public boolean loadAllAvailableAttachments(MessageViewInfo messageViewInfo) {
        boolean allPartsAvailable = true;

        for (AttachmentViewInfo attachmentViewInfo : messageViewInfo.attachments) {
            if (!attachmentViewInfo.isContentAvailable()) {
                allPartsAvailable = false;
                continue;
            }

            if (isAlreadyAdded(attachmentViewInfo)) {
                continue;
            }

            if (attachmentViewInfo.inlineAttachment) {
                addInlineAttachment(attachmentViewInfo);
            } else {
                addInternalAttachment(attachmentViewInfo);
            }
        }

        return allPartsAvailable;
    }

    private boolean isAlreadyAdded(AttachmentViewInfo attachmentViewInfo) {
        return attachments.containsKey(attachmentViewInfo.internalUri) ||
                inlineAttachments.containsKey(attachmentViewInfo.internalUri);
    }

    /**
     * Loads the attachments of a draft that is being edited.
     *
     * <p>Unlike a message that is only displayed, an edited draft is written back to the server. Attachments whose
     * content was not downloaded are therefore not just missing from the screen, they are lost on the next save. So
     * the complete message is fetched once, mirroring what the message view offers through its download button.</p>
     */
    public void processDraftMessage(MessageViewInfo messageViewInfo) {
        boolean allPartsAvailable = loadAllAvailableAttachments(messageViewInfo);
        if (allPartsAvailable) {
            completeMessageDownload = CompleteMessageDownload.NONE;
            postPerformStalledAction();
            return;
        }

        switch (completeMessageDownload) {
            case NONE: {
                completeMessageDownload = CompleteMessageDownload.IN_PROGRESS;
                attachmentMvpView.downloadCompleteMessage();
                break;
            }
            case IN_PROGRESS: {
                if (messageViewInfo.isMessageIncomplete) {
                    // Loaded again before the download finished, e.g. after a rotation. The result is still to come.
                    break;
                }
                onCompleteMessageDownloadFailed();
                break;
            }
            case FAILED: {
                attachmentMvpView.showMissingAttachmentsPartialMessageWarning();
                break;
            }
        }
    }

    /**
     * Called when fetching the complete message of a draft failed, for example without a network connection.
     *
     * <p>Sending or saving now would drop the missing parts, so a waiting send or save is cancelled. The next attempt
     * to send or save tries the download again.</p>
     */
    public void onCompleteMessageDownloadFailed() {
        if (completeMessageDownload != CompleteMessageDownload.IN_PROGRESS) {
            return;
        }

        completeMessageDownload = CompleteMessageDownload.FAILED;
        if (actionToPerformAfterWaiting != WaitingAction.NONE) {
            actionToPerformAfterWaiting = WaitingAction.NONE;
            attachmentMvpView.dismissWaitingForAttachmentDialog();
        }
        attachmentMvpView.showMissingAttachmentsPartialMessageWarning();
    }

    /**
     * Whether the draft being edited still lacks parts that were not downloaded. Saving it in this state would remove
     * those parts from the server.
     */
    public boolean hasMissingDraftParts() {
        return completeMessageDownload != CompleteMessageDownload.NONE;
    }

    public void processMessageToForward(MessageViewInfo messageViewInfo) {
        boolean isMissingParts = !loadAllAvailableAttachments(messageViewInfo);
        if (isMissingParts) {
            attachmentMvpView.showMissingAttachmentsPartialMessageWarning();
        }
    }

    public void processMessageToForwardAsAttachment(MessageViewInfo messageViewInfo) throws MessagingException {
        if (messageViewInfo.isMessageIncomplete) {
            attachmentMvpView.showMissingAttachmentsPartialMessageForwardWarning();
        } else {
            LocalMessage localMessage = (LocalMessage) messageViewInfo.message;
            MessageReference messageReference = localMessage.makeMessageReference();
            Uri rawMessageUri = RawMessageProvider.getRawMessageUri(messageReference);

            addInternalAttachment(rawMessageUri, "message/rfc822", true);
        }
    }

    private void addAttachmentAndStartLoader(Attachment attachment) {
        attachments.put(attachment.uri, attachment);
        listener.onAttachmentAdded();
        attachmentMvpView.addAttachmentView(attachment);

        if (attachment.getState() == LoadingState.URI_ONLY) {
            initAttachmentInfoLoader(attachment);
        } else if (attachment.getState() == LoadingState.METADATA) {
            initAttachmentContentLoader(attachment);
        } else {
            throw new IllegalStateException("Attachment can only be added in URI_ONLY or METADATA state!");
        }
    }

    private void initAttachmentInfoLoader(Attachment attachment) {
        if (attachment.getState() != LoadingState.URI_ONLY) {
            throw new IllegalStateException("initAttachmentInfoLoader can only be called for URI_ONLY state!");
        }

        Bundle bundle = new Bundle();
        bundle.putParcelable(LOADER_ARG_ATTACHMENT, attachment.uri);
        loaderManager.initLoader(attachment.loaderId, bundle, mAttachmentInfoLoaderCallback);
    }

    private void initAttachmentContentLoader(Attachment attachment) {
        if (attachment.getState() != LoadingState.METADATA) {
            throw new IllegalStateException("initAttachmentContentLoader can only be called for METADATA state!");
        }

        Bundle bundle = new Bundle();
        bundle.putParcelable(LOADER_ARG_ATTACHMENT, attachment.uri);
        loaderManager.initLoader(attachment.loaderId, bundle, mAttachmentContentLoaderCallback);
    }

    private int getNextFreeLoaderId() {
        if (nextLoaderId >= MAX_TOTAL_LOADERS) {
            throw new AssertionError("more than " + MAX_TOTAL_LOADERS + " attachments? hum.");
        }
        return LOADER_ID_MASK | nextLoaderId++;
    }

    private LoaderManager.LoaderCallbacks<Attachment> mAttachmentInfoLoaderCallback =
            new LoaderManager.LoaderCallbacks<Attachment>() {
                @Override
                public Loader<Attachment> onCreateLoader(int id, Bundle args) {
                    Uri uri = BundleCompat.getParcelable(args, LOADER_ARG_ATTACHMENT, Uri.class);
                    return new AttachmentInfoLoader(context, attachments.get(uri), logger);
                }

                @Override
                public void onLoadFinished(Loader<Attachment> loader, Attachment attachment) {
                    int loaderId = loader.getId();
                    loaderManager.destroyLoader(loaderId);

                    if (!attachments.containsKey(attachment.uri)) {
                        return;
                    }

                    if (attachment.getState() == LoadingState.METADATA) {
                        attachmentMvpView.updateAttachmentView(attachment);
                        attachments.put(attachment.uri, attachment);
                        initAttachmentContentLoader(attachment);
                    } else {
                        attachments.remove(attachment.uri);
                        attachmentMvpView.removeAttachmentView(attachment);
                    }
                }

                @Override
                public void onLoaderReset(Loader<Attachment> loader) {
                    // nothing to do
                }
            };

    private LoaderManager.LoaderCallbacks<Attachment> mAttachmentContentLoaderCallback =
            new LoaderManager.LoaderCallbacks<Attachment>() {
                @Override
                public Loader<Attachment> onCreateLoader(int id, Bundle args) {
                    Uri uri = BundleCompat.getParcelable(args, LOADER_ARG_ATTACHMENT, Uri.class);
                    return new AttachmentContentLoader(context, attachments.get(uri), logger);
                }

                @Override
                public void onLoadFinished(Loader<Attachment> loader, Attachment attachment) {
                    int loaderId = loader.getId();
                    loaderManager.destroyLoader(loaderId);

                    if (!attachments.containsKey(attachment.uri)) {
                        return;
                    }

                    if (attachment.getState() == Attachment.LoadingState.COMPLETE) {
                        attachmentMvpView.updateAttachmentView(attachment);
                        attachments.put(attachment.uri, attachment);
                    } else {
                        attachments.remove(attachment.uri);
                        attachmentMvpView.removeAttachmentView(attachment);
                    }

                    postPerformStalledAction();
                }

                @Override
                public void onLoaderReset(Loader<Attachment> loader) {
                    // nothing to do
                }
            };

    private LoaderManager.LoaderCallbacks<Attachment> mInlineAttachmentContentLoaderCallback =
            new LoaderManager.LoaderCallbacks<Attachment>() {
                @Override
                public Loader<Attachment> onCreateLoader(int id, Bundle args) {
                    Uri uri = BundleCompat.getParcelable(args, LOADER_ARG_ATTACHMENT, Uri.class);
                    return new AttachmentContentLoader(context, inlineAttachments.get(uri).getAttachment(), logger);
                }

                @Override
                public void onLoadFinished(Loader<Attachment> loader, Attachment attachment) {
                    int loaderId = loader.getId();
                    loaderManager.destroyLoader(loaderId);

                    if (attachment.getState() == Attachment.LoadingState.COMPLETE) {
                        inlineAttachments.put(attachment.uri, new InlineAttachment(
                                inlineAttachments.get(attachment.uri).getContentId(), attachment, null));
                        listener.onInlineAttachmentLoaded();
                    } else {
                        inlineAttachments.remove(attachment.uri);
                    }

                    postPerformStalledAction();
                }

                @Override
                public void onLoaderReset(Loader<Attachment> loader) {
                    // nothing to do
                }
            };

    private void postPerformStalledAction() {
        new Handler().post(new Runnable() {
            @Override
            public void run() {
                performStalledAction();
            }
        });
    }

    private void performStalledAction() {
        if (actionToPerformAfterWaiting == WaitingAction.NONE) {
            return;
        }

        if (completeMessageDownload == CompleteMessageDownload.IN_PROGRESS || hasLoadingAttachments()) {
            return;
        }

        attachmentMvpView.dismissWaitingForAttachmentDialog();

        WaitingAction waitingFor = actionToPerformAfterWaiting;
        actionToPerformAfterWaiting = WaitingAction.NONE;

        switch (waitingFor) {
            case SEND: {
                attachmentMvpView.performSendAfterChecks();
                break;
            }
            case SAVE: {
                attachmentMvpView.performSaveAfterChecks();
                break;
            }
        }
    }

    private void addAttachmentsFromResultIntent(Intent data) {
        // TODO draftNeedsSaving = true
        ClipData clipData = data.getClipData();
        if (clipData != null) {
            for (int i = 0, end = clipData.getItemCount(); i < end; i++) {
                Uri uri = clipData.getItemAt(i).getUri();
                if (uri != null) {
                    addExternalAttachment(uri);
                }
            }
            return;
        }

        Uri uri = data.getData();
        if (uri != null) {
            addExternalAttachment(uri);
        }
    }

    public void attachmentProgressDialogCancelled() {
        actionToPerformAfterWaiting = WaitingAction.NONE;
    }

    public void onClickRemoveAttachment(Uri uri) {
        Attachment attachment = attachments.get(uri);

        loaderManager.destroyLoader(attachment.loaderId);

        attachmentMvpView.removeAttachmentView(attachment);
        attachments.remove(uri);
        listener.onAttachmentRemoved();
    }

    public void onActivityResult(int resultCode, int requestCode, Intent data) {
        if (requestCode != REQUEST_CODE_ATTACHMENT_URI) {
            throw new AssertionError("onActivityResult must only be called for our request code");
        }
        if (resultCode != Activity.RESULT_OK) {
            return;
        }

        if (data == null) {
            return;
        }
        addAttachmentsFromResultIntent(data);
    }

    public enum WaitingAction {
        NONE,
        SEND,
        SAVE
    }

    private enum CompleteMessageDownload {
        NONE,
        IN_PROGRESS,
        FAILED
    }

    public interface AttachmentMvpView {
        void showWaitingForAttachmentDialog(WaitingAction waitingAction);
        void dismissWaitingForAttachmentDialog();
        void showPickAttachmentDialog(int requestCode);

        void addAttachmentView(Attachment attachment);
        void removeAttachmentView(Attachment attachment);
        void updateAttachmentView(Attachment attachment);

        // TODO these should not really be here :\
        void performSendAfterChecks();
        void performSaveAfterChecks();

        void showMissingAttachmentsPartialMessageWarning();
        void showMissingAttachmentsPartialMessageForwardWarning();
        void downloadCompleteMessage();
    }

    public interface AttachmentsChangedListener {
        void onAttachmentAdded();
        void onAttachmentRemoved();
        void onInlineAttachmentLoaded();
    }
}
