package net.thunderbird.library.outlook.pst

/**
 * The text of a message. If both are present, they contain the same text.
 */
data class PstBody(val text: String?, val html: String?)
