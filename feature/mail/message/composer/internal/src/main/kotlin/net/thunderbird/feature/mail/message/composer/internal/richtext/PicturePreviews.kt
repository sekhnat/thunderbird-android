package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.Annotation
import android.text.Editable
import android.text.Spanned
import android.widget.EditText
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.picture.InlinePicture

/** The width and height of a picture until it is loaded. */
private const val PLACEHOLDER_SIZE = 96

/**
 * Displays the pictures in the text of [editText].
 *
 * @param getFile Finds the file with the content ID of a picture.
 */
internal class PicturePreviews(
    private val editText: EditText,
    private val getFile: (String) -> File?,
    private val coroutineScope: CoroutineScope = MainScope(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val bitmaps = mutableMapOf<File, Bitmap?>()

    init {
        editText.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft && editText.text.pictureAnnotations().isNotEmpty()) {
                editText.post { displayAgain() }
            }
        }
    }

    /**
     * Adds previews for new pictures, and removes the ones of pictures that no longer exist.
     */
    fun update(text: Editable) {
        val annotations = text.pictureAnnotations()
        val spans = text.getSpans(0, text.length, PictureSpan::class.java)
        spans.filter { span -> annotations.none { it === span.annotation } }.forEach { text.removeSpan(it) }
        annotations.filter { annotation -> spans.none { it.annotation === annotation } }.forEach { annotation ->
            val picture = annotation.toPicture()
            val position = text.getSpanStart(annotation)
            if (picture == null) {
                text.delete(position, position + 1)
            } else {
                val span = createSpan(annotation, picture)
                text.setSpan(span, position, position + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    /**
     * Displays the pictures again, because their files or the available space changed.
     */
    fun displayAgain() {
        val text = editText.text
        text.getSpans(0, text.length, PictureSpan::class.java).forEach { text.removeSpan(it) }
        update(text)
    }

    private fun createSpan(annotation: Annotation, picture: InlinePicture): PictureSpan {
        val file = getFile(picture.contentId)
        if (file != null && file !in bitmaps) load(file)

        val bitmap = file?.let { bitmaps[it] }
        val density = editText.resources.displayMetrics.density
        val width = (picture.width ?: bitmap?.width ?: PLACEHOLDER_SIZE) * density
        val height = (picture.height ?: bitmap?.height ?: PLACEHOLDER_SIZE) * density
        val scale = minOf(1f, editText.availableTextWidth / width)
        return PictureSpan(
            annotation = annotation,
            bitmap = bitmap,
            width = (width * scale).roundToInt().coerceAtLeast(1),
            height = (height * scale).roundToInt().coerceAtLeast(1),
            description = editText.resources.getString(R.string.rich_text_picture_description),
        )
    }

    private fun load(file: File) {
        bitmaps[file] = null
        val maxWidth = editText.availableTextWidth
        coroutineScope.launch {
            bitmaps[file] = withContext(ioDispatcher) { decode(file, maxWidth) }
            displayAgain()
        }
    }

    private fun decode(file: File, maxWidth: Int): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (size.outWidth / (inSampleSize * 2) >= maxWidth) inSampleSize *= 2
        }
        return BitmapFactory.decodeFile(file.path, options)
    }
}
