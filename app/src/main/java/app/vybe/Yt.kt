package app.vybe

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.YoutubeSearchExtractor
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Minimal NewPipe downloader using HttpURLConnection. */
class VybeDownloader : Downloader() {
    override fun execute(request: Request): Response {
        val conn = URL(request.url()).openConnection() as HttpURLConnection
        conn.requestMethod = request.httpMethod()
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        request.headers().forEach { (k, values) ->
            if (!k.equals("Accept-Encoding", true)) {
                values.forEach { conn.addRequestProperty(k, it) }
            }
        }
        val body = request.dataToSend()
        if (body != null && body.isNotEmpty()) {
            conn.doOutput = true
            conn.outputStream.use { it.write(body) }
        }
        val code = conn.responseCode
        val stream = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?: ByteArrayInputStream(ByteArray(0))
        val headers = HashMap<String, List<String>>()
        for ((k, v) in conn.headerFields) {
            if (k != null) headers[k] = v
        }
        return Response(code, conn.responseMessage.orEmpty(), headers, stream, conn.url.toString())
    }

    override fun executeAsync(request: Request, callback: Downloader.AsyncCallback) {
        Thread {
            try {
                callback.onSuccess(execute(request))
            } catch (e: Exception) {
                callback.onError(e)
            }
        }.start()
    }
}

/** YouTube Music search. Streams resolve lazily at playback time. */
object Yt {
    val downloader = VybeDownloader()

    init {
        NewPipe.init(downloader, Localization("en", "US"))
    }

    fun ensureInit() = Unit

    suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.youtube.com/results?search_query=$q"
        val extractor = YoutubeSearchExtractor(downloader, url, emptyList())
        extractor.fetchPage()
        extractor.initialPage.items.mapNotNull { raw ->
            val item = raw as? StreamInfoItem ?: return@mapNotNull null
            val id = Uri.parse(item.url).getQueryParameter("v") ?: return@mapNotNull null
            if (item.duration <= 0) return@mapNotNull null
            Track(
                id = "yt:$id",
                uri = "vybe://yt/$id",
                title = item.name,
                artist = item.uploaderName ?: "",
                art = item.thumbnailUrl?.takeIf { it.isNotBlank() }
                    ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                videoId = id,
            )
        }.take(20)
    }
}

/** Resolves a video id to a fresh audio URL. Never persist URLs; they expire. */
object YtStreams {
    private data class Entry(val url: String, val expiresAt: Long)
    private val cache = ConcurrentHashMap<String, Entry>()
    private const val TTL_MS = 90 * 60 * 1000L

    @Throws(IOException::class)
    fun resolve(videoId: String): String {
        Yt.ensureInit()
        val now = System.currentTimeMillis()
        cache[videoId]?.let { if (now < it.expiresAt) return it.url }
        try {
            val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
            val audio = info.audioStreams
                .filter { !it.content.isNullOrBlank() }
                .maxByOrNull { it.bitrate }
                ?: throw IOException("No audio stream for $videoId")
            val url = audio.content ?: throw IOException("No audio stream for $videoId")
            cache[videoId] = Entry(url, now + TTL_MS)
            return url
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("YouTube resolve failed for $videoId", e)
        }
    }

    fun invalidate(videoId: String) {
        cache.remove(videoId)
    }
}
