package net.thunderbird.library.outlook.pst

import java.io.InputStream

interface PstAttachment {
    val name: String?
    val mimeType: String?

    /** Used by the HTML code to refer to the attachment. */
    val contentId: String?

    /** Whether the attachment is displayed as part of the text. */
    val isInline: Boolean

    /** The location of the file, if the message only contains a link to it. */
    val linkedPath: String?

    val isMessage: Boolean

    /** Returns the contents of the attached file, or `null` if there are none. */
    fun openData(): InputStream?

    /** Returns the attached message, or `null` if this is a file. */
    fun readMessage(): PstMessage?
}
