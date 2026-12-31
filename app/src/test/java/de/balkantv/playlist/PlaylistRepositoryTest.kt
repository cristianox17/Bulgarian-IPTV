package de.balkantv.playlist

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlaylistRepositoryTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun loadsCachesAndRefreshesPlaylistSuccessfully() = runTest {
        val m3uBody = """
            #EXTM3U
            #EXTINF:-1 tvg-id="BNT1.bg" group-title="General",BNT 1
            https://shift03.isp.bg/BNT1_HD/index.m3u8
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(m3uBody))
        server.enqueue(MockResponse().setResponseCode(200).setBody(m3uBody))

        val repo = PlaylistRepository(
            client = OkHttpClient(),
            playlistUrl = server.url("/bg.m3u").toString()
        )

        val first = repo.loadChannels(forceRefresh = false)
        assertTrue(first is PlaylistResult.Success)
        assertEquals(1, (first as PlaylistResult.Success).channels.size)
        assertEquals(1, server.requestCount)

        // Second call uses cache without hitting network
        val cached = repo.loadChannels(forceRefresh = false)
        assertTrue(cached is PlaylistResult.Success)
        assertEquals(1, server.requestCount)

        // Manual refresh bypasses cache
        val refreshed = repo.loadChannels(forceRefresh = true)
        assertTrue(refreshed is PlaylistResult.Success)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun returnsGermanErrorOnHttpFailure() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("Service Unavailable"))

        val repo = PlaylistRepository(
            client = OkHttpClient(),
            playlistUrl = server.url("/bg.m3u").toString()
        )

        val result = repo.loadChannels(forceRefresh = true)
        assertTrue(result is PlaylistResult.Error)
        val error = result as PlaylistResult.Error
        assertTrue(error.userMessage.contains("HTTP 503"))
    }

    @Test
    fun returnsGermanErrorOnEmptyPlaylist() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("#EXTM3U\n"))

        val repo = PlaylistRepository(
            client = OkHttpClient(),
            playlistUrl = server.url("/bg.m3u").toString()
        )

        val result = repo.loadChannels(forceRefresh = true)
        assertTrue(result is PlaylistResult.Error)
        assertTrue((result as PlaylistResult.Error).userMessage.contains("leer"))
    }
}
