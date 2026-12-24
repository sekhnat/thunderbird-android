package com.fsck.k9.ui.messagelist.item

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.view.ViewCompat
import app.k9mail.core.ui.legacy.designsystem.atom.icon.Icons
import com.fsck.k9.ui.R
import com.fsck.k9.ui.messagelist.MessageDateGroup
import com.fsck.k9.ui.messagelist.MessageListViewItem
import com.google.android.material.textview.MaterialTextView

class DateGroupHeadingViewHolder(view: View) : MessageListViewHolder(view) {
    private val titleView: MaterialTextView = view.findViewById(R.id.date_group_title)
    private val countView: MaterialTextView = view.findViewById(R.id.date_group_count)
    private val iconView: ImageView = view.findViewById(R.id.date_group_icon)
    private var group: MessageDateGroup? = null

    fun bind(item: MessageListViewItem.DateGroupHeading) {
        group = item.group
        val resources = itemView.resources
        titleView.setText(item.group.labelResId)
        countView.text = if (item.isIncomplete) {
            resources.getString(R.string.message_date_group_count_or_more, item.messageCount)
        } else {
            resources.getString(R.string.message_date_group_count, item.messageCount)
        }
        iconView.setImageResource(if (item.isCollapsed) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess)
        ViewCompat.setStateDescription(
            itemView,
            resources.getString(
                if (item.isCollapsed) R.string.message_date_group_collapsed else R.string.message_date_group_expanded,
            ),
        )
    }

    companion object {
        fun create(
            layoutInflater: LayoutInflater,
            parent: ViewGroup,
            onClick: (MessageDateGroup) -> Unit,
        ): DateGroupHeadingViewHolder {
            val view = layoutInflater.inflate(R.layout.message_list_item_date_group, parent, false)
            ViewCompat.setAccessibilityHeading(view, true)
            val viewHolder = DateGroupHeadingViewHolder(view)
            view.setOnClickListener { viewHolder.group?.let(onClick) }
            return viewHolder
        }
    }
}
