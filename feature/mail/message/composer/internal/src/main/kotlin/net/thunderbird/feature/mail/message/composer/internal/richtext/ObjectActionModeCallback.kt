package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.graphics.Rect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import net.thunderbird.feature.mail.message.composer.internal.R

/**
 * The floating menu of a table, which works like the one for selected text.
 */
internal class TableActionModeCallback(
    private val contentRect: () -> Rect?,
    private val onConvertToTextClick: () -> Unit,
    private val onRemoveClick: () -> Unit,
) : ActionMode.Callback2() {
    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        menu.add(Menu.NONE, R.id.rich_text_table_convert, 0, R.string.rich_text_table_convert_to_text_action)
        menu.add(Menu.NONE, R.id.rich_text_table_remove, 1, R.string.rich_text_table_remove_action)
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.rich_text_table_convert -> onConvertToTextClick()
            R.id.rich_text_table_remove -> onRemoveClick()
            else -> return false
        }
        mode.finish()
        return true
    }

    override fun onDestroyActionMode(mode: ActionMode) = Unit

    override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
        contentRect()?.let { outRect.set(it) } ?: super.onGetContentRect(mode, view, outRect)
    }
}
