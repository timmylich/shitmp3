package io.github.timmylich.shitmp3.media

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.timmylich.shitmp3.MainActivity
import io.github.timmylich.shitmp3.R
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.lib.Covers
import io.github.timmylich.shitmp3.lib.appScope
import io.github.timmylich.shitmp3.tr
import kotlinx.coroutines.launch

/** Home-screen widget: cover, title, artist, back / play / forward. The service refreshes it on every track or play-state change. */
class WidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widget.update(context)

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    val p = Fx.player ?: return
    when (intent.action) {
      ACTION_PREV -> p.seekToPrevious()
      ACTION_NEXT -> p.seekToNext()
      ACTION_PLAY -> if (p.isPlaying) p.pause() else { if (p.playbackState == androidx.media3.common.Player.STATE_IDLE) p.prepare(); p.play() }
    }
  }

  companion object {
    const val ACTION_PREV = "io.github.timmylich.shitmp3.widget.PREV"
    const val ACTION_PLAY = "io.github.timmylich.shitmp3.widget.PLAY"
    const val ACTION_NEXT = "io.github.timmylich.shitmp3.widget.NEXT"
  }
}

object Widget {
  private var artwork: kotlinx.coroutines.Job? = null
  fun update(ctx: Context) {
    artwork?.cancel()
    val app = ctx.applicationContext
    val manager = AppWidgetManager.getInstance(app)
    val ids = manager.getAppWidgetIds(ComponentName(app, WidgetProvider::class.java))
    if (ids.isEmpty()) return
    val p = Fx.player
    val t = Store.track(p?.currentMediaItem?.mediaId)
    val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    fun action(a: String, code: Int) = PendingIntent.getBroadcast(app, code, Intent(app, WidgetProvider::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)
    val v = RemoteViews(app.packageName, R.layout.widget).apply {
      setTextViewText(R.id.w_title, t?.title ?: "Shit MP3")
      setTextViewText(R.id.w_artist, t?.artist?.ifEmpty { tr("Неизвестный исполнитель") } ?: tr("Ничего не играет"))
      setImageViewResource(R.id.w_play, if (p?.isPlaying == true) R.drawable.ic_w_pause else R.drawable.ic_w_play)
      setOnClickPendingIntent(R.id.w_root, open)
      // Without a running player there is nothing to control: the buttons open the app.
      setOnClickPendingIntent(R.id.w_prev, if (p != null) action(WidgetProvider.ACTION_PREV, 1) else open)
      setOnClickPendingIntent(R.id.w_play, if (p != null) action(WidgetProvider.ACTION_PLAY, 2) else open)
      setOnClickPendingIntent(R.id.w_next, if (p != null) action(WidgetProvider.ACTION_NEXT, 3) else open)
      setImageViewResource(R.id.w_cover, R.drawable.cover_placeholder)
    }
    manager.updateAppWidget(ids, v)
    if (t != null) artwork = appScope.launch {
      val b = Covers.load(app, t, 240) ?: return@launch
      v.setImageViewBitmap(R.id.w_cover, b)
      manager.updateAppWidget(ids, v)
    }
  }
}
