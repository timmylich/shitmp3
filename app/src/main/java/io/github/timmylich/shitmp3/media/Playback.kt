package io.github.timmylich.shitmp3.media

import io.github.timmylich.shitmp3.tr

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import android.os.SystemClock
import androidx.compose.runtime.mutableLongStateOf
import io.github.timmylich.shitmp3.lib.LrcLib
import io.github.timmylich.shitmp3.lib.mmss
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.timmylich.shitmp3.R
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track

/** Steps of the "repeat this track N more times" button. */
val REPEAT_STEPS = listOf(0, 1, 2, 3, 5)

/** Order mode and the per-track repeat countdown; shared by the notification and the app (same process). */
object Modes {
  var repeatLeft by mutableIntStateOf(0)
  /** Repeat mode to restore when the countdown ends. */
  var savedRepeat = Player.REPEAT_MODE_OFF

  /** Shuffle → album on repeat → one track on repeat → shuffle. */
  fun cycleMode(p: Player) {
    val repeat = if (repeatLeft > 0) savedRepeat else p.repeatMode
    val (shuffle, next) = when {
      repeat == Player.REPEAT_MODE_ONE -> true to Player.REPEAT_MODE_ALL
      p.shuffleModeEnabled -> false to Player.REPEAT_MODE_ALL
      else -> false to Player.REPEAT_MODE_ONE
    }
    p.shuffleModeEnabled = shuffle
    if (repeatLeft > 0) savedRepeat = next else p.repeatMode = next
  }

  /** Queue order (ids) from before shuffle was turned on, to put it back. */
  private var unshuffled: List<String> = emptyList()

  fun reset() {
    unshuffled = emptyList()
    repeatLeft = 0
    savedRepeat = Player.REPEAT_MODE_OFF
  }

  /** Shuffle on: the current track stays and everything else follows it in one random order. Off: the old order is back.
   *  The current item is never removed, so playback goes on uninterrupted. */
  fun arrange(p: Player, on: Boolean) {
    val n = p.mediaItemCount
    val ci = p.currentMediaItemIndex
    val items = (0 until n).map { p.getMediaItemAt(it) }
    if (on) unshuffled = items.map { it.mediaId }
    if (n < 2 || ci !in items.indices) return
    val cur = items[ci]
    val order = if (on) listOf(cur) + items.filterIndexed { i, _ -> i != ci }.shuffled()
    else {
      val rank = HashMap<String, Int>()
      unshuffled.forEachIndexed { i, id -> rank.putIfAbsent(id, i) }
      items.sortedBy { rank[it.mediaId] ?: Int.MAX_VALUE }
    }
    val at = order.indexOfFirst { it === cur }
    if (ci + 1 < n) p.removeMediaItems(ci + 1, n)
    if (ci > 0) p.removeMediaItems(0, ci)
    p.addMediaItems(0, order.subList(0, at))
    p.addMediaItems(order.subList(at + 1, order.size))
  }

  /** 0 → 1 → 2 → 3 → 5 → 0 more plays of the current track. */
  fun cycleRepeatN(p: Player) {
    val next = REPEAT_STEPS[(REPEAT_STEPS.indexOf(repeatLeft).coerceAtLeast(0) + 1) % REPEAT_STEPS.size]
    if (repeatLeft == 0 && next > 0) savedRepeat = p.repeatMode
    repeatLeft = next
    p.repeatMode = if (next > 0) Player.REPEAT_MODE_ONE else savedRepeat
  }
}

/** UI side: a MediaController plus the state Compose reads. */
object Playback {
  var controller by mutableStateOf<MediaController?>(null); private set
  var currentId by mutableStateOf<String?>(null); private set
  /** Wants to play: stays true while buffering after a seek, so the button does not flicker. */
  var playing by mutableStateOf(false); private set
  var shuffle by mutableStateOf(false); private set
  var repeat by mutableStateOf(Player.REPEAT_MODE_OFF); private set
  /** Ids after the current one in play order (shuffle respected). */
  var queue by mutableStateOf<List<String>>(emptyList()); private set
  /** Direction of the last track change: 1 forward, -1 back (for the slide animation). */
  var dir by mutableIntStateOf(1); private set
  private var pendingDir: Int? = null

  /** Artwork for tracks without a cover (see [item]). */
  var placeholder: Uri? = null; private set

  private var connection: ListenableFuture<MediaController>? = null

  fun disconnect() {
    val future = connection
    connection = null
    controller = null
    currentId = null
    playing = false
    queue = emptyList()
    pendingDir = null
    if (future != null) MediaController.releaseFuture(future)
  }

