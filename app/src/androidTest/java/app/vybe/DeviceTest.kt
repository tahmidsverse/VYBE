package app.vybe

import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    @get:Rule val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.READ_MEDIA_AUDIO, android.Manifest.permission.POST_NOTIFICATIONS,
    )
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context: Context = inst.targetContext

    private fun wav(seconds: Int): ByteArray {
        val rate = 8000
        val data = rate * 2 * seconds
        val b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(data)
        for (i in 0 until rate * seconds) b.putShort(((i % 40) * 200 - 4000).toShort())
        return b.array()
    }

    private fun waitFor(what: String, seconds: Int = 30, check: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) {
            if (check()) return
            Thread.sleep(200)
        }
        fail("Timed out: $what")
    }

    private fun <T> main(block: () -> T): T {
        var out: T? = null
        inst.runOnMainSync { out = block() }
        @Suppress("UNCHECKED_CAST") return out as T
    }

    private fun connect(): MediaController {
        val f = main {
            MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
        }
        return f.get()
    }

    private fun local(name: String): Track {
        val file = File(context.filesDir, "$name.wav").apply { writeBytes(wav(20)) }
        return Track("test:$name", Uri.fromFile(file).toString(), name, "Tester")
    }

    @Test fun localPlaybackQueueNotificationAndMediaButtons() {
        Store.init(context)
        val activity = ActivityScenario.launch(MainActivity::class.java)
        val c = connect()
        val list = listOf(local("one"), local("two"), local("three"))
        main { c.setMediaItems(list.map { it.mediaItem(context) }); c.prepare(); c.play() }
        waitFor("position advances") { main { c.isPlaying && c.currentPosition > 1000 } }
        main { c.seekToNext() }
        waitFor("next track") { main { c.currentMediaItem?.mediaId == "test:two" } }
        main { c.moveMediaItem(2, 0); c.shuffleModeEnabled = true; c.repeatMode = Player.REPEAT_MODE_ALL }
        waitFor("queue saved") {
            Store.queue()?.let { it.tracks.first().id == "test:three" && it.shuffle && it.repeat == Player.REPEAT_MODE_ALL } == true
        }
        val notifications = context.getSystemService(NotificationManager::class.java)
        waitFor("media notification") { notifications.activeNotifications.isNotEmpty() }
        // Background: leave the app, music keeps going.
        activity.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        inst.uiAutomation.executeShellCommand("input keyevent KEYCODE_HOME").close()
        val before = main { c.currentPosition }
        Thread.sleep(3000)
        assertTrue(main { c.isPlaying && c.currentPosition > before })
        // The same media button intent the widget sends.
        context.startService(
            Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(ComponentName(context, PlaybackService::class.java))
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)),
        )
        waitFor("widget button pauses") { main { !c.isPlaying } }
        // Hardware / Bluetooth style key through the system.
        inst.uiAutomation.executeShellCommand("cmd media_session dispatch play").close()
        waitFor("system media key resumes") { main { c.isPlaying } }
        main { c.pause(); c.release() }
    }

    @Test fun widgetIsOfferedToTheLauncher() {
        val providers = AppWidgetManager.getInstance(context).installedProviders
        assertTrue(providers.any { it.provider.packageName == context.packageName })
    }

    @Test fun libraryLeavesOutWhatsAppAudio() {
        fun insert(folder: String, name: String): Uri {
            val uri = context.contentResolver.insert(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/x-wav")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, folder)
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                },
            )!!
            context.contentResolver.openOutputStream(uri)!!.use { it.write(wav(2)) }
            return uri
        }
        val stamp = System.currentTimeMillis()
        val good = insert("Music/VybeTest/", "keep$stamp.wav")
        val bad = listOf(
            insert("Music/WhatsApp Audio/", "voice$stamp.wav"),
            insert("Music/WhatsApp Voice Notes/", "note$stamp.wav"),
        )
        try {
            fun ids() = Library.scan(context).map { it.uri }
            waitFor("kept song listed") { good.toString() in ids() }
            bad.forEach { assertFalse(it.toString() in ids()) }
            // Excluded files are still there, untouched.
            bad.forEach { u -> assertTrue(context.contentResolver.openInputStream(u)!!.use { it.read() } == 'R'.code) }
        } finally {
            (bad + good).forEach { context.contentResolver.delete(it, null, null) }
        }
    }

    private fun onlineTrack(): Track = runBlocking {
        val found = Archive.search("jazz")
        assertTrue("search returned nothing", found.isNotEmpty())
        found.take(10).firstNotNullOf { r -> Archive.tracks(r.id).firstOrNull() }
    }

    @Test fun onlineSearchStreamsRealAudio() {
        val track = onlineTrack()
        ActivityScenario.launch(MainActivity::class.java).use {
            val c = connect()
            main { c.setMediaItems(listOf(track.mediaItem(context))); c.prepare(); c.play() }
            waitFor("stream plays ${track.uri}", 90) { main { c.isPlaying && c.currentPosition > 2000 } }
            main { c.pause(); c.release() }
        }
    }

    @Test fun downloadFinishesAndResolvesOffline() {
        val track = onlineTrack()
        Downloads.start(context, track)
        try {
            waitFor("download ${track.uri}", 180) {
                Downloads.refresh(context)
                Downloads.items.any { it.track.id == track.id && it.state == Downloads.State.DONE && it.bytes > 1000 }
            }
            assertEquals("file", Downloads.localUri(context, track.id)?.scheme)
        } finally {
            Downloads.remove(context, track.id)
        }
        assertNull(Downloads.localUri(context, track.id))
    }

    @get:Rule val compose = createEmptyComposeRule()

    @Test fun screenshots() {
        val out = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        ActivityScenario.launch(MainActivity::class.java).use {
            val c = connect()
            main { c.setMediaItems(listOf(local("Sample track").mediaItem(context))); c.prepare(); c.play() }
            fun shot(name: String) {
                compose.mainClock.advanceTimeBy(500)
                Thread.sleep(1500)
                val bitmap = inst.uiAutomation.takeScreenshot() ?: return
                File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            Thread.sleep(8000)
            shot("1-home")
            for ((i, tab) in listOf("Search", "Library", "Downloads").withIndex()) {
                compose.onNodeWithText(tab).performClick()
                shot("${i + 2}-$tab")
            }
            compose.onNodeWithText("Sample track").performClick()
            shot("5-player")
            main { c.pause(); c.release() }
        }
    }
}
