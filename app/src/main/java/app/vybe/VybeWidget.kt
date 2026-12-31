package app.vybe

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.view.KeyEvent
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi

@OptIn(UnstableApi::class)
class VybeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Store.init(context)
        val q = Store.queue()
        show(context, q?.tracks?.getOrNull(q.index), false, null)
    }

    companion object {
        fun show(context: Context, track: Track?, playing: Boolean, art: Bitmap?) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, VybeWidget::class.java))
            if (ids.isEmpty()) return
            val v = RemoteViews(context.packageName, R.layout.widget)
            v.setTextViewText(R.id.title, track?.title ?: "VYBE")
            v.setTextViewText(R.id.artist, track?.artist?.ifEmpty { "Unknown artist" } ?: "Music without limits.")
            if (art != null) v.setImageViewBitmap(R.id.art, Bitmap.createScaledBitmap(art, 256, 256, true))
            else v.setImageViewResource(R.id.art, R.drawable.logo_foreground)
            v.setImageViewResource(R.id.play, if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).putExtra("nowPlaying", true),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.root, open)
            // With an empty queue there is nothing to control, so the buttons open the app.
            v.setOnClickPendingIntent(R.id.prev, if (track == null) open else key(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS, false))
            v.setOnClickPendingIntent(R.id.play, if (track == null) open else key(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, !playing))
            v.setOnClickPendingIntent(R.id.next, if (track == null) open else key(context, KeyEvent.KEYCODE_MEDIA_NEXT, false))
            manager.updateAppWidget(ids, v)
        }

        /** Sends a real media button press to the MediaSession service. */
        private fun key(context: Context, code: Int, foreground: Boolean): PendingIntent {
            val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
                .setComponent(ComponentName(context, PlaybackService::class.java))
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val request = code * 2 + if (foreground) 1 else 0
            return if (foreground && Build.VERSION.SDK_INT >= 26) PendingIntent.getForegroundService(context, request, intent, flags)
            else PendingIntent.getService(context, request, intent, flags)
        }
    }
}
