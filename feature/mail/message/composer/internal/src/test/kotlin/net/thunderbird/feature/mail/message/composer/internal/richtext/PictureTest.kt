package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.content.ClipData
import android.content.ClipDescription
import android.net.Uri
import android.text.SpannableStringBuilder
import android.widget.EditText
import android.widget.FrameLayout
import androidx.core.view.ContentInfoCompat
import androidx.core.view.ViewCompat
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import java.io.File
import net.thunderbird.feature.mail.message.composer.picture.InlinePicture
import net.thunderbird.feature.mail.message.composer.picture.PictureFile
import net.thunderbird.feature.mail.message.composer.picture.PictureSupport
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val PICTURE_STYLE = "max-width:100%;height:auto"
private const val PICTURE_HTML = """<img src="cid:1@picture" width="640" height="480" style="$PICTURE_STYLE" alt="">"""

@RunWith(RobolectricTestRunner::class)
class PictureTest {
    private val context = RuntimeEnvironment.getApplication()
    private val editText = EditText(context)
    private val pictureSupport = FakePictureSupport()
    private val converter = DefaultRichTextHtmlConverter()
    private val testSubject = createEditor().apply { pictureSupport = this@PictureTest.pictureSupport }

    @Test
    fun `pictures should not change when converting them to HTML and back`() {
        listOf(
            """<div dir="auto">a $PICTURE_HTML b</div>""",
            """<div dir="auto"><a href="https://domain.example/">$PICTURE_HTML</a></div>""",
            """<ul dir="auto"><li>$PICTURE_HTML</li></ul>""",
            """<div dir="auto"><img src="cid:a&amp;b" style="$PICTURE_STYLE" alt=""></div>""",
        ).forEach { html ->
            val text = converter.fromHtml(html)
            assertThat(converter.toHtml(text), name = html).isEqualTo(html)
            assertThat(converter.hasFormatting(text), name = html).isTrue()
        }
    }

    @Test
    fun `pictures that are not part of the message should be dropped`() {
        listOf(
            """<img src="https://domain.example/tracker.png">""",
            """<img src="file:///data/secret">""",
            """<img src="data:image/png;base64,AAAA">""",
            """<img src="cid:a b">""",
            """<img alt="cid:1@picture">""",
        ).forEach { html ->
            assertThat(converter.fromHtml(html).toString(), name = html).isEmpty()
        }
    }

    @Test
    fun `pictures should not be part of the plain text`() {
        assertThat(converter.toPlainText(converter.fromHtml("a $PICTURE_HTML b"))).isEqualTo("a  b")
    }

    @Test
    fun `insertPictures should replace the selection and put each picture on its own line`() {
        // Arrange
        editText.setText("one two")
        editText.setSelection(4, 7)

        // Act
        testSubject.insertPictures(listOf(InlinePicture("1@picture", 640, 480), InlinePicture("2")))
        editText.text.insert(editText.selectionEnd, "!")

        // Assert
        assertThat(testSubject.html)
            .isEqualTo(
                """<div dir="auto">one $PICTURE_HTML<br><img src="cid:2" style="$PICTURE_STYLE" alt="">!</div>""",
            )
        assertThat(testSubject.pictureIds).containsExactly("1@picture", "2")
    }

    @Test
    fun `replacePicture should only change the chosen picture`() {
        // Arrange
        testSubject.setHtml("""<img src="cid:1"> and <img src="cid:1">""")

        // Act
        testSubject.replacePicture(index = 1, InlinePicture("2"))

        // Assert
        assertThat(testSubject.pictureIds).containsExactly("1", "2")
    }

    @Test
    fun `undoing the removal of a table and a picture should restore both`() {
        // Arrange
        testSubject.isTableSupportEnabled = true
        testSubject.setHtml("<table><tr><td>a</td><td>b</td></tr></table>$PICTURE_HTML")
        val html = testSubject.html
        val removedText = editText.text.toString()
        editText.text.clear()

        // Act
        editText.text.insert(0, removedText)

        // Assert
        assertThat(testSubject.html).isEqualTo(html)
    }

    @Test
    fun `pictures copied in another message should not be pasted`() {
        // Arrange
        val text = SpannableStringBuilder("a")
        text.appendPicture(InlinePicture("1@picture"))
        text.appendPicture(InlinePicture("other"))

        // Act
        paste(ClipData.newPlainText("", text))

        // Assert
        assertThat(editText.text.toString()).isEqualTo("a\uFFFC")
        assertThat(testSubject.pictureIds).containsExactly("1@picture")
    }

    @Test
    fun `pasted picture files should be passed on`() {
        // Arrange
        val uri = Uri.parse("content://pictures/1")

        // Act
        val remaining = paste(ClipData(ClipDescription("", arrayOf("image/png")), ClipData.Item(uri)))

        // Assert
        assertThat(remaining).isNull()
        assertThat(pictureSupport.receivedPictures).containsExactly(uri)
        assertThat(editText.text.toString()).isEmpty()
    }

    @Test
    fun `pictures should be removed when they are not supported`() {
        // Arrange
        val testSubject = createEditor()

        // Act
        testSubject.setHtml("a$PICTURE_HTML$PICTURE_HTML")

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">a</div>""")
    }

    @Test
    fun `large pictures should be displayed smaller than they are`() {
        // Arrange
        val file = PictureFile(File("picture"), "image/jpeg", width = 4000, height = 3000)

        // Act
        val result = InlinePicture.of("1", file)

        // Assert
        assertThat(result).isEqualTo(InlinePicture("1", width = 1024, height = 768))
    }

    private fun createEditor() = DefaultRichTextEditor(editText, FrameLayout(context), converter) {}

    private fun paste(clip: ClipData): ContentInfoCompat? {
        val content = ContentInfoCompat.Builder(clip, ContentInfoCompat.SOURCE_CLIPBOARD).build()
        return ViewCompat.performReceiveContent(editText, content)
    }
}

private class FakePictureSupport : PictureSupport {
    val receivedPictures = mutableListOf<Uri>()

    override val isCameraAvailable: Boolean = true
    override fun isKnown(contentId: String): Boolean = contentId == "1@picture"
    override fun getFile(contentId: String): File? = null
    override fun isResizable(contentId: String): Boolean = true
    override fun onChoosePicturesClick() = Unit
    override fun onTakePictureClick() = Unit
    override fun onResizePictureClick(pictureIndex: Int) = Unit
    override fun onPicturesReceived(uris: List<Uri>, access: Any) {
        receivedPictures += uris
    }
}
