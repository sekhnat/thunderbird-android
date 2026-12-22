package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.content.ClipboardManager
import android.content.Context
import android.text.Annotation
import android.text.Editable
import android.text.Selection
import android.text.SpanWatcher
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.TabStopSpan
import android.text.style.URLSpan
import android.view.ActionMode
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
import androidx.core.view.ViewCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.richtext.RichTextEditor
import net.thunderbird.feature.mail.message.composer.richtext.RichTextHtmlConverter

/** The system fails to save the state of the screen if the text is much larger than this. */
private const val MAX_TABLE_HTML_LENGTH = 100_000

private const val TAB_WIDTH_EM = 4
private const val TAB_STOP_COUNT = 20

/**
 * Applies formatting to the text of [editText] and keeps it intact while the text is edited.
 */
@Suppress("TooManyFunctions")
internal class DefaultRichTextEditor(
    private val editText: EditText,
    private val toolbarContainer: ViewGroup,
    private val converter: RichTextHtmlConverter,
    private val onFormattingChanged: Runnable,
) : RichTextEditor {
    private val _toolbarState = MutableStateFlow(RichTextToolbarState())
    val toolbarState: StateFlow<RichTextToolbarState> = _toolbarState.asStateFlow()

    private val text: Editable get() = editText.text

    /** Styles switched on or off without selecting text. They apply to the text typed next. */
    private val typingStyles = mutableMapOf<InlineStyle, Boolean>()

    private val tablePreviews = TablePreviews(editText)

    /** The tables removed last, because undoing that only restores the text. */
    private var removedTables = emptyList<Annotation>()

    private val tablePasteListener = TablePasteListener(::pasteTables, converter::toPlainText)
    private var tableActionMode: ActionMode? = null

    /** Whether the user pasted text using the menu, so it is already clear whether it should become a table. */
    private var isPasting = false

    private var textChange: TextChange? = null
    private var hadFormatting = false

    /** Whether the text is changed by this class, so the change doesn't need to be processed again. */
    private var isUpdatingText = false

    private val selectionWatcher = object : SpanWatcher {
        override fun onSpanAdded(text: Spannable, what: Any, start: Int, end: Int) = onSpanUpdated(what)

        override fun onSpanRemoved(text: Spannable, what: Any, start: Int, end: Int) = Unit

        override fun onSpanChanged(text: Spannable, what: Any, ostart: Int, oend: Int, nstart: Int, nend: Int) =
            onSpanUpdated(what)

        private fun onSpanUpdated(what: Any) {
            if (what === Selection.SELECTION_START || what === Selection.SELECTION_END) onSelectionChanged()
        }
    }

    private val textWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
            if (!isUpdatingText) textChange = TextChange(s, start, count, after)
        }

        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) = Unit

        override fun afterTextChanged(s: Editable) {
            if (!isUpdatingText) onTextChanged(s)
        }
    }

    init {
        editText.addTextChangedListener(textWatcher)
        updateText { normalize(it) }
        hadFormatting = hasFormatting
    }

    override var isFormattingEnabled: Boolean = true
        set(value) {
            field = value
            typingStyles.clear()
            toolbarContainer.visibility = if (value) View.VISIBLE else View.GONE
        }

    override var isTableSupportEnabled: Boolean = false
        set(value) {
            field = value
            tablePreviews.onClick = if (value) ::onClick else null
            ViewCompat.setOnReceiveContentListener(
                editText,
                TablePasteListener.MIME_TYPES.takeIf { value },
                tablePasteListener.takeIf { value },
            )
            updateText { normalize(it) }
        }

    override val hasFormatting: Boolean get() = converter.hasFormatting(text)

    override val html: String get() = converter.toHtml(text)

    override val plainText: String get() = converter.toPlainText(text)

    override fun setHtml(html: String) {
        val content = converter.fromHtml(html)
        textChange = null
        isUpdatingText = true
        try {
            editText.setText(content)
        } finally {
            isUpdatingText = false
        }
        removedTables = emptyList()
        updateText { normalize(it) }
        hadFormatting = hasFormatting
    }

    fun toggleStyle(style: InlineStyle) {
        val selection = selection
        if (selection.isEmpty) {
            typingStyles[style] = style !in toolbarState.value.styles
            finishComposingText()
            updateToolbarState()
        } else {
            val isEnabled = !text.hasStyle(style, selection.start, selection.end)
            changeFormatting { it.setStyle(style, selection.start, selection.end, isEnabled) }
        }
    }

    fun toggleBlockStyle(style: BlockStyle) {
        val selection = selection
        val newStyle = style.takeIf { text.commonBlockStyle(selection) != style }
        changeFormatting { it.setBlockStyle(selection, newStyle, editText.textSize) }
    }

    /**
     * Links the selected text, or the whole link the cursor is in. Without either, the URL is inserted as text.
     */
    fun setLink(url: String?) {
        val range = linkSelection
        when {
            !range.isEmpty -> changeFormatting { it.setLink(range.start, range.end, url) }

            url != null -> {
                val linkText = SpannableString(url.removePrefix("mailto:"))
                linkText.setLink(0, linkText.length, url)
                changeFormatting { it.insert(range.start, linkText) }
            }
        }
    }

    fun clearFormatting() {
        typingStyles.clear()
        val selection = selection
        val range = if (selection.isEmpty) text.lineRanges().first { it.end >= selection.start } else selection
        changeFormatting { text ->
            InlineStyle.entries.forEach { text.setStyle(it, range.start, range.end, isEnabled = false) }
            text.setLink(range.start, range.end, url = null)
            text.setBlockStyle(range, style = null, editText.textSize)
        }
    }

    private fun pasteTables(content: PastedContent) {
        val tableHtmlLength = text.tableHtmlLength + content.text.tableHtmlLength
        val isTooLarge = content.hasTooLargeTable || tableHtmlLength > MAX_TABLE_HTML_LENGTH
        val canPasteTables = isFormattingEnabled && !isTooLarge
        val newText = if (canPasteTables) content.text else content.text.withTablesAsText(converter::toPlainText)
        if (isFormattingEnabled && isTooLarge) {
            Toast.makeText(editText.context, R.string.rich_text_table_too_large_notice, Toast.LENGTH_LONG).show()
        }

        isPasting = true
        text.replaceWithLines(selection, if (isFormattingEnabled) newText else newText.toString())
        isPasting = false
        if (canPasteTables) endBlockAfterTable()
    }

    private fun endBlockAfterTable() {
        val position = selection.start
        val isLineEmpty = isLineBreakOrEdge(text, position - 1) && isLineBreakOrEdge(text, position)
        if (isLineEmpty && text.blockStyleAt(position) != null) {
            updateText { it.setBlockStyle(TextRange(position, position), style = null, editText.textSize) }
        }
    }

    /**
     * Keyboards have their own way to paste, which only inserts plain text.
     */
    private fun replaceKeyboardPaste(range: TextRange) {
        val pastedText = text.subSequence(range.start, range.end).toString()
        val containsCells = '\t' in pastedText && '\n' in pastedText
        if (!isTableSupportEnabled || !isFormattingEnabled || !containsCells) return

        // The keyboard has to be done with its change before the text can be replaced.
        editText.post {
            val isUnchanged = range.end <= text.length && TextUtils.regionMatches(
                text,
                range.start,
                pastedText,
                0,
                pastedText.length,
            )
            val clipboardManager = editText.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val content = if (isUnchanged) {
                tablePasteListener.readKeyboardPaste(pastedText, clipboardManager.primaryClip)
            } else {
                null
            }
            if (content != null) {
                Selection.setSelection(text, range.start, range.end)
                pasteTables(content)
            }
        }
    }

    private fun onClick(table: Annotation?) {
        tableActionMode?.finish()
        if (table != null) showTableActions(table)
    }

    private fun showTableActions(annotation: Annotation) {
        val callback = TableActionModeCallback(
            contentRect = { tablePreviews.boundsOf(annotation) },
            onConvertToTextClick = {
                changeFormatting { it.replaceTableWithText(annotation, converter::toPlainText) }
            },
            onRemoveClick = {
                val position = text.getSpanStart(annotation)
                if (position >= 0) text.delete(position, position + 1)
            },
        )
        tableActionMode = editText.startActionMode(callback, ActionMode.TYPE_FLOATING)
    }

    private val selection: TextRange
        get() {
            val start = editText.selectionStart.coerceAtLeast(0)
            val end = editText.selectionEnd.coerceAtLeast(0)
            return TextRange(minOf(start, end), maxOf(start, end))
        }

    private val linkSelection: TextRange
        get() {
            val selection = selection
            return if (selection.isEmpty) currentLink?.range ?: selection else selection
        }

    private val currentLink: LinkRange?
        get() = text.getSpans(selection.start, selection.end, URLSpan::class.java).firstOrNull()
            ?.let { LinkRange(text.rangeOf(it), it.url.orEmpty()) }

    private fun onTextChanged(text: Editable) {
        val change = textChange
        textChange = null
        tableActionMode?.finish()
        updateText {
            if (change != null) {
                val inserted = change.applyFormatting(text, typingStyles, isFormattingEnabled)
                restoreTables(text, change)
                if (!isPasting && change.isEditOf(text)) replaceKeyboardPaste(inserted)
                endBlockOnEmptyLine(text, inserted)
            }
            normalize(text)
        }
        typingStyles.clear()

        if (hadFormatting != hasFormatting) {
            hadFormatting = !hadFormatting
            onFormattingChanged.run()
        }
    }

    private fun restoreTables(text: Editable, change: TextChange) {
        val tables = change.removedTables.ifEmpty { removedTables }
        text.positionsOfMissingTables(change.newRange).zip(tables).forEach { (position, table) ->
            text.setTable(position, table)
        }
        if (change.removedTables.isNotEmpty()) removedTables = change.removedTables
    }

    private fun normalize(text: Editable) {
        if (!isTableSupportEnabled) {
            text.tableAnnotations().forEach { text.replaceTableWithText(it, converter::toPlainText) }
        }
        text.normalizeTables(editText.textSize)
        text.normalizeBlocks(editText.textSize)
        tablePreviews.update(text)
    }

    /**
     * Pressing enter in an empty list item or quoted line ends the list or quote instead of adding another line.
     */
    private fun endBlockOnEmptyLine(text: Editable, inserted: TextRange) {
        val position = inserted.start
        val isLineBreak = inserted.end - position == 1 && text[position] == '\n'
        val wasLineEmpty = isLineBreakOrEdge(text, position - 1) && isLineBreakOrEdge(text, position + 1)
        if (isLineBreak && wasLineEmpty && text.blockStyleAt(position) != null) {
            text.delete(position, position + 1)
            text.setBlockStyle(TextRange(position, position), style = null, editText.textSize)
        }
    }

    private fun isLineBreakOrEdge(text: Editable, index: Int) = text.getOrElse(index) { '\n' } == '\n'

    private fun changeFormatting(block: (Editable) -> Unit) {
        updateText {
            block(it)
            normalize(it)
        }
        hadFormatting = hasFormatting
        onFormattingChanged.run()
    }

    private fun updateText(block: (Editable) -> Unit) {
        isUpdatingText = true
        try {
            block(text)
        } finally {
            isUpdatingText = false
        }

        // Setting a new text replaces the object the watcher is attached to.
        if (text.getSpanStart(selectionWatcher) < 0) {
            text.setSpan(selectionWatcher, 0, text.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
            addTabStops()
        }
        updateToolbarState()
    }

    /**
     * By default tabs are hardly visible, so the columns of tables that are converted to text can't be told apart.
     */
    private fun addTabStops() {
        for (index in 1..TAB_STOP_COUNT) {
            val tabStop = TabStopSpan.Standard((index * TAB_WIDTH_EM * editText.textSize).toInt())
            text.setSpan(tabStop, 0, text.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        }
    }

    private fun onSelectionChanged() {
        if (isUpdatingText || textChange != null) return

        typingStyles.clear()
        updateToolbarState()
    }

    private fun updateToolbarState() {
        val selection = selection
        _toolbarState.value = RichTextToolbarState(
            styles = InlineStyle.entries.filter { isStyleActive(it, selection) }.toSet(),
            blockStyle = text.commonBlockStyle(selection),
            linkUrl = currentLink?.url,
        )
    }

    private fun isStyleActive(style: InlineStyle, selection: TextRange): Boolean {
        return if (selection.isEmpty) {
            typingStyles[style] ?: (selection.start > 0 && text.hasStyle(style, selection.start - 1, selection.start))
        } else {
            text.hasStyle(style, selection.start, selection.end)
        }
    }

    /**
     * Makes the keyboard start a new word, so it doesn't replace the text before the cursor when typing continues.
     */
    private fun finishComposingText() {
        val inputMethodManager = editText.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        inputMethodManager.restartInput(editText)
    }
}
