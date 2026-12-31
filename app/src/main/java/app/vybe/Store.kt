package app.vybe

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Small persistent state: likes, playlists, history, hidden folders and the playback queue. */
object Store {
    private lateinit var prefs: SharedPreferences

    var liked by mutableStateOf(listOf<Track>()); private set
    var recent by mutableStateOf(listOf<Track>()); private set
    var playlists by mutableStateOf(mapOf<String, List<Track>>()); private set
    var hiddenFolders by mutableStateOf(setOf<String>()); private set

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("vybe", Context.MODE_PRIVATE)
        liked = tracks("liked")
        recent = tracks("recent")
        playlists = runCatching {
            val o = JSONObject(prefs.getString("playlists", "{}")!!)
            o.keys().asSequence().associateWith { Track.list(o.getJSONArray(it)) }
        }.getOrDefault(emptyMap())
        hiddenFolders = prefs.getStringSet("hidden", emptySet())!!.toSet()
    }

    private fun tracks(key: String) =
        runCatching { Track.list(JSONArray(prefs.getString(key, "[]"))) }.getOrDefault(emptyList())

    private fun put(key: String, value: String) = prefs.edit().putString(key, value).apply()

    fun isLiked(id: String) = liked.any { it.id == id }
    fun toggleLike(t: Track) {
        liked = if (isLiked(t.id)) liked.filterNot { it.id == t.id } else listOf(t) + liked
        put("liked", Track.array(liked).toString())
    }

    fun played(t: Track) {
        recent = (listOf(t) + recent.filterNot { it.id == t.id }).take(30)
        put("recent", Track.array(recent).toString())
    }

    private fun savePlaylists(p: Map<String, List<Track>>) {
        playlists = p
        put("playlists", JSONObject().also { o -> p.forEach { (k, v) -> o.put(k, Track.array(v)) } }.toString())
    }

    fun createPlaylist(name: String) {
        if (name.isNotBlank() && name !in playlists) savePlaylists(playlists + (name to emptyList()))
    }
    fun deletePlaylist(name: String) = savePlaylists(playlists - name)
    fun addToPlaylist(name: String, t: Track) {
        val list = playlists[name].orEmpty()
        if (list.none { it.id == t.id }) savePlaylists(playlists + (name to list + t))
    }
    fun removeFromPlaylist(name: String, id: String) =
        savePlaylists(playlists + (name to playlists[name].orEmpty().filterNot { it.id == id }))

    fun setFolderHidden(folder: String, hidden: Boolean) {
        hiddenFolders = if (hidden) hiddenFolders + folder else hiddenFolders - folder
        prefs.edit().putStringSet("hidden", hiddenFolders).apply()
    }

    data class Queue(val tracks: List<Track>, val index: Int, val position: Long, val shuffle: Boolean, val repeat: Int)

    fun saveQueue(q: Queue) = put(
        "queue",
        JSONObject().put("tracks", Track.array(q.tracks)).put("index", q.index).put("position", q.position)
            .put("shuffle", q.shuffle).put("repeat", q.repeat).toString(),
    )

    fun queue(): Queue? = runCatching {
        val o = JSONObject(prefs.getString("queue", null)!!)
        Queue(Track.list(o.getJSONArray("tracks")), o.getInt("index"), o.getLong("position"),
            o.getBoolean("shuffle"), o.getInt("repeat")).takeIf { it.tracks.isNotEmpty() }
    }.getOrNull()
}
