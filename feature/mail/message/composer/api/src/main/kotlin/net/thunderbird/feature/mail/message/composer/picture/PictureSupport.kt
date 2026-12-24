package net.thunderbird.feature.mail.message.composer.picture

import android.net.Uri
import java.io.File
import net.thunderbird.feature.mail.message.composer.richtext.RichTextEditor

/**
 * Connects the editor with the files of the pictures in the text. A picture is identified by the content ID that is
 * used for it in the message.
 */
interface PictureSupport {
    val isCameraAvailable: Boolean

    /**
     * Whether the picture belongs to this message. Its file can still be loading.
     */
    fun isKnown(contentId: String): Boolean

    fun getFile(contentId: String): File?

    /**
     * Whether there is more than one size to choose from.
     */
    fun isResizable(contentId: String): Boolean

    fun onChoosePicturesClick()

    fun onTakePictureClick()

    /**
     * @param pictureIndex The position in [RichTextEditor.pictureIds].
     */
    fun onResizePictureClick(pictureIndex: Int)

    /**
     * Called when the user pasted pictures, or chose them using the keyboard.
     *
     * @param access Has to be referenced for as long as [uris] are read.
     */
    fun onPicturesReceived(uris: List<Uri>, access: Any)
}
