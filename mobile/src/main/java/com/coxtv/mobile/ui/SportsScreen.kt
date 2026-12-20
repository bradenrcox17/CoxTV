package com.coxtv.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coxtv.AppContainer
import com.coxtv.data.scoresByGame
import com.coxtv.data.forGame
import com.coxtv.data.shownGames
import com.coxtv.data.Categories
import com.coxtv.data.DeviceLink
import com.coxtv.data.Sports
import com.coxtv.mobile.ui.theme.CoxColors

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

private val SECTIONS = listOf("Live now", "College Football", "Your teams")

/** Sports: every live game by league (your teams first), the College Football guide, and your teams. */
@Composable
fun SportsScreen(container: AppContainer, onPlay: (channelId: String, category: String) -> Unit) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Text("Sports", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp))
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SECTIONS.forEachIndexed { i, label ->
                FilterChip(selected = section == i, onClick = { section = i }, label = { Text(label) })
            }
        }
        when (section) {
            0 -> LiveSports(container, onPlay, onEditTeams = { section = 2 })
            1 -> CfbList(container, onPlay = { id -> onPlay(id, Categories.CFB) })
            else -> TeamsList(container)
        }
    }
}

@Composable
private fun LiveSports(container: AppContainer, onPlay: (String, String) -> Unit, onEditTeams: () -> Unit) {
    val repo = container.repository
    val allGames by repo.sports.collectAsStateWithLifecycle(emptyList())
    val cfb by repo.cfbGuide.collectAsStateWithLifecycle(null)
    val allTeams by repo.allTeams.collectAsStateWithLifecycle(emptyMap())
    val scores = remember(cfb) { scoresByGame(cfb) }
    val locals by repo.localStations.collectAsStateWithLifecycle(emptyList())
    val nowPlaying by repo.nowPlaying.collectAsStateWithLifecycle(emptyMap())
    val games = remember(allGames, cfb, locals, nowPlaying) { shownGames(allGames, cfb, locals, nowPlaying) }
    val myTeams = remember(allTeams) { allTeams.flatMap { (sport, teams) -> teams.map { sport to it } } }
    // Your teams' games first, then playoff and championship games, then by league in the usual order.
    val byLeague = remember(games) {
        val mine = games.filter { it.mine }
        val post = games.filter { !it.mine && it.postseason != null }
        val rest = games.filter { !it.mine && it.postseason == null }.groupBy { it.league }
        val ordered = Sports.LEAGUES.mapNotNull { l -> rest[l]?.let { l to it } } +
            rest.filterKeys { it !in Sports.LEAGUES }.toList()
        (if (mine.isNotEmpty()) listOf("★ Your teams" to mine) else emptyList()) +
            (if (post.isNotEmpty()) listOf("Playoffs & championships" to post) else emptyList()) + ordered
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "teams") {
            Column {
                SectionTitle("Your teams", null)
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(myTeams, key = { (sport, t) -> "$sport:${t.key}" }) { (sport, t) -> TeamChip(container, sport, t) }
                    item(key = "add") {
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(CoxColors.PanelHi).clickable(onClick = onEditTeams)
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                        ) { Text(if (myTeams.isEmpty()) "+ Add your teams" else "+ Add", color = CoxColors.TextDim) }
                    }
                }
            }
        }
        if (games.isEmpty()) {
            item(key = "empty") {
                Text(
                    "No live games right now (or the TV guide hasn't loaded yet). Games show up here as they start.",
                    color = CoxColors.TextDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
            }
        }
        for ((league, list) in byLeague) {
            item(key = "h:$league") { SectionTitle(league, "${list.size} live") }
            items(list, key = { "g:$league:" + it.channel.id }) { g ->
                GameCard(
                    container, g, scores.forGame(g),
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                ) { onPlay(g.channel.id, Categories.SPORTS) }
            }
        }
    }
}

@Composable
private fun TeamChip(container: AppContainer, sport: String, team: DeviceLink.Team) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(CoxColors.PanelHi).padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TeamSlot(container, leagueForSport(sport), team.display, 36.dp)
        Text(team.display, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
