package io.github.timmylich.shitmp3.media

import io.github.timmylich.shitmp3.tr

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.math.pow
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.LibraryResult
import androidx.media3.session.SessionError
import android.media.audiofx.LoudnessEnhancer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.mutableLongStateOf
import io.github.timmylich.shitmp3.lib.LrcLib
import io.github.timmylich.shitmp3.lib.Waves
import io.github.timmylich.shitmp3.lib.appScope
import io.github.timmylich.shitmp3.lib.mmss
import io.github.timmylich.shitmp3.data.smartTracks
import io.github.timmylich.shitmp3.data.SMART
import io.github.timmylich.shitmp3.data.sorted
import kotlinx.coroutines.launch
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.timmylich.shitmp3.MainActivity
import io.github.timmylich.shitmp3.R
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import java.io.File

private val CMD_MODE = SessionCommand("mode", Bundle.EMPTY)
private val CMD_REPEAT_N = SessionCommand("repeatN", Bundle.EMPTY)
private val CMD_FX = SessionCommand("fx", Bundle.EMPTY)

/** Steps of the "repeat this track N more times" button. */
val REPEAT_STEPS = listOf(0, 1, 2, 3, 5)

/** Background playback with the system media notification. */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class PlaybackService : MediaLibraryService() {
  private var session: MediaLibrarySession? = null
  private var exo: ExoPlayer? = null
  private val handler = Handler(Looper.getMainLooper())
  // Sleep timer, A-B loop, fades: 10 times a second while playing, rarely while paused.
  private val ticker = object : Runnable {
    override fun run() {
      val p = exo ?: return
      Clock.tick(p)
      handler.postDelayed(this, if (p.isPlaying) 100 else 500)
    }
  }

  override fun onCreate() {
    super.onCreate()
    // Our reverb sits in the player's own audio pipeline.
    val renderers = object : DefaultRenderersFactory(this) {
      override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
        DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(Fx.reverb, Fx.spectrum)).build()
    }
    val player = ExoPlayer.Builder(this, renderers)
      .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
      .setHandleAudioBecomingNoisy(true)
      .build()
    // Audio only: cover pictures embedded in files must not spin up a video decoder.
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
      .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).setTrackTypeDisabled(C.TRACK_TYPE_IMAGE, true).build()
    // Shuffle reorders the queue itself (see Modes.arrange), so the play order is always the item order.
    player.setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(0))
    Fx.player = player
    Fx.ctx = applicationContext
    exo = player
    Fx.onEffectsChanged = { refreshButtons() }
    player.addListener(object : Player.Listener {
      override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
        if (Modes.repeatLeft > 0) {
          if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
            if (--Modes.repeatLeft == 0) player.repeatMode = Modes.savedRepeat
          } else {
            // Skipped to another track by hand: the countdown was for the old one.
            Modes.repeatLeft = 0
            player.repeatMode = Modes.savedRepeat
          }
        }
        if (item != null) Store.bumpPlays(item.mediaId)
        Clock.clearLoop()
        Fx.applyTrack()
        // Measure the next track now, so levelling is ready when it starts.
        player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET }?.let { Fx.measure(Store.track(player.getMediaItemAt(it).mediaId)) }
        refreshButtons()
        Widget.update(this@PlaybackService)
      }
      override fun onIsPlayingChanged(isPlaying: Boolean) {
        Widget.update(this@PlaybackService)
        if (isPlaying) { handler.removeCallbacks(ticker); handler.post(ticker) }
      }
      override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && Clock.sleepAfterTrack) Clock.sleepOff()
      }
      override fun onRepeatModeChanged(repeatMode: Int) = refreshButtons()
      override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        Modes.arrange(player, shuffleModeEnabled)
        refreshButtons()
      }
      override fun onAudioSessionIdChanged(audioSessionId: Int) = Fx.attach(audioSessionId)
    })
    Fx.attach(player.audioSessionId)
    val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    handler.post(ticker)
    session = MediaLibrarySession.Builder(this, NextUpPlayer(player), callback(player))
      .setSessionActivity(open)
      // Otherwise the session re-sends its state every 3 s; MIUI rebuilds the shade card on each one,
      // even under the finger, and then seeks to the very end. The app reads the position itself.
      .setPeriodicPositionUpdateEnabled(false)
      .build()
  }

  /** App, notification and Android Auto: playback commands, custom buttons and the browse tree. */
  private fun callback(player: ExoPlayer) = object : MediaLibrarySession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
          MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(CMD_MODE).add(CMD_REPEAT_N).add(CMD_FX).build())
            .setMediaButtonPreferences(buttons(player))
            .build()

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
          when (customCommand.customAction) {
            CMD_MODE.customAction -> Modes.cycleMode(player)
            CMD_REPEAT_N.customAction -> Modes.cycleRepeatN(player)
            CMD_FX.customAction -> Store.track(player.currentMediaItem?.mediaId)?.let { Fx.toggleEffects(it) }
          }
          refreshButtons()
          return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?) =
          Futures.immediateFuture(LibraryResult.ofItem(Browse.root(), params))

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String) =
          Futures.immediateFuture(Browse.item(mediaId)?.let { LibraryResult.ofItem(it, null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))

        override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?) =
          Futures.immediateFuture(LibraryResult.ofItemList(Browse.children(parentId).drop(page * pageSize).take(pageSize), params))

        // Browsers (Android Auto) send ids only; the app sends whole items with their files.
        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>) =
          Futures.immediateFuture(mediaItems.map(Browse::resolve).toMutableList())

        // A track tapped in a list in Auto plays with the rest of that list queued after it.
        override fun onSetMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) =
          Futures.immediateFuture(
            mediaItems.singleOrNull()?.let { Browse.queueFor(it.mediaId) }?.let { (list, i) -> MediaSession.MediaItemsWithStartPosition(list, i, C.TIME_UNSET) }
              ?: MediaSession.MediaItemsWithStartPosition(mediaItems.map(Browse::resolve), startIndex, startPositionMs),
          )
  }

  private var shownButtons = ""

  /** Only real changes go out: every update makes MIUI rebuild the shade card, which resets a seek bar under the finger. */
  private fun refreshButtons() {
    val s = session ?: return
    val b = buttons(exo ?: return)
    val key = b.joinToString { "${it.icon}/${it.iconResId}/${it.displayName}" }
    if (key == shownButtons) return
    shownButtons = key
    s.setMediaButtonPreferences(b)
  }

  /** Notification: mode (shuffle / repeat) left of "back", repeat-N right of "forward". */
  private fun buttons(p: ExoPlayer): List<CommandButton> {
    val repeat = if (Modes.repeatLeft > 0) Modes.savedRepeat else p.repeatMode
    val (modeIcon, modeName) = when {
      repeat == Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE to tr("Один трек по кругу")
      p.shuffleModeEnabled -> CommandButton.ICON_SHUFFLE_ON to tr("Перемешивание")
      else -> CommandButton.ICON_REPEAT_ALL to tr("Альбом по кругу")
    }
    val repIcon = when (Modes.repeatLeft) {
      1 -> R.drawable.ic_rep_1
      2 -> R.drawable.ic_rep_2
      3 -> R.drawable.ic_rep_3
      5, 4 -> R.drawable.ic_rep_5
      else -> R.drawable.ic_rep_0
    }
    val mode = CommandButton.Builder(modeIcon).setDisplayName(modeName).setSessionCommand(CMD_MODE).setSlots(CommandButton.SLOT_OVERFLOW).build()
    // The right-hand button is the user's choice in settings.
    val right = if (Store.data.settings.notifButton == "effects") {
      val on = Fx.effectsOn(Store.track(p.currentMediaItem?.mediaId))
      CommandButton.Builder(CommandButton.ICON_UNDEFINED).setCustomIconResId(if (on) R.drawable.ic_fx_on else R.drawable.ic_fx_off)
        .setDisplayName(if (on) tr("Slowed / reverb: вкл") else tr("Slowed / reverb: выкл")).setSessionCommand(CMD_FX).setSlots(CommandButton.SLOT_OVERFLOW).build()
    } else CommandButton.Builder(CommandButton.ICON_UNDEFINED).setCustomIconResId(repIcon)
      .setDisplayName(if (Modes.repeatLeft > 0) tr("Повторить ещё {0}", Modes.repeatLeft) else tr("Повторить трек"))
      .setSessionCommand(CMD_REPEAT_N).setSlots(CommandButton.SLOT_OVERFLOW).build()
    return listOf(mode, right)
  }

  override fun onGetSession(info: MediaSession.ControllerInfo) = session

  override fun onTaskRemoved(rootIntent: Intent?) {
    val p = session?.player
    if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
  }

  override fun onDestroy() {
    handler.removeCallbacks(ticker)
    session?.run { player.release(); release() }
    session = null
    Fx.player = null
    Fx.release()
    Widget.update(this)
    super.onDestroy()
  }
}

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

