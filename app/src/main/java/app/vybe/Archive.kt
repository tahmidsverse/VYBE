package app.vybe

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Recording(val id: String, val title: String, val artist: String, val license: String) {
    val art get() = Archive.art(id)
}

/** Internet Archive public search and metadata. Only items with a Creative Commons or public domain licence are used. */
object Archive {
    fun art(id: String) = "https://archive.org/services/img/$id"

    fun openLicense(url: String) = url.contains("creativecommons.org/", ignoreCase = true)

    suspend fun search(text: String): List<Recording> {
        val words = text.replace(Regex("""[^\p{L}\p{M}\p{N} ]"""), " ").trim()
        val match = if (words.isEmpty()) "collection:netlabels"
        else words.split(Regex(" +")).joinToString(" AND ", "(", ")") { "(title:\"$it\" OR creator:\"$it\" OR subject:\"$it\")" }
        val q = "mediatype:audio AND licenseurl:*creativecommons* AND $match"
        val url = "https://archive.org/advancedsearch.php?q=" + URLEncoder.encode(q, "UTF-8") +
            "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=licenseurl&sort[]=downloads+desc&rows=40&output=json"
        return parseSearch(get(url))
    }

    fun parseSearch(body: String): List<Recording> {
        val docs = JSONObject(body).getJSONObject("response").getJSONArray("docs")
        return (0 until docs.length()).map { docs.getJSONObject(it) }.mapNotNull { d ->
            val license = text(d, "licenseurl")
            if (!openLicense(license)) null
            else Recording(d.getString("identifier"), text(d, "title").ifEmpty { d.getString("identifier") }, text(d, "creator"), license)
        }
    }

    suspend fun tracks(id: String): List<Track> =
        parseItem(id, get("https://archive.org/metadata/" + Uri.encode(id))) { Uri.encode(it, "/") }

    fun parseItem(id: String, body: String, encode: (String) -> String): List<Track> {
        val root = JSONObject(body)
        if (root.optBoolean("is_dark")) return emptyList()
        val meta = root.optJSONObject("metadata") ?: return emptyList()
        val license = text(meta, "licenseurl")
        if (!openLicense(license)) return emptyList()
        val files = root.optJSONArray("files") ?: JSONArray()
        val all = (0 until files.length()).map { files.getJSONObject(it) }.filterNot { it.optString("private") == "true" }
        // One format per item, so the same song is not listed twice.
        val audio = listOf<(String) -> Boolean>(
            { it.contains("MP3", true) }, { it.contains("Ogg Vorbis", true) }, { it.contains("Flac", true) },
        ).firstNotNullOfOrNull { wanted -> all.filter { wanted(it.optString("format")) }.takeIf { it.isNotEmpty() } }.orEmpty()
        return audio.distinctBy { it.getString("name").substringBeforeLast('.').removeSuffix("_vbr") }
            .sortedWith(compareBy({ it.optString("track").substringBefore('/').toIntOrNull() ?: Int.MAX_VALUE }, { it.getString("name") }))
            .map { f ->
                val name = f.getString("name")
                Track(
                    id = "ia:$id/$name",
                    uri = "https://archive.org/download/$id/" + encode(name),
                    title = text(f, "title").ifEmpty { name.substringAfterLast('/').substringBeforeLast('.') },
                    artist = text(f, "artist").ifEmpty { text(f, "creator") }.ifEmpty { text(meta, "creator") },
                    album = text(meta, "title"),
                    art = art(id),
                    archiveId = id,
                    license = license,
                )
            }
    }

    private fun text(o: JSONObject, key: String): String = when (val v = o.opt(key)) {
        is JSONArray -> (0 until v.length()).joinToString(", ") { v.getString(it) }
        null, JSONObject.NULL -> ""
        else -> v.toString()
    }

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "VYBE/2.0 (Android music player)")
        try {
            if (c.responseCode != 200) throw IOException("Internet Archive returned ${c.responseCode}")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
