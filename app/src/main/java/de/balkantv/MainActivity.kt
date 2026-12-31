package de.balkantv

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import de.balkantv.data.FavoritesRepository
import de.balkantv.data.PlaybackSettings
import de.balkantv.model.Channel
import de.balkantv.player.IPTVPlayerManager
import de.balkantv.playlist.PlaylistRepository
import de.balkantv.playlist.PlaylistResult
import de.balkantv.ui.AppSection
import de.balkantv.ui.BalkanColors
import de.balkantv.ui.BalkanTvTheme
import de.balkantv.ui.ChannelScreen
import de.balkantv.ui.HomeScreen
import de.balkantv.ui.SettingsScreen
import de.balkantv.ui.TvFocusableSurface
import de.balkantv.util.AppUpdater
import de.balkantv.util.UpdateCheckResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val currentSection: AppSection = AppSection.HOME,
    val channels: List<Channel> = emptyList(),
    val isLoadingPlaylist: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val pendingUpdate: UpdateCheckResult.UpdateAvailable? = null,
    val updateDialogStatus: String? = null,
    val playlistError: String? = null,
    val lastUpdatedMillis: Long? = null,
    val isFullscreen: Boolean = false,
    val settingsStatusBanner: String? = null
)

/**
 * Main entry activity for Balkan TV on Android TV and Amazon Fire TV Stick 4K.
 */
class MainActivity : ComponentActivity() {

    private lateinit var playlistRepository: PlaylistRepository
    private lateinit var favoritesRepository: FavoritesRepository
    private lateinit var playerManager: IPTVPlayerManager

    private val _uiState = MutableStateFlow(MainUiState())
    private val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _favoriteUrls = MutableStateFlow<Set<String>>(emptySet())
    private val _playbackSettings = MutableStateFlow(PlaybackSettings())

    private var lastBackPressMillis: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        playlistRepository = PlaylistRepository()
        favoritesRepository = FavoritesRepository(applicationContext)
        playerManager = IPTVPlayerManager(applicationContext)

        observePersistence()
        setupBackNavigation()
        refreshPlaylist(forceRefresh = false)
        checkForStartupUpdate()

