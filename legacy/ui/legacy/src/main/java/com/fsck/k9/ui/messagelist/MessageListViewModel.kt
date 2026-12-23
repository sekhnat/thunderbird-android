package com.fsck.k9.ui.messagelist

import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.k9mail.legacy.message.controller.MessageReference
import java.util.LinkedList
import net.thunderbird.components.core.logging.Logger

private const val TAG = "LegacyMessageListViewModel"

private const val SEARCH_RESULTS_PAGE_SIZE = 200

class MessageListViewModel(
    private val messageListLiveDataFactory: MessageListLiveDataFactory,
    private val logger: Logger,
) : ViewModel() {
    private var currentMessageListLiveData: MessageListLiveData? = null
    private val messageListLiveData = MediatorLiveData<MessageListInfo>()

    /**
     * The number of search results to load, or `null` to load all of them.
     */
    var searchResultLimit: Int? = SEARCH_RESULTS_PAGE_SIZE
        private set

    val messageSortOverrides = LinkedList<Pair<MessageReference, MessageSortOverride>>()

    fun getMessageListLiveData(): LiveData<MessageListInfo> {
        return messageListLiveData
    }

    fun loadMessageList(config: MessageListConfig, forceUpdate: Boolean = false) {
        logger.debug(TAG) { "loadMessageList() called with: config = $config, forceUpdate = $forceUpdate" }
        if (!forceUpdate && currentMessageListLiveData?.config == config) return

        removeCurrentMessageListLiveData()

        val liveData = messageListLiveDataFactory.create(viewModelScope, config)
        currentMessageListLiveData = liveData

        messageListLiveData.addSource(liveData) { items ->
            messageListLiveData.value = items
        }
    }

    /**
     * Loads the next page of search results. Does nothing if there are no more, or if they are being loaded already.
     */
    fun loadMoreSearchResults() {
        val limit = searchResultLimit ?: return
        val liveData = currentMessageListLiveData
        if (liveData?.value?.hasMoreSearchResults == true) {
            searchResultLimit = limit + SEARCH_RESULTS_PAGE_SIZE
            loadMessageList(liveData.config.copy(limit = searchResultLimit))
        }
    }

    fun loadAllSearchResults() {
        val liveData = currentMessageListLiveData ?: return

        searchResultLimit = null
        loadMessageList(liveData.config.copy(limit = null))
    }

    private fun removeCurrentMessageListLiveData() {
        currentMessageListLiveData?.let {
            currentMessageListLiveData = null
            messageListLiveData.removeSource(it)
        }
    }
}
