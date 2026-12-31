package de.balkantv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.balkantv.BuildConfig
import de.balkantv.data.PlaybackSettings
import de.balkantv.util.NetworkUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    channelCount: Int,
    favoriteCount: Int,
    lastUpdatedMillis: Long?,
    isLoadingPlaylist: Boolean,
    isCheckingUpdate: Boolean,
    statusBanner: String?,
    playbackSettings: PlaybackSettings,
    onNavigate: (AppSection) -> Unit,
    onRefreshPlaylist: () -> Unit,
    onClearFavorites: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onToggleAutoPlayLast: (Boolean) -> Unit,
    onToggleAutoRetry: (Boolean) -> Unit,
    onToggleUpscaler: (Boolean) -> Unit
) {
    val scrollState = rememberScrollState()
    val formattedTime = lastUpdatedMillis?.let {
        SimpleDateFormat("dd.MM.yyyy HH:mm 'Uhr'", Locale.GERMANY).format(Date(it))
    } ?: "Noch nicht geladen"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BalkanColors.Background)
    ) {
        TvTopNavBar(
            currentSection = AppSection.SETTINGS,
            onNavigate = onNavigate
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 40.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "EINSTELLUNGEN",
                color = BalkanColors.TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )

            if (!statusBanner.isNullOrBlank()) {
                Text(
                    text = statusBanner,
                    color = BalkanColors.AccentGreen,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BalkanColors.AccentGreenDark)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            // Actionable settings row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                SettingsActionCard(
                    title = "Senderliste aktualisieren",
                    description = if (isLoadingPlaylist) {
                        "Aktualisierung läuft …"
                    } else {
                        "Lädt die aktuelle bulgarische IPTV-org Playlist neu ($channelCount Sender)."
                    },
                    actionLabel = if (isLoadingPlaylist) "Lädt …" else "Jetzt aktualisieren",
                    onClick = onRefreshPlaylist,
                    modifier = Modifier.weight(1f)
                )

                SettingsActionCard(
                    title = "App-Update prüfen",
                    description = if (isCheckingUpdate) {
                        "Suche oder lade Update herunter …"
                    } else {
                        "Prüft auf GitHub nach einer neueren Version und aktualisiert Balkan TV direkt."
                    },
                    actionLabel = if (isCheckingUpdate) "Läuft …" else "Auf Update prüfen",
                    onClick = onCheckForUpdate,
                    modifier = Modifier.weight(1f)
                )

                SettingsActionCard(
                    title = "Favoriten zurücksetzen",
                    description = "Entfernt alle gespeicherten Favoriten ($favoriteCount gespeichert).",
                    actionLabel = "Favoriten löschen",
                    onClick = onClearFavorites,
                    modifier = Modifier.weight(1f)
                )
            }

            // Playback settings toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                SettingsToggleCard(
                    title = "Letzten Sender automatisch starten",
                    description = "Startet beim Öffnen von LIVE TV automatisch den zuletzt gesehenen Sender.",
                    enabled = playbackSettings.autoPlayLastChannel,
                    onToggle = { onToggleAutoPlayLast(!playbackSettings.autoPlayLastChannel) },
                    modifier = Modifier.weight(1f)
                )

                SettingsToggleCard(
                    title = "Automatischer Neuversuch",
                    description = "Versucht bei einem Stream-Abbruch einmalig automatisch neu zu verbinden.",
                    enabled = playbackSettings.autoRetryOnError,
                    onToggle = { onToggleAutoRetry(!playbackSettings.autoRetryOnError) },
                    modifier = Modifier.weight(1f)
                )

                SettingsToggleCard(
                    title = "CAS-Upscaling (Schärfe)",
                    description = "Schärft SD-/HD-Live-Sender der M3U-Liste per OpenGL-Shader für 4K-TVs nach.",
                    enabled = playbackSettings.upscalerEnabled,
                    onToggle = { onToggleUpscaler(!playbackSettings.upscalerEnabled) },
                    modifier = Modifier.weight(1f)
                )
            }

            // App & Source information card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BalkanColors.SecondaryBackground)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "QUELLEN & APP-INFORMATIONEN",
                    color = BalkanColors.AccentGreen,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                InfoRow("IPTV-Quelle (Bulgarien)", NetworkUtils.BULGARIA_PLAYLIST_URL)
                InfoRow("NOVA Live-Quelle", NetworkUtils.NOVA_LIVE_URL)
                InfoRow("Letzte Aktualisierung", formattedTime)
                InfoRow("App-Version", "Balkan TV ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Hinweis: Die Verfügbarkeit der einzelnen IPTV-Streams wird ausschließlich von den jeweiligen Sendern und Anbietern gesteuert.",
                    color = BalkanColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun SettingsActionCard(
    title: String,
    description: String,
    actionLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TvFocusableSurface(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 14.dp,
        contentPadding = PaddingValues(20.dp)
    ) { isFocused ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = title,
                color = BalkanColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = description,
                color = BalkanColors.TextSecondary,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = actionLabel,
                color = if (isFocused) BalkanColors.Background else BalkanColors.AccentGreen,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isFocused) BalkanColors.AccentGreen else BalkanColors.SecondaryBackground)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun SettingsToggleCard(
    title: String,
    description: String,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    TvFocusableSurface(
        onClick = onToggle,
        selected = enabled,
        modifier = modifier,
        cornerRadius = 14.dp,
        contentPadding = PaddingValues(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    color = BalkanColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = description,
                    color = BalkanColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = if (enabled) "EIN" else "AUS",
                color = if (enabled) BalkanColors.Background else BalkanColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (enabled) BalkanColors.AccentGreen else BalkanColors.SecondaryBackground)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = BalkanColors.TextSecondary,
            fontSize = 14.sp
        )
        Text(
            text = value,
            color = BalkanColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
