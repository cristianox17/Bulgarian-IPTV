package de.balkantv.playlist

import de.balkantv.model.Channel

/**
 * Dedicated, reusable M3U / M3U8 playlist parser.
 *
 * Handles UTF-8 (including optional BOM), CRLF/LF line endings, #EXTINF attributes
 * (tvg-id, tvg-name, tvg-logo, group-title, http-user-agent, http-referrer),
 * #EXTVLCOPT overrides, missing metadata, malformed entries, and duplicate stream URLs.
 */
object M3UParser {

    private val ATTRIBUTE_REGEX = Regex("""([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"""")

    fun parse(rawContent: String): List<Channel> {
        if (rawContent.isBlank()) return emptyList()

        val content = rawContent.removePrefix("\uFEFF")
        val lines = content.lineSequence()
        val channels = mutableListOf<Channel>()
        val seenUrls = LinkedHashSet<String>()

        var pendingMeta: PendingExtInf? = null
        var pendingUserAgent: String? = null
        var pendingReferrer: String? = null

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    continue
                }

                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    pendingMeta = parseExtInfLine(line)
                    pendingUserAgent = pendingMeta.userAgent
                    pendingReferrer = pendingMeta.referrer
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(":", "").trim()
                    when {
                        opt.startsWith("http-user-agent=", ignoreCase = true) -> {
                            pendingUserAgent = opt.substringAfter("=", "").trim().ifBlank { null }
                        }

                        opt.startsWith("http-referrer=", ignoreCase = true) -> {
                            pendingReferrer = opt.substringAfter("=", "").trim().ifBlank { null }
                        }
                    }
                }

                line.startsWith("#") -> {
                    // Other comment or unsupported directive; ignore safely.
                    continue
                }

                else -> {
                    if (!isValidStreamUrl(line)) {
                        // Malformed entry; reset pending metadata and continue.
                        pendingMeta = null
                        pendingUserAgent = null
                        pendingReferrer = null
                        continue
                    }

                    val normalizedUrl = line.trim()
                    if (!seenUrls.add(normalizedUrl)) {
                        // Duplicate stream URL; skip.
                        pendingMeta = null
                        pendingUserAgent = null
                        pendingReferrer = null
                        continue
                    }

                    val meta = pendingMeta
                    val resolvedName = listOfNotNull(
                        meta?.displayName?.takeIf { it.isNotBlank() },
                        meta?.tvgName?.takeIf { it.isNotBlank() },
                        meta?.tvgId?.takeIf { it.isNotBlank() }
                    ).firstOrNull() ?: deriveNameFromUrl(normalizedUrl)

                    val resolvedGroup = meta?.groupTitle
                        ?.trim()
                        ?.takeIf { it.isNotBlank() && !it.equals("Undefined", ignoreCase = true) }
                        ?: Channel.DEFAULT_GROUP

                    val resolvedLogo = meta?.tvgLogo
                        ?.trim()
                        ?.takeIf { isValidHttpUrl(it) }

                    val stableId = meta?.tvgId
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { "$it|$normalizedUrl" }
                        ?: normalizedUrl

                    channels.add(
                        Channel(
                            id = stableId,
                            name = resolvedName,
                            streamUrl = normalizedUrl,
                            logoUrl = resolvedLogo,
                            groupTitle = resolvedGroup,
                            tvgId = meta?.tvgId?.takeIf { it.isNotBlank() },
                            tvgName = meta?.tvgName?.takeIf { it.isNotBlank() },
                            userAgent = pendingUserAgent,
                            referrer = pendingReferrer
                        )
                    )

                    pendingMeta = null
                    pendingUserAgent = null
                    pendingReferrer = null
                }
            }
        }

        return channels
    }

    private fun parseExtInfLine(line: String): PendingExtInf {
        val body = line.substringAfter(":", "")
        val commaIndex = findSeparatorCommaIndex(body)

        val headerPart = if (commaIndex >= 0) body.substring(0, commaIndex) else body
        val displayName = if (commaIndex >= 0 && commaIndex + 1 < body.length) {
            body.substring(commaIndex + 1).trim()
        } else {
            ""
        }

        val attrs = HashMap<String, String>()
        for (match in ATTRIBUTE_REGEX.findAll(headerPart)) {
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues[2].trim()
            attrs[key] = value
        }

        return PendingExtInf(
            tvgId = attrs["tvg-id"],
            tvgName = attrs["tvg-name"],
            tvgLogo = attrs["tvg-logo"],
            groupTitle = attrs["group-title"],
            userAgent = attrs["http-user-agent"]?.ifBlank { null },
            referrer = attrs["http-referrer"]?.ifBlank { null },
            displayName = displayName
        )
    }

    /**
     * Finds the comma separating #EXTINF attributes from the channel title,
     * ignoring any commas inside double-quoted attribute values.
     */
    private fun findSeparatorCommaIndex(text: String): Int {
        var inQuotes = false
        for (i in text.indices) {
            when (text[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    private fun isValidStreamUrl(url: String): Boolean {
        val lower = url.lowercase()
        return (lower.startsWith("http://") || lower.startsWith("https://")) &&
            !url.any { it.isWhitespace() } &&
            url.length > 10
    }

    private fun isValidHttpUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    private fun deriveNameFromUrl(url: String): String {
        val withoutQuery = url.substringBefore("?").trimEnd('/')
        val lastSegment = withoutQuery.substringAfterLast('/')
            .substringBeforeLast('.')
            .trim()
        return lastSegment.ifBlank { "Unbekannter Sender" }
    }

    private data class PendingExtInf(
        val tvgId: String?,
        val tvgName: String?,
        val tvgLogo: String?,
        val groupTitle: String?,
        val userAgent: String?,
        val referrer: String?,
        val displayName: String
    )
}
