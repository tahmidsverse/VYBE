package app.vybe

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private fun androidx.compose.foundation.lazy.LazyListScope.tracks(m: PlayerModel, list: List<Track>) =
    items(list.size) { TrackRow(m, list, it) }

@Composable
private fun RecordingRow(r: Recording, go: (Screen) -> Unit) =
    Line(r.title, r.artist.ifEmpty { "Internet Archive" }, r.art, onClick = { go(Screen.Online(r)) })

@Composable
fun HomeScreen(m: PlayerModel, go: (Screen) -> Unit) = LazyColumn {
    item {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo_mark), null, Modifier.size(40.dp))
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text("VYBE", style = MaterialTheme.typography.headlineLarge)
                Text("Music without limits.", color = Grey, style = MaterialTheme.typography.bodySmall)
            }
            IconButton({ go(Screen.Settings) }) { Icon(Icons.Filled.Settings, "Settings") }
        }
    }
    if (Store.recent.isNotEmpty()) {
        item { Header("Recently played") }
        tracks(m, Store.recent.take(5))
    }
    item { Header("Open-licensed releases") }
    if (m.featured.isEmpty()) item { Note("Online picks appear here when you're connected.") }
    items(m.featured) { RecordingRow(it, go) }
}

@Composable
fun SearchScreen(m: PlayerModel, go: (Screen) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        text, { text = it; m.search(it) }, Modifier.fillMaxWidth().padding(16.dp),
        label = { Text("Songs, artists, recordings") }, singleLine = true,
    )
    val local = if (text.isBlank()) emptyList() else m.songs.filter {
        it.title.contains(text, true) || it.artist.contains(text, true)
    }
    LazyColumn {
        if (local.isNotEmpty()) { item { Header("On this phone") }; tracks(m, local) }
        if (text.isNotBlank()) item { Header("Internet Archive") }
        if (m.searching) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
        if (m.searchError.isNotEmpty()) item {
            Note(m.searchError)
            TextButton({ m.search(text) }) { Text("Retry") }
        }
        if (text.isNotBlank() && !m.searching && m.searchError.isEmpty() && m.results.isEmpty()) item { Note("No open-licensed recordings found.") }
        if (text.isNotBlank()) items(m.results) { RecordingRow(it, go) }

        if (text.isNotBlank()) item { Header("YouTube Music") }
        if (m.ytError.isNotEmpty()) item {
            Note(m.ytError)
            TextButton({ m.search(text) }) { Text("Retry") }
        }
        if (text.isNotBlank() && !m.searching && m.ytError.isEmpty() && m.ytResults.isEmpty()) item { Note("No YouTube Music results.") }
        if (text.isNotBlank()) tracks(m, m.ytResults)
    }
}

@Composable
fun LibraryScreen(m: PlayerModel, go: (Screen) -> Unit, askPermission: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var name by remember { mutableStateOf("") }
    val names = listOf("Songs", "Albums", "Artists", "Playlists", "Liked")
    val context = LocalContext.current
    ScrollableTabRow(tab, edgePadding = 8.dp, containerColor = Black) {
        names.forEachIndexed { i, n -> Tab(tab == i, { tab = i }, text = { Text(n) }) }
    }
    val songs = m.songs
    LazyColumn {
        if (tab < 3 && !Library.allowed(context)) item {
            Note("VYBE needs access to music on this phone.")
            Button(askPermission, Modifier.padding(16.dp)) { Text("Allow access") }
        } else if (tab < 3 && songs.isEmpty()) item { Note("No music found. Check your folders in Settings.") }
        when (tab) {
            0 -> tracks(m, songs)
            1 -> items(songs.groupBy { it.album }.toList().sortedBy { it.first.lowercase() }) { (album, t) ->
                Line(album.ifEmpty { "Unknown album" }, "${t.size} songs", t.first().art, onClick = { go(Screen.Album(album)) })
            }
            2 -> items(songs.groupBy { it.artist }.toList().sortedBy { it.first.lowercase() }) { (artist, t) ->
                Line(artist.ifEmpty { "Unknown artist" }, "${t.size} songs", t.first().art, onClick = { go(Screen.Artist(artist)) })
            }
            3 -> {
                item {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(name, { name = it }, Modifier.weight(1f), label = { Text("New playlist") }, singleLine = true)
                        IconButton({ Store.createPlaylist(name.trim()); name = "" }) { Icon(Icons.Filled.Add, "Create playlist") }
                    }
                }
                items(Store.playlists.toList()) { (p, t) ->
                    Line(p, "${t.size} songs", t.firstOrNull()?.art ?: "", onClick = { go(Screen.Playlist(p)) })
                }
            }
            else -> if (Store.liked.isEmpty()) item { Note("Songs you like appear here.") } else tracks(m, Store.liked)
        }
    }
}

