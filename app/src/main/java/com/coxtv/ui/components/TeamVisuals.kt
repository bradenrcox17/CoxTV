package com.coxtv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.coxtv.AppContainer
import com.coxtv.data.TeamInfo
import com.coxtv.ui.theme.CoxColors

/** The red of LIVE badges. */
val LiveRed = Color(0xFFE5383B)

/** ESPN's logo and colors for a team named in a game title, once they've loaded. */
@Composable
fun rememberTeam(container: AppContainer, league: String, side: String): TeamInfo? {
    val info by produceState<TeamInfo?>(null, league, side) {
        value = runCatching { container.teamLogos.find(league, side) }.getOrNull()
    }
    return info
}

private fun hexColor(hex: String?): Color? = hex?.toLongOrNull(16)?.let { Color(0xFF000000L or it) }

/** The team color that stands out on the dark disc: its main color, else its alternate. */
fun ringColor(info: TeamInfo?): Color {
    val main = hexColor(info?.color)
    val alt = hexColor(info?.altColor)
    return when {
        main != null && main.luminance() > 0.06f -> main
        alt != null && alt.luminance() > 0.06f -> alt
        else -> main ?: CoxColors.TextDim
    }
}

private fun shortName(side: String, info: TeamInfo?): String {
    info?.abbr?.takeIf { it.isNotBlank() }?.let { return it }
    val words = side.split(' ').filter { it.isNotBlank() && it.first().isLetterOrDigit() }
    return if (words.size >= 2) words.take(3).joinToString("") { it.first().uppercase() } else side.take(4).uppercase()
}

/**
 * The logo slot every team uses: a dark disc with a ring in the team's color and the real logo
 * fitted inside (never cropped). Falls back to the team's short name when there's no logo.
 */
@Composable
fun LogoSlot(info: TeamInfo?, side: String, size: Dp, modifier: Modifier = Modifier) {
    val ring = (size * 0.045f).coerceAtLeast(2.dp)
    Box(
        modifier.size(size).clip(CircleShape).background(CoxColors.PanelHi).border(ring, ringColor(info), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val url = info?.logoDark ?: info?.logo
        if (url != null) {
            AsyncImage(model = url, contentDescription = info?.name, contentScale = ContentScale.Fit, modifier = Modifier.size(size * 0.66f))
        } else {
            Text(shortName(side, info), color = CoxColors.Text, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.26f).sp, maxLines = 1)
        }
    }
}

@Composable
fun TeamSlot(container: AppContainer, league: String, side: String, size: Dp, modifier: Modifier = Modifier) {
    LogoSlot(rememberTeam(container, league, side), side, size, modifier)
}

/** Red LIVE badge, optionally with what's live ("LIVE · NFL"). */
@Composable
fun LiveBadge(label: String? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(5.dp)).background(LiveRed).padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
        Text(if (label.isNullOrBlank()) "LIVE" else "LIVE · $label", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
    }
}
