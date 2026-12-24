package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Looper
import android.os.Parcel
import android.text.TextUtils
import android.widget.EditText
import android.widget.FrameLayout
import androidx.core.view.ContentInfoCompat
import androidx.core.view.ViewCompat
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

private const val TABLE_HTML = "<table><tr><td>a</td><td>b</td></tr><tr><td>c</td><td>d</td></tr></table>"

/** What Excel for Android puts on the clipboard. The definitions of the classes are not included. */
private const val EXCEL_TEXT = "Item A\t Rs1 \r\nItem B\t Rs- \r\n"
private const val EXCEL_HTML = """<body link="#0563C1" vlink="#954F72">

<table width=285 style='border-collapse:collapse;width:214pt'>
<!--StartFragment-->
 <col width=207 style='width:155pt'>
 <col width=78 style='width:59pt'>
 <tr height=20 style='height:15.0pt'>
  <td width=207 height=20 class=xl75 style='width:155pt;height:15.0pt'>Item A</td>
  <td width=78 class=xl76 align=right style='width:59pt'><span style='mso-spacerun:yes'> </span>Rs1<span style='mso-spacerun:yes'> </span></td>
 </tr>
 <tr height=20 style='height:15.0pt'>
  <td height=20 class=xl77 style='height:15.0pt'>Item B</td>
  <td class=xl78 align=right><span style='mso-spacerun:yes'> </span>Rs-<span style='mso-spacerun:yes'> </span></td>
 </tr>
<!--EndFragment-->
</table>

</body>"""

