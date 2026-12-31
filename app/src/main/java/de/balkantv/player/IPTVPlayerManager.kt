package de.balkantv.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import de.balkantv.model.Channel
import de.balkantv.util.NetworkUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PlaybackStatus {
    IDLE,
    CONNECTING,
    BUFFERING,
    PLAYING,
    PAUSED,
    ERROR
}

data class PlayerUiState(
    val currentChannel: Channel? = null,
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val statusMessage: String = "Wähle einen Sender aus der Liste.",
    val errorMessage: String? = null,
    val isPlaying: Boolean = false,
    val autoRetrying: Boolean = false
)

/**
 * Manages AndroidX Media3 ExoPlayer lifecycle, FFmpeg software audio decoding
 * (for MP2 / AC-3 / E-AC-3 Bulgarian DVB-IPTV streams), per-channel HTTP headers,
 * live-window recovery, buffering, and German error reporting.
 */
@OptIn(UnstableApi::class)
class IPTVPlayerManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRetryRunnable: Runnable? = null

    private var autoRetryEnabled: Boolean = true
    private var autoRetryAttempts: Int = 0
    private val maxAutoRetries = 2

    private val renderersFactory = DefaultRenderersFactory(appContext)
        .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        .setEnableDecoderFallback(true)

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            15_000, // minBufferMs
            60_000, // maxBufferMs
            2_000,  // bufferForPlaybackMs
            4_000   // bufferForPlaybackAfterRebufferMs
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext, renderersFactory)
        .setLoadControl(loadControl)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_IDLE -> {
                    _uiState.update { state ->
                        if (state.status == PlaybackStatus.ERROR) state
                        else state.copy(
                            status = PlaybackStatus.IDLE,
                            statusMessage = "Bereit für die Wiedergabe.",
                            isPlaying = false
                        )
                    }
                }

                Player.STATE_BUFFERING -> {
                    _uiState.update { state ->
                        state.copy(
                            status = if (state.status == PlaybackStatus.CONNECTING) {
                                PlaybackStatus.CONNECTING
                            } else {
                                PlaybackStatus.BUFFERING
                            },
                            statusMessage = if (state.status == PlaybackStatus.CONNECTING) {
                                "Verbindung wird hergestellt …"
                            } else {
                                "Stream wird gepuffert …"
                            },
                            errorMessage = null
                        )
                    }
                }

                Player.STATE_READY -> {
                    autoRetryAttempts = 0
                    val playing = exoPlayer.playWhenReady
                    _uiState.update { state ->
                        state.copy(
                            status = if (playing) PlaybackStatus.PLAYING else PlaybackStatus.PAUSED,
                            statusMessage = if (playing) "Live" else "Wiedergabe pausiert",
                            errorMessage = null,
                            isPlaying = playing,
                            autoRetrying = false
                        )
                    }
                }

                Player.STATE_ENDED -> {
                    val currentChannel = _uiState.value.currentChannel
                    if (autoRetryEnabled && autoRetryAttempts < maxAutoRetries && currentChannel != null) {
                        autoRetryAttempts++
                        _uiState.update { state ->
                            state.copy(
                                status = PlaybackStatus.CONNECTING,
                                statusMessage = "Stream wird neu verbunden ($autoRetryAttempts/$maxAutoRetries) …",
                                errorMessage = null,
                                isPlaying = false,
                                autoRetrying = true
                            )
                        }
                        scheduleRetry(currentChannel, delayMs = 2_000L * autoRetryAttempts)
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                status = PlaybackStatus.ERROR,
                                statusMessage = "Stream beendet",
                                errorMessage = "Dieser Sender ist momentan nicht verfügbar.",
                                isPlaying = false,
                                autoRetrying = false
                            )
                        }
                    }
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { state ->
                if (state.status == PlaybackStatus.ERROR || state.status == PlaybackStatus.IDLE) {
                    state.copy(isPlaying = false)
                } else {
                    state.copy(
                        isPlaying = isPlaying,
                        status = if (isPlaying) PlaybackStatus.PLAYING else if (exoPlayer.playbackState == Player.STATE_READY) PlaybackStatus.PAUSED else state.status,
                        statusMessage = if (isPlaying) "Live" else if (exoPlayer.playbackState == Player.STATE_READY) "Wiedergabe pausiert" else state.statusMessage
                    )
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // Standard Media3 live-stream recovery when stream falls behind live window
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                exoPlayer.seekToDefaultPosition()
                exoPlayer.prepare()
                return
            }

            val currentChannel = _uiState.value.currentChannel
            if (autoRetryEnabled && autoRetryAttempts < maxAutoRetries && currentChannel != null) {
                autoRetryAttempts++
                _uiState.update { state ->
                    state.copy(
                        status = PlaybackStatus.CONNECTING,
                        statusMessage = "Verbindung wird erneut hergestellt ($autoRetryAttempts/$maxAutoRetries) …",
                        errorMessage = null,
                        isPlaying = false,
                        autoRetrying = true
                    )
                }
                scheduleRetry(currentChannel, delayMs = 2_000L * autoRetryAttempts)
                return
            }

            _uiState.update { state ->
                state.copy(
                    status = PlaybackStatus.ERROR,
                    statusMessage = "Wiedergabefehler",
                    errorMessage = mapErrorToGermanMessage(error),
                    isPlaying = false,
                    autoRetrying = false
                )
            }
        }
    }

    private var upscalerEnabled: Boolean = true

    init {
        exoPlayer.addListener(playerListener)
        applyVideoEffects()
    }

    fun setAutoRetryEnabled(enabled: Boolean) {
        autoRetryEnabled = enabled
    }

    fun setUpscalerEnabled(enabled: Boolean) {
        if (upscalerEnabled == enabled) return
        upscalerEnabled = enabled
        applyVideoEffects()
    }

    private fun applyVideoEffects() {
        try {
            val effects = if (upscalerEnabled) {
                listOf(CasSharpenEffect(sharpness = 0.45f))
            } else {
                emptyList()
            }
            exoPlayer.setVideoEffects(effects)
        } catch (_: Exception) {
            // Gracefully fall back to default hardware scaling if GL effect is unsupported
        }
    }

    fun playChannel(channel: Channel) {
        cancelPendingRetry()
        autoRetryAttempts = 0
        startPlayback(channel)
    }

    fun retry() {
        val channel = _uiState.value.currentChannel ?: return
        cancelPendingRetry()
        autoRetryAttempts = maxAutoRetries
        startPlayback(channel)
    }

    private fun startPlayback(channel: Channel) {
        _uiState.update {
            it.copy(
                currentChannel = channel,
                status = PlaybackStatus.CONNECTING,
                statusMessage = "Verbindung wird hergestellt …",
                errorMessage = null,
                isPlaying = false,
                autoRetrying = false
            )
        }

        try {
            val dataSourceFactory = OkHttpDataSource.Factory(NetworkUtils.httpClient)
                .setUserAgent(channel.userAgent ?: NetworkUtils.DEFAULT_USER_AGENT)

            if (!channel.referrer.isNullOrBlank()) {
                dataSourceFactory.setDefaultRequestProperties(
                    mapOf("Referer" to channel.referrer)
                )
            }

            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))

            val mediaItemBuilder = MediaItem.Builder()
                .setUri(Uri.parse(channel.streamUrl))
                .setLiveConfiguration(
                    MediaItem.LiveConfiguration.Builder()
                        .setMaxPlaybackSpeed(1.02f)
                        .build()
                )

            val lowerUrl = channel.streamUrl.substringBefore("?").lowercase()
            when {
                lowerUrl.endsWith(".m3u8") -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                lowerUrl.endsWith(".mpd") -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
            }

            val mediaSource = mediaSourceFactory.createMediaSource(mediaItemBuilder.build())
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            exoPlayer.setMediaSource(mediaSource)
            exoPlayer.playWhenReady = true
            exoPlayer.prepare()
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    status = PlaybackStatus.ERROR,
                    statusMessage = "Wiedergabefehler",
                    errorMessage = "Stream konnte nicht geladen werden.",
                    isPlaying = false,
                    autoRetrying = false
                )
            }
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        if (state.status == PlaybackStatus.ERROR) {
            retry()
            return
        }
        if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
            exoPlayer.playWhenReady = false
        } else {
            if (exoPlayer.playbackState == Player.STATE_IDLE && state.currentChannel != null) {
                startPlayback(state.currentChannel)
            } else {
                exoPlayer.playWhenReady = true
            }
        }
    }

    fun pause() {
        if (exoPlayer.playWhenReady) {
            exoPlayer.playWhenReady = false
        }
    }

    fun stop() {
        cancelPendingRetry()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _uiState.update {
            it.copy(
                status = PlaybackStatus.IDLE,
                statusMessage = "Wähle einen Sender aus der Liste.",
                errorMessage = null,
                isPlaying = false,
                autoRetrying = false
            )
        }
    }

    fun release() {
        cancelPendingRetry()
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
    }

    private fun scheduleRetry(channel: Channel, delayMs: Long) {
        cancelPendingRetry()
        val runnable = Runnable { startPlayback(channel) }
        pendingRetryRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelPendingRetry() {
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRetryRunnable = null
    }

    private fun mapErrorToGermanMessage(error: PlaybackException): String {
        val cause = error.cause
        if (cause is HttpDataSource.InvalidResponseCodeException) {
            return when (cause.responseCode) {
                403, 451 -> "Dieser Sender ist momentan nicht verfügbar (Zugriff eingeschränkt oder Geo-Sperre)."
                404, 410 -> "Dieser Sender ist momentan nicht verfügbar."
                in 500..599 -> "Der Server dieses Senders ist derzeit nicht erreichbar."
                else -> "Stream konnte nicht geladen werden (HTTP ${cause.responseCode})."
            }
        }

        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Stream konnte nicht geladen werden. Zeitüberschreitung oder keine Verbindung."

            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "Dieser Sender ist momentan nicht verfügbar."

            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED ->
                "Dieser Stream wird vom Player leider nicht unterstützt."

            else -> "Stream konnte nicht geladen werden."
        }
    }
}
