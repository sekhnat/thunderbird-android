package com.fsck.k9.activity.misc

import android.os.Parcelable
import com.fsck.k9.message.Attachment.LoadingState
import java.io.File
import kotlinx.parcelize.Parcelize

/**
 * A picture that is displayed as part of the text.
 *
 * @property originalPath The file with the original size of a picture that was made smaller.
 */
@Parcelize
data class InlineAttachment(
    val contentId: String,
    val attachment: Attachment,
    val originalPath: String? = null,
) : Parcelable {
    val file: File? get() = attachment.fileName?.takeIf { attachment.state == LoadingState.COMPLETE }?.let { File(it) }

    /** The file with the best quality. */
    val sourceFile: File? get() = originalPath?.let { File(it) }?.takeIf { it.exists() } ?: file
}
