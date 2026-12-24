package net.thunderbird.feature.mail.message.list.color

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.Test

class MessageColorRuleTest {

    @Test
    fun `should not match without a condition`() {
        assertThat(MessageColorRule(id = "1", sender = " ").matches(createMessage())).isFalse()
    }

    @Test
    fun `should find the sender in the name and the address`() {
        assertThat(MessageColorRule(id = "1", sender = "shop news").matches(createMessage())).isTrue()
        assertThat(MessageColorRule(id = "1", sender = "@SHOP.example ").matches(createMessage())).isTrue()
        assertThat(MessageColorRule(id = "1", sender = "ayesha").matches(createMessage())).isFalse()
    }

    @Test
    fun `should find all words of the subject in any order`() {
        assertThat(MessageColorRule(id = "1", subjectWords = "sale  final").matches(createMessage())).isTrue()
        assertThat(MessageColorRule(id = "1", subjectWords = "final offer").matches(createMessage())).isFalse()
    }

    @Test
    fun `should only match if all conditions are met`() {
        val testSubject = MessageColorRule(
            id = "1",
            sender = "shop",
            subjectWords = "sale",
            isUnreadOnly = true,
            importance = RuleImportance.HIGH,
        )

        assertThat(testSubject.matches(createMessage(importance = RuleImportance.HIGH))).isTrue()
        assertThat(testSubject.matches(createMessage(importance = RuleImportance.LOW))).isFalse()
        assertThat(testSubject.matches(createMessage(importance = null))).isFalse()
        assertThat(testSubject.matches(createMessage(isUnread = false, importance = RuleImportance.HIGH))).isFalse()
    }

    @Test
    fun `should use the color of the first rule that matches`() {
        val rules = listOf(
            MessageColorRule(id = "1", sender = "ayesha", color = RuleColor.RED),
            MessageColorRule(id = "2", sender = "shop", color = RuleColor.GREEN),
            MessageColorRule(id = "3", isUnreadOnly = true, color = RuleColor.BLUE),
        )

        assertThat(rules.findColor(createMessage())).isEqualTo(RuleColor.GREEN)
        assertThat(rules.take(1).findColor(createMessage())).isNull()
    }

    private fun createMessage(isUnread: Boolean = true, importance: RuleImportance? = null) = MessageColorRule.Message(
        senders = listOf("Shop News", "news@shop.example"),
        subject = "Final sale",
        isUnread = isUnread,
        importance = importance,
    )
}
