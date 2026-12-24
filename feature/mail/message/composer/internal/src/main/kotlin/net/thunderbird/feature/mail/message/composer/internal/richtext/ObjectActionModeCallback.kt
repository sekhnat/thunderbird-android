package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.graphics.Rect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.annotation.IdRes
import androidx.annotation.StringRes

internal class ObjectAction(
    @param:IdRes val id: Int,
    @param:StringRes val label: Int,
    val onClick: () -> Unit,
)

/**
 * The floating menu of a table or picture, which works like the one for selected text.
 */
internal class ObjectActionModeCallback(
    private val contentRect: () -> Rect?,
    private val actions: List<ObjectAction>,
) : ActionMode.Callback2() {
    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        actions.forEachIndexed { index, action -> menu.add(Menu.NONE, action.id, index, action.label) }
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        val action = actions.firstOrNull { it.id == item.itemId } ?: return false
        action.onClick()
        mode.finish()
        return true
    }

    override fun onDestroyActionMode(mode: ActionMode) = Unit

    override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
        contentRect()?.let { outRect.set(it) } ?: super.onGetContentRect(mode, view, outRect)
    }
}
