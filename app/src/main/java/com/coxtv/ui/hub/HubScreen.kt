@file:OptIn(ExperimentalComposeUiApi::class)

package com.coxtv.ui.hub

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.coxtv.AppContainer
import com.coxtv.data.Categories
import com.coxtv.data.DeviceLink
import com.coxtv.data.LiveScore
import com.coxtv.data.SportsGame
import com.coxtv.data.Sports
import com.coxtv.data.Teams
import com.coxtv.data.TvRepository
import com.coxtv.data.Upcoming
import com.coxtv.data.UpcomingGame
import com.coxtv.data.db.Channel
import com.coxtv.data.db.ProgramEntity
import com.coxtv.data.forGame
import com.coxtv.data.scoresByGame
import com.coxtv.data.shownGames
import com.coxtv.ui.components.ChannelLogo
import com.coxtv.ui.components.Clock
import com.coxtv.ui.components.CoxWordmark
import com.coxtv.ui.components.LiveBadge
import com.coxtv.ui.components.ProgressLine
import com.coxtv.ui.components.TeamSlot
import com.coxtv.ui.components.collectAsStateCompat
import com.coxtv.ui.components.rememberNow
import com.coxtv.ui.components.rememberTimeFormatter
import com.coxtv.ui.components.touchClick
import com.coxtv.ui.theme.CoxColors

/** Where each top-bar item goes. */
class HubActions(
    val onHome: () -> Unit,
    val onSports: () -> Unit,
    val onGuide: () -> Unit,
    val onChannels: (category: String?) -> Unit,
    val onSearch: () -> Unit,
    val onSettings: () -> Unit,
    val onFavoriteTeams: () -> Unit,
    val onPlay: (channelId: String, category: String) -> Unit,
)

/** The league whose logos a favorite-teams list uses. */
private fun leagueForSport(sport: String): String = when (sport) {
    "nfl" -> "NFL"
    "nba" -> "NBA"
    "wnba" -> "WNBA"
    "mlb" -> "MLB"
    "nhl" -> "NHL"
    "soccer" -> "Soccer"
    "ncaaf" -> "College Football"
    else -> sport.uppercase()
}

/**
 * Home and Sports: rows of cards under a top bar (Home, Guide, Sports, Channels, Search, Settings).
 * Home: live games (your teams first, on your local stations), games starting in the next 15
 * minutes ("Upcoming", your teams first), what's on your favorites, "Coming up"
 * and your teams' next games when nothing is live, and categories. Sports: shortcuts, live games by
 * league and your teams.
 */
