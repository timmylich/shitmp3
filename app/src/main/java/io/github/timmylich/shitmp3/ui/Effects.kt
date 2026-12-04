/** Slowed / reverb dialog for one track, several selected tracks, or the whole player. */
package io.github.timmylich.shitmp3.ui

import io.github.timmylich.shitmp3.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.media.Fx
import io.github.timmylich.shitmp3.media.Playback
import kotlin.math.roundToInt

/** What the dialog edits: these tracks (ids), or null = player-wide setting for tracks without their own. */
@Composable
fun EffectsDialog(trackIds: List<String>?, onDismiss: () -> Unit) {
  val tracks = trackIds?.let { ids -> Store.data.tracks.filter { it.id in ids } }
  val s = Store.data.settings
  val first = tracks?.firstOrNull()
  var speed by remember { mutableFloatStateOf(first?.speed ?: s.globalSpeed) }
  var reverb by remember { mutableFloatStateOf(first?.reverb ?: s.globalReverb) }
  fun set(sp: Float, rv: Float, save: Boolean) {
    speed = sp
    reverb = rv
    when {
      tracks == null -> if (save) Playback.setGlobalEffects(sp, rv) else Fx.live(sp, rv)
      save -> Playback.setEffects(tracks, sp, rv)
      // Live preview only when the playing track is among the edited ones.
      Playback.currentId in trackIds -> Fx.live(sp, rv)
    }
  }
  val title = when {
    tracks == null -> tr("Slowed / Reverb для всего плеера")
    tracks.size == 1 -> "Slowed / Reverb"
    else -> tr("Slowed / Reverb · треков: {0}", tracks.size)
  }
  val message = if (tracks == null) tr("Для всех треков без своих настроек. Файлы не меняются.")
  else tr("Действует при воспроизведении и запоминается для трека. Файл не меняется.")
  IosAlert(
    title, message, onDismiss,
    listOf(AlertButton(tr("Сбросить")) { set(1f, 0f, true) }, AlertButton(tr("Готово"), bold = true, onClick = onDismiss)),
  ) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
      Text(tr("Скорость"), Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Dim)
      Text("×%.2f".format(speed), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
    // Left half 0.5..1, right half 1..2, so ×1 is in the middle; snaps to 0.05.
    IosSlider(speedToPos(speed), { set((posToSpeed(it) * 20).roundToInt() / 20f, reverb, false) }, 0f..1f, onDone = { set(speed, reverb, true) })
    Row(Modifier.fillMaxWidth()) {
      Text("×0.5", Modifier.weight(1f), fontSize = 11.sp, color = Dim)
      Text("×1", Modifier.weight(1f), fontSize = 11.sp, color = Dim, textAlign = TextAlign.Center)
      Text("×2", Modifier.weight(1f), fontSize = 11.sp, color = Dim, textAlign = TextAlign.End)
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
      Text(tr("Реверберация"), Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Dim)
      Text(if (reverb <= 0f) tr("нет") else "${(reverb * 100).roundToInt()}%", fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
    IosSlider(reverb, { set(speed, (it * 20).roundToInt() / 20f, false) }, 0f..1f, onDone = { set(speed, reverb, true) })
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      for ((name, sp, rv) in listOf(Triple("Slowed", 0.85f, 0.35f), Triple(tr("Глубокий"), 0.75f, 0.6f), Triple("Nightcore", 1.25f, 0f))) {
        Text(
          name, Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Fill).clickable { set(sp, rv, true) }.padding(vertical = 8.dp),
          fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        )
      }
    }
  }
}

private fun posToSpeed(p: Float) = if (p <= 0.5f) 0.5f + p else 1f + (p - 0.5f) * 2f
private fun speedToPos(s: Float) = if (s <= 1f) s - 0.5f else 0.5f + (s - 1f) / 2f

fun showEffects(trackIds: List<String>?) = Overlay.show { EffectsDialog(trackIds, Overlay::hide) }
