package de.balkantv.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockerTest {

    @Test
    fun blocksKnownAdAndTrackerDomains() {
        assertTrue(AdBlocker.shouldBlock("https://googleads.g.doubleclick.net/pagead/ads?client=ca-pub-123"))
        assertTrue(AdBlocker.shouldBlock("https://imasdk.googleapis.com/js/sdkloader/ima3.js"))
        assertTrue(AdBlocker.shouldBlock("https://www.googletagmanager.com/gtm.js?id=GTM-K7H88B"))
        assertTrue(AdBlocker.shouldBlock("https://hit.gemius.pl/xgemius.js"))
        assertTrue(AdBlocker.shouldBlock("https://cdn.taboola.com/libtrc/impl.js"))
    }

    @Test
    fun alwaysAllowsOfficialNovaAndCdnPlaybackHosts() {
        assertFalse(AdBlocker.shouldBlock("https://nova.bg/live"))
        assertFalse(AdBlocker.shouldBlock("https://i.cdn.bg/live/0OmMKJ4SgY"))
        assertFalse(AdBlocker.shouldBlock("https://edge1.cdn.bg/live/stream.m3u8"))
        assertFalse(AdBlocker.shouldBlock("https://assets.netinfo.bg/player.js"))
    }
}
