package de.balkantv.playlist

import de.balkantv.model.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3UParserTest {

    @Test
    fun parsesStandardBulgarianPlaylistEntriesWithMetadataAndVlcOpt() {
        val sample = "\uFEFF#EXTM3U\r\n" +
            "#EXTINF:-1 tvg-id=\"BNT1.bg@SD\" tvg-name=\"БНТ 1\" tvg-logo=\"https://i.imgur.com/7JU9b5j.png\" group-title=\"General\",БНТ 1 (1080p)\r\n" +
            "https://shift03.isp.bg/BNT1_HD/index.m3u8\r\n" +
            "#EXTINF:-1 tvg-id=\"78TV.bg@SD\" tvg-logo=\"https://example.com/78.png\" http-user-agent=\"Mozilla/5.0 (Windows NT 10.0, Win64)\" group-title=\"Entertainment\",7/8 TV\r\n" +
            "#EXTVLCOPT:http-user-agent=CustomUA/2.0\r\n" +
            "#EXTVLCOPT:http-referrer=https://example.bg/\r\n" +
            "http://213.91.179.28:8000/play/a0cn\r\n"

        val channels = M3UParser.parse(sample)

        assertEquals(2, channels.size)

        val bnt1 = channels[0]
        assertEquals("БНТ 1 (1080p)", bnt1.name)
        assertEquals("https://shift03.isp.bg/BNT1_HD/index.m3u8", bnt1.streamUrl)
        assertEquals("https://i.imgur.com/7JU9b5j.png", bnt1.logoUrl)
        assertEquals("General", bnt1.groupTitle)
        assertEquals("BNT1.bg@SD", bnt1.tvgId)
        assertEquals("БНТ 1", bnt1.tvgName)

        val sevenEight = channels[1]
        assertEquals("7/8 TV", sevenEight.name)
        assertEquals("CustomUA/2.0", sevenEight.userAgent)
        assertEquals("https://example.bg/", sevenEight.referrer)
        assertEquals("Entertainment", sevenEight.groupTitle)
    }

    @Test
    fun deduplicatesStreamUrlsAndSkipsMalformedEntries() {
        val sample = """
            #EXTM3U
            #EXTINF:-1 tvg-id="bTV.bg" group-title="Undefined",bTV
            http://85.11.189.178:8080/bTV/index.m3u8

            #EXTINF:-1 tvg-id="bTV.dup",bTV Duplicate
            http://85.11.189.178:8080/bTV/index.m3u8

            #EXTINF:-1,Malformed Entry
            not-a-valid-url

            #EXTINF:-1 tvg-logo="invalid-logo",Channel Without Logo
            https://example.com/live/stream.m3u8
        """.trimIndent()

        val channels = M3UParser.parse(sample)

        assertEquals(2, channels.size)
        assertEquals("bTV", channels[0].name)
        assertEquals(Channel.DEFAULT_GROUP, channels[0].groupTitle)
        assertEquals("Channel Without Logo", channels[1].name)
        assertNull(channels[1].logoUrl)
    }

    @Test
    fun handlesEmptyOrWhitespaceInput() {
        assertTrue(M3UParser.parse("").isEmpty())
        assertTrue(M3UParser.parse("   \r\n  #EXTM3U \n ").isEmpty())
    }

    @Test
    fun derivesBadgeTextCleanlyForMissingLogos() {
        val channel = Channel(
            id = "1",
            name = "BNT 1 (1080p) [Geo-blocked]",
            streamUrl = "https://example.com/bnt1.m3u8"
        )
        assertEquals("B1", channel.badgeText)

        val singleWord = Channel(
            id = "2",
            name = "bTV",
            streamUrl = "https://example.com/btv.m3u8"
        )
        assertEquals("BTV", singleWord.badgeText)
    }
}
