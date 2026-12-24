package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.graphics.Color
import android.graphics.Typeface
import android.os.Parcel
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.BulletSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle
import net.thunderbird.feature.mail.message.composer.richtext.TextFont
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DefaultRichTextEditorTest {
    private val editText = EditText(RuntimeEnvironment.getApplication())
    private val toolbarContainer = FrameLayout(RuntimeEnvironment.getApplication())
    private var formattingChangeCount = 0
    private val testSubject = DefaultRichTextEditor(
        editText = editText,
        toolbarContainer = toolbarContainer,
        converter = DefaultRichTextHtmlConverter(),
        onFormattingChanged = { formattingChangeCount++ },
    )

    @Test
    fun `should format the selected text`() {
        // Arrange
        editText.setText("one two")
        editText.setSelection(4, 7)

        // Act
        testSubject.toggleStyle(InlineStyle.BOLD)

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">one <b>two</b></div>""")
        assertThat(testSubject.toolbarState.value.styles).isEqualTo(setOf(InlineStyle.BOLD))
        assertThat(formattingChangeCount).isEqualTo(1)
    }

    @Test
    fun `should remove formatting from a part of the formatted text`() {
        // Arrange
        testSubject.setHtml("<b>one two three</b>")
        editText.setSelection(4, 7)

        // Act
        testSubject.toggleStyle(InlineStyle.BOLD)

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto"><b>one </b>two<b> three</b></div>""")
    }

    @Test
    fun `should format text typed after switching on a style`() {
        // Arrange
        type("one ")

        // Act
        testSubject.toggleStyle(InlineStyle.BOLD)
        type("two")
        testSubject.toggleStyle(InlineStyle.BOLD)
        type(" three")

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">one <b>two</b> three</div>""")
    }

    @Test
    fun `should keep formatting when the keyboard replaces the whole word`() {
        // Arrange
        type("one ")
        testSubject.toggleStyle(InlineStyle.BOLD)

        // Act
        listOf("t", "tw", "two", "twos", "two").fold("") { previousWord, word ->
            val end = editText.text.length
            editText.text.replace(end - previousWord.length, end, word)
            word
        }

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">one <b>two</b></div>""")
    }

    @Test
    fun `should keep formatting of a part of a word the keyboard replaces`() {
        // Arrange
        testSubject.setHtml("un<b>do</b>")

        // Act
        editText.text.replace(0, 4, "undone")

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">un<b>done</b></div>""")
    }

    @Test
    fun `should ignore the underline of the word being typed`() {
        // Arrange
        val word = SpannableString("word")
        word.setSpan(UnderlineSpan(), 0, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE or Spanned.SPAN_COMPOSING)

        // Act
        editText.text.append(word)

        // Assert
        assertThat(testSubject.hasFormatting).isFalse()
        assertThat(testSubject.toolbarState.value.styles).isEmpty()
    }

    @Test
    fun `should not extend a link when typing after it`() {
        // Arrange
        testSubject.setHtml("""<a href="https://domain.example/">link</a>""")
        editText.setSelection(4)

        // Act
        type(" text")

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto"><a href="https://domain.example/">link</a> text</div>""")
    }

    @Test
    fun `should keep a link when the keyboard replaces its text`() {
        // Arrange
        testSubject.setHtml("""<a href="https://domain.example/">link</a>""")

        // Act
        editText.text.replace(0, 4, "Link")

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto"><a href="https://domain.example/">Link</a></div>""")
    }

    @Test
    fun `should insert a link when no text is selected`() {
        // Act
        testSubject.setLink("mailto:a@domain.example")

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto"><a href="mailto:a@domain.example">a@domain.example</a></div>""")
    }

    @Test
    fun `should remove the link the cursor is in`() {
        // Arrange
        testSubject.setHtml("""<a href="https://domain.example/">link</a>""")
        editText.setSelection(2)

        // Act
        testSubject.setLink(null)

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">link</div>""")
    }

    @Test
    fun `should continue a list on the next line`() {
        // Arrange
        type("one")
        testSubject.toggleBlockStyle(BlockStyle.NUMBERED_LIST)

        // Act
        type("\n")
        type("two")

        // Assert
        assertThat(testSubject.html).isEqualTo("""<ol dir="auto"><li>one</li><li>two</li></ol>""")
        assertThat(decorationNumbers()).containsExactly(1, 2)
    }

    @Test
    fun `should end a list when pressing enter in an empty item`() {
        // Arrange
        type("one")
        testSubject.toggleBlockStyle(BlockStyle.BULLETED_LIST)
        type("\n")

        // Act
        type("\n")
        type("two")

        // Assert
        assertThat(testSubject.html).isEqualTo("""<ul dir="auto"><li>one</li></ul><div dir="auto">two</div>""")
        assertThat(testSubject.toolbarState.value.blockStyle).isNull()
    }

    @Test
    fun `should split a list item`() {
        // Arrange
        testSubject.setHtml("<ul><li>onetwo</li></ul>")

        // Act
        editText.text.insert(3, "\n")

        // Assert
        assertThat(testSubject.html).isEqualTo("""<ul dir="auto"><li>one</li><li>two</li></ul>""")
    }

    @Test
    fun `should join a list item with the previous line`() {
        // Arrange
        testSubject.setHtml("one<ul><li>two</li><li>three</li></ul>")

        // Act
        editText.text.delete(3, 4)

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto">onetwo</div><ul dir="auto"><li>three</li></ul>""")
    }

    @Test
    fun `should renumber a list when an item is removed`() {
        // Arrange
        testSubject.setHtml("<ol><li>one</li><li>two</li><li>three</li></ol>")

        // Act
        editText.text.delete(4, 8)

        // Assert
        assertThat(decorationNumbers()).containsExactly(1, 2)
    }

    @Test
    fun `should indent restored lists according to the text size`() {
        // Arrange
        editText.setTextSize(TypedValue.COMPLEX_UNIT_PX, 100f)

        // Act
        testSubject.setHtml("<ul><li>one</li></ul>")

        // Assert
        val decoration = editText.text.getSpans(0, 3, BlockDecorationSpan::class.java).single()
        assertThat(decoration.getLeadingMargin(true)).isEqualTo(175)
    }

    @Test
    fun `should only keep supported formatting of pasted text`() {
        // Arrange
        val pastedText = SpannableString("bold\nitem")
        pastedText.setSpan(StyleSpan(Typeface.BOLD_ITALIC), 0, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        pastedText.setSpan(ForegroundColorSpan(Color.RED), 0, 9, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        pastedText.setSpan(BulletSpan(), 5, 9, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        // Act
        editText.text.insert(0, pastedText)

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto"><b><i>bold</i></b></div><ul dir="auto"><li>item</li></ul>""")
        assertThat(editText.text.getSpans(0, 9, ForegroundColorSpan::class.java).toList()).isEmpty()
    }

    @Test
    fun `should paste plain text while formatting is disabled`() {
        // Arrange
        testSubject.isFormattingEnabled = false
        val pastedText = SpannableString("bold")
        pastedText.setSpan(StyleSpan(Typeface.BOLD), 0, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        // Act
        editText.text.insert(0, pastedText)

        // Assert
        assertThat(testSubject.hasFormatting).isFalse()
        assertThat(toolbarContainer.visibility).isEqualTo(View.GONE)
    }

    @Test
    fun `should clear all formatting of the current line`() {
        // Arrange
        testSubject.setHtml("""<ul><li><b>one</b> <a href="https://domain.example/">two</a></li></ul>""")
        editText.setSelection(1)

        // Act
        testSubject.clearFormatting()

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">one two</div>""")
        assertThat(testSubject.hasFormatting).isFalse()
    }

    @Test
    fun `should update the toolbar when the cursor moves`() {
        // Arrange
        testSubject.setHtml("one <b>two</b>")

        // Act
        editText.setSelection(6)
        val stylesInBoldText = testSubject.toolbarState.value.styles
        editText.setSelection(2)
        val stylesInPlainText = testSubject.toolbarState.value.styles

        // Assert
        assertThat(stylesInBoldText).isEqualTo(setOf(InlineStyle.BOLD))
        assertThat(stylesInPlainText).isEmpty()
    }

    @Test
    fun `should report when deleting text removes the last formatting`() {
        // Arrange
        testSubject.setHtml("one <b>two</b>")

        // Act
        editText.text.delete(4, 7)

        // Assert
        assertThat(testSubject.hasFormatting).isFalse()
        assertThat(formattingChangeCount).isEqualTo(1)
    }

    @Test
    fun `formatting should survive the system saving and restoring the text`() {
        // Arrange
        val html = """<div dir="auto"><b>a</b> <a href="https://domain.example/">b</a></div>""" +
            """<ol dir="auto"><li>c</li></ol>"""
        testSubject.setHtml(html)

        // Act
        editText.setText(writeAndReadParcel(editText.text))

        // Assert
        assertThat(testSubject.html).isEqualTo(html)
        assertThat(decorationNumbers()).containsExactly(1)
        editText.setSelection(1)
        assertThat(testSubject.toolbarState.value.styles.contains(InlineStyle.BOLD)).isTrue()
    }

    @Test
    fun `should use the chosen font, size and color for the text typed next`() {
        // Arrange
        type("one ")

        // Act
        testSubject.setAttribute(TextAttribute.SIZE, "20")
        testSubject.setAttribute(TextAttribute.COLOR, "#ff0000")
        type("two")
        testSubject.setAttribute(TextAttribute.SIZE, null)
        type("!")

        // Assert
        assertThat(testSubject.html).isEqualTo(
            """<div dir="auto">one <span style="font-size:20pt;color:#ff0000">two</span>""" +
                """<span style="color:#ff0000">!</span></div>""",
        )
        assertThat(testSubject.toolbarState.value.attributes).isEqualTo(mapOf(TextAttribute.COLOR to "#ff0000"))
    }

    @Test
    fun `should not use the formatting chosen for the previous content`() {
        // Arrange
        testSubject.toggleStyle(InlineStyle.BOLD)

        // Act
        testSubject.setHtml("")
        type("one")

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">one</div>""")
    }

    @Test
    fun `should change the color of a part of the text`() {
        // Arrange
        testSubject.setHtml("""<span style="color:#ff0000">one two three</span>""")
        editText.setSelection(4, 7)

        // Act
        testSubject.setAttribute(TextAttribute.COLOR, "#0070c0")

        // Assert
        assertThat(testSubject.html).isEqualTo(
            """<div dir="auto"><span style="color:#ff0000">one </span><span style="color:#0070c0">two</span>""" +
                """<span style="color:#ff0000"> three</span></div>""",
        )
        assertThat(displayedAttributes()).containsExactly("#ff0000 0-4", "#0070c0 4-7", "#ff0000 7-13")
    }

    @Test
    fun `should keep the font when the keyboard replaces a word`() {
        // Arrange
        testSubject.setHtml("""one <span style="font-size:20pt">tow</span>""")

        // Act
        editText.text.replace(4, 7, "two")

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto">one <span style="font-size:20pt">two</span></div>""")
    }

    @Test
    fun `should align lines and continue the alignment on the next line`() {
        // Arrange
        type("one\ntwo")

        // Act
        testSubject.setAlignment(TextAlignment.CENTER)
        type("\nthree")

        // Assert
        assertThat(testSubject.html)
            .isEqualTo("""<div dir="auto">one</div><div dir="auto" style="text-align:center">two<br>three</div>""")
        assertThat(testSubject.toolbarState.value.alignment).isEqualTo(TextAlignment.CENTER)
    }

    @Test
    fun `should remove the alignment when aligning to the left`() {
        // Arrange
        testSubject.setHtml("""<div style="text-align:right">one</div>""")

        // Act
        testSubject.setAlignment(TextAlignment.LEFT)

        // Assert
        assertThat(testSubject.html).isEqualTo("""<div dir="auto">one</div>""")
        assertThat(testSubject.hasFormatting).isFalse()
    }

    @Test
    fun `text should count as formatted when there is a default font`() {
        // Arrange
        testSubject.defaultTextStyle = DefaultTextStyle(TextFont.GEORGIA, size = 18)
        val hasFormattingWithoutText = testSubject.hasFormatting

        // Act
        type("one")

        // Assert
        assertThat(hasFormattingWithoutText).isFalse()
        assertThat(testSubject.hasFormatting).isTrue()
        assertThat(formattingChangeCount).isEqualTo(1)
        assertThat(testSubject.html)
            .isEqualTo("""<div style="font-family:Georgia,serif;font-size:18pt"><div dir="auto">one</div></div>""")
        assertThat(testSubject.toolbarState.value.attributes)
            .isEqualTo(mapOf(TextAttribute.FONT to "GEORGIA", TextAttribute.SIZE to "18"))
    }

    @Test
    fun `the default font should not count as formatting while formatting is disabled`() {
        // Arrange
        testSubject.defaultTextStyle = DefaultTextStyle(TextFont.GEORGIA)
        type("one")

        // Act
        testSubject.isFormattingEnabled = false

        // Assert
        assertThat(testSubject.hasFormatting).isFalse()
    }

    @Test
    fun `text should be displayed in the default size`() {
        // Arrange
        editText.setTextSize(TypedValue.COMPLEX_UNIT_PX, 20f)
        val testSubject = DefaultRichTextEditor(editText, toolbarContainer, DefaultRichTextHtmlConverter()) {}

        // Act
        testSubject.defaultTextStyle = DefaultTextStyle(size = 18)
        testSubject.setHtml("""<span style="font-size:36pt">one</span>""")

        // Assert
        assertThat(editText.textSize).isEqualTo(30f)
        val paint = TextPaint().apply { textSize = editText.textSize }
        editText.text.getSpans(0, 3, TextAttributeSpan::class.java).single().updateMeasureState(paint)
        assertThat(paint.textSize).isEqualTo(60f)
    }

    @Test
    fun `fonts, colors and alignment should survive the system saving and restoring the text`() {
        // Arrange
        val html =
            """<div dir="auto" style="text-align:center"><span style="font-family:Georgia,serif">a</span></div>""" +
                """<div dir="auto"><span style="color:#000000;background-color:#ffff00">b</span></div>"""
        testSubject.setHtml(html)

        // Act
        editText.setText(writeAndReadParcel(editText.text))

        // Assert
        assertThat(testSubject.html).isEqualTo(html)
        assertThat(displayedAttributes()).containsExactly("GEORGIA 0-1", "#ffff00 2-3")
    }

    private fun displayedAttributes(): List<String> {
        val text = editText.text
        return text.getSpans(0, text.length, TextAttributeSpan::class.java)
            .sortedBy { text.getSpanStart(it) }
            .map { "${it.annotation.value} ${text.getSpanStart(it)}-${text.getSpanEnd(it)}" }
    }

    private fun type(text: String) {
        text.forEach { editText.text.insert(editText.selectionEnd, it.toString()) }
    }

    private fun decorationNumbers(): List<Int> {
        val text = editText.text
        return text.getSpans(0, text.length, BlockDecorationSpan::class.java)
            .sortedBy { text.getSpanStart(it) }
            .map { it.number }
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
