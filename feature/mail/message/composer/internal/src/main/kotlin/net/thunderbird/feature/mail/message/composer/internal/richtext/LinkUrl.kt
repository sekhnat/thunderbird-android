package net.thunderbird.feature.mail.message.composer.internal.richtext

internal val SAFE_LINK_SCHEMES = arrayOf("http", "https", "mailto", "tel")

private val SCHEME_REGEX = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):.*")
private val HOST_AND_PORT_REGEX = Regex("^[^/@:]+:[0-9]+(/.*)?$")
private val EMAIL_ADDRESS_REGEX = Regex("^[^/@:\\s]+@[^/@:\\s]+$")
private val PLAIN_URL_REGEX = Regex("""\bhttps?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
private val TRAILING_PUNCTUATION = charArrayOf('.', ',', ';', ':', '!', '?', ')', '\'')

internal object LinkUrl {
    /**
     * Turns what the user entered into a link target, e.g. by adding a missing scheme.
     *
     * @return `null` if [input] can't be used as link target.
     */
    fun fromUserInput(input: String): String? {
        val url = input.trim()
        val completeUrl = when {
            EMAIL_ADDRESS_REGEX.matches(url) -> "mailto:$url"
            HOST_AND_PORT_REGEX.matches(url) || !SCHEME_REGEX.matches(url) -> "https://$url"
            else -> url
        }
        return completeUrl.takeIf { url.isNotEmpty() && url.none { it.isWhitespace() } && isSafe(it) }
    }

    fun isSafe(url: String): Boolean {
        val scheme = SCHEME_REGEX.find(url.trim())?.groupValues?.get(1)
        return scheme != null && scheme.lowercase() in SAFE_LINK_SCHEMES
    }

    /**
     * Finds web addresses in text, so they can be sent as links.
     */
    fun findIn(text: CharSequence): List<LinkRange> = PLAIN_URL_REGEX.findAll(text).map { match ->
        val url = match.value.trimEnd(*TRAILING_PUNCTUATION)
        LinkRange(TextRange(match.range.first, match.range.first + url.length), url)
    }.toList()
}
