package io.github.timmylich.shitmp3.ui

import io.github.timmylich.shitmp3.lib.LrcLib
import androidx.compose.material.icons.rounded.Search
import io.github.timmylich.shitmp3.tr

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.lib.lrcStamp
import io.github.timmylich.shitmp3.lib.setCover
import io.github.timmylich.shitmp3.lib.Waves
import io.github.timmylich.shitmp3.lib.mmss
import io.github.timmylich.shitmp3.lib.appScope
import io.github.timmylich.shitmp3.lib.saveTrimmedCopy
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.produceState
import io.github.timmylich.shitmp3.media.Playback
import kotlinx.coroutines.launch

@Composable
fun EditScreen(id: String) {
  val t = Store.track(id) ?: return
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  var title by remember { mutableStateOf(t.title) }
  var artist by remember { mutableStateOf(t.artist) }
  var album by remember { mutableStateOf(t.album) }
  var genre by remember { mutableStateOf(t.genre) }
  var year by remember { mutableStateOf(t.year) }
  var lyrics by remember { mutableStateOf(TextFieldValue(t.lyrics)) }
  var cover by remember { mutableStateOf(t.cover) }
  var clipStart by remember { mutableStateOf(t.clipStartMs) }
  var clipEnd by remember { mutableStateOf(if (t.clipEndMs > 0) t.clipEndMs else t.durationMs) }
  val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) scope.launch { setCover(ctx, uri)?.let { cover = it } }
  }
  // Trim as stored: 0 = from the start / to the end.
  fun clipA() = if (clipStart < 500) 0L else clipStart
  fun clipB() = if (clipEnd >= t.durationMs - 500) 0L else clipEnd
  val save = {
    Store.saveTrack(t.copy(title = title.ifBlank { t.title }, artist = artist, album = album, genre = genre, year = year, lyrics = lyrics.text, cover = cover, clipStartMs = clipA(), clipEndMs = clipB()))
    Nav.pop()
    Unit
  }
  var copying by remember { mutableStateOf(false) }
  val here = Playback.currentId == t.id
  Column(Modifier.fillMaxSize()) {
    Header(tr("Редактирование"), back = true) { TextAction(tr("Готово"), onClick = save) }
    Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        CoverArt(t.copy(cover = cover), Modifier.size(110.dp).shadow(12.dp, RoundedCornerShape(12.dp)), 330, 12)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          PillButton(tr("Сменить обложку"), Icons.Rounded.Image) { pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
          if (cover != null) TextAction(tr("Вернуть встроенную")) { cover = null }
        }
      }
      Field(title, { title = it }, tr("Название"), Modifier.fillMaxWidth())
      Field(artist, { artist = it }, tr("Исполнитель"), Modifier.fillMaxWidth())
      Field(album, { album = it }, tr("Альбом"), Modifier.fillMaxWidth())
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(genre, { genre = it }, tr("Жанр"), Modifier.weight(1f))
        Field(year, { year = it }, tr("Год"), Modifier.weight(1f), number = true)
      }
      if (t.durationMs >= 1000) TrimEditor(
        t, clipStart, clipEnd, { a, b -> clipStart = a; clipEnd = b },
        saved = t.clipStartMs == clipA() && t.clipEndMs == clipB(),
        copying = copying,
        onSave = {
          Store.saveTrack(t.copy(clipStartMs = clipA(), clipEndMs = clipB()))
          Toast.makeText(ctx, tr("Обрезка сохранена: заработает со следующего запуска трека"), Toast.LENGTH_SHORT).show()
        },
        onCopy = {
          val app = ctx.applicationContext
          val (a, b) = clipA() to clipB()
          copying = true
          appScope.launch {
            runCatching { saveTrimmedCopy(app, t, a, b) }
              .onSuccess { Store.addTrack(it); Toast.makeText(app, tr("Копия сохранена: {0}", it.title), Toast.LENGTH_LONG).show() }
              .onFailure { Toast.makeText(app, tr("Не удалось сохранить копию: {0}", it.message), Toast.LENGTH_LONG).show() }
            copying = false
          }
        },
      )
      Text(tr("Титры"), Modifier.padding(top = 8.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
      Text(tr("Обычный текст или LRC: строка с меткой [мм:сс.сс] подсвечивается в плеере вовремя, перевод пишется через «|». Включите трек и жмите «Метка» в начале каждой строки."), fontSize = 13.sp, color = Dim)
      var finding by remember { mutableStateOf(false) }
      PillButton(if (finding) tr("Ищу текст…") else tr("Найти текст (LRCLIB)"), Icons.Rounded.Search, Modifier.fillMaxWidth(), enabled = !finding) {
        finding = true
        scope.launch {
          val original = lyrics.text
          val found = try {
            LrcLib.find(t.copy(title = title, artist = artist))
          } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
          } catch (e: Exception) {
            Toast.makeText(ctx, tr("Не удалось: {0}", e.message), Toast.LENGTH_SHORT).show()
            return@launch
          } finally {
            finding = false
          }
          if (lyrics.text != original) return@launch
          if (found != null) lyrics = TextFieldValue(found) else Toast.makeText(ctx, tr("Текст не найден"), Toast.LENGTH_SHORT).show()
        }
      }
      PillButton(if (here) tr("Поставить метку") else tr("Метка (включите этот трек)"), Icons.Rounded.Timer, Modifier.fillMaxWidth(), enabled = here) {
        // Stamp the start of the line under the cursor with the current playback position.
        val pos = (Playback.positionMs + Playback.clipStartMs).takeIf { here } ?: return@PillButton
        val text = lyrics.text
        val start = text.lastIndexOf('\n', (lyrics.selection.start - 1).coerceAtLeast(0)).let { if (it < 0 || lyrics.selection.start == 0) 0 else it + 1 }
        val rest = text.substring(start).replace(Regex("""^(\[\d+:\d{2}(?:[.:]\d+)?])+\s*"""), "")
        val line = lrcStamp(pos) + " "
        val end = rest.indexOf('\n').let { if (it < 0) rest.length else it }
        val next = (start + line.length + end + 1).coerceAtMost(start + line.length + rest.length)
        lyrics = TextFieldValue(text.substring(0, start) + line + rest, TextRange(next))
      }
      Field(lyrics, { lyrics = it }, null, Modifier.fillMaxWidth(), placeholder = tr("[00:12.30] Первая строка | перевод\n[00:15.80] Вторая строка"), minLines = 8)
      if (t.source != null) Text(tr("Источник: {0}", t.source), fontSize = 12.sp, color = Color.White.copy(alpha = 0.45f))
      BottomSpace()
    }
  }
}

