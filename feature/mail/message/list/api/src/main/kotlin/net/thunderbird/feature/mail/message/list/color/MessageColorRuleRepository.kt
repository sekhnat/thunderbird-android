package net.thunderbird.feature.mail.message.list.color

import kotlinx.coroutines.flow.StateFlow

interface MessageColorRuleRepository {
    /** The rules in the order they are checked. */
    val rules: StateFlow<List<MessageColorRule>>

    /**
     * Replaces the rule with the same ID, or adds the rule at the end.
     */
    suspend fun save(rule: MessageColorRule)

    suspend fun delete(id: String)

    /**
     * Swaps the rule with the one before it. Does nothing if it is the first one.
     */
    suspend fun moveUp(id: String)
}
