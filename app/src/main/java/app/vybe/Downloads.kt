package app.vybe

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Offline copies of openly licensed recordings, fetched by Android's DownloadManager. */
object Downloads {
    enum class State { RUNNING, DONE, FAILED }
    data class Item(val track: Track, val job: Long, val path: String, val state: State, val percent: Int, val bytes: Long)

    var items by mutableStateOf(listOf<Item>()); private set

    private fun prefs(c: Context) = c.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    private fun manager(c: Context) = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    private fun records(c: Context): List<JSONObject> = runCatching {
        val a = JSONArray(prefs(c).getString("records", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }
    }.getOrDefault(emptyList())

    private fun save(c: Context, r: List<JSONObject>) =
        prefs(c).edit().putString("records", JSONArray().also { a -> r.forEach { a.put(it) } }.toString()).commit()

    @Synchronized
    fun refresh(c: Context) {
        items = records(c).map { r ->
            val track = Track.from(r.getJSONObject("track"))
            val job = r.getLong("job")
            val file = File(r.getString("path"))
            var state = State.FAILED
            var percent = 0
            if (r.optBoolean("done") && file.exists()) {
                state = State.DONE; percent = 100
            } else manager(c).query(DownloadManager.Query().setFilterById(job))?.use { q ->
                if (q.moveToFirst()) {
                    val status = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val got = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    percent = if (total > 0) (got * 100 / total).toInt() else 0
                    state = when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> State.DONE
                        DownloadManager.STATUS_FAILED -> State.FAILED
                        else -> State.RUNNING
                    }
                    if (state == State.DONE) markDone(c, track.id)
                }
            }
            Item(track, job, file.path, state, percent, if (file.exists()) file.length() else 0)
        }
    }

    private fun markDone(c: Context, id: String) {
        save(c, records(c).onEach { if (it.getJSONObject("track").getString("id") == id) it.put("done", true) })
    }

    @Synchronized
    fun start(c: Context, track: Track) {
        if (!track.online || !Archive.openLicense(track.license)) return
        remove(c, track.id)
        val name = track.id.hashCode().toUInt().toString() + "." + track.uri.substringAfterLast('.', "mp3")
        val dir = c.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: return
        val file = File(dir, name)
        file.delete()
        val job = manager(c).enqueue(
            DownloadManager.Request(Uri.parse(track.uri))
                .setTitle(track.title)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(file)),
        )
        save(c, records(c) + JSONObject().put("track", track.json()).put("job", job).put("path", file.path))
        refresh(c)
    }

    /** Cancels a running download or deletes a finished one. */
    @Synchronized
    fun remove(c: Context, id: String) {
        val (gone, keep) = records(c).partition { it.getJSONObject("track").getString("id") == id }
        gone.forEach {
            if (!it.optBoolean("done")) manager(c).remove(it.getLong("job"))
            File(it.getString("path")).delete()
        }
        if (gone.isNotEmpty()) { save(c, keep); refresh(c) }
    }

    /** The offline file for a track, if one has finished downloading. */
    fun localUri(c: Context, id: String): Uri? = records(c)
        .firstOrNull { it.optBoolean("done") && it.getJSONObject("track").getString("id") == id }
        ?.let { File(it.getString("path")) }?.takeIf { it.exists() }?.let { Uri.fromFile(it) }
}
