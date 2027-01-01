package app.vybe

import org.json.JSONArray
import org.json.JSONObject

/** One playable recording, local or online. */
data class Track(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val art: String = "",
    val folder: String = "",
    /** Internet Archive identifier; empty for files on the phone. */
    val archiveId: String = "",
    val license: String = "",
    /** YouTube video id; empty unless this is a YouTube Music track. */
    val videoId: String = "",
) {
    val online get() = archiveId.isNotEmpty()
    val youtube get() = videoId.isNotEmpty()

    fun json(): JSONObject = JSONObject().put("id", id).put("uri", uri).put("title", title)
        .put("artist", artist).put("album", album).put("art", art).put("folder", folder)
        .put("archiveId", archiveId).put("license", license).put("videoId", videoId)

    companion object {
        fun from(o: JSONObject) = Track(
            id = o.getString("id"),
            uri = o.getString("uri"),
            title = o.optString("title"),
            artist = o.optString("artist"),
            album = o.optString("album"),
            art = o.optString("art"),
            folder = o.optString("folder"),
            archiveId = o.optString("archiveId"),
            license = o.optString("license"),
            videoId = o.optString("videoId"),
        )

        fun list(a: JSONArray) = (0 until a.length()).map { from(a.getJSONObject(it)) }
        fun array(t: List<Track>) = JSONArray().also { a -> t.forEach { a.put(it.json()) } }
    }
}
