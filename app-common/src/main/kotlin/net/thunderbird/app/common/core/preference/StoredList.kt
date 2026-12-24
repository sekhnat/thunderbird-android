package net.thunderbird.app.common.core.preference

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.preference.PreferenceChangeBroker
import net.thunderbird.core.preference.PreferenceChangeSubscriber
import net.thunderbird.core.preference.PreferenceScope
import net.thunderbird.core.preference.storage.StorageProvider

private const val TAG = "StoredList"

/**
 * Keeps a list of items as one general setting, so it is part of the settings export.
 */
internal class StoredList<T>(
    private val key: String,
    itemSerializer: KSerializer<T>,
    private val storageProvider: StorageProvider,
    preferenceChangeBroker: PreferenceChangeBroker,
    private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(itemSerializer)
    private val mutex = Mutex()
    private val mutableItems = MutableStateFlow(load())

    private val subscriber = PreferenceChangeSubscriber { scope ->
        // Sent after the settings were imported
        if (scope == PreferenceScope.ALL) mutableItems.value = load()
    }

    val items: StateFlow<List<T>> = mutableItems.asStateFlow()

    init {
        preferenceChangeBroker.subscribe(subscriber)
    }

    suspend fun update(updater: (List<T>) -> List<T>) = withContext(ioDispatcher) {
        mutex.withLock {
            val newItems = updater(mutableItems.value)
            storageProvider.createStorageEditor()
                .putString(key, json.encodeToString(serializer, newItems))
                .commit()
            mutableItems.value = newItems
        }
    }

    private fun load(): List<T> {
        val text = storageProvider.storage.getStringOrNull(key)
        if (text.isNullOrEmpty()) return emptyList()

        return try {
            json.decodeFromString(serializer, text)
        } catch (_: SerializationException) {
            reportInvalidValue()
        } catch (_: IllegalArgumentException) {
            reportInvalidValue()
        }
    }

    /** The message of the exception contains parts of the value, which is private. */
    private fun reportInvalidValue(): List<T> {
        logger.warn(TAG) { "The value of $key can't be read" }
        return emptyList()
    }
}
