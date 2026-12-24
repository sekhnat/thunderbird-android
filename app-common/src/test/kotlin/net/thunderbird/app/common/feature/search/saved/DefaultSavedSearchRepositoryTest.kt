package net.thunderbird.app.common.feature.search.saved

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.doesNotContain
import assertk.assertions.extracting
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.preferences.TestStoragePersister
import net.thunderbird.core.preference.DefaultPreferenceChangeBroker
import net.thunderbird.core.preference.PreferenceScope
import net.thunderbird.core.preference.storage.DefaultStorageProvider
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.search.legacy.api.MessageSearchField
import net.thunderbird.feature.search.legacy.filter.DateFilter
import net.thunderbird.feature.search.legacy.filter.MessageFilter
import net.thunderbird.feature.search.legacy.saved.SavedSearch
import net.thunderbird.feature.search.legacy.saved.SavedSearchFolder

class DefaultSavedSearchRepositoryTest {
    private val logger = TestLogger()
    private val storageProvider = DefaultStorageProvider(TestStoragePersister(logger))
    private val broker = DefaultPreferenceChangeBroker()

    @Test
    fun `should keep all parts of a search after a restart`() = runTest {
        val savedSearch = SavedSearch(
            id = "1",
            name = "Invoices",
            query = "invoice \"2026\"",
            field = MessageSearchField.TEXT_IN_SUBJECT,
            folder = SavedSearchFolder(AccountIdFactory.create(), "INBOX/Bills & more"),
            filter = MessageFilter(
                isUnreadOnly = true,
                date = DateFilter.Range(LocalDate(2026, 1, 1), LocalDate(2026, 12, 31)),
            ),
        )

        createTestSubject().save(savedSearch)

        assertThat(createTestSubject().savedSearches.value).containsExactly(savedSearch)
    }

    @Test
    fun `should replace a search with the same name`() = runTest {
        val testSubject = createTestSubject()
        testSubject.save(SavedSearch("1", "Invoices", "invoice"))
        testSubject.save(SavedSearch("2", "Trips", "flight"))

        testSubject.save(SavedSearch("3", "invoices", "bill"))

        assertThat(testSubject.savedSearches.value).extracting { it.query }.containsExactly("bill", "flight")
    }

    @Test
    fun `should rename and delete a search`() = runTest {
        val testSubject = createTestSubject()
        testSubject.save(SavedSearch("1", "Invoices", "invoice"))
        testSubject.save(SavedSearch("2", "Trips", "flight"))

        testSubject.rename("2", "Travel")
        testSubject.delete("1")

        assertThat(testSubject.savedSearches.value).containsExactly(SavedSearch("2", "Travel", "flight"))
    }

    @Test
    fun `should use imported searches`() = runTest {
        val testSubject = createTestSubject()
        storageProvider.createStorageEditor()
            .putString("savedSearches", """[{"id":"1","name":"Trips","query":"flight","new":true}]""")
            .commit()

        broker.publish(PreferenceScope.ALL)

        assertThat(testSubject.savedSearches.value).containsExactly(SavedSearch("1", "Trips", "flight"))
    }

    @Test
    fun `should ignore an invalid value without revealing it`() {
        storageProvider.createStorageEditor().putString("savedSearches", "[{\"name\":\"private\"").commit()

        assertThat(createTestSubject().savedSearches.value).isEmpty()
        assertThat(logger.events.toString()).doesNotContain("private")
    }

    @Test
    fun `should not reveal the search as text`() {
        assertThat(SavedSearch("1", "private name", "private query").toString()).isEqualTo("SavedSearch(id=1)")
    }

    private fun createTestSubject() = DefaultSavedSearchRepository(
        storageProvider = storageProvider,
        preferenceChangeBroker = broker,
        logger = logger,
        ioDispatcher = Dispatchers.Unconfined,
    )
}
