package de.balkantv.playlist

import de.balkantv.model.Channel
import de.balkantv.util.NetworkUtils
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed interface PlaylistResult {
    data class Success(
        val channels: List<Channel>,
        val fetchedAtMillis: Long
    ) : PlaylistResult

    data class Error(
        val userMessage: String,
        val technicalDetail: String? = null
    ) : PlaylistResult
}

/**
 * Fetches and caches the official IPTV-org Bulgarian playlist on a background dispatcher.
 */
class PlaylistRepository(
    private val client: OkHttpClient = NetworkUtils.httpClient,
    private val playlistUrl: String = NetworkUtils.BULGARIA_PLAYLIST_URL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    @Volatile
    private var cachedResult: PlaylistResult.Success? = null

    suspend fun loadChannels(forceRefresh: Boolean = false): PlaylistResult {
        if (!forceRefresh) {
            cachedResult?.let { return it }
        }

        return withContext(ioDispatcher) {
            try {
                val request = Request.Builder()
                    .url(playlistUrl)
                    .header("User-Agent", "BalkanTV/1.0 (Android TV)")
                    .header("Accept", "audio/x-mpegurl, application/vnd.apple.mpegurl, text/plain, */*")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext PlaylistResult.Error(
                            userMessage = "Senderliste konnte nicht geladen werden (HTTP ${response.code}).",
                            technicalDetail = "HTTP ${response.code} ${response.message}"
                        )
                    }

                    val body = response.body?.string().orEmpty()
                    val parsed = M3UParser.parse(body)
                    if (parsed.isEmpty()) {
                        return@withContext PlaylistResult.Error(
                            userMessage = "Die geladene Senderliste ist leer oder enthält keine gültigen Streams.",
                            technicalDetail = "Parsed 0 channels from $playlistUrl"
                        )
                    }

                    val success = PlaylistResult.Success(
                        channels = parsed,
                        fetchedAtMillis = System.currentTimeMillis()
                    )
                    cachedResult = success
                    success
                }
            } catch (e: SocketTimeoutException) {
                PlaylistResult.Error(
                    userMessage = "Zeitüberschreitung beim Laden der Senderliste. Bitte erneut versuchen.",
                    technicalDetail = e.message
                )
            } catch (e: UnknownHostException) {
                PlaylistResult.Error(
                    userMessage = "Keine Internetverbindung. Bitte Netzwerk prüfen.",
                    technicalDetail = e.message
                )
            } catch (e: IOException) {
                PlaylistResult.Error(
                    userMessage = "Netzwerkfehler beim Abrufen der Senderliste.",
                    technicalDetail = e.message
                )
            } catch (e: Exception) {
                PlaylistResult.Error(
                    userMessage = "Unerwarteter Fehler beim Laden der Senderliste.",
                    technicalDetail = e.message
                )
            }
        }
    }

    fun clearCache() {
        cachedResult = null
    }
}
