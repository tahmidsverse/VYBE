package app.vybe

import android.app.PendingIntent
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.IOException

/** The single playback engine for local, online and downloaded tracks. */
@UnstableApi
class PlaybackService : MediaSessionService() {
    private lateinit var player: ExoPlayer
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var waitingForNetwork = false
    private var failures = 0
    private var ytRetryFor: String? = null

    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) {
            handler.post {
                if (waitingForNetwork) {
                    waitingForNetwork = false
                    player.prepare()
                }
            }
        }
    }

    private val saver = object : Runnable {
        override fun run() {
            if (player.isPlaying) save()
            handler.postDelayed(this, 5_000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Store.init(this)

        val resolving = ResolvingDataSource.Factory(DefaultDataSource.Factory(this)) { spec ->
            val uri = spec.uri
            if (uri.scheme == "vybe" && uri.host == "yt") {
                val videoId = uri.pathSegments.firstOrNull()
                    ?: throw IOException("Bad YouTube uri: $uri")
                spec.withUri(Uri.parse(YtStreams.resolve(videoId)))
            } else {
                spec
            }
        }

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolving))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        restore()
        player.addListener(listener)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra("nowPlaying", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player).setSessionActivity(open).setCallback(callback).build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().also { it.setSmallIcon(R.drawable.ic_stat) },
        )
        (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).registerDefaultNetworkCallback(network)
        handler.post(saver)
        updateWidget()
    }

    private val callback = object : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
            mediaItems.map { it.track()?.mediaItem(this@PlaybackService) ?: it }.toMutableList(),
        )

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val q = Store.queue() ?: return Futures.immediateFailedFuture(UnsupportedOperationException())
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(
                    q.tracks.map { it.mediaItem(this@PlaybackService) }, q.index, q.position,
                ),
            )
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED,
                )
            ) save()
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_TIMELINE_CHANGED,
                )
            ) updateWidget()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                ytRetryFor = null
                failures = 0
                player.currentMediaItem?.track()?.let(Store::played)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val track = player.currentMediaItem?.track()
            if (track?.youtube == true && ytRetryFor != track.id &&
                (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                    error.cause is HttpDataSource.InvalidResponseCodeException)
            ) {
                ytRetryFor = track.id
                YtStreams.invalidate(track.videoId)
                player.seekTo(player.currentMediaItemIndex, player.currentPosition.coerceAtLeast(0))
                player.prepare()
                return
            }
            if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
            ) {
                waitingForNetwork = true
            } else if (player.hasNextMediaItem() && ++failures <= 3) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }
    }

    private fun restore() {
        val q = Store.queue() ?: return
        player.setMediaItems(q.tracks.map { it.mediaItem(this) }, q.index.coerceIn(q.tracks.indices), q.position)
        player.shuffleModeEnabled = q.shuffle
        player.repeatMode = q.repeat
        player.prepare()
    }

    private fun save() {
        val tracks = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).track() }
        Store.saveQueue(
            Store.Queue(tracks, player.currentMediaItemIndex, player.currentPosition.coerceAtLeast(0),
                player.shuffleModeEnabled, player.repeatMode),
        )
    }

    private fun updateWidget() {
        val track = player.currentMediaItem?.track()
        val playing = player.playWhenReady && player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED
        VybeWidget.show(this, track, playing, null)
        val art = track?.art?.takeIf { it.isNotEmpty() } ?: return
        val loading = session?.bitmapLoader?.loadBitmap(Uri.parse(art)) ?: return
        loading.addListener(
            {
                val bitmap = runCatching { loading.get() }.getOrNull()
                if (bitmap != null && player.currentMediaItem?.mediaId == track.id) {
                    VybeWidget.show(this, track, playing, bitmap)
                }
            },
            { handler.post(it) },
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        save()
        VybeWidget.show(this, player.currentMediaItem?.track(), false, null)
        handler.removeCallbacksAndMessages(null)
        (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(network)
        session?.release()
        session = null
        player.release()
        super.onDestroy()
    }
}