  fun connect(ctx: Context) {
    if (connection != null) return
    val app = ctx.applicationContext
    placeholder = Uri.parse("android.resource://${app.packageName}/${R.drawable.cover_placeholder}")
    // Application context: an Activity-bound connection is torn down with the Activity and crashes on release.
    val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
    val future = MediaController.Builder(app, token).setListener(object : MediaController.Listener {
      override fun onDisconnected(controller: MediaController) {
        if (Playback.controller === controller) disconnect()
      }
    }).buildAsync()
    connection = future
    future.addListener({
      if (connection !== future) return@addListener
      val c = runCatching { future.get() }.getOrElse {
        connection = null
        Log.e("Playback", "Controller connection failed", it)
        return@addListener
      }
      c.addListener(object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync()
      })
      controller = c
      sync()
    }, ContextCompat.getMainExecutor(app))
  }

  private fun sync() {
    val c = controller ?: return
    val id = c.currentMediaItem?.mediaId
    if (id != currentId) {
      dir = pendingDir ?: 1
      pendingDir = null
      if (id != null) LrcLib.auto(id)
    }
    currentId = id
    playing = c.playWhenReady && c.playbackState != Player.STATE_ENDED && c.playbackState != Player.STATE_IDLE
    shuffle = c.shuffleModeEnabled
    repeat = c.repeatMode
    val out = mutableListOf<String>()
    val tl = c.currentTimeline
    var i = c.currentMediaItemIndex
    while (!tl.isEmpty && out.size < 200) {
      i = tl.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, false)
      if (i == C.INDEX_UNSET) break
      out += c.getMediaItemAt(i).mediaId
    }
    queue = out
  }

  /** With [shuffle] the tapped track plays first and the rest of [list] follows in random order. */
  fun play(list: List<Track>, index: Int, shuffle: Boolean = controller?.shuffleModeEnabled == true) {
    val c = controller ?: return
    if (index !in list.indices) return
    pendingDir = 1
    if (c.shuffleModeEnabled) c.shuffleModeEnabled = false
    c.setMediaItems(list.map { it.item() }, index, 0)
    c.prepare()
    c.play()
    if (shuffle) c.shuffleModeEnabled = true
  }

  fun playNext(t: Track) {
    val c = controller ?: return
    if (c.mediaItemCount == 0) play(listOf(t), 0) else c.addMediaItem(c.currentMediaItemIndex + 1, t.item())
  }

  /** Moves the [from]-th upcoming track to position [to] of the upcoming list (play order is always item order). */
  fun moveInQueue(from: Int, to: Int) {
    val c = controller ?: return
    val base = c.currentMediaItemIndex + 1
    if (base + maxOf(from, to) >= c.mediaItemCount) return
    c.moveMediaItem(base + from, base + to)
  }

  fun jumpTo(offset: Int, id: String) {
    val c = controller ?: return
    val i = c.currentMediaItemIndex + 1 + offset
    if (i !in 0 until c.mediaItemCount || c.getMediaItemAt(i).mediaId != id) return
    pendingDir = 1
    c.seekTo(i, 0)
    c.play()
  }

  fun toggle() = controller?.let { if (it.playWhenReady && it.playbackState != Player.STATE_ENDED) it.pause() else { if (it.playbackState == Player.STATE_IDLE) it.prepare(); if (it.playbackState == Player.STATE_ENDED) it.seekTo(0); it.play() } }
  fun next() = controller?.let { pendingDir = 1; it.seekToNext() }
  fun prev() = controller?.let { pendingDir = -1; it.seekToPrevious() }
  // The session shows the shade wall-clock time (see NextUpPlayer); the app works in track time, straight from the player.
  val clipStartMs: Long get() = Fx.player?.currentMediaItem?.clippingConfiguration?.startPositionMs ?: 0L
  val positionMs: Long get() = Fx.player?.currentPosition ?: controller?.currentPosition ?: 0L
  val durationMs: Long get() = (Fx.player?.duration ?: controller?.duration ?: 0L).coerceAtLeast(0L)
  fun seek(ms: Long) { Fx.player?.seekTo(ms) ?: controller?.seekTo(ms) }

  /** Swipe-away of the mini player: stop and forget the queue. */
  fun stop() = controller?.let { it.stop(); it.clearMediaItems() }
  fun toggleShuffle() = controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
  fun cycleRepeat() = controller?.let {
    it.repeatMode = when (it.repeatMode) {
      Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
      Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
      else -> Player.REPEAT_MODE_OFF
    }
  }

  /** Same button as in the notification. */
  fun cycleRepeatN() = controller?.sendCustomCommand(CMD_REPEAT_N, Bundle.EMPTY)

  /** Same effects for several tracks at once. */
  fun setEffects(tracks: List<Track>, speed: Float, reverb: Float) {
    val ids = tracks.mapTo(HashSet()) { it.id }
    Store.update { d -> d.copy(tracks = d.tracks.map { if (it.id in ids) it.copy(speed = speed, reverb = reverb) else it }) }
    if (speed != 1f || reverb > 0f) Store.settings { it.copy(lastSpeed = speed, lastReverb = reverb) }
    if (currentId in ids) Fx.applyTrack()
  }

  /** Player-wide effects for tracks without their own. */
  fun setGlobalEffects(speed: Float, reverb: Float) {
    Store.settings { it.copy(globalSpeed = speed, globalReverb = reverb) }
    Fx.applyTrack()
  }

  /** Plays the given tracks right after the current one, in this order. */
  fun playNext(tracks: List<Track>) {
    val c = controller ?: return
    if (tracks.isEmpty()) return
    if (c.mediaItemCount == 0) play(tracks, 0) else c.addMediaItems(c.currentMediaItemIndex + 1, tracks.map { it.item() })
  }

  /** Effects while a slider moves: heard at once, saved by [setEffects] when the finger lifts. */
  fun tryEffects(t: Track, speed: Float, reverb: Float) {
    if (currentId == t.id) Fx.live(speed, reverb)
  }
}

