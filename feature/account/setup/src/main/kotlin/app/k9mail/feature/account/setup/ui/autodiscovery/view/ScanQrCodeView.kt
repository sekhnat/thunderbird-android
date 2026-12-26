package app.k9mail.feature.account.setup.ui.autodiscovery.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import app.k9mail.feature.account.setup.R
import net.thunderbird.components.ui.bolt.atom.DividerHorizontal
import net.thunderbird.components.ui.bolt.atom.button.ButtonDefaults
import net.thunderbird.components.ui.bolt.atom.button.ButtonOutlined
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextBodySmall
import net.thunderbird.components.ui.bolt.theme.BoltTheme

/**
 * Button to import accounts from Thunderbird on a computer, instead of entering an email address.
 */
@Composable
internal fun ScanQrCodeView(
    onScanQrCodeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.quadruple),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ButtonOutlined(
            text = stringResource(R.string.account_setup_auto_discovery_scan_qr_code_button_label),
            onClick = onScanQrCodeClick,
            modifier = Modifier.testTag("account_setup_scan_qr_code_button"),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = BoltTheme.colors.primary,
            ),
            shape = ButtonDefaults.outlinedShape(
                border = ButtonDefaults.outlinedButtonBorder(
                    color = BoltTheme.colors.primary,
                ),
            ),
            icon = Icons.Outlined.QrCode,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.quarter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DividerHorizontal(modifier = Modifier.weight(weight = 1f))
            TextBodySmall(
                text = stringResource(R.string.account_setup_auto_discovery_scan_qr_code_divider),
                modifier = Modifier.weight(weight = 0.25f),
                textAlign = TextAlign.Center,
            )
            DividerHorizontal(modifier = Modifier.weight(weight = 1f))
        }
    }
}
