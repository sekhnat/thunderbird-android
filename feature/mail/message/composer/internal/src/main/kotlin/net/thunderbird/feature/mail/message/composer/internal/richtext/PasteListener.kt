package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.content.ClipData
import android.net.Uri
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.SpannedString
import android.view.View
import androidx.core.view.ContentInfoCompat
import androidx.core.view.OnReceiveContentListener
import com.fleeksoft.ksoup.Ksoup

internal class PastedContent(val text: Spanned, val hasTooLargeTable: Boolean = false)

/**
 * Handles pasted and dropped content with formatting, tables or pictures. Plain text is left to the system.
 */
internal class PasteListener(
    private val onPaste: (PastedContent) -> Unit,
    private val onPicturesReceived: (uris: List<Uri>, access: Any) -> Boolean,
    private val cellToPlainText: (CharSequence) -> String,
) : OnReceiveContentListener {
    override fun onReceiveContent(view: View, payload: ContentInfoCompat): ContentInfoCompat? {
        val content = readContent(payload)
        return when {
            content != null && content.text.isNotEmpty() -> {
                onPaste(content)
                null
            }

            receivePictures(payload) -> null

            else -> payload.takeIf { content == null }
        }
    }

    private fun receivePictures(payload: ContentInfoCompat): Boolean {
        val clip = payload.clip
        val uris = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
        val hasPictures = uris.isNotEmpty() && clip.description.hasMimeType(PICTURE_MIME_TYPE)
        return hasPictures && onPicturesReceived(uris, payload)
    }

    private fun readContent(payload: ContentInfoCompat): PastedContent? {
        val isPaste = payload.source == ContentInfoCompat.SOURCE_CLIPBOARD ||
            payload.source == ContentInfoCompat.SOURCE_DRAG_AND_DROP
        if (!isPaste || payload.clip.itemCount != 1) return null

        val item = payload.clip.getItemAt(0)
        val isPlainText = payload.flags and ContentInfoCompat.FLAG_CONVERT_TO_PLAIN_TEXT != 0
        return if (isPlainText) readPlainText(item) else readContent(item)
    }

    private fun readPlainText(item: ClipData.Item): PastedContent? {
        return item.text?.let { PastedContent(SpannedString(it.withTablesAsText(cellToPlainText).toString())) }
    }

    /**
     * Reads the tables in text that was pasted by the keyboard, which only inserts plain text.
     *
     * @param clip The content of the clipboard. It is only used if it is what the keyboard pasted.
     */
    fun readKeyboardPaste(text: String, clip: ClipData?): PastedContent? {
        val item = clip?.takeIf { it.itemCount == 1 }?.getItemAt(0)
        val isClipPasted = item?.text?.toString()?.withoutLineEndings() == text.withoutLineEndings()
        return (if (isClipPasted) item?.let { readContent(it) } else null) ?: readTabSeparatedText(text)
    }

    private fun String.withoutLineEndings() = filterNot { it == '\r' || it == '\n' }

    private fun readContent(item: ClipData.Item): PastedContent? {
        val text = item.text
        val html = item.htmlText
        return when {
            text is Spanned && text.objectAnnotations().isNotEmpty() -> PastedContent(text)
            html != null -> readHtml(html)
            html == null && text != null -> readTabSeparatedText(text.toString())
            else -> null
        }
    }

    private fun readHtml(html: String): PastedContent? {
        val document = Ksoup.parse(html)
        val reader = RichTextHtmlReader(StyleSheet.of(document), isPasting = true)
        val text = reader.read(document.body())
        return PastedContent(text, reader.hasTooLargeTable)
    }

    private fun readTabSeparatedText(text: String): PastedContent? {
        val table = TabSeparatedText.parse(text) ?: return null
        return if (table.isTooLarge) {
            PastedContent(SpannedString(text), hasTooLargeTable = true)
        } else {
            PastedContent(SpannableStringBuilder().apply { appendTable(table) })
        }
    }

    companion object {
        const val PICTURE_MIME_TYPE = "image/*"
        const val TEXT_MIME_TYPE = "text/*"
    }
}
