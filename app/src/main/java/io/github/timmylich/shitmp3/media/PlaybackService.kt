package io.github.timmylich.shitmp3.media

import io.github.timmylich.shitmp3.tr

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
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
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.LibraryResult
import androidx.media3.session.SessionError
import android.os.Handler
import android.os.Looper
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.timmylich.shitmp3.MainActivity
import io.github.timmylich.shitmp3.R
import io.github.timmylich.shitmp3.data.Store

private val CMD_MODE = SessionCommand("mode", Bundle.EMPTY)
internal val CMD_REPEAT_N = SessionCommand("repeatN", Bundle.EMPTY)
private val CMD_FX = SessionCommand("fx", Bundle.EMPTY)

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
    Fx.application = application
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
    override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
      if (!controller.isTrusted && controller.uid != android.os.Process.myUid()) return MediaSession.ConnectionResult.reject()
      return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
        .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().add(CMD_MODE).add(CMD_REPEAT_N).add(CMD_FX).build())
        .setMediaButtonPreferences(buttons(player))
        .build()
    }

    override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
      when (customCommand.customAction) {
        CMD_MODE.customAction -> Modes.cycleMode(player)
        CMD_REPEAT_N.customAction -> Modes.cycleRepeatN(player)
        CMD_FX.customAction -> Store.track(player.currentMediaItem?.mediaId)?.let { Fx.toggleEffects(it) }
      }
      refreshButtons()
      return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    // The car can connect before the first activity or the disk read has finished.
    private fun <T> afterLoad(block: () -> T): ListenableFuture<T> {
      val loaded = (application as io.github.timmylich.shitmp3.App).loaded
      return Futures.transform(Futures.nonCancellationPropagating(loaded), { block() }, mainExecutor)
    }

    override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?) =
      afterLoad { LibraryResult.ofItem(Browse.root(), params) }

    override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String) =
      afterLoad { Browse.item(mediaId)?.let { LibraryResult.ofItem(it, null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE) }

    override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?) =
      afterLoad { LibraryResult.ofItemList(Browse.children(parentId, page, pageSize), params) }

    // Browsers (Android Auto) send ids only; the app sends whole items with their files.
    override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>) =
      afterLoad { Browse.resolve(mediaItems, controller.uid == android.os.Process.myUid()).toMutableList() }

    // A track tapped in a list in Auto plays with the rest of that list queued after it.
    override fun onSetMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) =
      afterLoad {
        val queue = mediaItems.singleOrNull()?.let { Browse.queueFor(it.mediaId) }
        if (queue != null) {
          MediaSession.MediaItemsWithStartPosition(queue.first, queue.second, C.TIME_UNSET)
        } else {
          val items = Browse.resolve(mediaItems, controller.uid == android.os.Process.myUid())
          require(startIndex == C.INDEX_UNSET || startIndex in items.indices)
          MediaSession.MediaItemsWithStartPosition(items, startIndex, startPositionMs)
        }
      }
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
    Fx.onEffectsChanged = {}
    exo?.release()
    exo = null
    session?.release()
    session = null
    Fx.player = null
    Fx.application = null
    Clock.sleepOff()
    Clock.clearLoop()
    Modes.reset()
    Fx.release()
    Widget.update(this)
    super.onDestroy()
  }
}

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
