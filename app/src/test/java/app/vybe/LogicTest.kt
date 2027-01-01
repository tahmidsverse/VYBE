package app.vybe

import org.junit.Assert.*
import org.junit.Test

class LogicTest {
    @Test fun whatsappAudioIsExcluded() {
        listOf(
            "WhatsApp/Media/WhatsApp Voice Notes/202701/",
            "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/",
            "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Audio/",
            "Music/WhatsApp Audio/",
        ).forEach { assertTrue(it, Filter.isMessageAudio(it, "a.opus")) }
        assertTrue(Filter.isMessageAudio("Download/", "PTT-20270101-WA0001.opus"))
        assertTrue(Filter.isMessageAudio("Music/", "AUD-20270101-WA0002.mp3"))
    }

    @Test fun normalMusicIsKept() {
        assertFalse(Filter.isMessageAudio("Music/", "song.mp3"))
        assertFalse(Filter.isMessageAudio("Download/What's Up/", "Aud - Track.mp3"))
    }

    @Test fun onlyOpenLicensedItemsAreUsed() {
        val body = """{"response":{"docs":[
          {"identifier":"a","title":"A","creator":["X","Y"],"licenseurl":"http://creativecommons.org/licenses/by/3.0/"},
          {"identifier":"b","title":"B"}]}}"""
        val r = Archive.parseSearch(body)
        assertEquals(listOf("a"), r.map { it.id })
        assertEquals("X, Y", r[0].artist)
        assertTrue(Archive.parseItem("b", """{"metadata":{},"files":[{"name":"x.mp3","format":"VBR MP3"}]}""") { it }.isEmpty())
    }

    @Test fun itemFilesResolveOncePerSongInTrackOrder() {
        val body = """{"metadata":{"title":"Album","creator":"X","licenseurl":"https://creativecommons.org/publicdomain/zero/1.0/"},
          "files":[{"name":"2.mp3","format":"VBR MP3","track":"2"},{"name":"1.mp3","format":"VBR MP3","track":"1/2"},
          {"name":"1.ogg","format":"Ogg Vorbis"},{"name":"c.jpg","format":"JPEG"},{"name":"p.mp3","format":"VBR MP3","private":"true"}]}"""
        val t = Archive.parseItem("id", body) { it }
        assertEquals(listOf("https://archive.org/download/id/1.mp3", "https://archive.org/download/id/2.mp3"), t.map { it.uri })
    }

    @Test fun youtubeTrackRoundTripsThroughJson() {
        val t = Track("yt:abc", "vybe://yt/abc", "Song", "Artist", videoId = "abc")
        val back = Track.from(t.json())
        assertEquals("abc", back.videoId)
        assertTrue(back.youtube)
        assertFalse(back.online)
    }
}
