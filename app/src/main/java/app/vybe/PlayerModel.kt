package app.vybe

import android.app.Application
import android.content.ComponentName
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** UI state. Playback itself lives in [PlaybackService]; this only talks to its session. */
@OptIn(UnstableApi::class)
class PlayerModel(app: Application) : AndroidViewModel(app) {
    var current by mutableStateOf<Track?>(null); private set
    var queue by mutableStateOf(listOf<Track>()); private set
    var index by mutableStateOf(0); private set
    var playing by mutableStateOf(false); private set
    var buffering by mutableStateOf(false); private set
    var position by mutableStateOf(0L); private set
    var duration by mutableStateOf(0L); private set
    var shuffle by mutableStateOf(false); private set
    var repeat by mutableStateOf(Player.REPEAT_MODE_OFF); private set
    var error by mutableStateOf("")

    private var allLocal by mutableStateOf(listOf<Track>())
    val folders get() = allLocal.map { it.folder }.distinct().sorted()
    val songs get() = allLocal.filter { it.folder !in Store.hiddenFolders }

    var results by mutableStateOf(listOf<Recording>()); private set
    var ytResults by mutableStateOf(listOf<Track>()); private set
    var searching by mutableStateOf(false); private set
    var searchError by mutableStateOf("")
    var ytError by mutableStateOf("")
    var featured by mutableStateOf(listOf<Recording>()); private set
    private var searchJob: Job? = null

    private var controller: MediaController? = null
    private val future: ListenableFuture<MediaController>

    init {
        Store.init(app)
        future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        future.addListener(
            {
                controller = runCatching { future.get() }.getOrNull()?.also {
                    it.addListener(object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) = sync()
                        override fun onPlayerError(e: PlaybackException) {
                            error = if (e.errorCode in 2001..2002) "No connection. Playback resumes when the network returns."
                            else "This recording could not be played."
                        }
                    })
                }
                sync()
            },
            app.mainExecutor,
        )
        viewModelScope.launch {
            while (true) {
                controller?.let { position = it.currentPosition; duration = it.duration.coerceAtLeast(0) }
                withContext(Dispatchers.IO) { Downloads.refresh(app) }
                delay(if (playing) 500 else 1000)
            }
        }
        viewModelScope.launch { featured = runCatching { Archive.search("") }.getOrDefault(emptyList()) }
    }

    private fun sync() {
        val c = controller ?: return
        queue = (0 until c.mediaItemCount).mapNotNull { c.getMediaItemAt(it).track() }
        index = c.currentMediaItemIndex
        current = c.currentMediaItem?.track()
        playing = c.isPlaying
        buffering = c.playbackState == Player.STATE_BUFFERING
        shuffle = c.shuffleModeEnabled
        repeat = c.repeatMode
        if (c.isPlaying) error = ""
    }

    fun scan() = viewModelScope.launch { allLocal = withContext(Dispatchers.IO) { Library.scan(getApplication()) } }

    fun search(text: String) {
        searchJob?.cancel()
        searchError = ""
        ytError = ""
        if (text.isBlank()) {
            results = emptyList()
            ytResults = emptyList()
            searching = false
            return
        }
        searching = true
        searchJob = viewModelScope.launch {
            delay(600)
            val archiveJob = async {
                try {
                    Archive.search(text)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
            val ytJob = async {
                try {
                    Yt.search(text)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
            val a = archiveJob.await()
            val y = ytJob.await()
            results = a.orEmpty()
            if (a == null) searchError = "Could not reach Internet Archive. Check your connection and try again."
            ytResults = y.orEmpty()
            if (y == null) ytError = "Could not reach YouTube Music. Check your connection and try again."
            searching = false
        }
    }

    fun play(list: List<Track>, start: Int) {
        val c = controller ?: return
        error = ""
        c.setMediaItems(list.map { it.mediaItem(getApplication()) }, start, 0)
        c.prepare()
        c.play()
    }

    fun toggle() {
        val c = controller ?: return
        if (c.playWhenReady && c.playbackState != Player.STATE_IDLE && c.playbackState != Player.STATE_ENDED) c.pause()
        else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0)
            c.play()
        }
    }

    fun next() { controller?.seekToNext() }
    fun previous() { controller?.seekToPrevious() }
    fun seek(ms: Long) { controller?.seekTo(ms); position = ms }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() { controller?.let { it.repeatMode = (it.repeatMode + 1) % 3 } }
    fun jump(i: Int) { controller?.let { it.seekTo(i, 0); it.prepare(); it.play() } }
    fun move(from: Int, to: Int) { if (to in queue.indices) controller?.moveMediaItem(from, to) }
    fun removeAt(i: Int) { controller?.removeMediaItem(i) }
    fun addToQueue(t: Track) {
        val c = controller ?: return
        c.addMediaItem(t.mediaItem(getApplication()))
        if (c.mediaItemCount == 1) c.prepare()
    }

    override fun onCleared() = MediaController.releaseFuture(future)
}
