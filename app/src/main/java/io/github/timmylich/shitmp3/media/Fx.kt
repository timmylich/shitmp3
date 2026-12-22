package io.github.timmylich.shitmp3.media

import io.github.timmylich.shitmp3.tr

import android.app.Application
import android.media.audiofx.Equalizer
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.pow
import android.media.audiofx.LoudnessEnhancer
import io.github.timmylich.shitmp3.lib.Waves
import io.github.timmylich.shitmp3.lib.appScope
import kotlinx.coroutines.launch
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track

/** Audio effects: system equalizer on the player's session (levels in settings, millibels) and per-track slowed / reverb. */
object Fx {
  data class Band(val hz: Int)

  /** The service's player (same process); null while the service is down. */
  var player: ExoPlayer? = null
  private var eq: Equalizer? = null
  private var loud: LoudnessEnhancer? = null
  var application: Application? = null
  val reverb = ReverbProcessor()
  val spectrum = SpectrumTap()
  var bands by mutableStateOf<List<Band>>(emptyList()); private set
  var range by mutableStateOf(-1500..1500); private set
  var presets by mutableStateOf<List<String>>(emptyList()); private set

  @androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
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
      release()
      Log.w("Fx", "equalizer unavailable", e)
    }
    try {
      val effect = LoudnessEnhancer(session)
      loud = effect
      effect.enabled = true
    } catch (e: Exception) {
      runCatching { loud?.release() }
      loud = null
      Log.w("Fx", "Loudness enhancer unavailable", e)
    }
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
    if (next !in presets.indices) {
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
    val c = application ?: return
    if (t == null || t.loudDb != null || !Store.data.settings.normalize || !measuring.add(t.id)) return
    appScope.launch {
      val w = try { Waves.wave(c, t) } finally { measuring.remove(t.id) }
      val cur = Store.track(t.id) ?: return@launch
      if (w == null || cur.uri != t.uri) return@launch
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
    bands = emptyList()
    presets = emptyList()
    runCatching { loud?.release() }
    loud = null
  }

}
