package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.text.Annotation
import android.text.Editable
import android.text.Selection
import android.text.SpanWatcher
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.TabStopSpan
import android.text.style.URLSpan
import android.util.TypedValue
import android.view.ActionMode
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
import androidx.core.view.ViewCompat
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.picture.InlinePicture
import net.thunderbird.feature.mail.message.composer.picture.PictureSupport
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle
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
) : RichTextEditor, RichTextToolbarActions {
    private val _toolbarState = MutableStateFlow(RichTextToolbarState())
    val toolbarState: StateFlow<RichTextToolbarState> = _toolbarState.asStateFlow()

    private val text: Editable get() = editText.text

    /** Formatting changed without selecting text. It applies to the text typed next. */
    private val typingFormats = mutableMapOf<CharacterFormat, String?>()

    /** The font without a default one. */
    private val originalTypeface = editText.typeface

    private val tablePreviews = TablePreviews(editText)
    private val picturePreviews = PicturePreviews(editText, getFile = { pictureSupport?.getFile(it) })

    /** The tables and pictures removed last, because undoing that only restores the text. */
    private var removedObjects = emptyList<Annotation>()

    private val pasteListener = PasteListener(::pasteContent, ::receivePictures, converter::toPlainText)
    private var clickDetector: ObjectClickDetector? = null
    private var objectActionMode: ActionMode? = null

    /** Whether the user pasted text using the menu, so it is already clear whether it should become a table. */
    private var isPasting = false

    private var textChange: TextChange? = null
    private var hadFormatting = false

    /** Whether the text is changed by this class, so the change doesn't need to be processed again. */
    var isUpdatingText = false
        private set

    /** Lets the user edit a table. The arguments are its position, the HTML, and how long that may get. */
    var onEditTable: ((index: Int, html: String, maxHtmlLength: Int) -> Unit)? = null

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

    override var defaultTextStyle: DefaultTextStyle = DefaultTextStyle.NONE
        set(value) {
            if (field == value) return

            val oldDefaultSize = defaultSize
            field = value
            editText.typeface = value.font?.let { Typeface.create(it.fontFamily, Typeface.NORMAL) } ?: originalTypeface
            editText.setTextSize(TypedValue.COMPLEX_UNIT_PX, editText.textSize * defaultSize / oldDefaultSize)
            updateText { normalize(it) }
            notifyIfFormattingChanged()
        }

    private val defaultSize: Int get() = defaultTextStyle.size ?: NORMAL_FONT_SIZE

    init {
        editText.addTextChangedListener(textWatcher)
        updateText { normalize(it) }
        hadFormatting = hasFormatting
    }

    override var isFormattingEnabled: Boolean = true
        set(value) {
            field = value
            typingFormats.clear()
            toolbarContainer.visibility = if (value) View.VISIBLE else View.GONE
        }

    override var isTableSupportEnabled: Boolean = false
        set(value) {
            field = value
            onSupportedObjectsChanged()
        }

    override var pictureSupport: PictureSupport? = null
        set(value) {
            field = value
            onSupportedObjectsChanged()
        }

    private fun onSupportedObjectsChanged() {
        val mimeTypes = listOfNotNull(
            PasteListener.TEXT_MIME_TYPE.takeIf { isTableSupportEnabled || pictureSupport != null },
            PasteListener.PICTURE_MIME_TYPE.takeIf { pictureSupport != null },
        )
        ViewCompat.setOnReceiveContentListener(
            editText,
            mimeTypes.toTypedArray().takeIf { it.isNotEmpty() },
            pasteListener.takeIf { mimeTypes.isNotEmpty() },
        )
        if (mimeTypes.isNotEmpty() && clickDetector == null) clickDetector = ObjectClickDetector(editText, ::onClick)
        updateText { normalize(it) }
    }

    override val pictureIds: List<String>
        get() = text.pictureAnnotations().mapNotNull { it.toPicture()?.contentId }

    override val hasFormatting: Boolean
        get() = converter.hasFormatting(text) || (isFormattingEnabled && defaultTextStyle.isSet && text.isNotBlank())

    override val html: String get() = converter.toHtml(text, defaultTextStyle)

    override val plainText: String get() = converter.toPlainText(text)

    override fun setHtml(html: String) {
        val content = converter.fromHtml(html, defaultTextStyle)
        textChange = null
        typingFormats.clear()
        isUpdatingText = true
        try {
            editText.setText(content)
        } finally {
            isUpdatingText = false
        }
        removedObjects = emptyList()
        updateText { normalize(it) }
        hadFormatting = hasFormatting
    }

    /** The keyboard options of the text, e.g. whether the keyboard may learn from it. */
    val imeOptions: Int get() = editText.imeOptions

    /** The content as it is stored in the cell of a table. */
    val cellHtml: String get() = RichTextHtmlWriter(text).writeCell()

    fun setCellContent(content: CharSequence) = setHtml(RichTextHtmlWriter(content).writeCell())

    override fun insertTable(rowCount: Int, columnCount: Int) {
        val content = SpannableStringBuilder().apply { appendTable(createTable(rowCount, columnCount)) }
        val previousTables = text.tableAnnotations()
        pasteContent(PastedContent(content))
        text.tableAnnotations().firstOrNull { table -> previousTables.none { it === table } }?.let { editTable(it) }
    }

    private fun editTable(annotation: Annotation) {
        val index = text.tableAnnotations().indexOfFirst { it === annotation }
        val maxHtmlLength = MAX_TABLE_HTML_LENGTH - (text.tableHtmlLength - annotation.value.length)
        if (index >= 0) onEditTable?.invoke(index, annotation.value, maxHtmlLength)
    }

    /**
     * @param index The position of the table in the text, counting only tables.
     */
    fun replaceTable(index: Int, html: String) {
        val annotation = text.tableAnnotations().getOrNull(index) ?: return
        val position = text.getSpanStart(annotation)
        changeFormatting {
            it.removeSpan(annotation)
            it.setObject(position, createTableAnnotation(html))
        }
    }

    override fun insertPictures(pictures: List<InlinePicture>) {
        val content = SpannableStringBuilder()
        pictures.forEachIndexed { index, picture ->
            if (index > 0) content.append('\n')
            content.appendPicture(picture)
        }
        val selection = selection
        changeFormatting {
            it.replace(selection.start, selection.end, content)
            Selection.setSelection(it, selection.start + content.length)
        }
    }

    override fun replacePicture(index: Int, picture: InlinePicture) {
        val annotation = text.pictureAnnotations().getOrNull(index) ?: return
        val position = text.getSpanStart(annotation)
        val content = SpannableStringBuilder().apply { appendPicture(picture) }
        changeFormatting {
            it.removeSpan(annotation)
            it.setObject(position, content.pictureAnnotations().single())
        }
    }

    override fun onPictureFilesChanged() = updateText { picturePreviews.displayAgain() }

    override fun addPictures(source: PictureSource) {
        when (source) {
            PictureSource.GALLERY -> pictureSupport?.onChoosePicturesClick()
            PictureSource.CAMERA -> pictureSupport?.onTakePictureClick()
        }
    }

    override fun toggleStyle(style: InlineStyle) {
        val selection = selection
        if (selection.isEmpty) {
            setTypingFormat(style, if (style in toolbarState.value.styles) null else ENABLED)
        } else {
            val isEnabled = !text.hasStyle(style, selection.start, selection.end)
            changeFormatting { it.setStyle(style, selection.start, selection.end, isEnabled) }
        }
    }

    override fun setAttribute(attribute: TextAttribute, value: String?) {
        val selection = selection
        val newValue = value.takeIf { it != defaultTextStyle.toAttributes()[attribute] }
        if (selection.isEmpty) {
            setTypingFormat(attribute, newValue)
        } else {
            changeFormatting { it.setAttribute(attribute, selection.start, selection.end, newValue) }
        }
    }

    private fun setTypingFormat(format: CharacterFormat, value: String?) {
        typingFormats[format] = value
        finishComposingText()
        updateToolbarState()
    }

    override fun setAlignment(alignment: TextAlignment) {
        val selection = selection
        changeFormatting { it.setAlignment(selection, alignment) }
    }

    override fun toggleBlockStyle(style: BlockStyle) {
        val selection = selection
        val newStyle = style.takeIf { text.commonBlockStyle(selection) != style }
        changeFormatting { it.setBlockStyle(selection, newStyle, editText.textSize) }
    }

    /**
     * Links the selected text, or the whole link the cursor is in. Without either, the URL is inserted as text.
     */
    override fun setLink(url: String?) {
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

    override fun clearFormatting() {
        typingFormats.clear()
        val selection = selection
        val range = if (selection.isEmpty) text.lineRanges().first { it.end >= selection.start } else selection
        changeFormatting { text ->
            CharacterFormat.entries.forEach { text.setFormat(it, range.start, range.end, value = null) }
            text.setLink(range.start, range.end, url = null)
            text.setBlockStyle(range, style = null, editText.textSize)
            text.setAlignment(range, alignment = null)
        }
    }

    private fun receivePictures(uris: List<Uri>, access: Any): Boolean {
        val pictureSupport = pictureSupport ?: return false
        pictureSupport.onPicturesReceived(uris, access)
        return true
    }

    private fun pasteContent(content: PastedContent) {
        val tableHtmlLength = text.tableHtmlLength + content.text.tableHtmlLength
        val isTooLarge = content.hasTooLargeTable || tableHtmlLength > MAX_TABLE_HTML_LENGTH
        val canPasteTables = isFormattingEnabled && !isTooLarge
        val newText = if (canPasteTables) content.text else content.text.withTablesAsText(converter::toPlainText)
        if (isFormattingEnabled && isTooLarge) {
            Toast.makeText(editText.context, R.string.rich_text_table_too_large_notice, Toast.LENGTH_LONG).show()
        }

        isPasting = true
        text.replaceWithLines(
            range = selection,
            newText = if (isFormattingEnabled) newText.withoutUnknownPictures() else newText.toString(),
        )
        isPasting = false
        if (canPasteTables) endBlockAfterTable()
    }

    /**
     * Removes pictures that were copied in another message.
     */
    private fun CharSequence.withoutUnknownPictures(): CharSequence {
        val content = SpannableStringBuilder(this)
        content.pictureAnnotations()
            .filter { annotation -> annotation.toPicture()?.let { pictureSupport?.isKnown(it.contentId) } != true }
            .forEach { annotation ->
                val position = content.getSpanStart(annotation)
                content.delete(position, position + 1)
            }
        return content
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
                pasteListener.readKeyboardPaste(pastedText, clipboardManager.primaryClip)
            } else {
                null
            }
            if (content != null) {
                Selection.setSelection(text, range.start, range.end)
                pasteContent(content)
            }
        }
    }

    private fun onClick(annotation: Annotation?) {
        objectActionMode?.finish()
        if (annotation == null) return

        val callback = ObjectActionModeCallback(
            contentRect = { editText.boundsOf(annotation) },
            actions = if (annotation.isTable) createTableActions(annotation) else createPictureActions(annotation),
        )
        objectActionMode = editText.startActionMode(callback, ActionMode.TYPE_FLOATING)
    }

    private fun createTableActions(annotation: Annotation) = listOf(
        ObjectAction(R.id.rich_text_table_edit, R.string.rich_text_table_edit_action) { editTable(annotation) },
        ObjectAction(R.id.rich_text_table_convert, R.string.rich_text_table_convert_to_text_action) {
            changeFormatting { it.replaceTableWithText(annotation, converter::toPlainText) }
        },
        ObjectAction(R.id.rich_text_table_remove, R.string.rich_text_table_remove_action) { removeObject(annotation) },
    )

    private fun createPictureActions(annotation: Annotation): List<ObjectAction> {
        val isResizable = annotation.toPicture()?.let { pictureSupport?.isResizable(it.contentId) } == true
        val resizeAction = ObjectAction(R.id.rich_text_picture_resize, R.string.rich_text_picture_resize_action) {
            val index = text.pictureAnnotations().indexOfFirst { it === annotation }
            if (index >= 0) pictureSupport?.onResizePictureClick(index)
        }
        val removeAction = ObjectAction(R.id.rich_text_picture_remove, R.string.rich_text_table_remove_action) {
            removeObject(annotation)
        }
        return listOfNotNull(resizeAction.takeIf { isResizable }, removeAction)
    }

    private fun removeObject(annotation: Annotation) {
        val position = text.getSpanStart(annotation)
        if (position >= 0) text.delete(position, position + 1)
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
        objectActionMode?.finish()
        updateText {
            if (change != null) {
                val inserted = change.applyFormatting(text, typingFormats, isFormattingEnabled)
                restoreObjects(text, change)
                if (!isPasting && change.isEditOf(text)) replaceKeyboardPaste(inserted)
                endBlockOnEmptyLine(text, inserted)
            }
            normalize(text)
        }
        typingFormats.clear()
        notifyIfFormattingChanged()
    }

    private fun notifyIfFormattingChanged() {
        if (hadFormatting != hasFormatting) {
            hadFormatting = !hadFormatting
            onFormattingChanged.run()
        }
    }

    private fun restoreObjects(text: Editable, change: TextChange) {
        val objects = change.removedObjects.ifEmpty { removedObjects }
        text.positionsOfMissingObjects(change.newRange).zip(objects).forEach { (position, annotation) ->
            text.setObject(position, annotation)
        }
        if (change.removedObjects.isNotEmpty()) removedObjects = change.removedObjects
    }

    private fun normalize(text: Editable) {
        if (!isTableSupportEnabled) {
            text.tableAnnotations().forEach { text.replaceTableWithText(it, converter::toPlainText) }
        }
        if (pictureSupport == null) {
            text.pictureAnnotations().map { text.getSpanStart(it) }.sortedDescending()
                .forEach { text.delete(it, it + 1) }
        }
        text.normalizeTables(editText.textSize)
        text.normalizeBlocks(editText.textSize)
        text.normalizeAlignments()
        text.displayAttributes(defaultSize)
        tablePreviews.update(text, defaultSize)
        picturePreviews.update(text)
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

        typingFormats.clear()
        updateToolbarState()
    }

    private fun updateToolbarState() {
        val selection = selection
        _toolbarState.value = RichTextToolbarState(
            styles = InlineStyle.entries.filter { isStyleActive(it, selection) }.toSet(),
            attributes = TextAttribute.entries.mapNotNull { attribute ->
                findActiveValue(attribute, selection)?.let { attribute to it }
            }.toMap(),
            alignment = text.commonAlignment(selection),
            blockStyle = text.commonBlockStyle(selection),
            linkUrl = currentLink?.url,
            pictureSources = availablePictureSources.toImmutableList(),
            isTableSupported = isTableSupportEnabled,
        )
    }

    private fun isStyleActive(style: InlineStyle, selection: TextRange): Boolean {
        return if (selection.isEmpty) {
            if (style in typingFormats) typingFormats[style] != null else text.hasStyle(style, precedingCharacter)
        } else {
            text.hasStyle(style, selection)
        }
    }

    private val availablePictureSources: List<PictureSource>
        get() = PictureSource.entries.filter { source ->
            val pictureSupport = pictureSupport
            pictureSupport != null && (source != PictureSource.CAMERA || pictureSupport.isCameraAvailable)
        }

    private fun findActiveValue(attribute: TextAttribute, selection: TextRange): String? {
        val range = if (selection.isEmpty) precedingCharacter else selection
        val isTyping = selection.isEmpty && attribute in typingFormats
        val value = if (isTyping) typingFormats[attribute] else text.commonAttribute(attribute, range.start, range.end)
        val isDefault = isTyping || text.attributeRanges(attribute, range.start, range.end)
            .none { it.range.start < range.end && it.range.end > range.start }
        return value ?: if (isDefault) defaultTextStyle.toAttributes()[attribute] else null
    }

    private val precedingCharacter: TextRange
        get() = TextRange(maxOf(selection.start - 1, 0), selection.start)

    private fun Editable.hasStyle(style: InlineStyle, range: TextRange) = hasStyle(style, range.start, range.end)

    /**
     * Makes the keyboard start a new word, so it doesn't replace the text before the cursor when typing continues.
     */
    private fun finishComposingText() {
        val inputMethodManager = editText.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        inputMethodManager.restartInput(editText)
    }
}
