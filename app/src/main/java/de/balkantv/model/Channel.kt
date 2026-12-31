package de.balkantv.model

/**
 * Represents a single Bulgarian IPTV channel parsed from the IPTV-org M3U playlist.
 */
data class Channel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val groupTitle: String = DEFAULT_GROUP,
    val tvgId: String? = null,
    val tvgName: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null
) {
    /**
     * Clean 1-3 character badge text used when a channel logo is unavailable or fails to load.
     */
    val badgeText: String
        get() {
            val cleaned = name
                .replace(Regex("\\([^)]*\\)"), "")
                .replace(Regex("\\[[^]]*]"), "")
                .trim()
            val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
            return when {
                words.isEmpty() -> "TV"
                words.size == 1 -> words[0].take(3).uppercase()
                else -> words.take(3).joinToString("") { it.first().uppercase() }
            }
        }

    companion object {
        const val DEFAULT_GROUP = "Allgemein"
    }
}
