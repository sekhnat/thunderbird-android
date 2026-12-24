package com.fsck.k9.activity.compose.picture.ui

import androidx.lifecycle.viewModelScope
import com.fsck.k9.activity.compose.picture.PictureStreams
import com.fsck.k9.activity.compose.picture.ui.PictureContract.Event
import com.fsck.k9.activity.compose.picture.ui.PictureContract.PreparedPicture
import com.fsck.k9.activity.compose.picture.ui.PictureContract.Result
import com.fsck.k9.activity.compose.picture.ui.PictureContract.SizeChoice
import com.fsck.k9.activity.compose.picture.ui.PictureContract.State
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.mail.message.composer.picture.PictureFile
import net.thunderbird.feature.mail.message.composer.picture.PictureProcessor
import net.thunderbird.feature.mail.message.composer.picture.PictureSize

/**
 * Prepares the pictures the user wants to put into the text.
 */
internal class PictureViewModel(
    private val pictureProcessor: PictureProcessor,
    private val pictureStreams: PictureStreams,
) : BaseViewModel<State, Event, Nothing>(initialState = State()), PictureContract.ViewModel {
    private val mutex = Mutex()

    /** The pictures to choose a size for. */
    private var pendingPictures = emptyList<PictureFile>()

    /** The position of the picture to resize, or `null` if [pendingPictures] are new. */
    private var replacedIndex: Int? = null

    override fun event(event: Event) {
        when (event) {
            is Event.OnPicturesChosen -> import(event)

            is Event.OnResizeClick -> askForSize(listOf(event.original), replacedIndex = event.index)

            is Event.OnSizeSelected -> updateState { state ->
                state.copy(sizeChoice = state.sizeChoice?.copy(selectedSize = event.size))
            }

            Event.OnSizeConfirmed -> confirmSize()

            Event.OnSizeDismissed -> dismissSize()

            is Event.OnResultsHandled -> updateState { state ->
                state.copy(results = state.results.drop(event.results.size).toImmutableList())
            }
        }
    }

    private fun import(event: Event.OnPicturesChosen) {
        viewModelScope.launch {
            val pictures = mutex.withLock {
                event.uris.mapNotNull { uri ->
                    pictureProcessor.import { pictureStreams.open(uri) }.also {
                        if (event.isTemporary) pictureStreams.delete(uri)
                    }
                }
            }
            if (pictures.size < event.uris.size) addResult(Result.Failure)
            when {
                pictures.isEmpty() -> Unit
                pictures.any { it.availableSizes.size > 1 } -> askForSize(pictures, replacedIndex = null)
                else -> addResult(Result.Insert(pictures.map { PreparedPicture(it, original = it) }))
            }
        }
    }

    private fun askForSize(pictures: List<PictureFile>, replacedIndex: Int?) {
        // Pictures can arrive while there already is a choice for other ones.
        val isAddition = replacedIndex == null && this.replacedIndex == null
        pendingPictures = if (isAddition) pendingPictures + pictures else pictures
        this.replacedIndex = replacedIndex

        val sizes = pendingPictures.flatMap { it.availableSizes }.distinct().sorted()
        val lastSize = pictureProcessor.lastSize
        updateState { state ->
            state.copy(
                sizeChoice = SizeChoice(
                    sizes = sizes.toImmutableList(),
                    selectedSize = lastSize.takeIf { it in sizes } ?: PictureSize.ORIGINAL,
                    originalWidth = pendingPictures.maxOf { it.width },
                ),
            )
        }
    }

    private fun confirmSize() {
        val size = state.value.sizeChoice?.selectedSize ?: return
        val pictures = pendingPictures
        val replacedIndex = replacedIndex
        pictureProcessor.lastSize = size
        clearChoice()

        viewModelScope.launch {
            val preparedPictures = mutex.withLock {
                pictures.mapNotNull { original ->
                    pictureProcessor.resize(original, size)?.let { PreparedPicture(it, original) }
                }
            }
            if (preparedPictures.size < pictures.size) addResult(Result.Failure)
            when {
                preparedPictures.isEmpty() -> Unit
                replacedIndex != null -> addResult(Result.Replace(replacedIndex, preparedPictures.single()))
                else -> addResult(Result.Insert(preparedPictures))
            }
        }
    }

    private fun dismissSize() {
        if (replacedIndex == null) pendingPictures.forEach { it.file.delete() }
        clearChoice()
    }

    private fun clearChoice() {
        pendingPictures = emptyList()
        replacedIndex = null
        updateState { it.copy(sizeChoice = null) }
    }

    private fun addResult(result: Result) {
        updateState { it.copy(results = (it.results + result).toImmutableList()) }
    }
}
