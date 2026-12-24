package net.thunderbird.feature.mail.message.list.color

import kotlinx.serialization.Serializable

/**
 * Colors the messages in a message list that match all the conditions that are set.
 *
 * @property sender Text that is part of the name or the address of the sender.
 * @property subjectWords Words that are all part of the subject.
 */
@Serializable
data class MessageColorRule(
    val id: String,
    val sender: String = "",
    val subjectWords: String = "",
    val isUnreadOnly: Boolean = false,
    val importance: RuleImportance? = null,
    val color: RuleColor = RuleColor.BLUE,
) {
    /**
     * Without a condition a rule would match every message.
     */
    val hasCondition: Boolean
        get() = sender.isNotBlank() || subjectWords.isNotBlank() || isUnreadOnly || importance != null

    fun matches(message: Message): Boolean {
        return hasCondition &&
            message.senders.anyContains(sender.trim()) &&
            subjectWords.split(' ').all { message.subject.contains(it, ignoreCase = true) } &&
            (!isUnreadOnly || message.isUnread) &&
            (importance == null || importance == message.importance)
    }

    private fun List<String>.anyContains(text: String): Boolean {
        return text.isEmpty() || any { it.contains(text, ignoreCase = true) }
    }

    /** What the user looks for is private, so it must not end up in logs. */
    override fun toString(): String = "MessageColorRule(id=$id, color=$color)"

    /**
     * The parts of a message the conditions refer to.
     *
     * @property senders The names and the addresses of the sender.
     */
    class Message(
        val senders: List<String>,
        val subject: String,
        val isUnread: Boolean,
        val importance: RuleImportance?,
    )
}

/**
 * Returns the color of the first rule that matches, or `null` if none does.
 */
fun List<MessageColorRule>.findColor(message: MessageColorRule.Message): RuleColor? {
    return firstOrNull { it.matches(message) }?.color
}

@Serializable
enum class RuleImportance {
    HIGH,
    LOW,
}

@Suppress("MagicNumber")
@Serializable
enum class RuleColor(val argb: Int) {
    RED(0xFFE53935.toInt()),
    ORANGE(0xFFFB8C00.toInt()),
    YELLOW(0xFFFDD835.toInt()),
    GREEN(0xFF43A047.toInt()),
    TEAL(0xFF00ACC1.toInt()),
    BLUE(0xFF1E88E5.toInt()),
    PURPLE(0xFF8E24AA.toInt()),
    PINK(0xFFD81B60.toInt()),
}