/** Audio effects: system equalizer on the player's session (levels in settings, millibels) and per-track slowed / reverb. */
object Fx {
  data class Band(val hz: Int)

  /** The service's player (same process); null while the service is down. */
  var player: ExoPlayer? = null
  private var eq: Equalizer? = null
  private var loud: LoudnessEnhancer? = null
  var ctx: Context? = null
  val reverb = ReverbProcessor()
  val spectrum = SpectrumTap()
  var bands by mutableStateOf<List<Band>>(emptyList()); private set
  var range by mutableStateOf(-1500..1500); private set
  var presets by mutableStateOf<List<String>>(emptyList()); private set

  fun attach(session: Int) {
    release()
    if (session == C.AUDIO_SESSION_ID_UNSET) return
    try {
      val e = Equalizer(0, session)
      eq = e
      bands = (0 until e.numberOfBands).map { Band(e.getCenterFreq(it.toShort()) / 1000) }
      range = e.bandLevelRange.let { it[0].toInt()..it[1].toInt() }
      presets = (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }
      apply()
    } catch (e: Exception) {
      Log.w("Fx", "equalizer unavailable", e)
    }
    loud = runCatching { LoudnessEnhancer(session).apply { enabled = true } }.getOrNull()
    level(Store.track(player?.currentMediaItem?.mediaId))
  }

