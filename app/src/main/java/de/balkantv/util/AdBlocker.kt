package de.balkantv.util

import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.net.URI

/**
 * Lightweight, privacy-friendly host-based Ad Blocker for the NOVA WebView.
 * Blocks ad networks, pre-roll VAST/IMA scripts, and trackers while always
 * allowing official NOVA / CDN video player hosts.
 */
object AdBlocker {

    private val ALLOWED_DOMAINS = setOf(
        "nova.bg",
        "cdn.bg",
        "i.cdn.bg",
        "netinfo.bg"
    )

    private val BLOCKED_DOMAINS = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "googletagmanager.com",
        "google-analytics.com",
        "imasdk.googleapis.com",
        "pagead2.googlesyndication.com",
        "adservice.google.com",
        "adnxs.com",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "pubmatic.com",
        "rubiconproject.com",
        "gemius.pl",
        "adocean.pl",
        "adform.net",
        "facebook.net",
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "mgid.com",
        "revcontent.com",
        "openx.net",
        "casalemedia.com",
        "smartadserver.com",
        "adsrvr.org",
        "amazon-adsystem.com",
        "moatads.com",
        "teads.tv",
        "spotxchange.com",
        "springserve.com",
        "2mdn.net",
        "adsystem.com",
        "zedo.com",
        "bidswitch.net",
        "lijit.com",
        "sharethrough.com",
        "indexww.com",
        "rlcdn.com",
        "bluekai.com",
        "krxd.net",
        "quantcount.com"
    )

    private val BLOCKED_PATH_HINTS = listOf(
        "/pagead/",
        "/gampad/",
        "/ads/vast",
        "doubleclick",
        "prebid"
    )

    fun shouldBlock(url: String): Boolean {
        val host = extractHost(url) ?: return false

        // Always allow core official NOVA and CDN playback domains
        if (ALLOWED_DOMAINS.any { host == it || host.endsWith(".$it") }) {
            return false
        }

        if (BLOCKED_DOMAINS.any { host == it || host.endsWith(".$it") }) {
            return true
        }

        val lowerUrl = url.lowercase()
        return BLOCKED_PATH_HINTS.any { lowerUrl.contains(it) }
    }

    fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    internal fun extractHost(url: String): String? {
        return try {
            URI(url).host?.lowercase()
        } catch (_: Exception) {
            null
        }
    }
}
