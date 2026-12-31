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
) {
    val online get() = archiveId.isNotEmpty()

    fun json(): JSONObject = JSONObject().put("id", id).put("uri", uri).put("title", title)
        .put("artist", artist).put("album", album).put("art", art).put("folder", folder)
        .put("archiveId", archiveId).put("license", license)

    companion object {
        fun from(o: JSONObject) = Track(
            o.getString("id"), o.getString("uri"), o.optString("title"), o.optString("artist"),
            o.optString("album"), o.optString("art"), o.optString("folder"),
            o.optString("archiveId"), o.optString("license"),
        )

        fun list(a: JSONArray) = (0 until a.length()).map { from(a.getJSONObject(it)) }
        fun array(t: List<Track>) = JSONArray().also { a -> t.forEach { a.put(it.json()) } }
    }
}
