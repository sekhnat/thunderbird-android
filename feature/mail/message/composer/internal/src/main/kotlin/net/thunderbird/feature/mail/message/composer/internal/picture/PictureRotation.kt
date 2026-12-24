package net.thunderbird.feature.mail.message.composer.internal.picture

import android.annotation.SuppressLint
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.File

/**
 * Reads how a photo has to be rotated to display it. The camera doesn't change the photo itself.
 *
 * Uses the class of the system, because the one of AndroidX would be another library to include.
 */
@SuppressLint("ExifInterface")
@Suppress("MagicNumber")
internal fun readRotation(file: File): Matrix {
    val orientation = ExifInterface(file.path)
        .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90f
        ExifInterface.ORIENTATION_ROTATE_180, ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180f
        ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270f
        else -> 0f
    }
    val isMirrored = orientation == ExifInterface.ORIENTATION_FLIP_HORIZONTAL ||
        orientation == ExifInterface.ORIENTATION_FLIP_VERTICAL ||
        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
        orientation == ExifInterface.ORIENTATION_TRANSVERSE
    return Matrix().apply {
        if (degrees != 0f) postRotate(degrees)
        if (isMirrored) postScale(-1f, 1f)
    }
}
