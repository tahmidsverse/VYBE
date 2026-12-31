package app.vybe

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

object Library {
    val permission: String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun allowed(context: Context) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** All music on the phone except message audio. Folder choices are applied by the caller. */
    @Suppress("DEPRECATION")
    fun scan(context: Context): List<Track> {
        if (!allowed(context)) return emptyList()
        val pathColumn =
            if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.RELATIVE_PATH else MediaStore.Audio.Media.DATA
        val columns = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DISPLAY_NAME, pathColumn,
        )
        val out = mutableListOf<Track>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(5).orEmpty()
                var path = c.getString(6).orEmpty()
                if (Build.VERSION.SDK_INT < 29) path = path.substringBeforeLast('/')
                if (Filter.isMessageAudio(path, name)) continue
                val artist = c.getString(2).orEmpty().takeUnless { it == MediaStore.UNKNOWN_STRING }.orEmpty()
                out += Track(
                    id = "local:$id",
                    uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
                    title = c.getString(1) ?: name,
                    artist = artist,
                    album = c.getString(3).orEmpty(),
                    art = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), c.getLong(4)).toString(),
                    folder = path.trimEnd('/').ifEmpty { "Phone storage" },
                )
            }
        }
        return out
    }
}
