package com.fsck.k9.activity.compose.picture

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.fsck.k9.activity.compose.AttachmentPresenter
import com.fsck.k9.activity.compose.picture.ui.PictureContract
import com.fsck.k9.activity.compose.picture.ui.PictureContract.PreparedPicture
import com.fsck.k9.activity.compose.picture.ui.PictureContract.Result
import com.fsck.k9.activity.compose.picture.ui.PictureSizeDialog
import com.fsck.k9.activity.compose.picture.ui.PictureViewModel
import com.fsck.k9.ui.R
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import net.thunderbird.core.ui.contract.mvi.observeWithoutEffect
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider
import net.thunderbird.feature.mail.message.composer.picture.InlinePicture
import net.thunderbird.feature.mail.message.composer.picture.PictureFile
import net.thunderbird.feature.mail.message.composer.picture.PictureProcessor
import net.thunderbird.feature.mail.message.composer.picture.PictureSupport
import net.thunderbird.feature.mail.message.composer.richtext.RichTextEditor
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

private const val STATE_IS_TAKING_PICTURE = "isTakingPicture"
private const val MAX_PICTURE_COUNT = 20

/**
 * Lets the user put pictures into the text.
 *
 * This has to be created in `onCreate()`.
 */
@Suppress("TooManyFunctions")
internal class PicturePresenter(
    private val activity: ComponentActivity,
    private val editor: RichTextEditor,
    private val attachmentPresenter: AttachmentPresenter,
    private val camera: Camera,
    dialogView: ComposeView,
    isDarkTheme: Boolean,
) : PictureSupport {
    private val viewModel: PictureViewModel by activity.viewModel()
    private val pictureProcessor: PictureProcessor by activity.inject()
    private val themeProvider: FeatureThemeProvider by activity.inject()

    private val choosePicturesLauncher = activity.registerForActivityResult(
        PickMultipleVisualMedia(MAX_PICTURE_COUNT),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.event(PictureContract.Event.OnPicturesChosen(uris))
    }

    /** Whether the photo the user is taking is for the text, and not an attachment. */
    private var isTakingPicture = false

    init {
        editor.pictureSupport = this
        dialogView.setContent {
            val (state, dispatch) = viewModel.observeWithoutEffect()
            themeProvider.WithTheme(darkTheme = isDarkTheme) {
                state.value.sizeChoice?.let { PictureSizeDialog(it, dispatch) }
            }
        }
        activity.lifecycleScope.launch {
            // Before that, the state of the text could still be restored, which would remove new pictures again.
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.state.map { it.results }.collect { results ->
                    if (results.isNotEmpty()) {
                        viewModel.event(PictureContract.Event.OnResultsHandled(results))
                        results.forEach { handleResult(it) }
                    }
                }
            }
        }
    }

    fun onSaveInstanceState(outState: Bundle) = outState.putBoolean(STATE_IS_TAKING_PICTURE, isTakingPicture)

    fun onRestoreInstanceState(savedInstanceState: Bundle) {
        isTakingPicture = savedInstanceState.getBoolean(STATE_IS_TAKING_PICTURE)
        editor.onPictureFilesChanged()
    }

    /**
     * @return `false` if the photo should be attached to the message.
     */
    fun onPhotoTaken(uri: Uri): Boolean {
        if (!isTakingPicture) return false

        isTakingPicture = false
        viewModel.event(PictureContract.Event.OnPicturesChosen(listOf(uri), isTemporary = true))
        return true
    }

    /**
     * Has to be called before taking a photo that should be attached to the message.
     */
    fun onAttachPhotoClick() {
        isTakingPicture = false
    }

    override val isCameraAvailable: Boolean get() = camera.isAvailable

    override fun isKnown(contentId: String): Boolean = attachmentPresenter.getInlineAttachment(contentId) != null

    override fun getFile(contentId: String): File? = attachmentPresenter.getInlineAttachment(contentId)?.file

    override fun isResizable(contentId: String): Boolean = (readOriginal(contentId)?.availableSizes.orEmpty()).size > 1

    override fun onChoosePicturesClick() {
        camera.onOpenOtherScreen()
        choosePicturesLauncher.launch(PickVisualMediaRequest(ImageOnly))
    }

    override fun onTakePictureClick() {
        isTakingPicture = true
        camera.open()
    }

    override fun onResizePictureClick(pictureIndex: Int) {
        val original = editor.pictureIds.getOrNull(pictureIndex)?.let { readOriginal(it) } ?: return
        viewModel.event(PictureContract.Event.OnResizeClick(pictureIndex, original))
    }

    override fun onPicturesReceived(uris: List<Uri>, access: Any) {
        if (editor.isFormattingEnabled) {
            viewModel.event(PictureContract.Event.OnPicturesChosen(uris, access))
        } else {
            uris.forEach { attachmentPresenter.addExternalAttachment(it, null) }
        }
    }

    private fun readOriginal(contentId: String): PictureFile? {
        return attachmentPresenter.getInlineAttachment(contentId)?.sourceFile?.let { pictureProcessor.read(it) }
    }

    private fun handleResult(result: Result) {
        when (result) {
            is Result.Insert -> editor.insertPictures(result.pictures.map { attach(it) })
            is Result.Replace -> editor.replacePicture(result.index, attach(result.picture))
            Result.Failure -> Toast.makeText(activity, R.string.picture_error, Toast.LENGTH_LONG).show()
        }
    }

    private fun attach(preparedPicture: PreparedPicture): InlinePicture {
        val contentId = "${UUID.randomUUID()}@picture"
        attachmentPresenter.addPicture(contentId, preparedPicture.picture, preparedPicture.original)
        return InlinePicture.of(contentId, preparedPicture.picture)
    }

    interface Camera {
        val isAvailable: Boolean

        fun open()

        /**
         * Called before opening another screen that returns a result.
         */
        fun onOpenOtherScreen()
    }
}