  fun apply() {
    val e = eq ?: return
    val s = Store.data.settings
    runCatching {
      s.eqLevels.forEachIndexed { i, l -> if (i < bands.size) e.setBandLevel(i.toShort(), l.toShort()) }
      e.enabled = s.eqOn
    }
  }

  /** Player button: next system preset, and after the last one the equalizer turns off. Returns what to show. */
  fun nextPreset(): String {
    if (presets.isEmpty()) return tr("Эквалайзер недоступен")
    val s = Store.data.settings
    val next = if (!s.eqOn) 0 else s.eqPreset + 1
    if (next >= presets.size) {
      Store.settings { it.copy(eqOn = false, eqPreset = -1) }
      apply()
      return tr("Эквалайзер выключен")
    }
    usePreset(next)
    Store.settings { it.copy(eqOn = true, eqPreset = next) }
    apply()
    return tr("Эквалайзер: {0}", presets[next])
  }

  fun setBand(i: Int, level: Int) {
    runCatching { eq?.setBandLevel(i.toShort(), level.toShort()) }
  }

  fun usePreset(i: Int) {
    val e = eq ?: return
    runCatching {
      e.usePreset(i.toShort())
      val levels = bands.indices.map { e.getBandLevel(it.toShort()).toInt() }
      Store.settings { it.copy(eqLevels = levels) }
    }
  }

  /** Slowed (speed and pitch together, like a slowed-down record) and reverb of the current track; nothing is rendered to a file. */
  /** A track's own effects win; a track without any follows the player-wide setting. */
  fun applyTrack() {
    val p = player ?: return
    val t = Store.track(p.currentMediaItem?.mediaId)
    val s = Store.data.settings
    if (t != null && hasOwn(t)) live(t.speed, t.reverb) else live(s.globalSpeed, s.globalReverb)
    level(t)
    onEffectsChanged()
  }

  /** Loudness levelling: loud tracks are turned down (player volume), quiet ones up (loudness enhancer, which also limits). */
  fun level(t: Track?) {
    val db = t?.loudDb
    if (!Store.data.settings.normalize || db == null) {
      Clock.level = 1f
      runCatching { loud?.setTargetGain(0) }
      if (Store.data.settings.normalize) measure(t)
      return
    }
    val g = (LEVEL_DB - db).coerceIn(-12f, 9f)
    Clock.level = if (g < 0) 10f.pow(g / 20f) else 1f
    runCatching { loud?.setTargetGain(if (g > 0) (g * 100).toInt() else 0) }
  }

  private const val LEVEL_DB = -14f
  private val measuring = HashSet<String>()

  /** Measures the track's loudness once (it is stored with the track). */
  fun measure(t: Track?) {
    val c = ctx ?: return
    if (t == null || t.loudDb != null || !Store.data.settings.normalize || !measuring.add(t.id)) return
    appScope.launch {
      val w = Waves.wave(c, t)
      measuring.remove(t.id)
      val cur = Store.track(t.id) ?: return@launch
      if (w == null) return@launch
      Store.saveTrack(cur.copy(loudDb = w.db))
      if (player?.currentMediaItem?.mediaId == t.id) level(Store.track(t.id))
    }
  }

  fun hasOwn(t: Track) = t.speed != 1f || t.reverb > 0f

