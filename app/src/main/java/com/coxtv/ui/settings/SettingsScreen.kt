package com.coxtv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.coxtv.AppContainer
import com.coxtv.ui.components.ChannelLogo
import com.coxtv.ui.components.CoxButton
import com.coxtv.ui.components.CoxWordmark
import com.coxtv.ui.components.FocusTile
import com.coxtv.ui.components.TvTextField
import com.coxtv.ui.components.collectAsStateCompat
import com.coxtv.ui.components.rememberTimeFormatter
import com.coxtv.ui.theme.CoxColors
import com.coxtv.work.EpgRefreshWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings: sources, categories and favorites, favorite teams, your ZIP code (and the local
 * stations it picks), refreshing channels and the guide, and updates.
 */
@Composable
fun SettingsScreen(
    container: AppContainer,
    onEditSources: () -> Unit,
    onOrganize: () -> Unit,
    onFavoriteTeams: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fmt = rememberTimeFormatter()
    val zip by container.settings.zip.collectAsStateCompat("")
    val locals by container.repository.localStations.collectAsStateCompat(emptyList())
    val lastEpg by container.settings.lastEpgRefresh.collectAsStateCompat(0L)
    val place by produceState<String?>(null, zip) {
        value = if (zip.isBlank()) null else withContext(Dispatchers.IO) { container.repository.placeName(zip) }
    }
    var zipText by remember(zip) { mutableStateOf(zip) }
    var zipStatus by remember { mutableStateOf<String?>(null) }
    var channelStatus by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    Row(Modifier.fillMaxSize().background(CoxColors.Bg).padding(horizontal = 48.dp, vertical = 28.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CoxWordmark(26.sp)
            Spacer(Modifier.height(10.dp))
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            SettingItem("Edit sources", "Playlist (M3U), guide or Xtream login, setup code", Modifier.focusRequester(firstFocus), onEditSources)
            SettingItem("Categories & favorites", "Which categories show, their order, favorites, hidden channels", onClick = onOrganize)
            SettingItem("Favorite teams", "NFL, college (every NCAA sport), NBA, WNBA, MLB, NHL, soccer", onClick = onFavoriteTeams)
            SettingItem(
                if (refreshing) "Refreshing channels…" else "Refresh channels",
                channelStatus ?: "Reload the channel list from your provider",
            ) {
                if (refreshing) return@SettingItem
                refreshing = true
                scope.launch {
                    channelStatus = try {
                        "Loaded ${container.repository.refreshChannels()} channels"
                    } catch (e: Exception) {
                        "Refresh failed: ${e.message}"
                    }
                    refreshing = false
                    EpgRefreshWorker.refreshNow(context)
                }
            }
            SettingItem("Refresh TV guide", if (lastEpg > 0) "Last updated ${fmt.day(lastEpg)} ${fmt.time(lastEpg)}" else "Guide not loaded yet") {
                EpgRefreshWorker.refreshNow(context)
            }
            SettingItem("Check for updates", "Installed version ${container.updates.currentVersion}") { container.updates.check() }
        }

        // Your ZIP code and the local stations it picks.
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.height(56.dp))
            Text("Your ZIP code", style = MaterialTheme.typography.titleLarge)
            Text(
                "Picks your local ABC, CBS, NBC, FOX and other stations: games on those networks play on yours. " +
                    "Saved to your account, so your other devices get it too.",
                style = MaterialTheme.typography.bodyMedium,
                color = CoxColors.TextDim,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TvTextField(zipText, { v -> zipText = v.filter(Char::isDigit).take(5) }, "ZIP code", Modifier.width(220.dp), placeholder = "37745", keyboardType = KeyboardType.Number)
                Spacer(Modifier.width(16.dp))
                CoxButton("Save", primary = true, onClick = {
                    if (zipText.isNotEmpty() && zipText.length != 5) {
                        zipStatus = "A ZIP code has 5 digits."
                    } else {
                        zipStatus = null
                        scope.launch { container.settings.setZip(zipText) }
                    }
                })
            }
            Text(
                zipStatus ?: when {
                    zip.isBlank() -> "Not set"
                    place != null -> "$zip · $place"
                    else -> "$zip (not a ZIP code we recognize)"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (zipStatus != null) CoxColors.Error else CoxColors.TextDim,
            )
            if (zip.isNotBlank() && place != null) {
                Spacer(Modifier.height(6.dp))
                Text("Your local channels", style = MaterialTheme.typography.titleMedium, color = CoxColors.Accent)
                if (locals.isEmpty()) {
                    Text("No local stations within 100 miles of this ZIP code in your playlist's local channels.", color = CoxColors.TextDim)
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(locals, key = { it.network }) { s ->
                        Row(
                            Modifier.fillMaxWidth().background(CoxColors.Panel, RoundedCornerShape(10.dp)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            ChannelLogo(s.channel, Modifier.size(width = 72.dp, height = 40.dp))
                            Column {
                                Text("${s.network} · ${s.channel.name}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    listOfNotNull(s.city, s.miles?.takeIf { it >= 5 }?.let { "$it mi away" }).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoxColors.TextDim,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingItem(title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FocusTile(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 2)
        }
    }
}
