package com.fsck.k9.activity.compose.picture.ui

import android.net.Uri
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.mail.message.composer.picture.PictureFile
import net.thunderbird.feature.mail.message.composer.picture.PictureSize

internal interface PictureContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Nothing>

    /**
     * @property sizeChoice Asks for the size of the chosen pictures.
     * @property results What has to be changed in the text. This is a part of the state so nothing gets lost while the
     *   screen is recreated.
     */
    data class State(
        val sizeChoice: SizeChoice? = null,
        val results: ImmutableList<Result> = persistentListOf(),
    )

    /**
     * @property originalWidth The width of the picture in pixels, or of the largest one if there is more than one.
     */
    data class SizeChoice(
        val sizes: ImmutableList<PictureSize>,
        val selectedSize: PictureSize,
        val originalWidth: Int,
    )

    /**
     * @property original The picture before it was made smaller.
     */
    data class PreparedPicture(val picture: PictureFile, val original: PictureFile)

    sealed interface Result {
        data class Insert(val pictures: List<PreparedPicture>) : Result

        /**
         * @property index The position of the picture to replace.
         */
        data class Replace(val index: Int, val picture: PreparedPicture) : Result

        data object Failure : Result
    }

    sealed interface Event {
        /**
         * @property access Has to be referenced for as long as [uris] are read.
         * @property isTemporary Whether to delete the files afterwards.
         */
        class OnPicturesChosen(
            val uris: List<Uri>,
            val access: Any? = null,
            val isTemporary: Boolean = false,
        ) : Event

        data class OnResizeClick(val index: Int, val original: PictureFile) : Event
        data class OnSizeSelected(val size: PictureSize) : Event
        data object OnSizeConfirmed : Event
        data object OnSizeDismissed : Event
        data class OnResultsHandled(val results: List<Result>) : Event
    }
}
