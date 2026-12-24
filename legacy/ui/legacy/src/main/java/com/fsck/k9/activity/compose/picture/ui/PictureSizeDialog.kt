package com.fsck.k9.activity.compose.picture.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.fsck.k9.activity.compose.picture.ui.PictureContract.Event
import com.fsck.k9.activity.compose.picture.ui.PictureContract.SizeChoice
import com.fsck.k9.ui.R
import com.fsck.k9.ui.base.R as BaseR
import net.thunderbird.components.ui.bolt.atom.RadioGroup
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.feature.mail.message.composer.picture.PictureSize

/**
 * Asks for the size of one or more pictures.
 */
@Composable
internal fun PictureSizeDialog(choice: SizeChoice, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    AlertDialog(
        title = stringResource(R.string.picture_size_title),
        confirmText = stringResource(BaseR.string.okay_action),
        onConfirmClick = { onEvent(Event.OnSizeConfirmed) },
        dismissText = stringResource(BaseR.string.cancel_action),
        onDismissClick = { onEvent(Event.OnSizeDismissed) },
        onDismissRequest = { onEvent(Event.OnSizeDismissed) },
        modifier = modifier,
    ) {
        RadioGroup(
            onClick = { onEvent(Event.OnSizeSelected(it)) },
            options = choice.sizes,
            optionTitle = { size ->
                resources.getString(
                    when (size) {
                        PictureSize.SMALL -> R.string.picture_size_small
                        PictureSize.MEDIUM -> R.string.picture_size_medium
                        PictureSize.LARGE -> R.string.picture_size_large
                        PictureSize.ORIGINAL -> R.string.picture_size_original
                    },
                    size.width ?: choice.originalWidth,
                )
            },
            selectedOption = choice.selectedSize,
        )
    }
}