        setContent {
            BalkanTvTheme {
                val state by uiState.collectAsState()
                val favorites by _favoriteUrls.collectAsState()
                val playbackSettings by _playbackSettings.collectAsState()
                val playerState by playerManager.uiState.collectAsState()

                Box(modifier = Modifier.fillMaxSize()) {
                    when (state.currentSection) {
                        AppSection.HOME -> {
                            HomeScreen(
                                channels = state.channels,
                                favoriteUrls = favorites,
                                isLoadingPlaylist = state.isLoadingPlaylist,
                                playlistError = state.playlistError,
                                onNavigate = ::navigateTo,
                                onOpenNovaLive = ::openNovaLive,
                                onSelectChannel = { channel ->
                                    navigateTo(AppSection.LIVE_TV)
                                    playChannel(channel)
                                },
                                onRefreshPlaylist = { refreshPlaylist(forceRefresh = true) }
                            )
                        }

                        AppSection.LIVE_TV -> {
                            ChannelScreen(
                                section = AppSection.LIVE_TV,
                                channels = state.channels,
                                favoriteUrls = favorites,
                                isLoadingPlaylist = state.isLoadingPlaylist,
                                playlistError = state.playlistError,
                                playerState = playerState,
                                exoPlayer = playerManager.exoPlayer,
                                isFullscreen = state.isFullscreen,
                                onNavigate = ::navigateTo,
                                onSelectChannel = ::playChannel,
                                onTogglePlayPause = { playerManager.togglePlayPause() },
                                onRetryPlayback = { playerManager.retry() },
                                onToggleFavorite = ::toggleFavorite,
                                onToggleFullscreen = ::toggleFullscreen,
                                onRefreshPlaylist = { refreshPlaylist(forceRefresh = true) }
                            )
                        }

                        AppSection.FAVORITES -> {
                            val favoriteChannels = state.channels.filter { it.streamUrl in favorites }
                            ChannelScreen(
                                section = AppSection.FAVORITES,
                                channels = favoriteChannels,
                                favoriteUrls = favorites,
                                isLoadingPlaylist = state.isLoadingPlaylist,
                                playlistError = state.playlistError,
                                playerState = playerState,
                                exoPlayer = playerManager.exoPlayer,
                                isFullscreen = state.isFullscreen,
                                onNavigate = ::navigateTo,
                                onSelectChannel = ::playChannel,
                                onTogglePlayPause = { playerManager.togglePlayPause() },
                                onRetryPlayback = { playerManager.retry() },
                                onToggleFavorite = ::toggleFavorite,
                                onToggleFullscreen = ::toggleFullscreen,
                                onRefreshPlaylist = { refreshPlaylist(forceRefresh = true) }
                            )
                        }

                        AppSection.SETTINGS -> {
                            SettingsScreen(
                                channelCount = state.channels.size,
                                favoriteCount = favorites.size,
                                lastUpdatedMillis = state.lastUpdatedMillis,
                                isLoadingPlaylist = state.isLoadingPlaylist,
                                isCheckingUpdate = state.isCheckingUpdate,
                                statusBanner = state.settingsStatusBanner,
                                playbackSettings = playbackSettings,
                                onNavigate = ::navigateTo,
                                onRefreshPlaylist = { refreshPlaylist(forceRefresh = true, showBanner = true) },
                                onClearFavorites = ::clearFavorites,
                                onCheckForUpdate = ::checkAndInstallUpdate,
                                onToggleAutoPlayLast = { enabled ->
                                    lifecycleScope.launch {
                                        favoritesRepository.setAutoPlayLastChannel(enabled)
                                    }
                                },
                                onToggleAutoRetry = { enabled ->
                                    lifecycleScope.launch {
                                        favoritesRepository.setAutoRetryOnError(enabled)
                                    }
                                },
                                onToggleUpscaler = { enabled ->
                                    lifecycleScope.launch {
                                        favoritesRepository.setUpscalerEnabled(enabled)
                                        _uiState.update {
                                            it.copy(
                                                settingsStatusBanner = if (enabled) {
                                                    "CAS-Upscaling aktiviert (gilt ab dem nächsten Senderstart)."
                                                } else {
                                                    "CAS-Upscaling deaktiviert."
                                                }
                                            )
                                        }
                                    }
                                }
                            )
                        }

                        AppSection.NOVA_LIVE -> {
                            HomeScreen(
                                channels = state.channels,
                                favoriteUrls = favorites,
                                isLoadingPlaylist = state.isLoadingPlaylist,
                                playlistError = state.playlistError,
                                onNavigate = ::navigateTo,
                                onOpenNovaLive = ::openNovaLive,
                                onSelectChannel = { channel ->
                                    navigateTo(AppSection.LIVE_TV)
                                    playChannel(channel)
                                },
                                onRefreshPlaylist = { refreshPlaylist(forceRefresh = true) }
                            )
                        }
                    }

                    state.pendingUpdate?.let { availableUpdate ->
                        UpdatePromptOverlay(
                            update = availableUpdate,
                            statusText = state.updateDialogStatus,
                            isDownloading = state.isCheckingUpdate,
                            onConfirmUpdate = { installUpdateFromDialog(availableUpdate) },
                            onDismiss = {
                                _uiState.update {
                                    it.copy(
                                        pendingUpdate = null,
                                        updateDialogStatus = null
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun observePersistence() {
        lifecycleScope.launch {
            favoritesRepository.favoriteUrls.collect { urls ->
                _favoriteUrls.value = urls
            }
        }
        lifecycleScope.launch {
            favoritesRepository.playbackSettings.collect { settings ->
                _playbackSettings.value = settings
                playerManager.setAutoRetryEnabled(settings.autoRetryOnError)
                playerManager.setUpscalerEnabled(settings.upscalerEnabled)
            }
        }
    }

    private fun checkForStartupUpdate() {
        lifecycleScope.launch {
            when (val check = AppUpdater.checkForUpdate()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            pendingUpdate = check,
                            updateDialogStatus = null
                        )
                    }
                }

                is UpdateCheckResult.UpToDate,
                is UpdateCheckResult.Error -> Unit
            }
        }
    }

    private fun installUpdateFromDialog(update: UpdateCheckResult.UpdateAvailable) {
        if (_uiState.value.isCheckingUpdate) return
        lifecycleScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    updateDialogStatus = "Update v${update.latestVersion} wird heruntergeladen …"
                )
            }
            val result = AppUpdater.downloadAndInstall(
                context = this@MainActivity,
                apkUrl = update.apkDownloadUrl,
                onProgress = { pct ->
                    _uiState.update {
                        it.copy(updateDialogStatus = "Update v${update.latestVersion} wird heruntergeladen ($pct %) …")
                    }
                }
            )
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isCheckingUpdate = false,
                        updateDialogStatus = "Download fertig – bitte Installation bestätigen."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCheckingUpdate = false,
                        updateDialogStatus = err.message ?: "Update konnte nicht installiert werden."
                    )
                }
            }
        }
    }

    private fun navigateTo(section: AppSection) {
        if (section == AppSection.NOVA_LIVE) {
            openNovaLive()
            return
        }

        val previousSection = _uiState.value.currentSection
        if (previousSection == AppSection.LIVE_TV || previousSection == AppSection.FAVORITES) {
            if (section == AppSection.HOME || section == AppSection.SETTINGS) {
                playerManager.pause()
            }
        }

        _uiState.update {
            it.copy(
                currentSection = section,
                isFullscreen = false,
                settingsStatusBanner = if (section == AppSection.SETTINGS) it.settingsStatusBanner else null
            )
        }

        if (section == AppSection.LIVE_TV && playerManager.uiState.value.currentChannel == null) {
            autoStartInitialChannelIfEnabled()
        }
    }

    private fun autoStartInitialChannelIfEnabled() {
        val settings = _playbackSettings.value
        val channels = _uiState.value.channels
        if (!settings.autoPlayLastChannel || channels.isEmpty()) return

        val lastUrl = settings.lastChannelUrl
        val target = channels.firstOrNull { it.streamUrl == lastUrl } ?: channels.first()
        playChannel(target)
    }

    private fun openNovaLive() {
        playerManager.pause()
        startActivity(Intent(this, NovaActivity::class.java))
    }

    private fun playChannel(channel: Channel) {
        playerManager.playChannel(channel)
        lifecycleScope.launch {
            favoritesRepository.setLastChannelUrl(channel.streamUrl)
        }
    }

    private fun toggleFavorite(channel: Channel) {
        lifecycleScope.launch {
            favoritesRepository.toggleFavorite(channel.streamUrl)
        }
    }

    private fun clearFavorites() {
        lifecycleScope.launch {
            favoritesRepository.clearFavorites()
            _uiState.update { it.copy(settingsStatusBanner = "Alle Favoriten wurden gelöscht.") }
        }
    }

    private fun checkAndInstallUpdate() {
        if (_uiState.value.isCheckingUpdate) return
        lifecycleScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    settingsStatusBanner = "Suche nach neuer Version auf GitHub …"
                )
            }
            when (val check = AppUpdater.checkForUpdate()) {
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            settingsStatusBanner = "Du nutzt bereits die neueste Version (v${check.currentVersion})."
                        )
                    }
                }

                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            settingsStatusBanner = check.message
                        )
                    }
                }

                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            pendingUpdate = check,
                            updateDialogStatus = null,
                            settingsStatusBanner = "Neue Version v${check.latestVersion} verfügbar!"
                        )
                    }
                }
            }
        }
    }

    private fun toggleFullscreen() {
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
    }

    private fun refreshPlaylist(forceRefresh: Boolean, showBanner: Boolean = false) {
        lifecycleScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingPlaylist = true,
                    playlistError = null,
                    settingsStatusBanner = if (showBanner) "Senderliste wird aktualisiert …" else it.settingsStatusBanner
                )
            }

            when (val result = playlistRepository.loadChannels(forceRefresh = forceRefresh)) {
                is PlaylistResult.Success -> {
                    _uiState.update {
                        it.copy(
                            channels = result.channels,
                            isLoadingPlaylist = false,
                            playlistError = null,
                            lastUpdatedMillis = result.fetchedAtMillis,
                            settingsStatusBanner = if (showBanner) {
                                "Senderliste aktualisiert: ${result.channels.size} Sender geladen."
                            } else {
                                it.settingsStatusBanner
                            }
                        )
                    }
                }

                is PlaylistResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingPlaylist = false,
                            playlistError = result.userMessage,
                            settingsStatusBanner = if (showBanner) result.userMessage else it.settingsStatusBanner
                        )
                    }
                }
            }
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val state = _uiState.value
                when {
                    state.pendingUpdate != null && !state.isCheckingUpdate -> {
                        _uiState.update {
                            it.copy(pendingUpdate = null, updateDialogStatus = null)
                        }
                    }

                    state.isFullscreen -> {
                        _uiState.update { it.copy(isFullscreen = false) }
                    }

                    state.currentSection != AppSection.HOME -> {
                        playerManager.pause()
                        _uiState.update {
                            it.copy(
                                currentSection = AppSection.HOME,
                                isFullscreen = false
                            )
                        }
                    }

                    else -> {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressMillis < 2_000L) {
                            finish()
                        } else {
                            lastBackPressMillis = now
                            Toast.makeText(
                                this@MainActivity,
                                "Zum Beenden erneut Zurück drücken",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
        })
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val section = _uiState.value.currentSection
        if (section == AppSection.LIVE_TV || section == AppSection.FAVORITES) {
            when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    playerManager.togglePlayPause()
                    return true
                }

                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    playerManager.pause()
                    return true
                }

                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    if (!playerManager.uiState.value.isPlaying) {
                        playerManager.togglePlayPause()
                    }
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onPause() {
        super.onPause()
        playerManager.pause()
    }

    override fun onDestroy() {
        playerManager.release()
        super.onDestroy()
    }
}

