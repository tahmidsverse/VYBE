package app.vybe

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player

private fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

@Composable
fun NowPlayingScreen(m: PlayerModel, go: (Screen) -> Unit) {
    val t = m.current
    if (t == null) { Note("Nothing is playing yet."); return }
    var drag by remember { mutableStateOf<Float?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Art(t.art, Modifier.weight(1f, fill = false).aspectRatio(1f), size = null)
        Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(t.artist.ifEmpty { "Unknown artist" }, color = Grey, maxLines = 1)
            }
            IconButton({ Store.toggleLike(t) }) {
                val liked = Store.isLiked(t.id)
                Icon(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like", tint = if (liked) Lime else White)
            }
        }
        val length = m.duration.coerceAtLeast(1)
        Slider(
            value = drag ?: (m.position.toFloat() / length).coerceIn(0f, 1f),
            onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let { m.seek((it * length).toLong()) }; drag = null },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(time(m.position), color = Grey, style = MaterialTheme.typography.bodySmall)
            Text(if (m.buffering) "Buffering…" else time(m.duration), color = Grey, style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton({ m.toggleShuffle() }) { Icon(Icons.Filled.Shuffle, "Shuffle", tint = if (m.shuffle) Lime else White) }
            IconButton({ m.previous() }) { Icon(Icons.Filled.SkipPrevious, "Previous", Modifier.size(40.dp)) }
            FilledIconButton({ m.toggle() }, Modifier.size(72.dp)) {
                if (m.buffering) CircularProgressIndicator(color = Black)
                else Icon(if (m.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause", Modifier.size(40.dp))
            }
            IconButton({ m.next() }) { Icon(Icons.Filled.SkipNext, "Next", Modifier.size(40.dp)) }
            IconButton({ m.cycleRepeat() }) {
                Icon(if (m.repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Repeat",
                    tint = if (m.repeat == Player.REPEAT_MODE_OFF) White else Lime)
            }
        }
        TextButton({ go(Screen.Queue) }) { Text("Queue") }
    }
}

@Composable
fun QueueScreen(m: PlayerModel) = LazyColumn {
    item { Header("Queue") }
    items(m.queue.size) { i ->
        val t = m.queue[i]
        Line(t.title, t.artist, t.art, i == m.index, { m.jump(i) }) {
            IconButton({ m.move(i, i - 1) }) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
            IconButton({ m.move(i, i + 1) }) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
            IconButton({ m.removeAt(i) }) { Icon(Icons.Filled.Close, "Remove") }
        }
    }
}
