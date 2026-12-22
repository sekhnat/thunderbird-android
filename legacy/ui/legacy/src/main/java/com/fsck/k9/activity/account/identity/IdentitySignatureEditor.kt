package com.fsck.k9.activity.account.identity

import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.isVisible
import com.fsck.k9.ui.R
import net.thunderbird.feature.mail.message.composer.richtext.RichTextEditorFactory

/**
 * Lets the user format the signature of an identity instead of writing HTML.
 */
internal class IdentitySignatureEditor(
    private val views: Views,
    private val signatureFormatter: SignatureFormatter,
    richTextEditorFactory: RichTextEditorFactory,
    isDarkTheme: Boolean,
) {
    private val richTextEditor = richTextEditorFactory.create(
        editText = views.signature,
        toolbarContainer = views.toolbarContainer,
        isDarkTheme = isDarkTheme,
        onFormattingChanged = {},
    )

    var editMode: SignatureEditMode = SignatureEditMode.PLAIN_TEXT
        private set

    val signature: String
        get() = if (editMode == SignatureEditMode.FORMATTED) richTextEditor.html else views.signature.text.toString()

    init {
        // Unlike a checked change listener, this isn't called when the state of the views is restored.
        views.isHtml.setOnClickListener { onIsHtmlClicked() }
        views.editModeButton.setOnClickListener { onEditModeButtonClicked() }
    }

    fun setSignature(signature: String, preferHtmlSource: Boolean = false) {
        restoreEditMode(signatureFormatter.selectEditMode(signature, views.isHtml.isChecked, preferHtmlSource))
        if (editMode == SignatureEditMode.FORMATTED) {
            richTextEditor.setHtml(signature)
        } else {
            views.signature.setText(signature)
        }
    }

    /**
     * Sets the mode without changing the text, which is restored by the system.
     */
    fun restoreEditMode(editMode: SignatureEditMode) {
        this.editMode = editMode
        richTextEditor.isFormattingEnabled = editMode == SignatureEditMode.FORMATTED
        views.preview.forEach { it.isVisible = editMode == SignatureEditMode.HTML_SOURCE }
        views.editModeButton.isVisible = editMode != SignatureEditMode.PLAIN_TEXT
        views.editModeButton.setText(
            if (editMode == SignatureEditMode.FORMATTED) {
                R.string.account_settings_signature_edit_html_action
            } else {
                R.string.account_settings_signature_edit_formatted_action
            },
        )
    }

    private fun onIsHtmlClicked() {
        val newSignature = if (views.isHtml.isChecked) {
            signatureFormatter.convertToHtml(signature)
        } else {
            signatureFormatter.convertToPlainText(signature)
        }
        setSignature(newSignature)
    }

    private fun onEditModeButtonClicked() {
        val preferHtmlSource = editMode == SignatureEditMode.FORMATTED
        val signature = signature
        setSignature(signature, preferHtmlSource)
        if (!preferHtmlSource && editMode == SignatureEditMode.HTML_SOURCE) views.onFormattingNotSupported()
    }

    class Views(
        val signature: EditText,
        val isHtml: CompoundButton,
        val editModeButton: TextView,
        val toolbarContainer: ViewGroup,
        val preview: List<View>,
        val onFormattingNotSupported: () -> Unit,
    )
}
