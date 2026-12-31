package app.vybe

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data object Library : Screen
    data object Downloads : Screen
    data object NowPlaying : Screen
    data object Queue : Screen
    data object Settings : Screen
    data class Artist(val name: String) : Screen
    data class Album(val name: String) : Screen
    data class Online(val recording: Recording) : Screen
    data class Playlist(val name: String) : Screen
}

@Composable
fun App(m: PlayerModel, openPlayer: MutableState<Boolean>, askPermission: () -> Unit) {
    var stack by remember { mutableStateOf(listOf<Screen>(Screen.Home)) }
    val screen = stack.last()
    val go: (Screen) -> Unit = { if (it != screen) stack = stack + it }
    val back = { stack = stack.dropLast(1) }
    BackHandler(stack.size > 1) { back() }
    LaunchedEffect(openPlayer.value) {
        if (openPlayer.value) { go(Screen.NowPlaying); openPlayer.value = false }
    }
    val tabs = listOf(
        Triple(Screen.Home, "Home", Icons.Filled.Home),
        Triple(Screen.Search, "Search", Icons.Filled.Search),
        Triple(Screen.Library, "Library", Icons.Filled.LibraryMusic),
        Triple(Screen.Downloads, "Downloads", Icons.Filled.Download),
    )
    Scaffold(
        containerColor = Black,
        bottomBar = {
            if (screen != Screen.NowPlaying) Column {
                if (m.current != null) MiniPlayer(m) { go(Screen.NowPlaying) }
                NavigationBar(containerColor = Black) {
                    tabs.forEach { (target, label, icon) ->
                        NavigationBarItem(
                            selected = stack.lastOrNull { s -> tabs.any { it.first == s } } == target,
                            onClick = { stack = listOf(target) },
                            icon = { Icon(icon, null) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (screen !in tabs.map { it.first }) IconButton({ back() }) { Icon(Icons.Filled.ArrowBack, "Back") }
            if (m.error.isNotEmpty()) Note(m.error)
            when (screen) {
                Screen.Home -> HomeScreen(m, go)
                Screen.Search -> SearchScreen(m, go)
                Screen.Library -> LibraryScreen(m, go, askPermission)
                Screen.Downloads -> DownloadsScreen(m)
                Screen.NowPlaying -> NowPlayingScreen(m, go)
                Screen.Queue -> QueueScreen(m)
                Screen.Settings -> SettingsScreen(m, askPermission)
                is Screen.Artist -> ArtistScreen(m, screen.name, go)
                is Screen.Album -> AlbumScreen(m, screen.name)
                is Screen.Online -> OnlineScreen(m, screen.recording)
                is Screen.Playlist -> PlaylistScreen(m, screen.name, back)
            }
        }
    }
}

@Composable
private fun MiniPlayer(m: PlayerModel, open: () -> Unit) {
    val t = m.current ?: return
    Row(
        Modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Charcoal).clickable(onClick = open).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Art(t.art)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (m.buffering) "Buffering…" else t.artist, maxLines = 1, color = Grey, style = MaterialTheme.typography.bodySmall)
        }
        IconButton({ m.toggle() }) { Icon(if (m.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause") }
        IconButton({ m.next() }) { Icon(Icons.Filled.SkipNext, "Next") }
    }
}
