package net.thunderbird.feature.search.index.internal

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.search.index.SearchIndex

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSearchIndexManagerTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val scheduler = FakeSearchIndexScheduler()

    @Test
    fun `should index the messages of all accounts after an update`() = runTest(testDispatcher) {
        // Arrange
        val source = FakeSearchIndexSource(
            ACCOUNT_1 to FakeAccount(messageCount = 250, missingCount = 250),
            ACCOUNT_2 to FakeAccount(messageCount = 50, missingCount = 50),
        )
        val testSubject = createTestSubject(source)

        // Act
        testSubject.startIfNecessary()
        val result = testSubject.run()

        // Assert
        assertThat(scheduler.isScheduled).isTrue()
        assertThat(result).isTrue()
        assertThat(testSubject.observe().first()).isEqualTo(SearchIndex(messageCount = 300, missingCount = 0))
    }

    @Test
    fun `should not start if all messages are indexed`() = runTest(testDispatcher) {
        val testSubject = createTestSubject(FakeSearchIndexSource(ACCOUNT_1 to FakeAccount(messageCount = 10)))

        testSubject.startIfNecessary()

        assertThat(scheduler.isScheduled).isFalse()
    }

    @Test
    fun `should report the progress of all accounts together`() = runTest(testDispatcher) {
        // Arrange
        val source = FakeSearchIndexSource(
            ACCOUNT_1 to FakeAccount(messageCount = 150, missingCount = 150),
            ACCOUNT_2 to FakeAccount(messageCount = 50, missingCount = 50),
        )
        val testSubject = createTestSubject(source)
        val progress = mutableListOf<SearchIndex.Progress?>()
        source.onIndexMessages = { progress.add(testSubject.observe().first().progress) }

        // Act
        testSubject.run()

        // Assert
        assertThat(progress.filterNotNull().map { it.processedCount to it.percentage }.distinct())
            .containsExactly(0 to 0, 100 to 50, 150 to 75)
        assertThat(progress.filterNotNull().all { it.isRunning && it.totalCount == 200 }).isTrue()
        assertThat(testSubject.observe().first().progress).isNull()
    }

    @Test
    fun `should emit the progress while messages are being indexed`() = runTest(testDispatcher) {
        // Arrange
        val source = FakeSearchIndexSource(ACCOUNT_1 to FakeAccount(messageCount = 150, missingCount = 150))
        val testSubject = createTestSubject(source)

        testSubject.observe().test {
            assertThat(expectMostRecentItem().progress).isEqualTo(SearchIndex.Progress(0, 150, isRunning = false))

            // Act
            testSubject.run()

            // Assert
            assertThat(expectMostRecentItem()).isEqualTo(SearchIndex(messageCount = 150, missingCount = 0))
        }
    }

    @Test
    fun `rebuild() should index all messages again`() = runTest(testDispatcher) {
        // Arrange
        val source = FakeSearchIndexSource(ACCOUNT_1 to FakeAccount(messageCount = 10))
        val testSubject = createTestSubject(source)

        // Act
        testSubject.rebuild()

        // Assert
        assertThat(scheduler.isScheduled).isTrue()
        assertThat(testSubject.observe().first()).isEqualTo(
            SearchIndex(messageCount = 10, missingCount = 0, SearchIndex.Progress(0, 10, isRunning = false)),
        )
    }

    @Test
    fun `rebuild() should not start from the beginning while messages are being indexed`() = runTest(testDispatcher) {
        // Arrange
        val source = FakeSearchIndexSource(ACCOUNT_1 to FakeAccount(messageCount = 250))
        val testSubject = createTestSubject(source)
        testSubject.rebuild()
        var batches = 0
        source.onIndexMessages = {
            batches++
            if (batches == 2) testSubject.rebuild()
        }

        // Act
        testSubject.run()

        // Assert
        assertThat(batches).isEqualTo(4)
        assertThat(testSubject.observe().first().progress).isNull()
    }

    @Test
    fun `cancel() should stop after the current batch and not start again automatically`() = runTest(testDispatcher) {
        // Arrange
        val source = FakeSearchIndexSource(
            ACCOUNT_1 to FakeAccount(messageCount = 250, missingCount = 250),
            ACCOUNT_2 to FakeAccount(messageCount = 250, missingCount = 250),
        )
        val testSubject = createTestSubject(source)
        source.onIndexMessages = { testSubject.cancel() }

        // Act
        testSubject.run()
        testSubject.startIfNecessary()

        // Assert
        assertThat(scheduler.isScheduled).isFalse()
        assertThat(testSubject.observe().first()).isEqualTo(SearchIndex(messageCount = 500, missingCount = 400))
    }

    @Test
    fun `rebuild() should continue after it was canceled`() = runTest(testDispatcher) {
        // Arrange
        val source = FakeSearchIndexSource(ACCOUNT_1 to FakeAccount(messageCount = 50, missingCount = 50))
        val testSubject = createTestSubject(source)
        testSubject.cancel()

        // Act
        testSubject.rebuild()
        testSubject.run()

        // Assert
        assertThat(testSubject.observe().first()).isEqualTo(SearchIndex(messageCount = 50, missingCount = 0))
    }

    @Test
    fun `should continue after the app was closed`() = runTest(testDispatcher) {
        // Arrange
        val source = FakeSearchIndexSource(
            ACCOUNT_1 to FakeAccount(messageCount = 250, missingCount = 150, queueTotal = 250),
        )
        val testSubject = createTestSubject(source)

        // Act
        testSubject.startIfNecessary()

        // Assert
        assertThat(scheduler.isScheduled).isTrue()
        assertThat(testSubject.observe().first().progress).isNotNull().isEqualTo(
            SearchIndex.Progress(processedCount = 100, totalCount = 250, isRunning = false),
        )
    }

    @Test
    fun `should index the other accounts if one fails and try again later`() = runTest(testDispatcher) {
        // Arrange
        val source = FakeSearchIndexSource(
            ACCOUNT_1 to FakeAccount(messageCount = 10, missingCount = 10),
            ACCOUNT_2 to FakeAccount(messageCount = 20, missingCount = 20),
        )
        source.failingAccounts.add(ACCOUNT_1)
        val testSubject = createTestSubject(source)

        // Act
        val result = testSubject.run()

        // Assert
        assertThat(result).isFalse()
        assertThat(testSubject.observe().first()).isEqualTo(SearchIndex(messageCount = 20, missingCount = 0))
    }

    @Test
    fun `should forget about removed accounts`() = runTest(testDispatcher) {
        // Arrange
        val source = FakeSearchIndexSource(ACCOUNT_1 to FakeAccount(messageCount = 10, missingCount = 10))
        val testSubject = createTestSubject(source)
        testSubject.startIfNecessary()

        // Act
        source.removeAccount(ACCOUNT_1)

        // Assert
        assertThat(testSubject.observe().first()).isEqualTo(SearchIndex(messageCount = 0, missingCount = 0))
        assertThat(testSubject.run()).isTrue()
    }

    private fun createTestSubject(source: FakeSearchIndexSource) = DefaultSearchIndexManager(
        source = source,
        scheduler = scheduler,
        logger = TestLogger(),
        ioDispatcher = testDispatcher,
    )

    private companion object {
        val ACCOUNT_1 = AccountIdFactory.create()
        val ACCOUNT_2 = AccountIdFactory.create()
    }
}
