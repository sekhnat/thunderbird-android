package net.thunderbird.feature.mail.message.composer.internal.table.ui

import android.text.SpannedString
import androidx.lifecycle.SavedStateHandle
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import net.thunderbird.feature.mail.message.composer.internal.richtext.RgbColor
import net.thunderbird.feature.mail.message.composer.internal.richtext.TextAlignment
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.CellPosition
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.EditedTable
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.Editor
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.Event
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.TableAction
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val TABLE_HTML =
    "<table><tbody><tr><td>a</td><td>b</td></tr><tr><td>c</td><td>d</td></tr></tbody></table>"
private const val MAX_LENGTH = 1_000

@RunWith(RobolectricTestRunner::class)
class TableEditorViewModelTest {
    private val savedStateHandle = SavedStateHandle()
    private val testSubject = TableEditorViewModel(savedStateHandle)

    private val editor: Editor get() = requireNotNull(testSubject.state.value.editor)

    @Test
    fun `saving should return the changed table`() {
        // Arrange
        open()

        // Act
        testSubject.event(Event.OnCellClick(CellPosition(1, 1)))
        testSubject.event(Event.OnContentChange(SpannedString("x")))
        testSubject.event(Event.OnAlignmentClick(TextAlignment.CENTER))
        testSubject.event(Event.OnFillColorClick(RgbColor.parse("#ffff00")))
        testSubject.event(Event.OnBordersClick)
        testSubject.event(Event.OnSaveClick)

        // Assert
        val html = """<table style="border:none"><tbody><tr><td>a</td><td>b</td></tr><tr><td>c</td>""" +
            """<td style="text-align:center;color:#000000;background-color:#ffff00">x</td></tr></tbody></table>"""
        assertThat(testSubject.state.value.editor).isNull()
        assertThat(testSubject.state.value.result).isEqualTo(EditedTable(index = 3, html))
    }

    @Test
    fun `typing should not display the content of the cell again`() {
        // Arrange
        open()
        val revision = editor.contentRevision

        // Act
        testSubject.event(Event.OnContentChange(SpannedString("x")))

        // Assert
        assertThat(editor.contentRevision).isEqualTo(revision)
    }

    @Test
    fun `the moved or new row should be selected`() {
        // Arrange
        open()
        testSubject.event(Event.OnCellClick(CellPosition(0, 1)))

        // Act
        testSubject.event(Event.OnActionClick(TableAction.MOVE_ROW_DOWN))
        val positionAfterMoving = editor.selectedCell
        testSubject.event(Event.OnActionClick(TableAction.INSERT_COLUMN_AFTER))
        val positionAfterInserting = editor.selectedCell
        testSubject.event(Event.OnActionClick(TableAction.DELETE_COLUMN))

        // Assert
        assertThat(positionAfterMoving).isEqualTo(CellPosition(1, 1))
        assertThat(positionAfterInserting).isEqualTo(CellPosition(1, 2))
        assertThat(editor.selectedCell).isEqualTo(CellPosition(1, 1))
        assertThat(editor.table.cells.map { it.content.toString() }).containsExactly("c", "d", "a", "b")
    }

    @Test
    fun `only possible actions should be available`() {
        // Arrange
        open("<table><tr><td>a</td><td>b</td></tr></table>")

        // Assert
        assertThat(editor.availableActions).containsExactly(
            TableAction.INSERT_ROW_ABOVE,
            TableAction.INSERT_ROW_BELOW,
            TableAction.INSERT_COLUMN_BEFORE,
            TableAction.INSERT_COLUMN_AFTER,
            TableAction.MOVE_COLUMN_RIGHT,
            TableAction.DELETE_COLUMN,
        )
    }

    @Test
    fun `rows and columns of a table with merged cells can't be changed`() {
        // Act
        open("<table><tr><td colspan='2'>a</td></tr><tr><td>b</td><td>c</td></tr></table>")

        // Assert
        assertThat(editor.availableActions).isEmpty()
    }

    @Test
    fun `leaving should only ask when there are changes`() {
        // Arrange
        open()
        testSubject.event(Event.OnBackClick)
        val editorWithoutChanges = testSubject.state.value.editor
        open()
        testSubject.event(Event.OnContentChange(SpannedString("x")))

        // Act
        testSubject.event(Event.OnBackClick)
        val isQuestionVisible = editor.isDiscardQuestionVisible
        testSubject.event(Event.OnDiscardDismissed)
        val isQuestionVisibleAfterDismissing = editor.isDiscardQuestionVisible
        testSubject.event(Event.OnBackClick)
        testSubject.event(Event.OnDiscardConfirmed)

        // Assert
        assertThat(editorWithoutChanges).isNull()
        assertThat(isQuestionVisible).isTrue()
        assertThat(isQuestionVisibleAfterDismissing).isFalse()
        assertThat(testSubject.state.value.editor).isNull()
        assertThat(testSubject.state.value.result).isNull()
    }

    @Test
    fun `a table that is too large should not be saved`() {
        // Arrange
        open()

        // Act
        testSubject.event(Event.OnContentChange(SpannedString("x".repeat(MAX_LENGTH))))
        testSubject.event(Event.OnSaveClick)

        // Assert
        assertThat(editor.isTooLarge).isTrue()
        assertThat(testSubject.state.value.result).isNull()
    }

    @Test
    fun `changes should survive that the app is closed by the system`() {
        // Arrange
        open()
        testSubject.event(Event.OnCellClick(CellPosition(1, 0)))
        testSubject.event(Event.OnContentChange(SpannedString("x")))
        val savedState = savedStateHandle.savedStateProvider().saveState()

        // Act
        val restoredViewModel = TableEditorViewModel(SavedStateHandle.createHandle(savedState, null))
        restoredViewModel.event(Event.OnSaveClick)

        // Assert
        assertThat(restoredViewModel.state.value.result).isNotNull()
            .isEqualTo(EditedTable(index = 3, TABLE_HTML.replace("c", "x")))
    }

    private fun open(html: String = TABLE_HTML) = testSubject.event(Event.OnOpen(EditedTable(3, html), MAX_LENGTH))
}
