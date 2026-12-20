package com.coxtv.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coxtv.AppContainer
import com.coxtv.data.LiveScore
import com.coxtv.data.scoresByGame
import com.coxtv.data.forGame
import com.coxtv.data.shownGames
import com.coxtv.data.Categories
import com.coxtv.data.SportsGame
import com.coxtv.data.Teams
import com.coxtv.data.TvRepository
import com.coxtv.data.Upcoming
import com.coxtv.data.UpcomingGame
import com.coxtv.data.db.Channel
import com.coxtv.data.db.ProgramEntity
import com.coxtv.mobile.ui.theme.CoxColors

/**
 * Home: live games (your teams first), games starting in the next 15 minutes ("Upcoming", your
 * teams first), what's on your favorite channels and
 * your categories. With no games on, the bar shows what's coming up and your teams' next games.
 */
@Composable
fun HomeScreen(
    container: AppContainer,
    onPlay: (channelId: String, category: String) -> Unit,
    onOpenCategory: (String) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
) {
    val repo = container.repository
    val now by rememberNow()
    val allGames by repo.sports.collectAsStateWithLifecycle(emptyList())
    val soon by repo.upcomingGames.collectAsStateWithLifecycle(emptyList())
    val cfb by repo.cfbGuide.collectAsStateWithLifecycle(null)
    val channels by repo.channels.collectAsStateWithLifecycle(null)
    val recent by repo.recentChannels.collectAsStateWithLifecycle(emptyList())
    val nowPlaying by repo.nowPlaying.collectAsStateWithLifecycle(emptyMap())
    val cats by repo.categories.collectAsStateWithLifecycle(emptyList())
    val locals by repo.localStations.collectAsStateWithLifecycle(emptyList())
    val games = remember(allGames, cfb, locals, nowPlaying) { shownGames(allGames, cfb, locals, nowPlaying) }

    val scores = remember(cfb) { scoresByGame(cfb) }
    val favorites = remember(channels) {
        channels.orEmpty().filter { it.favorite }.sortedBy { it.favoritePosition ?: Int.MAX_VALUE }
    }
    val upcoming = remember(cfb) { cfb?.rows.orEmpty().filter { !it.game.live }.take(12) }
    val myNext = remember(cfb) { cfb?.rows.orEmpty().filter { it.mine && !it.game.live }.take(4) }
    val shelf = favorites.ifEmpty { recent }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "top") {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CoxWordmark(MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, contentDescription = "Search what's on") }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
            }
        }

        // With no games on, a bar of what's coming up (live games have their own cards below).
        if (games.isEmpty() && upcoming.isNotEmpty()) {
            item(key = "ticker") {
                Column {
                    BarLabel("COMING UP", CoxColors.TextDim)
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(upcoming, key = { "u:" + it.game.matchup + it.game.kickoffSort }) { r ->
                            TickerChip(container, "College Football", Teams.sides(r.game.matchup), r.channel,
                                top = r.game.kickoff, bottom = r.game.network.ifBlank { r.channel?.name.orEmpty() },
                                onClick = { r.channel?.let { onPlay(it.id, Categories.CFB) } })
                        }
                    }
                }
            }
        }

        if (games.isNotEmpty()) {
            item(key = "live") {
                Column {
                    SectionTitle(
                        "Live sports",
                        when {
                            games.any { it.mine } && games.any { it.postseason != null } -> "Your teams first, then playoffs & championships"
                            games.any { it.mine } -> "Your teams first"
                            games.any { it.postseason != null } -> "Playoffs & championships first"
                            else -> null
                        },
                    )
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(games, key = { "g:" + it.channel.id }) { g ->
                            GameCard(container, g, scores.forGame(g), Modifier.width(264.dp)) { onPlay(g.channel.id, Categories.SPORTS) }
                        }
                    }
                }
            }
        }

        if (soon.isNotEmpty()) {
            item(key = "soon") {
                Column {
                    SectionTitle("Upcoming", "Starting in the next 15 minutes" + if (soon.any { it.mine || it.postseason != null }) " · your teams and playoffs first" else "")
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(soon, key = { "s:" + it.channel.id + ":" + it.startMs }) { g ->
                            SoonCard(container, g, now, Modifier.width(264.dp)) { onPlay(g.channel.id, Categories.ALL) }
                        }
                    }
                }
            }
        }

        if (shelf.isNotEmpty()) {
            item(key = "favs") {
                Column {
                    SectionTitle(
                        if (favorites.isNotEmpty()) "Live on your favorites" else "Recently watched",
                        if (games.isEmpty()) "No live games right now. They'll show up here." else null,
                    )
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(shelf, key = { "f:" + it.id }) { ch ->
                            ChannelCard(ch, ch.epgId?.let { nowPlaying[it] }, now) {
                                onPlay(ch.id, if (favorites.isNotEmpty()) Categories.FAVORITES else Categories.RECENT)
                            }
                        }
                    }
                }
            }
        }

        if (games.isEmpty() && myNext.isNotEmpty()) {
            item(key = "mine-h") { SectionTitle("Your teams · next up", null) }
            items(myNext, key = { "m:" + it.game.matchup + it.game.kickoffSort }) { r ->
                NextGameRow(container, r) { r.channel?.let { onPlay(it.id, Categories.CFB) } }
            }
        }

        if (cats.isNotEmpty()) {
            item(key = "cats-h") { SectionTitle("Categories", null) }
            items(cats.chunked(2), key = { "c:" + it.first() }) { pair ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (key in pair) {
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(CoxColors.Panel)
                                .clickable { onOpenCategory(key) }.padding(horizontal = 16.dp, vertical = 16.dp),
                        ) {
                            Text(Categories.label(key), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BarLabel(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        color = color,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 12.sp,
        letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
    )
}

@Composable
fun SectionTitle(title: String, hint: String?) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 10.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = CoxColors.TextDim)
    }
}

