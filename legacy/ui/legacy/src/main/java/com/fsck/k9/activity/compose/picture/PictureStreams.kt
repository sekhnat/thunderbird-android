package com.fsck.k9.activity.compose.picture

import android.content.Context
import android.net.Uri
import de.cketti.safecontentresolver.SafeContentResolver
import java.io.InputStream

/**
 * Reads the pictures the user has chosen.
 */
internal interface PictureStreams {
    fun open(uri: Uri): InputStream?

    fun delete(uri: Uri)
}

internal class DefaultPictureStreams(private val context: Context) : PictureStreams {
    /**
     * Other apps can't use this to read private files of this app.
     */
    override fun open(uri: Uri): InputStream? = SafeContentResolver.newInstance(context).openInputStream(uri)

    override fun delete(uri: Uri) {
        context.contentResolver.delete(uri, null, null)
    }
}