/** What needs a look at the clock while playing: sleep timer, A-B loop, fades and loudness levelling. Runs with the service's player. */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
object Clock {
  /** Sleep timer: SystemClock.elapsedRealtime() to stop at; 0 = off. */
  var sleepAt by mutableLongStateOf(0L)
  /** Sleep timer "after this track". */
  var sleepAfterTrack by mutableStateOf(false)
  /** A-B loop in track time; -1 = not set. */
  var loopA by mutableLongStateOf(-1L)
  var loopB by mutableLongStateOf(-1L)
  /** Volume factor from loudness levelling. */
  var level = 1f
  private const val SLEEP_FADE = 30_000L

  fun sleepIn(minutes: Int) {
    sleepAfterTrack = false
    Fx.player?.pauseAtEndOfMediaItems = false
    sleepAt = SystemClock.elapsedRealtime() + minutes * 60_000L
  }

  fun sleepAtTrackEnd() {
    sleepAt = 0
    sleepAfterTrack = true
    Fx.player?.pauseAtEndOfMediaItems = true
  }

  fun sleepOff() {
    sleepAt = 0
    sleepAfterTrack = false
    Fx.player?.pauseAtEndOfMediaItems = false
  }

  /** Mark A → mark B → off. Returns what to show. */
  fun cycleLoop(): String {
    val p = Fx.player ?: return ""
    val pos = p.currentPosition
    return when {
      loopA < 0 -> { loopA = pos; tr("Начало куска: {0}. Нажмите ещё раз в конце", mmss(pos)) }
      loopB < 0 && pos > loopA + 500 -> { loopB = pos; p.seekTo(loopA); tr("Повтор куска {0} – {1}", mmss(loopA), mmss(pos)) }
      loopB < 0 -> { loopA = pos; tr("Начало куска: {0}. Нажмите ещё раз в конце", mmss(pos)) }
      else -> { clearLoop(); tr("Повтор куска выключен") }
    }
  }

  fun clearLoop() { loopA = -1; loopB = -1 }

  fun tick(p: ExoPlayer) {
    var v = level
    if (sleepAt > 0) {
      val left = sleepAt - SystemClock.elapsedRealtime()
      if (left <= 0) { sleepAt = 0; p.pause(); p.volume = level; return }
      // The last half minute fades out, so falling asleep is not cut short by silence.
      if (left < SLEEP_FADE) v *= left / SLEEP_FADE.toFloat()
    }
    val pos = p.currentPosition
    if (loopA >= 0 && loopB > loopA && pos >= loopB) p.seekTo(loopA)
    val dur = p.duration
    val fade = (Store.data.settings.fadeSec * 1000 * p.playbackParameters.speed).toLong()
    if (fade > 0 && dur > 0 && loopB < 0 && p.repeatMode != Player.REPEAT_MODE_ONE) {
      v *= ((dur - pos).toFloat() / fade).coerceIn(0f, 1f)
      v *= (pos.toFloat() / (fade / 3f)).coerceIn(0f, 1f)
    }
    if (p.volume != v) p.volume = v
  }
}