@Composable
fun ArtistScreen(m: PlayerModel, artist: String, go: (Screen) -> Unit) {
    val songs = m.songs.filter { it.artist == artist }
    LazyColumn {
        item { Header(artist.ifEmpty { "Unknown artist" }) }
        items(songs.map { it.album }.distinct()) { album ->
            Line(album.ifEmpty { "Unknown album" }, "Album", onClick = { go(Screen.Album(album)) })
        }
        item { Header("Songs") }
        tracks(m, songs)
    }
}

@Composable
fun AlbumScreen(m: PlayerModel, album: String) {
    val songs = m.songs.filter { it.album == album }
    LazyColumn {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Art(songs.firstOrNull()?.art.orEmpty(), size = 192.dp)
                Header(album.ifEmpty { "Unknown album" })
            }
        }
        tracks(m, songs)
    }
}

@Composable
fun OnlineScreen(m: PlayerModel, r: Recording) {
    var list by remember(r.id) { mutableStateOf<List<Track>?>(null) }
    var failed by remember(r.id) { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    val uri = LocalUriHandler.current
    LaunchedEffect(r.id, attempt) {
        failed = false
        try {
            list = Archive.tracks(r.id)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    LazyColumn {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Art(r.art, size = 192.dp)
                Header(r.title)
                Text(r.artist, color = Grey, textAlign = TextAlign.Center)
                Text("Licence: ${r.license}", Modifier.clickable { uri.openUri(r.license) }.padding(16.dp),
                    color = Lime, style = MaterialTheme.typography.bodySmall)
            }
        }
        val l = list
        when {
            failed -> item { Note("Could not load this recording."); TextButton({ attempt++ }) { Text("Retry") } }
            l == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
            l.isEmpty() -> item { Note("This recording is unavailable or has no playable file.") }
            else -> tracks(m, l)
        }
    }
}

@Composable
fun PlaylistScreen(m: PlayerModel, name: String, back: () -> Unit) {
    val list = Store.playlists[name].orEmpty()
    LazyColumn {
        item {
            Header(name)
            TextButton({ Store.deletePlaylist(name); back() }) { Text("Delete playlist") }
        }
        if (list.isEmpty()) item { Note("Use ⋮ on any song to add it here.") }
        items(list.size) { TrackRow(m, list, it) { Store.removeFromPlaylist(name, list[it].id) } }
    }
}

@Composable
fun DownloadsScreen(m: PlayerModel) {
    val context = LocalContext.current
    val items = Downloads.items
    val done = items.filter { it.state == Downloads.State.DONE }
    LazyColumn {
        item {
            Header("Downloads")
            Note("%.1f MB used by %d songs".format(done.sumOf { it.bytes } / 1048576.0, done.size))
            if (items.isNotEmpty()) TextButton({ items.forEach { Downloads.remove(context, it.track.id) } }) { Text("Delete all") }
            else Note("Download openly licensed songs from their ⋮ menu to play them offline.")
        }
        items(items.filter { it.state != Downloads.State.DONE }) { d ->
            val failed = d.state == Downloads.State.FAILED
            Line(d.track.title, if (failed) "Failed" else "Downloading ${d.percent}%", d.track.art, onClick = {}) {
                if (failed) TextButton({ Downloads.start(context, d.track) }) { Text("Retry") }
                TextButton({ Downloads.remove(context, d.track.id) }) { Text(if (failed) "Remove" else "Cancel") }
            }
            if (!failed) LinearProgressIndicator({ d.percent / 100f }, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }
        val offline = done.map { it.track }
        items(offline.size) { TrackRow(m, offline, it) { Downloads.remove(context, offline[it].id) } }
    }
}

@Composable
fun SettingsScreen(m: PlayerModel, askPermission: () -> Unit) = LazyColumn {
    item {
        Header("Music folders")
        Note("Turn off folders you don't want. WhatsApp audio is always left out. No files are changed or deleted.")
        TextButton(askPermission) { Text("Check music permission") }
        TextButton({ m.scan() }) { Text("Rescan") }
    }
    items(m.folders) { f ->
        val on = f !in Store.hiddenFolders
        Line(f.substringAfterLast('/'), f, onClick = { Store.setFolderHidden(f, on) }) {
            Switch(on, { Store.setFolderHidden(f, !it) })
        }
    }
    item {
        Header("Background playback on Xiaomi")
        Note("If music stops with the screen off: phone Settings > Apps > VYBE > Battery saver > No restrictions.")
    }
}
