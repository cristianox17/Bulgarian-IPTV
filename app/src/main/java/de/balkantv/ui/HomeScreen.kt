package de.balkantv.ui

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.balkantv.model.Channel

@Composable
fun HomeScreen(
    channels: List<Channel>,
    favoriteUrls: Set<String>,
    isLoadingPlaylist: Boolean,
    playlistError: String?,
    onNavigate: (AppSection) -> Unit,
    onOpenNovaLive: () -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onRefreshPlaylist: () -> Unit
) {
    val novaFocusRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()

    LaunchedEffect(Unit) {
        try {
            novaFocusRequester.requestFocus()
        } catch (_: Exception) {
            // Focus tree may still be attaching
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BalkanColors.Background)
    ) {
        TvTopNavBar(
            currentSection = AppSection.HOME,
            onNavigate = onNavigate
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 36.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Prominent NOVA LIVE hero banner
            TvFocusableSurface(
                onClick = onOpenNovaLive,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(novaFocusRequester),
                cornerRadius = 18.dp,
                normalColor = BalkanColors.SecondaryBackground,
                contentPadding = PaddingValues(0.dp)
            ) { isFocused ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    BalkanColors.SecondaryBackground,
                                    if (isFocused) BalkanColors.AccentGreenDark else BalkanColors.Card
                                )
                            )
                        )
                        .padding(horizontal = 28.dp, vertical = 24.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(BalkanColors.AccentGreen)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "NOVA · OFFIZIELLER LIVESTREAM",
                                    color = BalkanColors.AccentGreen,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.4.sp
                                )
                            }
                            Text(
                                text = "NOVA Bulgaria Live ansehen",
                                color = BalkanColors.TextPrimary,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Direkter Zugriff auf den offiziellen NOVA PLAY Webplayer (play.nova.bg/live/nova-play) im Vollbildmodus.",
                                color = BalkanColors.TextSecondary,
                                fontSize = 15.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(24.dp))

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(BalkanColors.AccentGreen)
                                .padding(horizontal = 22.dp, vertical = 14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = BalkanColors.Background,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "NOVA LIVE",
                                    color = BalkanColors.Background,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }

            // Quick-access cards row: LIVE TV, FAVORITEN, EINSTELLUNGEN
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                HomeCategoryCard(
                    title = "LIVE TV",
                    subtitle = when {
                        isLoadingPlaylist -> "Senderliste wird geladen …"
                        playlistError != null -> "Ladefehler – öffnen zum Wiederholen"
                        else -> "${channels.size} bulgarische Sender verfügbar"
                    },
                    icon = Icons.Default.LiveTv,
                    onClick = { onNavigate(AppSection.LIVE_TV) },
                    modifier = Modifier.weight(1f)
                )

                HomeCategoryCard(
                    title = "FAVORITEN",
                    subtitle = if (favoriteUrls.isEmpty()) {
                        "Noch keine Favoriten gespeichert"
                    } else {
                        "${favoriteUrls.size} gespeicherte Sender"
                    },
                    icon = Icons.Default.Favorite,
                    onClick = { onNavigate(AppSection.FAVORITES) },
                    modifier = Modifier.weight(1f)
                )

                HomeCategoryCard(
                    title = "EINSTELLUNGEN",
                    subtitle = "Senderliste aktualisieren & Optionen",
                    icon = Icons.Default.Settings,
                    onClick = { onNavigate(AppSection.SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Dynamic preview rail from the official IPTV-org Bulgarian playlist
            val favoriteChannels = remember(channels, favoriteUrls) {
                channels.filter { it.streamUrl in favoriteUrls }
            }
            val railTitle = if (favoriteChannels.isNotEmpty()) {
                "DEINE FAVORITEN"
            } else {
                "BULGARISCHE SENDER (IPTV-ORG)"
            }
            val railChannels = remember(channels, favoriteChannels) {
                if (favoriteChannels.isNotEmpty()) favoriteChannels else channels.take(12)
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = railTitle,
                        color = BalkanColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                    if (playlistError != null) {
                        TvFocusableSurface(
                            onClick = onRefreshPlaylist,
                            accentFillWhenFocused = true,
                            cornerRadius = 8.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) { isFocused ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = if (isFocused) BalkanColors.Background else BalkanColors.AccentGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Neu laden",
                                    color = if (isFocused) BalkanColors.Background else BalkanColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                when {
                    isLoadingPlaylist && channels.isEmpty() -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(vertical = 16.dp)
                        ) {
                            CircularProgressIndicator(
                                color = BalkanColors.AccentGreen,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Bulgarische Senderliste wird geladen …",
                                color = BalkanColors.TextSecondary,
                                fontSize = 15.sp
                            )
                        }
                    }

                    playlistError != null && channels.isEmpty() -> {
                        Text(
                            text = playlistError,
                            color = BalkanColors.ErrorRed,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    railChannels.isNotEmpty() -> {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(end = 24.dp)
                        ) {
                            items(railChannels, key = { it.id }) { channel ->
                                TvFocusableSurface(
                                    onClick = { onSelectChannel(channel) },
                                    modifier = Modifier.width(210.dp),
                                    cornerRadius = 14.dp,
                                    contentPadding = PaddingValues(14.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ChannelLogoTile(channel = channel, size = 46.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = channel.name,
                                                color = BalkanColors.TextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = channel.groupTitle,
                                                color = BalkanColors.TextSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeCategoryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TvFocusableSurface(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 14.dp,
        contentPadding = PaddingValues(20.dp)
    ) { isFocused ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isFocused) BalkanColors.AccentGreen else BalkanColors.SecondaryBackground
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isFocused) BalkanColors.Background else BalkanColors.AccentGreen,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = BalkanColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = BalkanColors.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
