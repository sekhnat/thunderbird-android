package com.fsck.k9.backend.imap

import com.fsck.k9.backend.api.BackendFolder
import com.fsck.k9.mail.store.imap.ImapFolder
import net.thunderbird.components.core.logging.Logger

private const val TAG = "ImapFolderExtras"
private const val EXTRA_UID_VALIDITY = "imapUidValidity"
internal const val EXTRA_HIGHEST_KNOWN_UID = "imapHighestKnownUid"

/**
 * Set to `1` for folders the user wanted to download completely. Messages that are older than the ones a sync looks at
 * are not removed from these folders.
 */
internal const val EXTRA_KEEP_OLD_MESSAGES = "imapKeepOldMessages"

/**
 * Removes all local messages if the server assigned new UIDs to the messages of this folder.
 */
internal fun BackendFolder.updateUidValidity(remoteFolder: ImapFolder, logger: Logger) {
    val uidValidity = remoteFolder.getUidValidity()
    val oldUidValidity = getFolderExtraNumber(EXTRA_UID_VALIDITY)
    if (oldUidValidity == null && uidValidity != null) {
        logger.debug(tag = TAG) { "Saving UIDVALIDITY for ${remoteFolder.serverId}" }
        setFolderExtraNumber(EXTRA_UID_VALIDITY, uidValidity)
    } else if (oldUidValidity != null && oldUidValidity != uidValidity) {
        logger.debug(tag = TAG) { "UIDVALIDITY for ${remoteFolder.serverId} changed; clearing local message cache" }
        clearAllMessages()
        setFolderExtraNumber(EXTRA_UID_VALIDITY, uidValidity!!)
        setFolderExtraNumber(EXTRA_HIGHEST_KNOWN_UID, 0)
    }
}
