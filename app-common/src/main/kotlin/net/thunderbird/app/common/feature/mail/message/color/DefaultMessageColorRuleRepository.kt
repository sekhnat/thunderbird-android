package net.thunderbird.app.common.feature.mail.message.color

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import net.thunderbird.app.common.core.preference.StoredList
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.preference.PreferenceChangeBroker
import net.thunderbird.core.preference.storage.StorageProvider
import net.thunderbird.feature.mail.message.list.color.MessageColorRule
import net.thunderbird.feature.mail.message.list.color.MessageColorRuleRepository

private const val KEY = "messageColorRules"

internal class DefaultMessageColorRuleRepository(
    storageProvider: StorageProvider,
    preferenceChangeBroker: PreferenceChangeBroker,
    logger: Logger,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MessageColorRuleRepository {
    private val storedList = StoredList(
        key = KEY,
        itemSerializer = MessageColorRule.serializer(),
        storageProvider = storageProvider,
        preferenceChangeBroker = preferenceChangeBroker,
        ioDispatcher = ioDispatcher,
        logger = logger,
    )

    override val rules: StateFlow<List<MessageColorRule>> = storedList.items

    override suspend fun save(rule: MessageColorRule) = storedList.update { rules ->
        if (rules.any { it.id == rule.id }) {
            rules.map { if (it.id == rule.id) rule else it }
        } else {
            rules + rule
        }
    }

    override suspend fun delete(id: String) = storedList.update { rules -> rules.filterNot { it.id == id } }

    override suspend fun moveUp(id: String) = storedList.update { rules ->
        val index = rules.indexOfFirst { it.id == id }
        if (index > 0) {
            rules.toMutableList().apply { add(index - 1, removeAt(index)) }
        } else {
            rules
        }
    }
}
