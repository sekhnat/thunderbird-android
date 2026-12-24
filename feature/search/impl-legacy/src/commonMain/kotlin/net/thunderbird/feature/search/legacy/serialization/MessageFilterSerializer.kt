package net.thunderbird.feature.search.legacy.serialization

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import net.thunderbird.feature.search.legacy.filter.MessageFilter

/**
 * Converts a [MessageFilter] to text, e.g. to pass it to another screen.
 */
object MessageFilterSerializer {
    fun serialize(filter: MessageFilter): String = Json.encodeToString(MessageFilter.serializer(), filter)

    /**
     * Returns `null` if [text] isn't a filter.
     */
    fun deserialize(text: String): MessageFilter? = try {
        Json.decodeFromString(MessageFilter.serializer(), text)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
