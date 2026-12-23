package com.fsck.k9.mail.internet

import com.fsck.k9.mail.Multipart
import com.fsck.k9.mail.Part

/**
 * Deletes the content of a downloaded message. Call this when the message is no longer needed.
 *
 * The content is written to temporary files that are only deleted when it is read. Because that isn't the case for all
 * parts of a saved message, thousands of files would be left.
 */
fun Part.deleteTemporaryFiles() {
    when (val body = body) {
        is BinaryTempFileBody -> body.file?.delete()
        is Multipart -> body.bodyParts.forEach { it.deleteTemporaryFiles() }
        is Part -> body.deleteTemporaryFiles()
    }
}
