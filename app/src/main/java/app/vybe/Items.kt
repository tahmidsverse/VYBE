package app.vybe

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.json.JSONObject

fun Track.mediaItem(context: Context): MediaItem {
    val source = Downloads.localUri(context, id) ?: Uri.parse(uri)
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(source)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist.ifEmpty { "Unknown artist" })
                .setAlbumTitle(album)
                .setArtworkUri(art.takeIf { it.isNotEmpty() }?.let(Uri::parse))
                .setExtras(Bundle().apply { putString("track", json().toString()) })
                .build(),
        )
        .build()
}

fun MediaItem.track(): Track? =
    mediaMetadata.extras?.getString("track")?.let { Track.from(JSONObject(it)) }