  /** What is heard for [t] right now (own or player-wide). */
  fun effectsOn(t: Track?): Boolean {
    val s = Store.data.settings
    return (t != null && hasOwn(t)) || s.globalSpeed != 1f || s.globalReverb > 0f
  }

  /** Notification refresh hook, set by the service. */
  var onEffectsChanged: () -> Unit = {}

  /** One tap: effects off if the track has its own, otherwise the last used ones. Returns what to show. */
  fun toggleEffects(t: Track): String {
    val cur = Store.track(t.id) ?: t
    if (hasOwn(cur)) {
      Store.saveTrack(cur.copy(speed = 1f, reverb = 0f))
      applyTrack()
      return tr("Обычная скорость")
    }
    val s = Store.data.settings
    Store.saveTrack(cur.copy(speed = s.lastSpeed, reverb = s.lastReverb))
    applyTrack()
    return "Slowed ×%.2f".format(s.lastSpeed)
  }

  /** Applies effects without saving (slider drag). */
  fun live(speed: Float, reverbAmount: Float) {
    val p = player ?: return
    val k = speed.coerceIn(0.5f, 2f)
    if (p.playbackParameters.speed != k) p.playbackParameters = PlaybackParameters(k, k)
    reverb.amount = reverbAmount.coerceIn(0f, 1f)
  }

