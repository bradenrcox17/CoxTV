package com.coxtv.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.coxtv.AppContainer
import com.coxtv.data.Categories
import com.coxtv.mobile.MainActivity
import com.coxtv.mobile.ui.theme.CoxColors
import com.coxtv.work.EpgRefreshWorker

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home),
    Guide("Guide", Icons.Filled.DateRange),
    Sports("Sports", Icons.Filled.Star),
    Search("Search", Icons.Filled.Search),
    More("More", Icons.Filled.Menu),
}

private sealed interface Screen {
    data object Loading : Screen
    data class Setup(val canGoBack: Boolean) : Screen
    data object Main : Screen
    data class Organize(val tab: Int = 0) : Screen
    data class Player(val channelId: String, val category: String) : Screen
    data object Channels : Screen
    data object Remote : Screen
}

@Composable
fun MobileRoot(container: AppContainer, activity: MainActivity) {
    var stack by androidx.compose.runtime.remember { mutableStateOf<List<Screen>>(listOf(Screen.Loading)) }
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    // The category the channel list and guide show; also the zapping list in the player.
    var category by rememberSaveable { mutableStateOf<String?>(null) }

    fun push(s: Screen) { stack = stack + s }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun play(channelId: String, cat: String) = push(Screen.Player(channelId, cat))

    LaunchedEffect(Unit) {
        val config = container.settings.config()
        stack = if (!config.isConfigured) {
            listOf(Screen.Setup(canGoBack = false))
        } else {
            container.startupSync()
            listOf(Screen.Main)
        }
        container.updates.checkOnLaunch()
    }

    BackHandler(enabled = stack.size > 1 || (stack.lastOrNull() == Screen.Main && tab != Tab.Home)) {
        if (stack.size > 1) pop() else tab = Tab.Home
    }

    Box(Modifier.fillMaxSize()) {
        when (val screen = stack.last()) {
            Screen.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

            is Screen.Setup -> SetupScreen(
                container = container,
                canGoBack = screen.canGoBack,
                onBack = ::pop,
                onConnected = {
                    EpgRefreshWorker.refreshNow(activity)
                    stack = listOf(Screen.Main)
                },
            )

            Screen.Main -> MainTabs(
                tab = tab,
                onTab = { tab = it },
            ) {
                val cat = category ?: Categories.ALL
                when (tab) {
                    Tab.Home -> HomeScreen(
                        container = container,
                        onPlay = { id, c -> play(id, c) },
                        onOpenCategory = { key -> category = key; push(Screen.Channels) },
                        onSearch = { tab = Tab.Search },
                        onSettings = { tab = Tab.More },
                    )
                    Tab.Guide -> GuideScreen(
                        container = container,
                        category = cat,
                        onCategory = { category = it },
                        onPlay = { id -> play(id, cat) },
                    )
                    Tab.Sports -> SportsScreen(container = container, onPlay = { id, c -> play(id, c) })
                    Tab.Search -> SearchScreen(container = container, onPlay = { id, group -> play(id, group) })
                    Tab.More -> MoreScreen(
                        container = container,
                        onChannels = { push(Screen.Channels) },
                        onRemote = { push(Screen.Remote) },
                        onEditSources = { push(Screen.Setup(canGoBack = true)) },
                        onOrganize = { push(Screen.Organize()) },
                        onFavoriteTeams = { push(Screen.Organize(tab = 3)) },
                    )
                }
            }

            Screen.Channels -> BackBar(onBack = ::pop) {
                ChannelsScreen(
                    container = container,
                    category = category,
                    onCategory = { category = it },
                    onPlay = { id -> play(id, category ?: Categories.ALL) },
                )
            }

            Screen.Remote -> BackBar(onBack = ::pop) {
                RemoteScreen(container = container, onSetUp = { push(Screen.Setup(canGoBack = true)) })
            }

            is Screen.Organize -> OrganizeScreen(container = container, onBack = ::pop, initialTab = screen.tab)

            is Screen.Player -> PlayerScreen(
                container = container,
                activity = activity,
                channelId = screen.channelId,
                category = screen.category,
                onExit = ::pop,
            )
        }
        UpdateDialog(container.updates, activity)
    }
}

/** Bottom navigation bar on phones in portrait; a side rail on tablets and in landscape. */
@Composable
private fun MainTabs(tab: Tab, onTab: (Tab) -> Unit, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        if (useRail) {
            Scaffold { padding ->
                Row(Modifier.fillMaxSize().then(Modifier.padding(padding))) {
                    NavigationRail {
                        Tab.entries.forEach { t ->
                            NavigationRailItem(
                                selected = t == tab,
                                onClick = { onTab(t) },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxSize()) { content() }
                }
            }
        } else {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(
                                selected = t == tab,
                                onClick = { onTab(t) },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                },
            ) { padding ->
                Box(Modifier.fillMaxSize().then(Modifier.padding(padding))) { content() }
            }
        }
    }
}

/** A pushed screen with a back arrow above it. */
@Composable
private fun BackBar(onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            IconButton(onClick = onBack, modifier = Modifier.padding(start = 4.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Box(Modifier.weight(1f).fillMaxSize()) { content() }
        }
    }
}

/** More: browse channels by category, the TV remote, then Settings. */
@Composable
private fun MoreScreen(
    container: AppContainer,
    onChannels: () -> Unit,
    onRemote: () -> Unit,
    onEditSources: () -> Unit,
    onOrganize: () -> Unit,
    onFavoriteTeams: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        MoreItem(Icons.AutoMirrored.Filled.List, "Channels", "Browse every channel by category and favorites", onChannels)
        MoreItem(Icons.AutoMirrored.Filled.Send, "Remote", "Control a TV or play a channel on it", onRemote)
        HorizontalDivider()
        Box(Modifier.weight(1f).fillMaxSize()) {
            SettingsScreen(
                container = container,
                onEditSources = onEditSources,
                onOrganize = onOrganize,
                onFavoriteTeams = onFavoriteTeams,
            )
        }
    }
}

@Composable
private fun MoreItem(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = CoxColors.Bg),
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
        supportingContent = { Text(subtitle, color = CoxColors.TextDim) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
}
