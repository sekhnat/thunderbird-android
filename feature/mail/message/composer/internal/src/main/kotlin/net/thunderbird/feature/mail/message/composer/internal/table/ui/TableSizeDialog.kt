package net.thunderbird.feature.mail.message.composer.internal.table.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import net.thunderbird.components.ui.bolt.atom.button.ButtonIcon
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.composer.internal.R

private const val INITIAL_ROW_COUNT = 3
private const val INITIAL_COLUMN_COUNT = 2
private const val MAX_ROW_COUNT = 50
private const val MAX_COLUMN_COUNT = 10

/**
 * Asks for the size of a new table.
 */
@Composable
internal fun TableSizeDialog(
    onInsertClick: (rowCount: Int, columnCount: Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var rowCount by rememberSaveable { mutableIntStateOf(INITIAL_ROW_COUNT) }
    var columnCount by rememberSaveable { mutableIntStateOf(INITIAL_COLUMN_COUNT) }

    AlertDialog(
        title = stringResource(R.string.table_size_dialog_title),
        confirmText = stringResource(R.string.table_size_dialog_insert_action),
        onConfirmClick = { onInsertClick(rowCount, columnCount) },
        dismissText = stringResource(R.string.rich_text_link_dialog_cancel_action),
        onDismissClick = onDismiss,
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        Column {
            CountInput(R.string.table_size_dialog_rows, rowCount, MAX_ROW_COUNT, onCountChange = { rowCount = it })
            CountInput(
                label = R.string.table_size_dialog_columns,
                count = columnCount,
                maxCount = MAX_COLUMN_COUNT,
                onCountChange = { columnCount = it },
            )
        }
    }
}

@Composable
private fun CountInput(@StringRes label: Int, count: Int, maxCount: Int, onCountChange: (Int) -> Unit) {
    val labelText = stringResource(label)
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextBodyLarge(text = labelText, modifier = Modifier.weight(1f))
        ButtonIcon(
            onClick = { onCountChange(count - 1) },
            imageVector = Icons.Outlined.Remove,
            enabled = count > 1,
            contentDescription = stringResource(R.string.table_size_dialog_fewer_description, labelText),
        )
        TextBodyLarge(
            text = count.toString(),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = BoltTheme.sizes.iconLarge),
        )
        ButtonIcon(
            onClick = { onCountChange(count + 1) },
            imageVector = Icons.Outlined.Add,
            enabled = count < maxCount,
            contentDescription = stringResource(R.string.table_size_dialog_more_description, labelText),
        )
    }
}
