package com.fsck.k9.activity.compose.picture.ui

import android.net.Uri
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.fsck.k9.activity.compose.picture.PictureStreams
import com.fsck.k9.activity.compose.picture.ui.PictureContract.Event
import com.fsck.k9.activity.compose.picture.ui.PictureContract.PreparedPicture
import com.fsck.k9.activity.compose.picture.ui.PictureContract.Result
import com.fsck.k9.activity.compose.picture.ui.PictureContract.SizeChoice
import java.io.File
import java.io.InputStream
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import net.thunderbird.feature.mail.message.composer.picture.PictureFile
import net.thunderbird.feature.mail.message.composer.picture.PictureProcessor
import net.thunderbird.feature.mail.message.composer.picture.PictureSize
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PictureViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val largePhoto by lazy { createPicture("large", width = 4000) }
    private val photo by lazy { createPicture("photo", width = 800) }
    private val icon by lazy { createPicture("icon", width = 100) }
    private val animation by lazy { createPicture("animation", width = 800).copy(isAnimated = true) }

    private val streams = FakePictureStreams()
    private val processor = FakePictureProcessor(streams) {
        mapOf("large" to largePhoto, "photo" to photo, "icon" to icon, "animation" to animation)
    }
    private val testSubject = PictureViewModel(processor, streams)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `chosen pictures should be inserted in the chosen size`() {
        // Arrange
        processor.lastSize = PictureSize.MEDIUM

        // Act
        testSubject.event(Event.OnPicturesChosen(uris("photo", "icon")))
        val choice = testSubject.state.value.sizeChoice
        testSubject.event(Event.OnSizeSelected(PictureSize.SMALL))
        testSubject.event(Event.OnSizeConfirmed)

        // Assert
        assertThat(choice).isEqualTo(
            SizeChoice(
                sizes = persistentListOf(PictureSize.SMALL, PictureSize.MEDIUM, PictureSize.ORIGINAL),
                selectedSize = PictureSize.MEDIUM,
                originalWidth = 800,
            ),
        )
        assertThat(testSubject.state.value.sizeChoice).isNull()
        assertThat(testSubject.state.value.results).containsExactly(
            Result.Insert(
                listOf(PreparedPicture(photo.copy(width = 320), photo), PreparedPicture(icon, icon)),
            ),
        )
        assertThat(processor.lastSize).isEqualTo(PictureSize.SMALL)
    }

    @Test
    fun `there should be no question when there is nothing to choose`() {
        // Act
        testSubject.event(Event.OnPicturesChosen(uris("icon", "animation")))

        // Assert
        assertThat(testSubject.state.value.sizeChoice).isNull()
        assertThat(testSubject.state.value.results).containsExactly(
            Result.Insert(listOf(PreparedPicture(icon, icon), PreparedPicture(animation, animation))),
        )
    }

    @Test
    fun `the original size should be selected when the last one isn't available`() {
        // Arrange
        processor.lastSize = PictureSize.LARGE

        // Act
        testSubject.event(Event.OnPicturesChosen(uris("photo")))

        // Assert
        assertThat(testSubject.state.value.sizeChoice?.selectedSize).isEqualTo(PictureSize.ORIGINAL)
    }

    @Test
    fun `pictures that arrive while choosing a size should be included`() {
        // Act
        testSubject.event(Event.OnPicturesChosen(uris("photo")))
        testSubject.event(Event.OnPicturesChosen(uris("large")))
        testSubject.event(Event.OnSizeConfirmed)

        // Assert
        val result = testSubject.state.value.results.single() as Result.Insert
        assertThat(result.pictures.map { it.original }).containsExactly(photo, largePhoto)
    }

    @Test
    fun `unreadable files should be reported and the other pictures be used`() {
        // Act
        testSubject.event(Event.OnPicturesChosen(uris("unknown", "icon")))

        // Assert
        assertThat(testSubject.state.value.results)
            .containsExactly(Result.Failure, Result.Insert(listOf(PreparedPicture(icon, icon))))
    }

    @Test
    fun `resizing should replace the picture and keep its original`() {
        // Act
        testSubject.event(Event.OnResizeClick(index = 2, original = largePhoto))
        testSubject.event(Event.OnSizeSelected(PictureSize.LARGE))
        testSubject.event(Event.OnSizeConfirmed)

        // Assert
        assertThat(testSubject.state.value.results)
            .containsExactly(Result.Replace(2, PreparedPicture(largePhoto.copy(width = 1024), largePhoto)))
    }

    @Test
    fun `dismissing should only delete pictures that are not in the text`() {
        // Act
        testSubject.event(Event.OnPicturesChosen(uris("photo")))
        testSubject.event(Event.OnSizeDismissed)
        testSubject.event(Event.OnResizeClick(index = 0, original = largePhoto))
        testSubject.event(Event.OnSizeDismissed)

        // Assert
        assertThat(photo.file.exists()).isFalse()
        assertThat(largePhoto.file.exists()).isTrue()
        assertThat(testSubject.state.value.results).isEmpty()
    }

    @Test
    fun `photos of the camera should be deleted after they were copied`() {
        // Act
        testSubject.event(Event.OnPicturesChosen(uris("icon"), isTemporary = true))
        testSubject.event(Event.OnPicturesChosen(uris("photo")))

        // Assert
        assertThat(streams.deletedUris).isEqualTo(uris("icon"))
    }

    @Test
    fun `handled results should be removed`() {
        // Arrange
        testSubject.event(Event.OnPicturesChosen(uris("icon")))
        val results = testSubject.state.value.results
        testSubject.event(Event.OnPicturesChosen(uris("animation")))

        // Act
        testSubject.event(Event.OnResultsHandled(results))

        // Assert
        assertThat(testSubject.state.value.results)
            .containsExactly(Result.Insert(listOf(PreparedPicture(animation, animation))))
    }

    private fun uris(vararg names: String): List<Uri> = names.map { Uri.parse("content://pictures/$it") }

    private fun createPicture(name: String, width: Int): PictureFile {
        return PictureFile(folder.newFile(name), "image/jpeg", width, height = width)
    }
}

private class FakePictureStreams : PictureStreams {
    var lastOpenedName: String? = null
    val deletedUris = mutableListOf<Uri>()

    override fun open(uri: Uri): InputStream {
        lastOpenedName = uri.lastPathSegment
        return "".byteInputStream()
    }

    override fun delete(uri: Uri) {
        deletedUris += uri
    }
}

private class FakePictureProcessor(
    private val streams: FakePictureStreams,
    private val getPictures: () -> Map<String, PictureFile>,
) : PictureProcessor {
    override var lastSize: PictureSize = PictureSize.ORIGINAL

    override suspend fun import(openStream: () -> InputStream?): PictureFile? {
        openStream()
        return getPictures()[streams.lastOpenedName]
    }

    override fun read(file: File): PictureFile? = null

    override suspend fun resize(picture: PictureFile, size: PictureSize): PictureFile {
        return if (size in picture.availableSizes) picture.copy(width = size.width ?: picture.width) else picture
    }
}
