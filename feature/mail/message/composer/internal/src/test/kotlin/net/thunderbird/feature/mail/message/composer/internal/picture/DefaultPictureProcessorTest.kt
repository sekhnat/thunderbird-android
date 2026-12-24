package net.thunderbird.feature.mail.message.composer.internal.picture

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isBetween
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isSameInstanceAs
import assertk.assertions.isTrue
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.feature.mail.message.composer.picture.PictureFile
import net.thunderbird.feature.mail.message.composer.picture.PictureSize
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

private const val SECRET = "secret location"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DefaultPictureProcessorTest {
    private val context = RuntimeEnvironment.getApplication()
    private val testSubject = DefaultPictureProcessor(context, TestLogger())

    @Before
    fun setUp() {
        context.cacheDir.listFiles().orEmpty().forEach { it.delete() }
    }

    @Test
    fun `import should remove hidden data of a photo without changing its content`() = runTest {
        // Arrange
        val photo = createPhoto(ExifInterface.ORIENTATION_NORMAL)

        // Act
        val result = import(photo)

        // Assert
        assertThat(result.mimeType).isEqualTo("image/jpeg")
        assertThat(result.width to result.height).isEqualTo(400 to 200)
        assertNoHiddenData(result.file)
        assertThat(result.decode().sameAs(BitmapFactory.decodeByteArray(photo, 0, photo.size))).isTrue()
    }

    @Test
    fun `import should drop videos and other pictures stored after a photo`() = runTest {
        // Arrange
        val photo = createPhoto(ExifInterface.ORIENTATION_NORMAL)

        // Act
        val result = import(photo + photo + SECRET.toByteArray())

        // Assert
        assertNoHiddenData(result.file)
        assertThat(result.file.length()).isEqualTo(import(photo).file.length())
    }

    @Test
    fun `import should rotate a photo instead of only describing its rotation`() = runTest {
        // Act
        val result = import(createPhoto(ExifInterface.ORIENTATION_ROTATE_90))

        // Assert
        assertThat(result.width to result.height).isEqualTo(200 to 400)
        assertNoHiddenData(result.file)
        val bitmap = result.decode()
        assertThat(Color.red(bitmap.getPixel(100, 20))).isBetween(230, 255)
        assertThat(Color.blue(bitmap.getPixel(100, 380))).isBetween(230, 255)
    }

    @Test
    fun `import should remove text from a PNG and keep its transparency`() = runTest {
        // Arrange
        val png = createPicture(Bitmap.CompressFormat.PNG, isTransparent = true)
        val endOfHeader = 33
        val source = png.copyOf(endOfHeader) + createPngChunk("tEXt", SECRET) + createPngChunk("eXIf", SECRET) +
            png.copyOfRange(endOfHeader, png.size)

        // Act
        val result = import(source)

        // Assert
        assertThat(result.mimeType).isEqualTo("image/png")
        assertThat(result.file.readBytes().toList()).isEqualTo(png.toList())
    }

    @Test
    fun `import should keep an animation but remove its comments`() = runTest {
        // Arrange
        val source = createGif(frameCount = 2)

        // Act
        val result = import(source)

        // Assert
        assertThat(result.mimeType).isEqualTo("image/gif")
        assertThat(result.isAnimated).isTrue()
        assertThat(result.availableSizes).containsExactly(PictureSize.ORIGINAL)
        val content = String(result.file.readBytes(), Charsets.ISO_8859_1)
        assertThat(content.contains(SECRET)).isFalse()
        assertThat(content.contains("NETSCAPE2.0")).isTrue()
        assertThat(content.endsWith(";")).isTrue()
    }

    @Test
    fun `import should convert formats other apps can't display`() = runTest {
        // Arrange
        @Suppress("DEPRECATION")
        val webp = createPicture(Bitmap.CompressFormat.WEBP)

        // Act
        val result = import(webp)

        // Assert
        assertThat(result.mimeType).isEqualTo("image/jpeg")
        assertThat(result.width to result.height).isEqualTo(400 to 200)
    }

    @Test
    fun `import should fail without leaving files for anything that isn't a picture`() = runTest {
        listOf(SECRET.toByteArray(), ByteArray(0), createPhoto(ExifInterface.ORIENTATION_NORMAL).copyOf(20))
            .forEach { content ->
                assertThat(testSubject.import { ByteArrayInputStream(content) }).isNull()
            }
        assertThat(testSubject.import { null }).isNull()
        assertThat(testSubject.import { throw SecurityException("no access") }).isNull()
        assertThat(context.cacheDir.list().orEmpty().toList()).isEmpty()
    }

    @Test
    fun `resize should create a smaller picture`() = runTest {
        // Arrange
        val picture = import(createPhoto(ExifInterface.ORIENTATION_NORMAL))

        // Act
        val result = testSubject.resize(picture, PictureSize.SMALL)

        // Assert
        assertThat(picture.availableSizes).containsExactly(PictureSize.SMALL, PictureSize.ORIGINAL)
        assertThat(result).isNotNull()
        assertThat(result!!.width to result.height).isEqualTo(320 to 160)
        assertThat(result.decode().width).isEqualTo(320)
    }

    @Test
    fun `resize should not change pictures that are already small enough`() = runTest {
        // Arrange
        val picture = import(createPhoto(ExifInterface.ORIENTATION_NORMAL))

        // Act
        val result = testSubject.resize(picture, PictureSize.LARGE)

        // Assert
        assertThat(result).isNotNull().isSameInstanceAs(picture)
    }

    @Test
    fun `lastSize should be remembered`() {
        // Arrange
        val initialSize = testSubject.lastSize

        // Act
        testSubject.lastSize = PictureSize.SMALL

        // Assert
        assertThat(initialSize).isEqualTo(PictureSize.LARGE)
        assertThat(DefaultPictureProcessor(context, TestLogger()).lastSize).isEqualTo(PictureSize.SMALL)
    }

    private suspend fun import(content: ByteArray): PictureFile {
        return requireNotNull(testSubject.import { ByteArrayInputStream(content) })
    }

    private fun assertNoHiddenData(file: File) {
        val exif = ExifInterface(file.path)
        assertThat(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE)).isNull()
        assertThat(exif.getAttribute(ExifInterface.TAG_MODEL)).isNull()
        val content = String(file.readBytes(), Charsets.ISO_8859_1)
        assertThat(content.contains(SECRET)).isFalse()
        assertThat(content.contains("Exif")).isFalse()
    }

    private fun PictureFile.decode(): Bitmap = BitmapFactory.decodeFile(file.path)

    /**
     * Creates a photo with the location, which is red on the left and blue on the right.
     */
    private fun createPhoto(orientation: Int): ByteArray {
        val file = File.createTempFile("photo", ".jpg")
        file.writeBytes(createPicture(Bitmap.CompressFormat.JPEG))
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "52/1,31/1,12/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
            setAttribute(ExifInterface.TAG_MODEL, SECRET)
            saveAttributes()
        }
        return file.readBytes().also { file.delete() }
    }

    private fun createPicture(format: Bitmap.CompressFormat, isTransparent: Boolean = false): ByteArray {
        val bitmap = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        for (x in 0 until bitmap.width) {
            for (y in 0 until bitmap.height) {
                val color = if (x < 200) Color.RED else Color.BLUE
                bitmap.setPixel(x, y, if (isTransparent && y < 50) Color.TRANSPARENT else color)
            }
        }
        bitmap.setHasAlpha(isTransparent)
        return ByteArrayOutputStream().also { bitmap.compress(format, 90, it) }.toByteArray()
    }

    private fun createPngChunk(type: String, text: String): ByteArray {
        val content = (type + text).toByteArray()
        val checksum = CRC32().apply { update(content) }.value.toInt()
        return text.length.toBytes() + content + checksum.toBytes()
    }

    private fun Int.toBytes() = byteArrayOf(
        (this shr 24).toByte(),
        (this shr 16).toByte(),
        (this shr 8).toByte(),
        toByte(),
    )

    /**
     * Creates an animation without an end, which some apps do.
     */
    private fun createGif(frameCount: Int): ByteArray {
        val header = "GIF89a".toByteArray() + byteArrayOf(1, 0, 1, 0, 0x80.toByte(), 0, 0, 0, 0, 0, -1, -1, -1)
        val repeat = byteArrayOf(0x21, -1, 11) + "NETSCAPE2.0".toByteArray() + byteArrayOf(3, 1, 0, 0, 0)
        val comment = byteArrayOf(0x21, -2, SECRET.length.toByte()) + SECRET.toByteArray() + 0
        val frame = byteArrayOf(0x21, -7, 4, 0, 10, 0, 0, 0, 0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 0x44, 1, 0)
        return (0 until frameCount).fold(header + repeat + comment) { gif, _ -> gif + frame }
    }
}
