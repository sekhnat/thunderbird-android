package com.fsck.k9.activity.setup.signature

import android.text.InputType
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged
import net.thunderbird.feature.mail.message.composer.richtext.RichTextEditor
import net.thunderbird.feature.mail.message.composer.richtext.RichTextEditorFactory

/**
 * Edits an HTML signature as formatted text.
 */
@Composable
internal fun FormattedSignatureField(
    signatureHtml: String,
    onSignatureChange: (String) -> Unit,
    label: String,
    richTextEditorFactory: RichTextEditorFactory,
    modifier: Modifier = Modifier,
) {
    val isDarkTheme = isSystemInDarkTheme()
    val currentOnSignatureChange by rememberUpdatedState(onSignatureChange)

    AndroidView(
        factory = { context ->
            FormattedSignatureLayout(EditText(context), richTextEditorFactory, isDarkTheme).apply {
                onSignatureChanged = { currentOnSignatureChange(it) }
            }
        },
        update = { layout ->
            layout.setLabel(label)
            layout.setSignature(signatureHtml)
        },
        modifier = modifier,
    )
}

private class FormattedSignatureLayout(
    private val editText: EditText,
    richTextEditorFactory: RichTextEditorFactory,
    isDarkTheme: Boolean,
) : LinearLayout(editText.context) {
    private val editor: RichTextEditor
    private var signature = ""

    var onSignatureChanged: (String) -> Unit = {}

    init {
        orientation = VERTICAL
        editText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES

        val toolbarContainer = FrameLayout(context)
        addView(toolbarContainer, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(editText, LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        editor = richTextEditorFactory.create(editText, toolbarContainer, isDarkTheme, ::notifySignatureChanged)
        editText.doAfterTextChanged { notifySignatureChanged() }
    }

    fun setLabel(label: String) {
        editText.hint = label
    }

    /**
     * Only replaces the text if the signature was changed elsewhere, because that moves the cursor.
     */
    fun setSignature(newSignature: String) {
        if (newSignature != signature) {
            signature = newSignature
            editor.setHtml(newSignature)
        }
    }

    private fun notifySignatureChanged() {
        val newSignature = editor.html
        if (newSignature != signature) {
            signature = newSignature
            onSignatureChanged(newSignature)
        }
    }
}
