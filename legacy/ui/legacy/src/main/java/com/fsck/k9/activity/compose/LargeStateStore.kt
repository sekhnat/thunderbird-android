package com.fsck.k9.activity.compose

import android.os.Bundle
import android.os.Parcel
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.time.Duration.Companion.days
import net.thunderbird.components.core.logging.Logger

private const val TAG = "LargeStateStore"
private const val STATE_KEY_ID = "largeStateId"
private val BOOT_TIME_MARGIN = 1.days

/**
 * Keeps the saved state of a screen in a file when it is too large for Android.
 *
 * Android sends the saved state to the system when a screen is stopped, and the app crashes when it is larger than
 * about 1 MB. The quoted text of a reply can be larger than that.
 *
 * Use one instance per screen.
 *
 * @param directory A private directory that is only used for this.
 * @param getBootTime Returns when the device was started, in milliseconds since the epoch.
 */
internal class LargeStateStore(
    private val directory: File,
    private val classLoader: ClassLoader,
    private val logger: Logger,
    private val getBootTime: () -> Long,
) {
    private var id: String? = null

    /**
     * Moves the content of [outState] to a file when it is too large.
     */
    @Suppress("TooGenericExceptionCaught")
    fun save(outState: Bundle) {
        try {
            val content = readLargeContent(outState)
            if (content == null) delete() else moveToFile(outState, content)
        } catch (e: IOException) {
            logger.error(TAG, e) { "Couldn't write the saved state" }
        } catch (e: RuntimeException) {
            // Parcel throws this for content that can't be written to a file
            logger.error(TAG, e) { "Couldn't convert the saved state" }
        }
    }

    /**
     * Adds the content that was moved to a file to [savedInstanceState] again.
     *
     * @return `false` if the content is lost and [savedInstanceState] can't be used.
     */
    @Suppress("TooGenericExceptionCaught")
    fun restore(savedInstanceState: Bundle): Boolean {
        val fileId = savedInstanceState.getString(STATE_KEY_ID) ?: return true

        id = fileId
        return try {
            savedInstanceState.putAll(readBundle(getFile(fileId).readBytes()))
            true
        } catch (e: IOException) {
            logger.error(TAG, e) { "Couldn't read the saved state" }
            false
        } catch (e: RuntimeException) {
            // Parcel throws this for damaged content
            logger.error(TAG, e) { "The saved state is damaged" }
            false
        }
    }

    /**
     * Has to be called when the screen is closed for good.
     */
    fun delete() {
        id?.let { getFile(it).delete() }
        id = null
    }

    private fun moveToFile(state: Bundle, content: ByteArray) {
        directory.mkdirs()
        deleteOutdatedFiles()

        val fileId = id ?: UUID.randomUUID().toString().also { id = it }
        getFile(fileId).writeBytes(content)

        state.clear()
        state.putString(STATE_KEY_ID, fileId)
    }

    private fun readLargeContent(state: Bundle): ByteArray? {
        val parcel = Parcel.obtain()
        return try {
            parcel.writeBundle(state)
            if (parcel.dataSize() > MAX_STATE_SIZE) parcel.marshall() else null
        } finally {
            parcel.recycle()
        }
    }

    private fun readBundle(content: ByteArray): Bundle {
        val parcel = Parcel.obtain()
        return try {
            parcel.unmarshall(content, 0, content.size)
            parcel.setDataPosition(0)
            val bundle = checkNotNull(parcel.readBundle(classLoader)) { "No state found" }
            // The content is only read now, and it should fail here if it is damaged
            check(!bundle.isEmpty) { "The state is empty" }
            bundle
        } finally {
            parcel.recycle()
        }
    }

    /**
     * A saved state doesn't survive a restart of the device, so older files belong to screens that no longer exist.
     *
     * The margin is there because the clock can be corrected after the start.
     */
    private fun deleteOutdatedFiles() {
        val oldestValidTime = getBootTime() - BOOT_TIME_MARGIN.inWholeMilliseconds
        directory.listFiles().orEmpty()
            .filter { it.lastModified() < oldestValidTime }
            .forEach { it.delete() }
    }

    private fun getFile(fileId: String) = File(directory, fileId)

    companion object {
        /**
         * The limit of about 1 MB is shared by everything the app sends to the system at the same time.
         */
        const val MAX_STATE_SIZE = 256 * 1024
    }
}
