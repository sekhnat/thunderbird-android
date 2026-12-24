package net.thunderbird.feature.mail.message.list.internal.color.ui

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.thunderbird.feature.mail.message.list.color.MessageColorRule
import net.thunderbird.feature.mail.message.list.color.MessageColorRuleRepository
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.Effect
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.Event

@OptIn(ExperimentalCoroutinesApi::class)
class MessageColorRulesViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val repository = FakeMessageColorRuleRepository()
    private val rule = MessageColorRule(id = "1", sender = "news")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `should add a rule`() = runTest(testDispatcher) {
        val testSubject = MessageColorRulesViewModel(repository)

        testSubject.event(Event.OnAddClick)
        val newRule = checkNotNull(testSubject.state.value.editor).rule
        testSubject.event(Event.OnRuleChange(newRule.copy(subjectWords = "invoice")))
        testSubject.event(Event.OnSaveClick)

        assertThat(testSubject.state.value.editor).isNull()
        assertThat(testSubject.state.value.rules).containsExactly(newRule.copy(subjectWords = "invoice"))
    }

    @Test
    fun `should discard changes when going back`() = runTest(testDispatcher) {
        repository.save(rule)
        val testSubject = MessageColorRulesViewModel(repository)

        testSubject.event(Event.OnRuleClick(rule))
        testSubject.event(Event.OnRuleChange(rule.copy(sender = "other")))
        testSubject.event(Event.OnBackClick)

        assertThat(testSubject.state.value.editor).isNull()
        assertThat(testSubject.state.value.rules).containsExactly(rule)
        testSubject.effect.test {
            testSubject.event(Event.OnBackClick)
            assertThat(awaitItem()).isEqualTo(Effect.NavigateBack)
        }
    }

    @Test
    fun `should delete the edited rule`() = runTest(testDispatcher) {
        repository.save(rule)
        val testSubject = MessageColorRulesViewModel(repository)

        testSubject.event(Event.OnRuleClick(rule))
        testSubject.event(Event.OnDeleteClick)

        assertThat(testSubject.state.value.rules).isEmpty()
    }

    private class FakeMessageColorRuleRepository : MessageColorRuleRepository {
        override val rules = MutableStateFlow(emptyList<MessageColorRule>())

        override suspend fun save(rule: MessageColorRule) {
            rules.update { rules -> rules.filterNot { it.id == rule.id } + rule }
        }

        override suspend fun delete(id: String) {
            rules.update { rules -> rules.filterNot { it.id == id } }
        }

        override suspend fun moveUp(id: String) = error("Not used")
    }
}