@RunWith(RobolectricTestRunner::class)
class TablePasteTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val editText = EditText(activity).also { activity.setContentView(it) }
    private var formattingChangeCount = 0
    private val testSubject = DefaultRichTextEditor(
        editText = editText,
        toolbarContainer = FrameLayout(activity),
        converter = DefaultRichTextHtmlConverter(),
        onFormattingChanged = { formattingChangeCount++ },
    ).apply { isTableSupportEnabled = true }

    @Test
    fun `should paste an HTML table`() {
        // Act
        pasteHtml(TABLE_HTML)

        // Assert
        assertThat(testSubject.html).isEqualTo("${table("ab", "cd")}<div dir=\"auto\"><br></div>")
        assertThat(testSubject.plainText).isEqualTo("a\tb\nc\td\n")
        assertThat(testSubject.hasFormatting).isTrue()
        assertThat(formattingChangeCount).isEqualTo(1)
        assertThat(previews().size).isEqualTo(1)
    }

    @Test
    fun `should paste copied cells without HTML as table`() {
        // Act
        paste(ClipData.newPlainText("", "a\tb\r\nc\td\r\n"))

        // Assert
        assertThat(testSubject.html).isEqualTo("${table("ab", "cd")}<div dir=\"auto\"><br></div>")
    }

    @Test
    fun `should paste cells copied in Excel for Android`() {
        // Arrange
        val mimeTypes = arrayOf("Text", "Bitmap", "HTML Format", "text/html", "text/plain")
        val item = ClipData.Item(EXCEL_TEXT, EXCEL_HTML, null, Uri.parse("content://com.microsoft.office.excel"))

        // Act
        paste(ClipData("", mimeTypes, item))

        // Assert
        val css = "border:1px solid #ccc;padding:2px 6px"
        assertThat(testSubject.html.substringBefore("<div")).isEqualTo(
            """<table style="border-collapse:collapse"><tbody>""" +
                """<tr><td style="$css">Item A</td><td style="$css;text-align:right">Rs1</td></tr>""" +
                """<tr><td style="$css">Item B</td><td style="$css;text-align:right">Rs-</td></tr></tbody></table>""",
        )
        assertThat(testSubject.plainText).isEqualTo("Item A\tRs1\nItem B\tRs-\n")
    }

    @Test
    fun `should paste cells copied in Excel for Android using the keyboard`() {
        // Arrange
        setClipboard(ClipData.newHtmlText("", EXCEL_TEXT, EXCEL_HTML))

        // Act
        editText.text.append(EXCEL_TEXT)
        shadowOf(Looper.getMainLooper()).idle()

        // Assert
        assertThat(testSubject.html).contains("text-align:right\">Rs1</td>")
        assertThat(testSubject.plainText).isEqualTo("Item A\tRs1\nItem B\tRs-\n")
    }

    @Test
    fun `should put a table on its own line and continue typing after it`() {
        // Arrange
        editText.setText("before after")
        editText.setSelection(6, 7)

        // Act
        pasteHtml(TABLE_HTML)
        type("x")

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto">before</div>${table("ab", "cd")}<div dir="auto">xafter</div>""")
    }

    @Test
    fun `a table should not be affected by the formatting of the text before it`() {
        // Arrange
        testSubject.setHtml("""<b><span style="color:#ff0000">one</span></b>""")
        editText.setSelection(3)

        // Act
        pasteHtml(TABLE_HTML)

        // Assert
        val text = editText.text
        val position = text.getSpanStart(text.tableAnnotations().single())
        assertThat(text.hasStyle(InlineStyle.BOLD, position, position + 1)).isFalse()
        assertThat(text.commonAttribute(TextAttribute.COLOR, position, position + 1)).isNull()
        assertThat(text.hasStyle(InlineStyle.BOLD, 0, 3)).isTrue()
    }

    @Test
    fun `should paste text around a table`() {
        // Act
        pasteHtml("<p>one</p>$TABLE_HTML<p style=\"font-weight:700\">two</p>")

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto">one</div>${table("ab", "cd")}<div dir="auto"><b>two</b></div>""")
    }

    @Test
    fun `should not continue a list with a table`() {
        // Arrange
        testSubject.setHtml("<ul><li>one</li></ul>")
        editText.setSelection(3)

        // Act
        pasteHtml(TABLE_HTML)

        // Assert
        assertThat(testSubject.html.substringBefore("<div"))
            .isEqualTo("""<ul dir="auto"><li>one</li></ul>${table("ab", "cd")}""")
    }

    @Test
    fun `should keep text typed next to a table on separate lines`() {
        // Arrange
        testSubject.setHtml(TABLE_HTML)

        // Act
        editText.setSelection(0)
        type("one")
        editText.setSelection(editText.text.length)
        type("two")

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto">one</div>${table("ab", "cd")}<div dir="auto">two</div>""")
    }

    @Test
    fun `should remove a table when deleting its character`() {
        // Arrange
        testSubject.setHtml("one$TABLE_HTML")

        // Act
        editText.text.delete(4, 5)

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">one<br><br></div>""")
        assertThat(testSubject.hasFormatting).isFalse()
        assertThat(previews()).isEmpty()
    }

    @Test
    fun `should restore the table when undoing its removal`() {
        // Arrange
        testSubject.setHtml("one$TABLE_HTML")
        val removedText = editText.text.subSequence(4, 5).toString()
        editText.text.delete(4, 5)

        // Act
        editText.text.insert(4, removedText)

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">one</div>${table("ab", "cd")}""")
    }

    @Test
    fun `should cut and paste a table`() {
        // Arrange
        testSubject.setHtml("$TABLE_HTML<div>one</div>")
        val clip = ClipData.newPlainText("", writeAndReadParcel(editText.text.subSequence(0, 1)))
        editText.text.delete(0, 2)
        editText.setSelection(3)

        // Act
        paste(clip)

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto">one</div>${table("ab", "cd")}<div dir="auto"><br></div>""")
    }

    @Test
    fun `should paste a table as text when asked for plain text`() {
        // Arrange
        val clip = ClipData.newHtmlText("", "a\tb\nc\td", TABLE_HTML)

        // Act
        paste(clip, ContentInfoCompat.FLAG_CONVERT_TO_PLAIN_TEXT)
        shadowOf(Looper.getMainLooper()).idle()

        // Assert
        assertThat(editText.text.toString()).isEqualTo("a\tb\nc\td")
        assertThat(testSubject.hasFormatting).isFalse()
    }

    @Test
    fun `should paste a table as text while formatting is disabled`() {
        // Arrange
        testSubject.isFormattingEnabled = false

        // Act
        pasteHtml(TABLE_HTML)

        // Assert
        assertThat(editText.text.toString()).isEqualTo("a\tb\nc\td")
        assertThat(testSubject.hasFormatting).isFalse()
    }

    @Test
    fun `should paste a table with too many cells as text`() {
        // Arrange
        val row = "<tr>" + "<td>1</td>".repeat(10) + "</tr>"

        // Act
        pasteHtml("<table>${row.repeat(201)}</table>")

        // Assert
        assertThat(previews()).isEmpty()
        assertThat(editText.text.toString().lines().map { it.count { char -> char == '\t' } }.distinct())
            .containsExactly(9)
        assertThat(ShadowToast.getLatestToast()).isNotNull()
    }

    @Test
    fun `should paste a table as text when the tables get too large to save the state`() {
        // Arrange
        val longTable = "<table><tr><td>${"x".repeat(60_000)}</td><td>b</td></tr></table>"

        // Act
        pasteHtml(longTable)
        pasteHtml(longTable)

        // Assert
        assertThat(previews().size).isEqualTo(1)
    }

    @Test
    fun `should replace cells pasted by the keyboard with the table on the clipboard`() {
        // Arrange
        setClipboard(ClipData.newHtmlText("", "a\tb\r\nc\td\r\n", TABLE_HTML.replace("<td>a", "<td align=right>a")))
        type("one")

        // Act
        editText.text.append("a\tb\nc\td")
        shadowOf(Looper.getMainLooper()).idle()

        // Assert
        assertThat(testSubject.html).contains("text-align:right")
        assertThat(testSubject.plainText).isEqualTo("one\na\tb\nc\td\n")
    }

    @Test
    fun `should not use the clipboard if the keyboard pasted something else`() {
        // Arrange
        setClipboard(ClipData.newHtmlText("", "x\ty", TABLE_HTML))

        // Act
        editText.text.append("1\t2\n3\t4")
        shadowOf(Looper.getMainLooper()).idle()

        // Assert
        assertThat(testSubject.html).isEqualTo("${table("12", "34")}<div dir=\"auto\"><br></div>")
    }

    @Test
    fun `should not turn text into a table when it is set or converted`() {
        // Arrange
        testSubject.setHtml(TABLE_HTML)

        // Act
        testSubject.isTableSupportEnabled = false
        testSubject.isTableSupportEnabled = true
        editText.setText(writeAndReadParcel(editText.text))
        shadowOf(Looper.getMainLooper()).idle()

        // Assert
        assertThat(testSubject.hasFormatting).isFalse()
    }

    @Test
    fun `should only paste the text of a single cell`() {
        // Arrange
        type("one ")

        // Act
        pasteHtml("<style>td {color:red}</style><table><tr><td>two</td></tr></table>")

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">one two</div>""")
    }

    @Test
    fun `should keep the formatting of pasted text but not its look`() {
        // Act
        pasteHtml(
            """<p style="font-family:Verdana;font-size:20pt;text-align:center"><b>one</b> """ +
                """<span style="color:red;background:yellow;font-style:italic">two</span></p>""" +
                """<ol><li><a href="https://domain.example/">three</a></li></ol>""" +
                """<img src="https://domain.example/tracker.png">""",
        )

        // Assert
        assertThat(testSubject.html).isEqualTo(
            """<div dir="auto"><b>one</b> <i>two</i></div>""" +
                """<ol dir="auto"><li><a href="https://domain.example/">three</a></li></ol>""",
        )
    }

    @Test
    fun `should keep the look of text copied in the editor`() {
        // Arrange
        val html = """<div dir="auto"><span style="color:#ff0000">one</span></div>"""
        testSubject.setHtml(html)
        val clip = ClipData.newPlainText("", writeAndReadParcel(editText.text))
        editText.text.clear()

        // Act
        editText.text.insert(0, clip.getItemAt(0).text)

        // Assert
        assertThat(testSubject.html).isEqualTo(html)
    }

    @Test
    fun `should convert tables to text when they are not supported`() {
        // Arrange
        testSubject.setHtml(TABLE_HTML)

        // Act
        testSubject.isTableSupportEnabled = false

        // Assert
        assertThat(editText.text.toString()).isEqualTo("a\tb\nc\td")
        assertThat(testSubject.hasFormatting).isFalse()
    }

    @Test
    fun `a table should survive the system saving and restoring the text`() {
        // Arrange
        testSubject.setHtml("one$TABLE_HTML")
        val html = testSubject.html

        // Act
        testSubject.isFormattingEnabled = false
        editText.setText(writeAndReadParcel(editText.text))

        // Assert
        assertThat(testSubject.html).isEqualTo(html)
        assertThat(previews().size).isEqualTo(1)
    }

    private fun setClipboard(clip: ClipData) {
        RuntimeEnvironment.getApplication().getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }

    private fun pasteHtml(html: String) = paste(ClipData.newHtmlText("", "text", html))

    private fun paste(clip: ClipData, flags: Int = 0) {
        val content = ContentInfoCompat.Builder(clip, ContentInfoCompat.SOURCE_CLIPBOARD).setFlags(flags).build()
        ViewCompat.performReceiveContent(editText, content)
    }

    private fun type(text: String) {
        text.forEach { editText.text.insert(editText.selectionEnd, it.toString()) }
    }

    private fun previews() = editText.text.getSpans(0, editText.text.length, TableSpan::class.java).toList()

    private fun table(vararg rows: String): String {
        val css = "border:1px solid #ccc;padding:2px 6px"
        val cells = rows.joinToString("") { row ->
            "<tr>" + row.map { """<td style="$css">$it</td>""" }.joinToString("") + "</tr>"
        }
        return """<table style="border-collapse:collapse"><tbody>$cells</tbody></table>"""
    }

    private fun writeAndReadParcel(text: CharSequence): CharSequence {
        val parcel = Parcel.obtain()
        return try {
            TextUtils.writeToParcel(text, parcel, 0)
            parcel.setDataPosition(0)
            TextUtils.CHAR_SEQUENCE_CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }
}