@Composable
private fun UpdatePromptOverlay(
    update: UpdateCheckResult.UpdateAvailable,
    statusText: String?,
    isDownloading: Boolean,
    onConfirmUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    val confirmRequester = remember { FocusRequester() }
    val laterRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        try {
            confirmRequester.requestFocus()
        } catch (_: Exception) {
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.65f)
                .clip(RoundedCornerShape(18.dp))
                .background(BalkanColors.SecondaryBackground)
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "UPDATE VERFÜGBAR",
                color = BalkanColors.AccentGreen,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
            Text(
                text = "Balkan TV v${update.latestVersion} installieren?",
                color = BalkanColors.TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Installierte Version: v${BuildConfig.VERSION_NAME}. Die App wird direkt aktualisiert – deine Favoriten und Einstellungen bleiben erhalten.",
                color = BalkanColors.TextSecondary,
                fontSize = 15.sp
            )

            if (!statusText.isNullOrBlank()) {
                Text(
                    text = statusText,
                    color = BalkanColors.AccentGreen,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BalkanColors.AccentGreenDark)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TvFocusableSurface(
                    onClick = { if (!isDownloading) onConfirmUpdate() },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(confirmRequester)
                        .focusProperties { right = laterRequester },
                    accentFillWhenFocused = true,
                    cornerRadius = 12.dp,
                    normalColor = BalkanColors.AccentGreenDark,
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 18.dp)
                ) { isFocused ->
                    Text(
                        text = if (isDownloading) "Lädt herunter …" else "Jetzt aktualisieren",
                        color = if (isFocused) BalkanColors.Background else BalkanColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                TvFocusableSurface(
                    onClick = { if (!isDownloading) onDismiss() },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(laterRequester)
                        .focusProperties { left = confirmRequester },
                    accentFillWhenFocused = true,
                    cornerRadius = 12.dp,
                    normalColor = BalkanColors.Card,
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 18.dp)
                ) { isFocused ->
                    Text(
                        text = "Später",
                        color = if (isFocused) BalkanColors.Background else BalkanColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }
    }
}
