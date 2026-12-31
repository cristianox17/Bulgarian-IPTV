package de.balkantv.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import de.balkantv.model.Channel

object BalkanColors {
    val Background = Color(0xFF090D16)
    val SecondaryBackground = Color(0xFF111827)
    val Card = Color(0xFF20283A)
    val CardFocused = Color(0xFF28344D)
    val AccentGreen = Color(0xFF62D6A5)
    val AccentGreenDark = Color(0xFF163D34)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFAAB3C5)
    val ErrorRed = Color(0xFFEF6B6B)
    val BorderSubtle = Color(0xFF2B364D)
}

private val BalkanDarkColorScheme = darkColorScheme(
    primary = BalkanColors.AccentGreen,
    onPrimary = BalkanColors.Background,
    background = BalkanColors.Background,
    onBackground = BalkanColors.TextPrimary,
    surface = BalkanColors.SecondaryBackground,
    onSurface = BalkanColors.TextPrimary,
    surfaceVariant = BalkanColors.Card,
    onSurfaceVariant = BalkanColors.TextSecondary,
    error = BalkanColors.ErrorRed
)

@Composable
fun BalkanTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BalkanDarkColorScheme,
        content = content
    )
}

enum class AppSection(val label: String) {
    HOME("START"),
    LIVE_TV("LIVE TV"),
    NOVA_LIVE("NOVA LIVE"),
    FAVORITES("FAVORITEN"),
    SETTINGS("EINSTELLUNGEN")
}

@Composable
fun TvFocusableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentFillWhenFocused: Boolean = false,
    cornerRadius: Dp = 12.dp,
    normalColor: Color = BalkanColors.Card,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.(isFocused: Boolean) -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.03f else 1.0f,
        label = "tvFocusScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused && accentFillWhenFocused -> BalkanColors.AccentGreen
            isFocused -> BalkanColors.CardFocused
            selected -> BalkanColors.AccentGreenDark
            else -> normalColor
        },
        label = "tvFocusBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> BalkanColors.AccentGreen
            selected -> BalkanColors.AccentGreen.copy(alpha = 0.65f)
            else -> BalkanColors.BorderSubtle
        },
        label = "tvFocusBorder"
    )

    Surface(
        modifier = modifier
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(cornerRadius),
        color = bgColor,
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else 1.dp,
            color = borderColor
        )
    ) {
        Box(
            modifier = Modifier.padding(contentPadding),
            content = { content(isFocused) }
        )
    }
}

@Composable
fun TvTopNavBar(
    currentSection: AppSection,
    onNavigate: (AppSection) -> Unit,
    modifier: Modifier = Modifier,
    navFocusRequester: FocusRequester? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(BalkanColors.SecondaryBackground)
            .padding(horizontal = 32.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(BalkanColors.AccentGreen)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Box {
                androidx.compose.foundation.layout.Column {
                    Text(
                        text = "BALKAN TV",
                        color = BalkanColors.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "BULGARIEN · LIVE-FERNSEHEN",
                        color = BalkanColors.AccentGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val navItems = listOf(
                AppSection.LIVE_TV,
                AppSection.NOVA_LIVE,
                AppSection.FAVORITES,
                AppSection.SETTINGS
            )
            navItems.forEachIndexed { index, section ->
                val isSelected = currentSection == section
                val attachRequester = navFocusRequester != null &&
                    (isSelected || (currentSection == AppSection.HOME && index == 0))
                val itemModifier = if (attachRequester && navFocusRequester != null) {
                    Modifier.focusRequester(navFocusRequester)
                } else {
                    Modifier
                }
                TvFocusableSurface(
                    onClick = { onNavigate(section) },
                    modifier = itemModifier,
                    selected = isSelected,
                    accentFillWhenFocused = true,
                    cornerRadius = 10.dp,
                    normalColor = if (section == AppSection.NOVA_LIVE) {
                        BalkanColors.Card
                    } else {
                        BalkanColors.Background
                    },
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) { isFocused ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (section == AppSection.NOVA_LIVE) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isFocused) BalkanColors.Background else BalkanColors.AccentGreen
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = section.label,
                            color = when {
                                isFocused -> BalkanColors.Background
                                isSelected -> BalkanColors.AccentGreen
                                else -> BalkanColors.TextPrimary
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelLogoTile(
    channel: Channel,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    if (!channel.logoUrl.isNullOrBlank()) {
        SubcomposeAsyncImage(
            model = channel.logoUrl,
            contentDescription = channel.name,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(BalkanColors.SecondaryBackground)
                .padding(4.dp),
            loading = {
                ChannelBadgeFallback(channel.badgeText, size)
            },
            error = {
                ChannelBadgeFallback(channel.badgeText, size)
            }
        )
    } else {
        ChannelBadgeFallback(channel.badgeText, size, modifier)
    }
}

@Composable
private fun ChannelBadgeFallback(
    badgeText: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(BalkanColors.SecondaryBackground),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = badgeText,
            color = BalkanColors.AccentGreen,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
    }
}
