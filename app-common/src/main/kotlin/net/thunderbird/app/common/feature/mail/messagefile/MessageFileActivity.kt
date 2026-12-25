package net.thunderbird.app.common.feature.mail.messagefile

import android.os.Bundle
import androidx.activity.compose.setContent
import com.fsck.k9.ui.base.BaseActivity
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider
import net.thunderbird.feature.mail.messagefile.MessageFileViewer
import org.koin.android.ext.android.inject

/**
 * Displays an email from a file. Can be started by other apps.
 */
class MessageFileActivity : BaseActivity() {
    private val themeProvider: FeatureThemeProvider by inject()
    private val viewer: MessageFileViewer by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uri = intent.data
        if (uri == null) {
            finish()
            return
        }

        setContent {
            themeProvider.WithTheme {
                viewer.Content(uri = uri.toString(), onClose = ::finish)
            }
        }
    }
}
