package net.thunderbird.feature.mail.message.composer.picture

import java.io.File
import java.io.InputStream

/**
 * Prepares pictures for the text of a message.
 */
interface PictureProcessor {
    /** The size the user chose the last time. */
    var lastSize: PictureSize

    /**
     * Copies a picture without its location and other hidden data.
     *
     * @return `null` if it can't be read, or is not a picture other apps can display.
     */
    suspend fun import(openStream: () -> InputStream?): PictureFile?

    /**
     * Finds out the size of a picture that has been imported before. This only reads the first bytes of the file.
     */
    fun read(file: File): PictureFile?

    /**
     * Creates a smaller copy of a picture.
     *
     * @return The same picture if it isn't larger than [size], or `null` if there was an error.
     */
    suspend fun resize(picture: PictureFile, size: PictureSize): PictureFile?
}