/** A pill in the scores bar: both teams' logos and a score (or kickoff) with the clock or channel. */
@Composable
private fun TickerChip(
    container: AppContainer,
    league: String,
    sides: List<String>,
    channel: Channel?,
    top: String,
    bottom: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(CoxColors.Panel).clickable(onClick = onClick)
            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (sides.size == 2) {
            TeamSlot(container, league, sides[0], 34.dp)
            TeamSlot(container, league, sides[1], 34.dp, Modifier.offset(x = (-8).dp))
        } else if (channel != null) {
            ChannelLogo(channel, 48.dp, 30.dp, Modifier.padding(end = 8.dp))
        }
        Column {
            Text(top, fontWeight = FontWeight.Bold, fontSize = 14.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
            Text(bottom, fontSize = 11.sp, color = CoxColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(110.dp))
        }
    }
}

/** A live game: team logos and score up front, the channel's logo smaller in the corner. */
@Composable
fun GameCard(container: AppContainer, game: SportsGame, score: LiveScore?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val sides = remember(game.title) { Teams.sides(game.title) }
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(CoxColors.Panel).clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LiveBadge(score?.status?.ifBlank { null } ?: game.league)
            Spacer(Modifier.weight(1f))
            ChannelLogo(game.channel, 52.dp, 28.dp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            if (sides.size == 2) {
                TeamSlot(container, game.league, sides[0], 60.dp)
                val s = score?.forSides(sides)
                Text(
                    s ?: "vs",
                    fontFamily = if (s != null) FontFamily.Monospace else null,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (s != null) 22.sp else 16.sp,
                    color = if (s != null) CoxColors.Text else CoxColors.TextDim,
                )
                TeamSlot(container, game.league, sides[1], 60.dp)
            } else {
                ChannelLogo(game.channel, 120.dp, 60.dp)
            }
        }
        Text(game.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val tag = listOfNotNull(if (game.mine) "★ Your team" else null, game.postseason).joinToString(" · ")
        if (tag.isNotEmpty()) Text(tag, color = CoxColors.Accent, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A game starting in the next 15 minutes: start time, team logos, matchup and channel. */
@Composable
private fun SoonCard(container: AppContainer, game: UpcomingGame, now: Long, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val sides = remember(game.title) { Teams.sides(game.title) }
    val fmt = rememberTimeFormatter()
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(CoxColors.Panel).clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${Upcoming.startsIn(game.startMs, now)} · ${fmt.time(game.startMs)}",
                color = CoxColors.Accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            ChannelLogo(game.channel, 52.dp, 28.dp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            if (sides.size == 2) {
                TeamSlot(container, game.league, sides[0], 60.dp)
                Text("vs", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CoxColors.TextDim)
                TeamSlot(container, game.league, sides[1], 60.dp)
            } else {
                ChannelLogo(game.channel, 120.dp, 60.dp)
            }
        }
        Text(game.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(if (game.mine) "★ Your team" else null, game.postseason, game.league, game.channel.name).joinToString(" · "),
            color = if (game.mine || game.postseason != null) CoxColors.Accent else CoxColors.TextDim,
            style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A channel with what's on it now: the channel's logo, the show and how far through it is. */
@Composable
private fun ChannelCard(channel: Channel, program: ProgramEntity?, now: Long, onClick: () -> Unit) {
    Column(Modifier.width(184.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(14.dp)).background(CoxColors.Panel),
            contentAlignment = Alignment.Center,
        ) { ChannelLogo(channel, 120.dp, 60.dp) }
        Spacer(Modifier.height(8.dp))
        Text(program?.title ?: channel.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (program != null && program.endMs > program.startMs) {
            LinearProgressIndicator(
                progress = { ((now - program.startMs).toFloat() / (program.endMs - program.startMs)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp),
                drawStopIndicator = {},
                trackColor = CoxColors.PanelHi,
            )
            Text(minutesLeft(program.endMs, now), style = MaterialTheme.typography.bodySmall, color = CoxColors.TextDim, modifier = Modifier.padding(top = 4.dp))
        } else {
            Text(channel.name, style = MaterialTheme.typography.bodySmall, color = CoxColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One of your teams' next games: logos, matchup, kickoff and network. */
@Composable
private fun NextGameRow(container: AppContainer, row: TvRepository.CfbRow, onClick: () -> Unit) {
    val sides = remember(row.game.matchup) { Teams.sides(row.game.matchup) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).clip(RoundedCornerShape(14.dp))
            .background(CoxColors.Panel).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (sides.size == 2) {
            Row {
                TeamSlot(container, "College Football", sides[0], 44.dp)
                TeamSlot(container, "College Football", sides[1], 44.dp, Modifier.offset(x = (-10).dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(row.game.matchup, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(row.game.kickoff, row.game.network).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = CoxColors.TextDim,
            )
        }
    }
}
