package com.coxtv.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coxtv.AppContainer
import com.coxtv.mobile.ui.theme.CoxColors
import com.coxtv.work.EpgRefreshWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(container: AppContainer, onEditSources: () -> Unit, onOrganize: () -> Unit, onFavoriteTeams: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fmt = rememberTimeFormatter()
    val lastEpg by container.settings.lastEpgRefresh.collectAsStateWithLifecycle(0L)
    val epgUpdating by remember { EpgRefreshWorker.isRunning(context) }.collectAsStateWithLifecycle(false)
    var channelStatus by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val linked by container.settings.isLinked.collectAsStateWithLifecycle(false)
    val deviceName by container.settings.deviceName.collectAsStateWithLifecycle("")
    val useServer by container.settings.useServer.collectAsStateWithLifecycle(true)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp))

        Item(Icons.Filled.Edit, "Edit sources", "Change your playlist (M3U), guide or Xtream login", onEditSources)
        if (linked) {
            ListItem(
                modifier = Modifier.clickable { scope.launch { container.settings.setUseServer(!useServer) } },
                colors = ListItemDefaults.colors(containerColor = CoxColors.Bg),
                leadingContent = { Icon(Icons.Filled.Share, contentDescription = null) },
                headlineContent = { Text("Play through stream server") },
                supportingContent = {
                    Text(
                        "Linked as \"$deviceName\". " + if (useServer) "Shares one provider connection per channel with your TVs and tv.thecoxhome.com."
                        else "Off: channels play straight from the provider.",
                        color = CoxColors.TextDim,
                    )
                },
                trailingContent = { Switch(checked = useServer, onCheckedChange = { on -> scope.launch { container.settings.setUseServer(on) } }) },
            )
        }
        Item(
            Icons.AutoMirrored.Filled.List,
            "Categories & favorites",
            "Choose which categories show, their order, and the order of your favorites",
            onOrganize,
        )
        Item(
            Icons.Filled.Star,
            "Favorite teams",
            "NFL, college (every NCAA sport), NBA, WNBA, MLB, NHL and soccer teams, shown first in Sports on now",
            onFavoriteTeams,
        )
        LocalChannelsSection(container)
        Item(
            Icons.Filled.Refresh,
            if (refreshing) "Refreshing channels…" else "Refresh channels",
            channelStatus ?: "Reload the channel list from your provider",
        ) {
            if (refreshing) return@Item
            refreshing = true
            channelStatus = "Loading… large playlists can take a minute."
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
        Item(
            Icons.Filled.Refresh,
            "Refresh TV guide",
            when {
                epgUpdating -> "Updating guide…"
                lastEpg > 0 -> "Last updated ${fmt.day(lastEpg)} ${fmt.time(lastEpg)}"
                else -> "Guide not loaded yet"
            },
        ) { EpgRefreshWorker.refreshNow(context) }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Item(Icons.Filled.Info, "Check for updates", "Installed version ${container.updates.currentVersion}") {
            container.updates.check()
        }
    }
}

@Composable
private fun Item(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = CoxColors.Bg),
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle, color = CoxColors.TextDim) },
    )
}

/**
 * Your ZIP code (saved with your other settings on tv.thecoxhome.com, so every device you link
 * gets it) and the local stations it picks: games on those networks play on your station.
 */
@Composable
private fun LocalChannelsSection(container: AppContainer) {
    val scope = rememberCoroutineScope()
    val zip by container.settings.zip.collectAsStateWithLifecycle("")
    val locals by container.repository.localStations.collectAsStateWithLifecycle(emptyList())
    val place by produceState<String?>(null, zip) {
        value = if (zip.isBlank()) null else withContext(Dispatchers.IO) { container.repository.placeName(zip) }
    }
    var editing by remember { mutableStateOf(false) }

    Item(
        Icons.Filled.LocationOn,
        "Your ZIP code",
        when {
            zip.isBlank() -> "Set it to have games on ABC, CBS, NBC, FOX and others play on your local stations"
            place != null -> "$zip · $place"
            else -> "$zip (not a ZIP code we recognize)"
        },
    ) { editing = true }

    if (zip.isNotBlank() && place != null) {
        Text(
            "Your local channels",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp),
        )
        if (locals.isEmpty()) {
            Text(
                "No local stations within 100 miles of this ZIP code in your playlist's local channels.",
                color = CoxColors.TextDim,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        for (s in locals) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = CoxColors.Bg),
                leadingContent = { ChannelLogo(s.channel, 64.dp, 36.dp) },
                headlineContent = { Text("${s.network} · ${s.channel.name}") },
                supportingContent = {
                    Text(
                        listOfNotNull(s.city, s.miles?.takeIf { it >= 5 }?.let { "$it mi away" }).joinToString(" · ").ifBlank { "Location unknown" },
                        color = CoxColors.TextDim,
                    )
                },
            )
        }
    }

    if (editing) {
        var text by remember { mutableStateOf(zip) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Your ZIP code") },
            text = {
                Column {
                    Text("Picks your local ABC, CBS, NBC, FOX and other stations. Saved to your account, so your other devices get it too.", color = CoxColors.TextDim)
                    OutlinedTextField(
                        value = text,
                        onValueChange = { v -> text = v.filter(Char::isDigit).take(5) },
                        singleLine = true,
                        label = { Text("ZIP code") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = text.isEmpty() || text.length == 5,
                    onClick = {
                        editing = false
                        scope.launch { container.settings.setZip(text) }
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}