/** Trim without touching the file: the player plays only the kept part (applies the next time the track starts). */
@Composable
private fun TrimEditor(t: Track, start: Long, end: Long, set: (Long, Long) -> Unit, saved: Boolean, copying: Boolean, onSave: () -> Unit, onCopy: () -> Unit) {
  val ctx = LocalContext.current
  val levels by produceState<FloatArray?>(null, t.uri) { value = Waves.load(ctx, t) }
  val dur = t.durationMs.toFloat()
  val accent = MaterialTheme.colorScheme.primary
  Text(tr("Обрезка"), Modifier.padding(top = 8.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
  Text(tr("«Сохранить обрезку» — файл не меняется, звучит только выбранный кусок. «Сохранить копию» — новый файл «Название (1)» рядом с оригиналом. Громкие места на графике — обычно припев."), fontSize = 13.sp, color = Dim)
  Canvas(Modifier.fillMaxWidth().height(64.dp)) {
    val l = levels
    val a = start / dur
    val b = end / dur
    if (l == null) {
      drawRoundRect(Fill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
    } else {
      val step = size.width / l.size
      l.forEachIndexed { i, v ->
        val x = i * step
        val f = x / size.width
        val h = (0.08f + 0.92f * v) * size.height
        drawRoundRect(
          if (f in a..b) accent else Color.White.copy(alpha = 0.25f),
          androidx.compose.ui.geometry.Offset(x + step * 0.2f, (size.height - h) / 2), androidx.compose.ui.geometry.Size(step * 0.6f, h),
          androidx.compose.ui.geometry.CornerRadius(step * 0.3f),
        )
      }
    }
  }
  Row {
    Text(tr("Начало {0}", mmss(start)), Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Text(tr("Конец {0}", mmss(end)), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
  }
  IosSlider(start / dur, { set((it * dur).toLong().coerceIn(0L, (end - 1000).coerceAtLeast(0L)), end) }, 0f..1f)
  IosSlider(end / dur, { set(start, (it * dur).toLong().coerceIn((start + 1000).coerceAtMost(t.durationMs), t.durationMs)) }, 0f..1f)
  if (start > 0 || end < t.durationMs) TextAction(tr("Без обрезки")) { set(0, t.durationMs) }
  val whole = start < 500 && end >= t.durationMs - 500
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    PillButton(if (saved) tr("Сохранено") else tr("Сохранить обрезку"), Icons.Rounded.Check, Modifier.weight(1f), filled = !saved, enabled = !saved, onClick = onSave)
    PillButton(if (copying) tr("Сохраняю…") else tr("Сохранить копию"), Icons.Rounded.ContentCopy, Modifier.weight(1f), enabled = !copying && !whole, onClick = onCopy)
  }
}
