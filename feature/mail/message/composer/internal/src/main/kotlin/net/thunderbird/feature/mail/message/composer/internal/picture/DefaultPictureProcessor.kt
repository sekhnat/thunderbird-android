package net.thunderbird.feature.mail.message.composer.internal.picture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.os.Build
import androidx.core.content.edit
import androidx.core.graphics.scale
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.mail.message.composer.picture.PictureFile
import net.thunderbird.feature.mail.message.composer.picture.PictureProcessor
import net.thunderbird.feature.mail.message.composer.picture.PictureSize

private const val TAG = "DefaultPictureProcessor"
private const val FILE_PREFIX = "picture"
private const val PREFERENCES_NAME = "message_composer_pictures"
private const val PREFERENCE_LAST_SIZE = "last_size"

private const val MAX_FILE_SIZE = 100L * 1024 * 1024

/** Larger pictures are made smaller if they have to be decoded, because they would need too much memory. */
private const val MAX_DECODED_PIXELS = 16_000_000L
private const val ORIGINAL_QUALITY = 95
private const val RESIZED_QUALITY = 85

private const val JPEG = "image/jpeg"
private const val PNG = "image/png"
private const val GIF = "image/gif"
private const val WEBP = "image/webp"

internal class DefaultPictureProcessor(
    private val context: Context,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PictureProcessor {
    private val preferences by lazy { context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE) }

    override var lastSize: PictureSize
        get() = PictureSize.entries.firstOrNull { it.name == preferences.getString(PREFERENCE_LAST_SIZE, null) }
            ?: PictureSize.LARGE
        set(value) = preferences.edit { putString(PREFERENCE_LAST_SIZE, value.name) }

    override suspend fun import(openStream: () -> InputStream?): PictureFile? = processFile {
        val sourceFile = createFile()
        try {
            val isCopied = openStream()?.use { copy(it, sourceFile) } ?: false
            if (isCopied) removeMetadata(sourceFile) else null
        } finally {
            // It still contains the hidden data.
            sourceFile.delete()
        }
    }

    override fun read(file: File): PictureFile? {
        return readInfo(file)?.let {
            PictureFile(file, it.mimeType, it.width, it.height, isAnimated = it.mimeType == GIF)
        }
    }

    override suspend fun resize(picture: PictureFile, size: PictureSize): PictureFile? = processFile {
        val width = size.width
        if (width == null || size !in picture.availableSizes) return@processFile picture

        val bitmap = decode(picture.file, minWidth = width)
        val height = (picture.height.toFloat() * width / picture.width).roundToInt().coerceAtLeast(1)
        bitmap?.scale(width, height)?.save(RESIZED_QUALITY)
    }

    /**
     * Decoding can run out of memory, or fail in many ways if a file is broken.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun processFile(block: () -> PictureFile?): PictureFile? = withContext(ioDispatcher) {
        try {
            block()
        } catch (exception: IOException) {
            logger.warn(TAG, exception) { "Could not read or write a picture" }
            null
        } catch (exception: RuntimeException) {
            logger.warn(TAG, exception) { "Could not process a picture" }
            null
        } catch (error: OutOfMemoryError) {
            logger.warn(TAG, error) { "Not enough memory to process a picture" }
            null
        }
    }

    private fun copy(input: InputStream, file: File): Boolean {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var size = 0L
        file.outputStream().use { output ->
            while (size <= MAX_FILE_SIZE) {
                val count = input.read(buffer)
                if (count < 0) return size > 0
                output.write(buffer, 0, count)
                size += count
            }
        }
        return false
    }

    private fun removeMetadata(source: File): PictureFile? {
        val sourceInfo = readInfo(source) ?: return null
        val rotation = if (sourceInfo.mimeType in setOf(JPEG, WEBP)) readRotation(source) else Matrix()

        var frameCount = 0
        val target = createFile()
        val isCopied = target.outputStream().buffered().use { output ->
            when (sourceInfo.mimeType) {
                // Some apps ignore how a picture should be rotated.
                JPEG -> rotation.isIdentity && PictureMetadata.removeFromJpeg(source.readBytes(), output)

                PNG -> PictureMetadata.removeFromPng(source.readBytes(), output)

                GIF -> PictureMetadata.removeFromGif(source.readBytes(), output) { frameCount++ }

                else -> false
            }
        }
        val info = if (isCopied) readInfo(target) else null
        return if (info != null) {
            PictureFile(target, info.mimeType, info.width, info.height, isAnimated = frameCount > 1)
        } else {
            target.delete()
            decode(source)?.transform(rotation)?.save(ORIGINAL_QUALITY)
        }
    }

    private fun readInfo(file: File): PictureInfo? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        val mimeType = options.outMimeType
        return if (mimeType == null || options.outWidth <= 0 || options.outHeight <= 0) {
            null
        } else {
            PictureInfo(mimeType, options.outWidth, options.outHeight)
        }
    }

    /**
     * @param minWidth The picture is only made smaller while loading it if it stays at least this wide.
     */
    private fun decode(file: File, minWidth: Int = 1): Bitmap? {
        val info = readInfo(file) ?: return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (
                info.pixelCount / (inSampleSize * inSampleSize) > MAX_DECODED_PIXELS ||
                (minWidth > 1 && info.width / (inSampleSize * 2) >= minWidth)
            ) {
                inSampleSize *= 2
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }
        }
        return BitmapFactory.decodeFile(file.path, options)
    }

    private fun Bitmap.transform(matrix: Matrix): Bitmap {
        return if (matrix.isIdentity) this else Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    }

    private fun Bitmap.save(quality: Int): PictureFile? {
        val file = createFile()
        val isPng = hasAlpha()
        val isSaved = file.outputStream().buffered().use { output: OutputStream ->
            compress(if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, quality, output)
        }
        return PictureFile(file, if (isPng) PNG else JPEG, width, height).takeIf { isSaved }
    }

    private fun createFile(): File = File.createTempFile(FILE_PREFIX, null, context.cacheDir)

    private class PictureInfo(val mimeType: String, val width: Int, val height: Int) {
        val pixelCount: Long get() = width.toLong() * height
    }
}
