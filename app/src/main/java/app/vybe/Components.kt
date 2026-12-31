package app.vybe

import androidx.compose.foundation.Image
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage

@Composable
fun Art(url: String, modifier: Modifier = Modifier, size: Dp? = 48.dp) {
    val box = (if (size != null) modifier.size(size) else modifier).clip(RoundedCornerShape(16.dp)).background(Charcoal)
    val logo: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.logo_mark), null, Modifier.fillMaxSize(0.5f))
        }
    }
    SubcomposeAsyncImage(
        model = url.ifEmpty { null }, contentDescription = null, modifier = box,
        contentScale = ContentScale.Crop, loading = { logo() }, error = { logo() },
    )
}

@Composable
fun Header(text: String) =
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(16.dp, 24.dp, 16.dp, 8.dp))

@Composable
fun Note(text: String) =
    Text(text, color = Grey, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

@Composable
fun Line(
    title: String, subtitle: String, art: String? = null, active: Boolean = false,
    onClick: () -> Unit, trailing: @Composable RowScope.() -> Unit = {},
) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (art != null) { Art(art); Spacer(Modifier.width(16.dp)) }
    Column(Modifier.weight(1f)) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (active) Lime else White)
        Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Grey, style = MaterialTheme.typography.bodySmall)
    }
    trailing()
}

@Composable
fun TrackRow(m: PlayerModel, list: List<Track>, i: Int, onRemove: (() -> Unit)? = null) {
    val t = list[i]
    var menu by remember { mutableStateOf(false) }
    var choose by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Line(t.title, t.artist.ifEmpty { "Unknown artist" }, t.art, m.current?.id == t.id, { m.play(list, i) }) {
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More for ${t.title}") }
            DropdownMenu(menu, { menu = false }) {
                fun item(label: String, action: () -> Unit): Pair<String, () -> Unit> = label to action
                val actions = buildList {
                    add(item(if (Store.isLiked(t.id)) "Unlike" else "Like") { Store.toggleLike(t) })
                    add(item("Add to queue") { m.addToQueue(t) })
                    add(item("Add to playlist") { choose = true })
                    if (t.online) add(item("Download") { Downloads.start(context, t) })
                    if (onRemove != null) add(item("Remove", onRemove))
                }
                actions.forEach { (label, action) ->
                    DropdownMenuItem({ Text(label) }, { menu = false; action() })
                }
            }
        }
    }
    if (choose) PlaylistPicker(t) { choose = false }
}

@Composable
fun PlaylistPicker(track: Track, close: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Add to playlist") },
        text = {
            Column {
                Store.playlists.keys.forEach { p ->
                    TextButton({ Store.addToPlaylist(p, track); close() }) { Text(p) }
                }
                OutlinedTextField(name, { name = it }, label = { Text("New playlist") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton({
                val n = name.trim()
                if (n.isNotEmpty()) { Store.createPlaylist(n); Store.addToPlaylist(n, track); close() }
            }) { Text("Create and add") }
        },
        dismissButton = { TextButton(close) { Text("Cancel") } },
    )
}
