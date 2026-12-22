package io.github.timmylich.shitmp3.ui

import io.github.timmylich.shitmp3.lib.LrcLib
import android.widget.Toast
import io.github.timmylich.shitmp3.lib.appScope
import io.github.timmylich.shitmp3.tr

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.lib.parseLrc
import io.github.timmylich.shitmp3.lib.splitTr
import io.github.timmylich.shitmp3.media.Playback
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Synced lyrics: sung part of the current line bright, others dimmed and blurred by distance; plain text otherwise. */
@Composable
internal fun Lyrics(t: Track, modifier: Modifier) {
  val lines = remember(t.lyrics) { parseLrc(t.lyrics) }
  val fade = Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    // Soft top/bottom edges.
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
  }
  if (lines.isEmpty()) {
    Column(modifier.fillMaxWidth().then(fade).verticalScroll(rememberScrollState()).padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      for (l in t.lyrics.lines().filter { it.isNotBlank() }.map(::splitTr)) LyricLine(l.first, l.second, 1f, 0.85f)
    }
    return
  }
  val pos = playbackPosition(true).first + Playback.clipStartMs
  val cur = lines.indexOfLast { it.ms <= pos + 120 }
  val list = rememberLazyListState()
  LaunchedEffect(cur) { if (cur >= 0) list.animateScrollToItem(cur) }
  LazyColumn(modifier.fillMaxWidth().then(fade), state = list, contentPadding = PaddingValues(top = 28.dp, bottom = 240.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
    items(lines.size) { i ->
      val line = lines[i]
      val dist = if (cur < 0) i + 1 else abs(i - cur)
      val end = lines.getOrNull(i + 1)?.ms ?: (line.ms + 5000)
      val p = if (i == cur) ((pos - line.ms).toFloat() / (end - line.ms).coerceIn(300L, 8000L)).coerceIn(0f, 1f) else if (i < cur) 1f else 0f
      val a by animateFloatAsState(if (i == cur) 1f else maxOf(0.22f, 0.5f - 0.08f * dist), tween(350), label = "a")
      val b by animateFloatAsState(if (i == cur) 0f else minOf(3f, dist.toFloat()) * 1.3f, tween(350), label = "b")
      Box(Modifier.fillMaxWidth().blur(b.dp).clickable { Playback.seek((line.ms - Playback.clipStartMs).coerceAtLeast(0)) }) {
        if (line.text.isEmpty()) Dots(if (i == cur) p else 0f, a) else LyricLine(line.text, line.tr, if (i == cur) p else 1f, a, karaoke = i == cur)
      }
    }
  }
}

/** One lyric line; with [karaoke] the part after [progress] (in reading order, row by row) is dimmed. */
@Composable
private fun LyricLine(text: String, tr: String, progress: Float, alpha: Float, karaoke: Boolean = false) {
  var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
  Column(Modifier.graphicsLayer { this.alpha = alpha }) {
    Text(
      text,
      Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val l = layout ?: return@drawWithContent
        if (!karaoke || progress >= 1f) return@drawWithContent
        val rows = (0 until l.lineCount).map { l.getLineLeft(it) to l.getLineRight(it) }
        var left = progress * rows.sumOf { (a, b) -> (b - a).toDouble() }.toFloat()
        rows.forEachIndexed { r, (x0, x1) ->
          val from = x0 + left.coerceIn(0f, x1 - x0)
          left -= x1 - x0
          drawRect(Color.Black.copy(alpha = 0.4f), Offset(from, l.getLineTop(r)), Size(size.width - from, l.getLineBottom(r) - l.getLineTop(r)), blendMode = BlendMode.DstIn)
        }
      },
      fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold, onTextLayout = { layout = it },
    )
    if (tr.isNotEmpty()) Text(tr, Modifier.padding(top = 4.dp), fontSize = 16.sp, color = Color.White.copy(alpha = if (karaoke) 0.62f else 0.5f))
  }
}

/** Instrumental gap: three dots light up as it passes. */
@Composable
private fun Dots(progress: Float, alpha: Float) {
  Row(Modifier.graphicsLayer { this.alpha = alpha }.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for (i in 0..2) {
      val on = ((progress * 3) - i).coerceIn(0f, 1f)
      Box(Modifier.size(12.dp).graphicsLayer { val k = 0.8f + 0.25f * on; scaleX = k; scaleY = k }.background(Color.White.copy(alpha = 0.35f + 0.65f * on), CircleShape))
    }
  }
}

/** LRCLIB lookup from the player menu; the text is saved with the track. */
internal fun findLyrics(ctx: android.content.Context, t: Track) {
  val app = ctx.applicationContext
  Toast.makeText(app, tr("Ищу текст…"), Toast.LENGTH_SHORT).show()
  appScope.launch {
    val text = runCatching { LrcLib.find(t) }.getOrElse {
      Toast.makeText(app, tr("Не удалось: {0}", it.message), Toast.LENGTH_SHORT).show()
      return@launch
    }
    val cur = Store.track(t.id)
    if (cur == null || cur.uri != t.uri || cur.lyrics != t.lyrics) return@launch
    if (text == null) Toast.makeText(app, tr("Текст не найден"), Toast.LENGTH_SHORT).show()
    else { Store.saveTrack(cur.copy(lyrics = text)); Toast.makeText(app, tr("Текст найден"), Toast.LENGTH_SHORT).show() }
  }
}
