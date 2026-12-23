package net.thunderbird.feature.search.index.internal.ui

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.search.index.SearchIndex
import net.thunderbird.feature.search.index.internal.DefaultSearchIndexManager
import net.thunderbird.feature.search.index.internal.FakeAccount
import net.thunderbird.feature.search.index.internal.FakeSearchIndexScheduler
import net.thunderbird.feature.search.index.internal.FakeSearchIndexSource
import net.thunderbird.feature.search.index.internal.ui.SearchIndexContract.Event
import net.thunderbird.feature.search.index.internal.ui.SearchIndexContract.State

@OptIn(ExperimentalCoroutinesApi::class)
class SearchIndexViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val manager = DefaultSearchIndexManager(
        source = FakeSearchIndexSource(AccountIdFactory.create() to FakeAccount(messageCount = 10)),
        scheduler = FakeSearchIndexScheduler(),
        logger = TestLogger(),
        ioDispatcher = testDispatcher,
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `should start and cancel to index all messages`() = runTest(testDispatcher) {
        val testSubject = SearchIndexViewModel(manager)
        val idleState = State(SearchIndex(messageCount = 10, missingCount = 0))
        assertThat(testSubject.state.value).isEqualTo(idleState)

        testSubject.event(Event.OnRebuildClick)
        assertThat(testSubject.state.value).isEqualTo(
            State(SearchIndex(10, missingCount = 0, SearchIndex.Progress(0, 10, isRunning = false))),
        )

        testSubject.event(Event.OnCancelClick)
        assertThat(testSubject.state.value).isEqualTo(idleState)
    }
}
