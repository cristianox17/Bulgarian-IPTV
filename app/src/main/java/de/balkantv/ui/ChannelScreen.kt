package de.balkantv.ui

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import de.balkantv.model.Channel
import de.balkantv.player.PlaybackStatus
import de.balkantv.player.PlayerUiState
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun ChannelScreen(
    section: AppSection,
    channels: List<Channel>,
    favoriteUrls: Set<String>,
    isLoadingPlaylist: Boolean,
    playlistError: String?,
    playerState: PlayerUiState,
    exoPlayer: ExoPlayer,
    isFullscreen: Boolean,
    onNavigate: (AppSection) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onTogglePlayPause: () -> Unit,
    onRetryPlayback: () -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onToggleFullscreen: () -> Unit,
    onRefreshPlaylist: () -> Unit
) {
    if (isFullscreen) {
        FullscreenPlayerView(
            exoPlayer = exoPlayer,
            playerState = playerState,
            onTogglePlayPause = onTogglePlayPause,
            onRetryPlayback = onRetryPlayback,
            onToggleFullscreen = onToggleFullscreen
        )
        return
    }

    // Deterministic Fire TV D-pad focus graph:
    // - Channel list RIGHT -> Player controls (Pause/Abspielen, Neu laden, Merken, Vollbild)
    // - Channel list LEFT or top UP -> Top navigation bar (LIVE TV, NOVA LIVE, FAVORITEN, EINSTELLUNGEN)
    // - Player controls LEFT (from first button) -> Back to the last focused channel item
    // - Player controls UP -> Top navigation bar
    val topNavRequester = remember { FocusRequester() }
    val playPauseRequester = remember { FocusRequester() }
    val reloadRequester = remember { FocusRequester() }
    val favoriteRequester = remember { FocusRequester() }
    val fullscreenRequester = remember { FocusRequester() }

    // Keep a stable FocusRequester for the channel list without mutating item modifiers on click
    var lastFocusedChannelRequester by remember { mutableStateOf<FocusRequester?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BalkanColors.Background)
    ) {
        TvTopNavBar(
            currentSection = section,
            onNavigate = onNavigate,
            navFocusRequester = topNavRequester
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // LEFT COLUMN: Scrollable channel list (~34% width)
            Column(
                modifier = Modifier
                    .weight(0.34f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(BalkanColors.SecondaryBackground)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (section == AppSection.FAVORITES) "FAVORITEN" else "SENDERLISTE",
                            color = BalkanColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "${channels.size} Sender · Rechts = Steuerung",
                            color = BalkanColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }

                    TvFocusableSurface(
                        onClick = onRefreshPlaylist,
                        modifier = Modifier.focusProperties {
                            up = topNavRequester
                            left = topNavRequester
                            right = playPauseRequester
                        },
                        accentFillWhenFocused = true,
                        cornerRadius = 8.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) { isFocused ->
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Senderliste aktualisieren",
                            tint = if (isFocused) BalkanColors.Background else BalkanColors.AccentGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                when {
                    isLoadingPlaylist && channels.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = BalkanColors.AccentGreen,
                                    strokeWidth = 3.dp
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Senderliste wird geladen …",
                                    color = BalkanColors.TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }

                    playlistError != null && channels.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = playlistError,
                                    color = BalkanColors.ErrorRed,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                                TvFocusableSurface(
                                    onClick = onRefreshPlaylist,
                                    accentFillWhenFocused = true,
                                    cornerRadius = 10.dp,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                                ) { isFocused ->
                                    Text(
                                        text = "Erneut laden",
                                        color = if (isFocused) BalkanColors.Background else BalkanColors.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    channels.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (section == AppSection.FAVORITES) {
                                    "Du hast noch keine Favoriten gespeichert.\nWähle einen Sender unter LIVE TV und markiere ihn als Favorit."
                                } else {
                                    "Keine Sender verfügbar."
                                },
                                color = BalkanColors.TextSecondary,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            itemsIndexed(channels, key = { _, ch -> ch.id }) { index, channel ->
                                val isSelected = playerState.currentChannel?.streamUrl == channel.streamUrl
                                val isFav = channel.streamUrl in favoriteUrls
                                val itemRequester = remember(channel.id) { FocusRequester() }

                                val itemFocusModifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(itemRequester)
                                    .focusProperties {
                                        right = playPauseRequester
                                        left = topNavRequester
                                        if (index == 0) {
                                            up = topNavRequester
                                        }
                                    }
                                    .onPreviewKeyEvent { keyEvent ->
                                        if (keyEvent.type == KeyEventType.KeyDown) {
                                            when (keyEvent.key) {
                                                Key.DirectionRight -> {
                                                    lastFocusedChannelRequester = itemRequester
                                                    try {
                                                        playPauseRequester.requestFocus()
                                                    } catch (_: Exception) {
                                                    }
                                                    true
                                                }

                                                Key.DirectionLeft -> {
                                                    lastFocusedChannelRequester = itemRequester
                                                    try {
                                                        topNavRequester.requestFocus()
                                                    } catch (_: Exception) {
                                                    }
                                                    true
                                                }

                                                else -> false
                                            }
                                        } else {
                                            false
                                        }
                                    }

                                TvFocusableSurface(
                                    onClick = {
                                        lastFocusedChannelRequester = itemRequester
                                        onSelectChannel(channel)
                                    },
                                    selected = isSelected,
                                    cornerRadius = 12.dp,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = itemFocusModifier
                                ) { isFocused ->
                                    if (isFocused) {
                                        lastFocusedChannelRequester = itemRequester
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            color = if (isSelected) BalkanColors.AccentGreen else BalkanColors.TextSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.width(24.dp)
                                        )
                                        ChannelLogoTile(channel = channel, size = 38.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = channel.name,
                                                color = BalkanColors.TextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = channel.groupTitle,
                                                color = BalkanColors.TextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isFav) {
                                            Icon(
                                                imageVector = Icons.Default.Favorite,
                                                contentDescription = "Favorit",
                                                tint = BalkanColors.AccentGreen,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // RIGHT COLUMN: Video player + playback controls (~66% width)
            Column(
                modifier = Modifier
                    .weight(0.66f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                ) {
                    VideoSurfaceArea(
                        exoPlayer = exoPlayer,
                        playerState = playerState,
                        onRetryPlayback = onRetryPlayback,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Player status & Fire TV D-pad control bar
                val currentChannel = playerState.currentChannel
                val isFavorite = currentChannel != null && currentChannel.streamUrl in favoriteUrls

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(BalkanColors.SecondaryBackground)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentChannel?.name ?: "Kein Sender ausgewählt",
                            color = BalkanColors.TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val dotColor = when (playerState.status) {
                                PlaybackStatus.PLAYING -> BalkanColors.AccentGreen
                                PlaybackStatus.ERROR -> BalkanColors.ErrorRed
                                else -> BalkanColors.TextSecondary
                            }
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = playerState.statusMessage,
                                color = BalkanColors.TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PlayerControlButton(
                            label = if (playerState.isPlaying) "Pause" else "Abspielen",
                            icon = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .focusRequester(playPauseRequester)
                                .focusProperties {
                                    lastFocusedChannelRequester?.let { left = it }
                                    right = reloadRequester
                                    up = topNavRequester
                                }
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionLeft) {
                                        lastFocusedChannelRequester?.let {
                                            try {
                                                it.requestFocus()
                                            } catch (_: Exception) {
                                            }
                                            true
                                        } ?: false
                                    } else {
                                        false
                                    }
                                }
                        )

                        PlayerControlButton(
                            label = "Neu laden",
                            icon = Icons.Default.Refresh,
                            onClick = onRetryPlayback,
                            modifier = Modifier
                                .focusRequester(reloadRequester)
                                .focusProperties {
                                    left = playPauseRequester
                                    right = if (currentChannel != null) favoriteRequester else fullscreenRequester
                                    up = topNavRequester
                                }
                        )

                        if (currentChannel != null) {
                            PlayerControlButton(
                                label = if (isFavorite) "Favorit" else "Merken",
                                icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                highlighted = isFavorite,
                                onClick = { onToggleFavorite(currentChannel) },
                                modifier = Modifier
                                    .focusRequester(favoriteRequester)
                                    .focusProperties {
                                        left = reloadRequester
                                        right = fullscreenRequester
                                        up = topNavRequester
                                    }
                            )
                        }

                        PlayerControlButton(
                            label = "Vollbild",
                            icon = Icons.Default.Fullscreen,
                            onClick = onToggleFullscreen,
                            modifier = Modifier
                                .focusRequester(fullscreenRequester)
                                .focusProperties {
                                    left = if (currentChannel != null) favoriteRequester else reloadRequester
                                    up = topNavRequester
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullscreenPlayerView(
    exoPlayer: ExoPlayer,
    playerState: PlayerUiState,
    onTogglePlayPause: () -> Unit,
    onRetryPlayback: () -> Unit,
    onToggleFullscreen: () -> Unit
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val containerRequester = remember { FocusRequester() }
    val exitFullscreenRequester = remember { FocusRequester() }
    val fsPlayPauseRequester = remember { FocusRequester() }

    // Request focus ONLY when visibility actually changes (never on interactionTick,
    // otherwise pressing Left to Pause would immediately snap focus back to Exit!)
    LaunchedEffect(controlsVisible) {
        if (controlsVisible) {
            delay(60L) // allow AnimatedVisibility to attach buttons to the focus tree
            try {
                exitFullscreenRequester.requestFocus()
            } catch (_: Exception) {
            }
        } else {
            try {
                containerRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    // Auto-hide fullscreen buttons after 2.5 seconds of inactivity (without touching focus)
    LaunchedEffect(controlsVisible, interactionTick) {
        if (controlsVisible) {
            delay(2_500L)
            controlsVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(containerRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    if (!controlsVisible && keyEvent.key != Key.Back) {
                        controlsVisible = true
                        interactionTick++
                        return@onPreviewKeyEvent true
                    }
                    if (controlsVisible && keyEvent.key != Key.Back) {
                        interactionTick++
                    }
                }
                false
            }
    ) {
        VideoSurfaceArea(
            exoPlayer = exoPlayer,
            playerState = playerState,
            onRetryPlayback = onRetryPlayback,
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvFocusableSurface(
                    onClick = {
                        interactionTick++
                        onTogglePlayPause()
                    },
                    modifier = Modifier
                        .focusRequester(fsPlayPauseRequester)
                        .focusProperties { right = exitFullscreenRequester }
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionRight) {
                                interactionTick++
                                try {
                                    exitFullscreenRequester.requestFocus()
                                } catch (_: Exception) {
                                }
                                true
                            } else {
                                false
                            }
                        },
                    accentFillWhenFocused = true,
                    cornerRadius = 10.dp,
                    normalColor = BalkanColors.SecondaryBackground.copy(alpha = 0.85f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) { isFocused ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = if (isFocused) BalkanColors.Background else BalkanColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (playerState.isPlaying) "Pause" else "Abspielen",
                            color = if (isFocused) BalkanColors.Background else BalkanColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TvFocusableSurface(
                    onClick = onToggleFullscreen,
                    modifier = Modifier
                        .focusRequester(exitFullscreenRequester)
                        .focusProperties { left = fsPlayPauseRequester }
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) {
                                interactionTick++
                                try {
                                    fsPlayPauseRequester.requestFocus()
                                } catch (_: Exception) {
                                }
                                true
                            } else {
                                false
                            }
                        },
                    accentFillWhenFocused = true,
                    cornerRadius = 10.dp,
                    normalColor = BalkanColors.SecondaryBackground.copy(alpha = 0.85f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) { isFocused ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.FullscreenExit,
                            contentDescription = null,
                            tint = if (isFocused) BalkanColors.Background else BalkanColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Vollbild beenden",
                            color = if (isFocused) BalkanColors.Background else BalkanColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoSurfaceArea(
    exoPlayer: ExoPlayer,
    playerState: PlayerUiState,
    onRetryPlayback: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    // Prevent Android PlayerView from stealing D-pad focus from Compose controls
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        when (playerState.status) {
            PlaybackStatus.IDLE -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BalkanColors.Background.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Wähle links einen bulgarischen Sender aus.",
                        color = BalkanColors.TextSecondary,
                        fontSize = 18.sp
                    )
                }
            }

            PlaybackStatus.CONNECTING,
            PlaybackStatus.BUFFERING -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BalkanColors.Background.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            color = BalkanColors.AccentGreen,
                            strokeWidth = 4.dp,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = playerState.statusMessage,
                            color = BalkanColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            PlaybackStatus.ERROR -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BalkanColors.Background.copy(alpha = 0.92f))
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = BalkanColors.ErrorRed,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = playerState.errorMessage ?: "Dieser Sender ist momentan nicht verfügbar.",
                            color = BalkanColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Öffentliche IPTV-Streams können zeitweise offline oder regional eingeschränkt sein.",
                            color = BalkanColors.TextSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        TvFocusableSurface(
                            onClick = onRetryPlayback,
                            accentFillWhenFocused = true,
                            cornerRadius = 10.dp,
                            normalColor = BalkanColors.Card,
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                        ) { isFocused ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = if (isFocused) BalkanColors.Background else BalkanColors.AccentGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Erneut versuchen",
                                    color = if (isFocused) BalkanColors.Background else BalkanColors.TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            PlaybackStatus.PLAYING,
            PlaybackStatus.PAUSED -> Unit
        }
    }
}

@Composable
private fun PlayerControlButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TvFocusableSurface(
        onClick = onClick,
        modifier = modifier,
        selected = highlighted,
        accentFillWhenFocused = true,
        cornerRadius = 10.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    ) { isFocused ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    isFocused -> BalkanColors.Background
                    highlighted -> BalkanColors.AccentGreen
                    else -> BalkanColors.TextPrimary
                },
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (isFocused) BalkanColors.Background else BalkanColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
