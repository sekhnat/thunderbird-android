package com.fsck.k9.mail

private const val HEADER_IMPORTANCE = "Importance"
private const val HEADER_X_PRIORITY = "X-Priority"

/**
 * How important a message is according to its sender.
 *
 * @property databaseValue Do not change these values.
 */
enum class Importance(
    val databaseValue: Int,
    private val importanceHeader: String,
    private val priorityHeader: String,
) {
    LOW(databaseValue = -1, importanceHeader = "Low", priorityHeader = "5"),
    NORMAL(databaseValue = 0, importanceHeader = "Normal", priorityHeader = "3"),
    HIGH(databaseValue = 1, importanceHeader = "High", priorityHeader = "1"),
    ;

    /**
     * Adds the headers that are understood by most email clients.
     */
    fun addTo(message: Message) {
        if (this == NORMAL) return

        message.setHeader(HEADER_IMPORTANCE, importanceHeader)
        message.setHeader(HEADER_X_PRIORITY, priorityHeader)
    }

    companion object {
        /** Names of the headers used by [of]. */
        val HEADERS = listOf(HEADER_IMPORTANCE, HEADER_X_PRIORITY)

        @JvmStatic
        fun of(message: Message): Importance {
            return message.getFirstHeader(HEADER_IMPORTANCE)?.let { parseImportance(it) }
                ?: message.getFirstHeader(HEADER_X_PRIORITY)?.let { parsePriority(it) }
                ?: NORMAL
        }

        fun fromDatabaseValue(value: Int): Importance = entries.firstOrNull { it.databaseValue == value } ?: NORMAL

        private fun Message.getFirstHeader(name: String): String? = getHeader(name).firstOrNull()?.trim()

        private fun parseImportance(value: String): Importance? {
            return entries.firstOrNull { it.importanceHeader.equals(value, ignoreCase = true) }
        }

        /** The value is usually a number from 1 (highest) to 5 (lowest), sometimes followed by a description. */
        private fun parsePriority(value: String): Importance? = when (value.firstOrNull()) {
            '1', '2' -> HIGH
            '3' -> NORMAL
            '4', '5' -> LOW
            else -> null
        }
    }
}
