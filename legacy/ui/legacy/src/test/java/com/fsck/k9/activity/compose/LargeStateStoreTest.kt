package com.fsck.k9.activity.compose

import android.os.Bundle
import android.os.Parcel
import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isLessThan
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.fsck.k9.message.quote.InsertableHtmlContent
import java.io.File
import java.util.concurrent.TimeUnit
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.common.compat.BundleCompat
import net.thunderbird.core.android.testing.RobolectricTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val KEY_TEXT = "text"
private const val KEY_QUOTE = "quote"

class LargeStateStoreTest : RobolectricTest() {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val directory by lazy { File(temporaryFolder.root, "states") }
    private var bootTime = 0L
    private val testSubject by lazy { createStore() }

    @Test
    fun `small state should stay as it is`() {
        // Arrange
        val state = Bundle().apply { putString(KEY_TEXT, "small") }

        // Act
        testSubject.save(state)

        // Assert
        assertThat(state.keySet()).containsExactlyInAnyOrder(KEY_TEXT)
        assertThat(files()).isEmpty()
        assertThat(testSubject.restore(state)).isTrue()
        assertThat(state.getString(KEY_TEXT)).isEqualTo("small")
    }

    @Test
    fun `state with a large quote should become small`() {
        // Arrange
        val state = createLargeState()

        // Act
        testSubject.save(state)

        // Assert
        assertThat(sizeOf(state)).isLessThan(1024)
        assertThat(files()).hasSize(1)
    }

    @Test
    fun `large state should be restored by a new screen`() {
        // Arrange
        val state = createLargeState()
        testSubject.save(state)

        // Act
        val result = createStore().restore(state)

        // Assert
        val quote = BundleCompat.getSerializable(state, KEY_QUOTE, InsertableHtmlContent::class.java)
        assertThat(result).isTrue()
        assertThat(state.getString(KEY_TEXT)).isEqualTo("own text")
        assertThat(quote?.quotedContent).isEqualTo(LARGE_TEXT)
    }

    @Test
    fun `values added after saving should be kept when restoring`() {
        // Arrange
        val state = createLargeState()
        testSubject.save(state)
        state.putString("dialogs", "added later")

        // Act
        createStore().restore(state)

        // Assert
        assertThat(state.getString("dialogs")).isEqualTo("added later")
    }

    @Test
    fun `saving again should use the same file`() {
        // Arrange
        testSubject.save(createLargeState())

        // Act
        testSubject.save(createLargeState())

        // Assert
        assertThat(files()).hasSize(1)
    }

    @Test
    fun `restored screen should use the same file and delete it`() {
        // Arrange
        val state = createLargeState()
        testSubject.save(state)
        val restoredStore = createStore().apply { restore(state) }
        restoredStore.save(createLargeState())
        val fileCount = files().size

        // Act
        restoredStore.delete()

        // Assert
        assertThat(fileCount).isEqualTo(1)
        assertThat(files()).isEmpty()
    }

    @Test
    fun `file should be deleted when the state is small again`() {
        // Arrange
        testSubject.save(createLargeState())

        // Act
        testSubject.save(Bundle())

        // Assert
        assertThat(files()).isEmpty()
    }

    @Test
    fun `restore should fail when the file is missing`() {
        // Arrange
        val state = createLargeState()
        testSubject.save(state)
        files().forEach { it.delete() }

        // Act
        val result = createStore().restore(state)

        // Assert
        assertThat(result).isFalse()
        assertThat(state.getString(KEY_TEXT)).isNull()
    }

    @Test
    fun `restore should fail when the file is damaged`() {
        // Arrange
        val state = createLargeState()
        testSubject.save(state)
        files().forEach { it.writeBytes(ByteArray(0)) }

        // Act
        val result = createStore().restore(state)

        // Assert
        assertThat(result).isFalse()
    }

    @Test
    fun `files from before the last start of the device should be deleted`() {
        // Arrange
        val now = System.currentTimeMillis()
        bootTime = now
        directory.mkdirs()
        val outdated = File(directory, "outdated").apply { createNewFile() }
        val recent = File(directory, "recent").apply { createNewFile() }
        outdated.setLastModified(now - TimeUnit.DAYS.toMillis(2))
        recent.setLastModified(now - TimeUnit.HOURS.toMillis(2))

        // Act
        testSubject.save(createLargeState())

        // Assert
        assertThat(outdated.exists()).isFalse()
        assertThat(recent.exists()).isTrue()
    }

    private fun createStore() = LargeStateStore(
        directory = directory,
        classLoader = checkNotNull(javaClass.classLoader),
        logger = TestLogger(),
        getBootTime = { bootTime },
    )

    private fun files() = directory.listFiles().orEmpty().toList()

    private fun createLargeState() = Bundle().apply {
        putString(KEY_TEXT, "own text")
        putSerializable(
            KEY_QUOTE,
            InsertableHtmlContent().apply { setQuotedContent(StringBuilder(LARGE_TEXT)) },
        )
    }

    private fun sizeOf(state: Bundle): Int {
        val parcel = Parcel.obtain()
        parcel.writeBundle(state)
        return parcel.dataSize().also { parcel.recycle() }
    }

    private companion object {
        val LARGE_TEXT = "<p>quoted text</p>".repeat(30_000)
    }
}
