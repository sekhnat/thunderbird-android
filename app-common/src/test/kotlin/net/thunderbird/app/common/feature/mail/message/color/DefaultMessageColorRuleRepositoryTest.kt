package net.thunderbird.app.common.feature.mail.message.color

import assertk.assertThat
import assertk.assertions.containsExactly
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.preferences.TestStoragePersister
import net.thunderbird.core.preference.DefaultPreferenceChangeBroker
import net.thunderbird.core.preference.storage.DefaultStorageProvider
import net.thunderbird.feature.mail.message.list.color.MessageColorRule
import net.thunderbird.feature.mail.message.list.color.RuleColor
import net.thunderbird.feature.mail.message.list.color.RuleImportance

class DefaultMessageColorRuleRepositoryTest {
    private val storageProvider = DefaultStorageProvider(TestStoragePersister(TestLogger()))
    private val rule1 = MessageColorRule(id = "1", sender = "news@shop.example", color = RuleColor.RED)
    private val rule2 = MessageColorRule(id = "2", subjectWords = "invoice", importance = RuleImportance.HIGH)
    private val rule3 = MessageColorRule(id = "3", isUnreadOnly = true)

    @Test
    fun `should keep the rules in their order after a restart`() = runTest {
        createTestSubject().apply {
            save(rule1)
            save(rule2)
            save(rule3)
            moveUp(rule3.id)
        }

        assertThat(createTestSubject().rules.value).containsExactly(rule1, rule3, rule2)
    }

    @Test
    fun `should replace a rule without moving it`() = runTest {
        val testSubject = createTestSubject()
        testSubject.save(rule1)
        testSubject.save(rule2)

        testSubject.save(rule1.copy(color = RuleColor.GREEN))
        testSubject.moveUp(rule1.id)

        assertThat(testSubject.rules.value).containsExactly(rule1.copy(color = RuleColor.GREEN), rule2)
    }

    @Test
    fun `should delete a rule`() = runTest {
        val testSubject = createTestSubject()
        testSubject.save(rule1)
        testSubject.save(rule2)

        testSubject.delete(rule1.id)

        assertThat(testSubject.rules.value).containsExactly(rule2)
    }

    private fun createTestSubject() = DefaultMessageColorRuleRepository(
        storageProvider = storageProvider,
        preferenceChangeBroker = DefaultPreferenceChangeBroker(),
        logger = TestLogger(),
        ioDispatcher = Dispatchers.Unconfined,
    )
}