@Composable
fun HubScreen(container: AppContainer, sports: Boolean, actions: HubActions) {
    val repo = container.repository
    val now by rememberNow(30_000)
    val allGames by repo.sports.collectAsStateCompat(emptyList())
    val soon by repo.upcomingGames.collectAsStateCompat(emptyList())
    val cfb by repo.cfbGuide.collectAsStateCompat(null)
    val channels by repo.channels.collectAsStateCompat(null)
    val recent by repo.recentChannels.collectAsStateCompat(emptyList())
    val nowPlaying by repo.nowPlaying.collectAsStateCompat(emptyMap())
    val cats by repo.categories.collectAsStateCompat(emptyList())
    val locals by repo.localStations.collectAsStateCompat(emptyList())
    val allTeams by repo.allTeams.collectAsStateCompat(emptyMap())

    val games = remember(allGames, cfb, locals, nowPlaying) { shownGames(allGames, cfb, locals, nowPlaying) }
    val scores = remember(cfb) { scoresByGame(cfb) }
    val favorites = remember(channels) { channels.orEmpty().filter { it.favorite }.sortedBy { it.favoritePosition ?: Int.MAX_VALUE } }
    val shelf = favorites.ifEmpty { recent }
    val upcoming = remember(cfb) { cfb?.rows.orEmpty().filter { !it.game.live }.take(12) }
    val myNext = remember(cfb) { cfb?.rows.orEmpty().filter { it.mine && !it.game.live }.take(6) }
    val myTeams = remember(allTeams) { allTeams.flatMap { (sport, teams) -> teams.map { sport to it } } }

    val firstCard = remember { FocusRequester() }
    var focused by rememberSaveable { mutableStateOf(false) }
    val hasRows = channels != null

    LaunchedEffect(hasRows) {
        if (!hasRows || focused) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        focused = runCatching { firstCard.requestFocus() }.isSuccess
    }

    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoxWordmark(26.sp)
            Spacer(Modifier.width(32.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NavPill("Home", current = !sports, onClick = actions.onHome)
                NavPill("Guide", current = false, onClick = actions.onGuide)
                NavPill("Sports", current = sports, onClick = actions.onSports)
                NavPill("Channels", current = false, onClick = { actions.onChannels(null) })
                NavPill("Search", current = false, onClick = actions.onSearch)
                NavPill("Settings", current = false, onClick = actions.onSettings)
            }
            Spacer(Modifier.weight(1f))
            Clock()
        }
        Spacer(Modifier.height(16.dp))

        if (channels == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading channels…", color = CoxColors.TextDim)
            }
            return@Column
        }

        // The first card of the top row takes focus when the screen opens.
        val firstRow = when {
            sports -> "links"
            games.isNotEmpty() -> "live"
            soon.isNotEmpty() -> "soon"
            upcoming.isNotEmpty() -> "upcoming"
            shelf.isNotEmpty() -> "favs"
            else -> "cats"
        }
        fun focusFirst(row: String): Modifier = if (row == firstRow) Modifier.focusRequester(firstCard) else Modifier

        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {

            if (sports) {
                item(key = "links") {
                    val m = focusFirst("links")
                    CardRow("Sports") {
                        item { LinkCard("College Football guide", m) { actions.onChannels(Categories.CFB) } }
                        item { LinkCard("Favorite teams") { actions.onFavoriteTeams() } }
                        item { LinkCard("All sports on now") { actions.onChannels(Categories.SPORTS) } }
                    }
                }
                if (games.isEmpty()) {
                    item(key = "none") {
                        Text("No live games right now (or the TV guide hasn't loaded yet). Games show up here as they start.", color = CoxColors.TextDim)
                    }
                }
                // Your teams' games, then playoff and championship games, then by league.
                val mine = games.filter { it.mine }
                val post = games.filter { !it.mine && it.postseason != null }
                val rest = games.filter { !it.mine && it.postseason == null }.groupBy { it.league }
                val byLeague = (if (mine.isNotEmpty()) listOf("Your teams' games" to mine) else emptyList()) +
                    (if (post.isNotEmpty()) listOf("Playoffs & championships" to post) else emptyList()) +
                    Sports.LEAGUES.mapNotNull { l -> rest[l]?.let { l to it } } +
                    rest.filterKeys { it !in Sports.LEAGUES }.toList()
                for ((league, list) in byLeague) {
                    item(key = "l:$league") {
                        CardRow(league) {
                            items(list, key = { it.channel.id }) { g ->
                                GameCard(container, g, scores.forGame(g)) { actions.onPlay(g.channel.id, Categories.SPORTS) }
                            }
                        }
                    }
                }
                if (myTeams.isNotEmpty()) {
                    item(key = "teams") {
                        CardRow("Your teams") {
                            items(myTeams, key = { (s, t) -> "$s:${t.key}" }) { (sport, t) -> TeamCard(container, sport, t) { actions.onFavoriteTeams() } }
                        }
                    }
                }
            } else {
                if (games.isNotEmpty()) {
                    item(key = "live") {
                        val m = focusFirst("live")
                        CardRow("Live sports") {
                            items(games, key = { it.channel.id }) { g ->
                                GameCard(container, g, scores.forGame(g), if (g == games.first()) m else Modifier) {
                                    actions.onPlay(g.channel.id, Categories.SPORTS)
                                }
                            }
                        }
                    }
                }
                if (soon.isNotEmpty()) {
                    item(key = "soon") {
                        val m = focusFirst("soon")
                        CardRow("Upcoming   ·   next 15 min") {
                            items(soon, key = { "s:" + it.channel.id + ":" + it.startMs }) { g ->
                                SoonCard(container, g, now, if (g == soon.first()) m else Modifier) { actions.onPlay(g.channel.id, Categories.ALL) }
                            }
                        }
                    }
                }
                if (games.isEmpty() && upcoming.isNotEmpty()) {
                    item(key = "upcoming") {
                        val m = focusFirst("upcoming")
                        CardRow("Coming up") {
                            items(upcoming, key = { "u:" + it.game.matchup + it.game.kickoffSort }) { r ->
                                UpcomingCard(container, r, if (r == upcoming.first()) m else Modifier) { r.channel?.let { actions.onPlay(it.id, Categories.CFB) } }
                            }
                        }
                    }
                }
                if (shelf.isNotEmpty()) {
                    item(key = "favs") {
                        val m = focusFirst("favs")
                        val title = if (favorites.isNotEmpty()) "Live on your favorites" else "Recently watched"
                        CardRow(if (games.isEmpty()) "$title   ·   No live games right now" else title) {
                            items(shelf, key = { "f:" + it.id }) { ch ->
                                ChannelCard(ch, ch.epgId?.let { nowPlaying[it] }, now, if (ch == shelf.first()) m else Modifier) {
                                    actions.onPlay(ch.id, if (favorites.isNotEmpty()) Categories.FAVORITES else Categories.RECENT)
                                }
                            }
                        }
                    }
                }
                if (games.isEmpty() && myNext.isNotEmpty()) {
                    item(key = "mine") {
                        CardRow("Your teams · next up") {
                            items(myNext, key = { "m:" + it.game.matchup + it.game.kickoffSort }) { r ->
                                UpcomingCard(container, r) { r.channel?.let { actions.onPlay(it.id, Categories.CFB) } }
                            }
                        }
                    }
                }
                if (cats.isNotEmpty()) {
                    item(key = "cats") {
                        val m = focusFirst("cats")
                        CardRow("Categories") {
                            items(cats, key = { "c:$it" }) { key ->
                                LinkCard(Categories.label(key), if (key == cats.first()) m else Modifier) { actions.onChannels(key) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavPill(label: String, current: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.height(36.dp).touchClick(onClick),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (current) CoxColors.Text else Color.Transparent,
            contentColor = if (current) CoxColors.Bg else CoxColors.TextDim,
            focusedContainerColor = CoxColors.Accent,
            focusedContentColor = CoxColors.OnAccent,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Box(Modifier.padding(horizontal = 16.dp).height(36.dp), contentAlignment = Alignment.Center) {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
    }
}

@Composable
private fun CardRow(title: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleLarge, color = CoxColors.Text)
        Spacer(Modifier.height(10.dp))
        LazyRow(
            modifier = Modifier.focusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp),
            content = content,
        )
    }
}

/** A focusable card: dark panel, white ring and a slight zoom when focused. */
@Composable
private fun Card(width: Dp, height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(width, height).touchClick(onClick),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = CoxColors.Panel,
            contentColor = CoxColors.Text,
            focusedContainerColor = CoxColors.PanelHi,
            focusedContentColor = CoxColors.Text,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, CoxColors.Text), shape = RoundedCornerShape(14.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) { content() }
}

/** A live game: team logos and score up front, the channel's logo smaller in the corner. */
@Composable
private fun GameCard(container: AppContainer, game: SportsGame, score: LiveScore?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val sides = remember(game.title) { Teams.sides(game.title) }
    Card(300.dp, 172.dp, modifier, onClick) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiveBadge(score?.status?.ifBlank { null } ?: game.league)
                Spacer(Modifier.weight(1f))
                ChannelLogo(game.channel, Modifier.size(width = 60.dp, height = 32.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                if (sides.size == 2) {
                    TeamSlot(container, game.league, sides[0], 58.dp)
                    val s = score?.forSides(sides)
                    Text(
                        s ?: "vs",
                        fontFamily = if (s != null) com.coxtv.ui.theme.CoxFonts.Mono else null,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (s != null) 22.sp else 15.sp,
                        color = if (s != null) CoxColors.Text else CoxColors.TextDim,
                    )
                    TeamSlot(container, game.league, sides[1], 58.dp)
                } else {
                    ChannelLogo(game.channel, Modifier.size(width = 110.dp, height = 58.dp))
                }
            }
            Text(game.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val tag = listOfNotNull(if (game.mine) "★ Your team" else null, game.postseason).joinToString(" · ")
            if (tag.isNotEmpty()) Text(tag, fontSize = 12.sp, color = CoxColors.Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A game that hasn't started: logos, matchup, kickoff and network. */
@Composable
private fun UpcomingCard(container: AppContainer, row: TvRepository.CfbRow, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val sides = remember(row.game.matchup) { Teams.sides(row.game.matchup) }
    Card(300.dp, 150.dp, modifier, onClick) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                listOf(row.game.kickoff, row.game.network).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = CoxColors.TextDim, maxLines = 1,
            )
            if (sides.size == 2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    TeamSlot(container, "College Football", sides[0], 52.dp)
                    Text("at", fontSize = 14.sp, color = CoxColors.TextDim)
                    TeamSlot(container, "College Football", sides[1], 52.dp)
                }
            }
            Text(row.game.matchup, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A game starting in the next 15 minutes: start time, logos, matchup, channel. */
@Composable
private fun SoonCard(container: AppContainer, game: UpcomingGame, now: Long, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val sides = remember(game.title) { Teams.sides(game.title) }
    val fmt = rememberTimeFormatter()
    Card(300.dp, 172.dp, modifier, onClick) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${Upcoming.startsIn(game.startMs, now)} · ${fmt.time(game.startMs)}",
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = CoxColors.Accent, maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                ChannelLogo(game.channel, Modifier.size(width = 60.dp, height = 32.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                if (sides.size == 2) {
                    TeamSlot(container, game.league, sides[0], 52.dp)
                    Text("vs", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CoxColors.TextDim)
                    TeamSlot(container, game.league, sides[1], 52.dp)
                } else {
                    ChannelLogo(game.channel, Modifier.size(width = 110.dp, height = 52.dp))
                }
            }
            Text(game.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(if (game.mine) "★ Your team" else null, game.postseason, game.league, game.channel.name).joinToString(" · "),
                fontSize = 12.sp, color = if (game.mine || game.postseason != null) CoxColors.Accent else CoxColors.TextDim,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A channel with what's on it now. */
@Composable
private fun ChannelCard(channel: Channel, program: ProgramEntity?, now: Long, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(200.dp, 172.dp, modifier, onClick) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth().height(84.dp), contentAlignment = Alignment.Center) {
                ChannelLogo(channel, Modifier.size(width = 140.dp, height = 76.dp))
            }
            Text(program?.title ?: channel.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (program != null && program.endMs > program.startMs) {
                ProgressLine((now - program.startMs).toFloat() / (program.endMs - program.startMs), Modifier.fillMaxWidth())
                Text("${((program.endMs - now) / 60_000).coerceAtLeast(0)} min left", fontSize = 12.sp, color = CoxColors.TextDim)
            } else {
                Text(channel.name, fontSize = 12.sp, color = CoxColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LinkCard(title: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(220.dp, 64.dp, modifier, onClick) {
        Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Start)
        }
    }
}

@Composable
private fun TeamCard(container: AppContainer, sport: String, team: DeviceLink.Team, onClick: () -> Unit) {
    Card(240.dp, 64.dp, Modifier, onClick) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TeamSlot(container, leagueForSport(sport), team.display, 44.dp)
            Text(team.display, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