  fun release() {
    runCatching { eq?.release() }
    eq = null
    runCatching { loud?.release() }
    loud = null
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

  fun connect(ctx: Context) {
    if (controller != null) return
    val app = ctx.applicationContext
    placeholder = Uri.parse("android.resource://${app.packageName}/${R.drawable.cover_placeholder}")
    // Application context: an Activity-bound connection is torn down with the Activity and crashes on release.
    val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
    val future = MediaController.Builder(app, token).buildAsync()
    future.addListener({
      val c = runCatching { future.get() }.getOrNull() ?: return@addListener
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

  fun jumpTo(id: String) {
    val c = controller ?: return
    val i = (0 until c.mediaItemCount).firstOrNull { c.getMediaItemAt(it).mediaId == id } ?: return
    pendingDir = 1
    c.seekTo(i, 0)
    c.play()
  }

  fun toggle() = controller?.let { if (it.playWhenReady && it.playbackState != Player.STATE_ENDED) it.pause() else { if (it.playbackState == Player.STATE_IDLE) it.prepare(); if (it.playbackState == Player.STATE_ENDED) it.seekTo(0); it.play() } }
  fun next() = controller?.let { pendingDir = 1; it.seekToNext() }
  fun prev() = controller?.let { pendingDir = -1; it.seekToPrevious() }
  // The session shows the shade wall-clock time (see NextUpPlayer); the app works in track time, straight from the player.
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

  /** Saves the track's effects and applies them right away if it is playing. */
  fun setEffects(t: Track, speed: Float, reverb: Float) {
    Store.saveTrack(t.copy(speed = speed, reverb = reverb))
    if (speed != 1f || reverb > 0f) Store.settings { it.copy(lastSpeed = speed, lastReverb = reverb) }
    if (currentId == t.id) Fx.applyTrack()
  }

  /** Player button: effects off if the track has any, otherwise the last used ones (×0.8 with a little reverb at first). */
  fun toggleSlowed(t: Track): String = Fx.toggleEffects(t)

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

/** Browse tree for Android Auto and other media browsers: all tracks, smart lists, playlists. */
object Browse {
  private const val ROOT = "root"

  fun root() = folder(ROOT, "Shit MP3")

  private fun folder(id: String, title: String) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
    MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false).setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build(),
  ).build()

  private fun lists(): List<Pair<String, String>> =
    listOf("all" to tr("Все треки")) + SMART.map { "smart:${it.first}" to it.second } + Store.data.playlists.map { "pl:${it.id}" to it.name }

  private fun tracksOf(list: String): List<Track>? = when {
    list == "all" -> Store.data.tracks.sorted(Store.data.settings)
    list.startsWith("smart:") -> Store.data.smartTracks(list.removePrefix("smart:"))
    list.startsWith("pl:") -> Store.data.playlists.firstOrNull { it.id == list.removePrefix("pl:") }?.let { p ->
      val all = Store.data.tracks.associateBy { it.id }
      p.trackIds.mapNotNull { all[it] }
    }
    else -> null
  }

  /** Track in a list: the id says which list it came from ("list|trackId"), so tapping it queues the whole list. */
  private fun playable(list: String, t: Track): MediaItem {
    val i = t.item()
    return i.buildUpon().setMediaId("$list|${t.id}")
      .setMediaMetadata(i.mediaMetadata.buildUpon().setIsPlayable(true).setIsBrowsable(false).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()).build()
  }

  fun children(parent: String): List<MediaItem> =
    if (parent == ROOT) lists().map { folder(it.first, it.second) } else tracksOf(parent)?.map { playable(parent, it) } ?: emptyList()

  fun item(id: String): MediaItem? = when {
    id == ROOT -> root()
    '|' in id -> Store.track(id.substringAfter('|'))?.let { playable(id.substringBefore('|'), it) }
    else -> lists().firstOrNull { it.first == id }?.let { folder(it.first, it.second) } ?: Store.track(id)?.item()
  }

  fun resolve(i: MediaItem): MediaItem = if (i.localConfiguration != null) i else Store.track(i.mediaId.substringAfter('|'))?.item() ?: i

  fun queueFor(id: String): Pair<List<MediaItem>, Int>? {
    if ('|' !in id) return null
    val list = tracksOf(id.substringBefore('|')) ?: return null
    val i = list.indexOfFirst { it.id == id.substringAfter('|') }
    return if (i < 0) null else list.map { it.item() } to i
  }
}

fun Track.item(): MediaItem = MediaItem.Builder()
  .setMediaId(id)
  .setUri(uri)
  .apply {
    if (clipStartMs > 0 || clipEndMs > 0) setClippingConfiguration(
      MediaItem.ClippingConfiguration.Builder().setStartPositionMs(clipStartMs)
        .apply { if (clipEndMs > clipStartMs) setEndPositionMs(clipEndMs) }.build(),
    )
  }
  .setMediaMetadata(
    MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album)
      .apply { if (durationMs > 0) setDurationMs(((if (clipEndMs > clipStartMs) clipEndMs else durationMs) - clipStartMs).coerceAtLeast(1)) }
      // MIUI's media card drops the seek bar for tracks without artwork, so cover-less tracks get the placeholder.
      // A cover embedded in the file still wins: the system prefers picture data over this uri.
      .setArtworkUri(cover?.let { Uri.fromFile(File(it)) } ?: Playback.placeholder).build(),
  )
  .build()

/** What the system media controls see: the artist line also says what plays next. */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
private class NextUpPlayer(p: Player) : ForwardingPlayer(p) {
  // Slowed tracks play at 0.5..2x. MIUI's shade moves its bar at 1x whatever speed the session reports, runs ahead
  // and snaps back on every update. So the session reports wall-clock time at speed 1: a 3:00 track at x0.8 shows 3:45.
  // shortcut: a speed change mid-track updates the shown length only at the next track change.
  private val k get() = super.getPlaybackParameters().speed.takeIf { it > 0f } ?: 1f
  private fun out(ms: Long) = if (ms == C.TIME_UNSET || k == 1f) ms else (ms / k).toLong()
  private fun into(ms: Long) = if (k == 1f) ms else (ms * k).toLong()
  override fun getPlaybackParameters(): PlaybackParameters = PlaybackParameters.DEFAULT
  override fun getCurrentPosition() = out(super.getCurrentPosition())
  override fun getContentPosition() = out(super.getContentPosition())
  override fun getBufferedPosition() = out(super.getBufferedPosition())
  override fun getContentBufferedPosition() = out(super.getContentBufferedPosition())
  override fun getTotalBufferedDuration() = out(super.getTotalBufferedDuration())
  override fun getDuration() = out(super.getDuration())
  override fun getContentDuration() = out(super.getContentDuration())

  // MIUI/HyperOS shade sometimes reports a drag as a seek to exactly the end, which then skips the track. A seek that far is ignored.
  override fun seekTo(positionMs: Long) { if (!atEnd(positionMs)) super.seekTo(into(positionMs)) }
  override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
    if (mediaItemIndex == currentMediaItemIndex && atEnd(positionMs)) return
    super.seekTo(mediaItemIndex, if (positionMs == C.TIME_UNSET) positionMs else into(positionMs))
  }
  private fun atEnd(pos: Long) = duration != C.TIME_UNSET && duration > 0 && pos >= duration - 300

  override fun getMediaMetadata(): MediaMetadata {
    val m = super.getMediaMetadata()
    val i = nextMediaItemIndex
    if (i == C.INDEX_UNSET) return m
    val next = getMediaItemAt(i).mediaMetadata
    val nextName = next.title?.toString().orEmpty()
    val artist = m.artist?.toString().orEmpty()
    return m.buildUpon().setArtist(listOf(artist, tr("далее: {0}", nextName)).filter { it.isNotBlank() }.joinToString("  ·  ")).build()
  }
}
