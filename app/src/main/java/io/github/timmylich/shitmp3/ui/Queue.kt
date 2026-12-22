/** Play queue as a sheet over every screen; it grows out of the card that opened it (mini player or the player's "next" card). */
package io.github.timmylich.shitmp3.ui

import io.github.timmylich.shitmp3.tr

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.lib.mmss
import io.github.timmylich.shitmp3.media.Playback

object QueueUi {
  var open by mutableStateOf(false)
  /** Window bounds of the card the sheet grows from; empty = bottom of the screen. */
  var from by mutableStateOf(Rect.Zero); private set
  fun show(anchor: Rect = Rect.Zero) { from = anchor; open = true }
  fun hide() { open = false }

  /** Finger-driven opening (drag up on the player's "next" card): 0 = card, 1 = full sheet; null when not dragging. */
  var manual by mutableStateOf<Float?>(null)
  var releaseSeq by mutableIntStateOf(0); private set
  var releaseOpen = false; private set
  fun beginDrag(anchor: Rect) { from = anchor; manual = 0f; open = true }
  fun dragBy(f: Float) { manual = ((manual ?: 0f) + f).coerceIn(0f, 1f) }
  fun endDrag(velocityUp: Float = 0f) { releaseOpen = (manual ?: 0f) > 0.3f || velocityUp > 1000f; releaseSeq++ }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

@Composable
fun QueueSheet() {
  val p = remember { Animatable(0f) }
  var shown by remember { mutableStateOf(false) }
  val open = QueueUi.open && Playback.currentId != null
  LaunchedEffect(open) {
    if (open) {
      shown = true
      if (QueueUi.manual == null) p.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 380f))
    } else if (shown) {
      p.animateTo(0f, tween(260))
      shown = false
      QueueUi.hide()
    }
  }
  // Finger lifted: continue from where it was to fully open or back into the card.
  LaunchedEffect(QueueUi.releaseSeq) {
    val m = QueueUi.manual ?: return@LaunchedEffect
    p.snapTo(m)
    QueueUi.manual = null
    if (QueueUi.releaseOpen) p.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 380f)) else QueueUi.hide()
  }
  if (!shown) return
  BackHandler { QueueUi.hide() }
  val d = LocalDensity.current
  val win = LocalWindowInfo.current.containerSize
  val top = WindowInsets.statusBars.getTop(d) + with(d) { 8.dp.toPx() }
  val margin = with(d) { 8.dp.toPx() }
  val from = QueueUi.from.takeIf { it != Rect.Zero } ?: with(d) { Rect(margin, win.height - 150.dp.toPx(), win.width - margin, win.height - 70.dp.toPx()) }
  val k = QueueUi.manual ?: p.value
  val l = lerp(from.left, margin, k)
  val r = lerp(from.right, win.width - margin, k)
  val t = lerp(from.top, top, k)
  val b = from.bottom
  val cur = Store.track(Playback.currentId)
  val all = remember(Store.data.tracks) { Store.data.tracks.associateBy { it.id } }
  val next = remember(Playback.queue, all) {
    Playback.queue.mapIndexedNotNull { i, id -> all[id]?.let { IndexedValue(i, it) } }
  }

  Box(Modifier.fillMaxSize().graphicsLayer { alpha = k }.background(Color.Black.copy(alpha = 0.45f)).clickable(remember { MutableInteractionSource() }, null) { QueueUi.hide() })
  Column(
    Modifier.offset { IntOffset(l.toInt(), t.toInt()) }
      .width(with(d) { (r - l).toDp() }).height(with(d) { (b - t).coerceAtLeast(1f).toDp() })
      .graphicsLayer { shadowElevation = 24.dp.toPx(); shape = RoundedCornerShape(18.dp); clip = true }
      .background(Color(0xF7202024)),
  ) {
    // The card's top row: the current track rides up with the sheet's top edge.
    Row(
      Modifier.fillMaxWidth().clickable { QueueUi.hide() }
        .pointerInput(Unit) { detectVerticalDragGestures { _, dy -> if (dy > 10) QueueUi.hide() } }
        .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      CoverArt(cur, Modifier.size(46.dp), 138, 9)
      Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text(cur?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(cur?.artist.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = Dim)
      }
      Icon(if (Playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Пауза/играть"), Modifier.size(34.dp).press { Playback.toggle() })
      Spacer(Modifier.width(10.dp))
      Icon(Icons.Rounded.KeyboardArrowDown, tr("Закрыть"), Modifier.size(30.dp).graphicsLayer { alpha = k }, tint = Dim)
    }
    Column(Modifier.graphicsLayer { alpha = k }) {
      Text(if (next.isEmpty()) tr("Дальше ничего нет") else tr("Далее · {0}", next.size), Modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
      val rowPx = with(d) { 58.dp.toPx() }
      var from by remember { mutableStateOf<Int?>(null) }
      var dy by remember { mutableFloatStateOf(0f) }
      fun destination() = from?.takeIf { it in next.indices }?.let {
        (it + (dy / rowPx).roundToInt()).coerceIn(0, next.lastIndex)
      }
      val target = destination()
      LazyColumn {
        items(next.size, key = { "${next[it].value.id}#$it" }) { i ->
          val tr = next[i].value
          val f = from
          val shift = when {
            f == null || target == null -> 0f
            i == f -> dy
            i in (f + 1)..target -> -rowPx
            i in target until f -> rowPx
            else -> 0f
          }
          Row(
            Modifier.fillMaxWidth().height(58.dp).zIndex(if (i == f) 1f else 0f)
              .graphicsLayer { translationY = shift; if (i == f) { scaleX = 1.03f; scaleY = 1.03f; shadowElevation = 12.dp.toPx() } }
              .background(if (i == f) Color(0xFF2C2C30) else Color.Transparent)
              .clickable { Playback.jumpTo(next[i].index, tr.id) }.padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            // Drag zone on the left edge.
            Box(
              Modifier.width(44.dp).fillMaxHeight().then(
                Modifier.pointerInput(i, next, rowPx) {
                  detectDragGestures(
                    onDragStart = { from = i; dy = 0f },
                    onDragEnd = { destination()?.let { t -> if (t != i) Playback.moveInQueue(next[i].index, next[t].index) }; from = null; dy = 0f },
                    onDragCancel = { from = null; dy = 0f },
                  ) { ch, amount -> ch.consume(); dy += amount.y }
                },
              ),
              contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.DragHandle, tr("Перетащить"), Modifier.size(22.dp), tint = Dim) }
            CoverArt(tr, Modifier.size(42.dp), 126, 6)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
              Text(tr.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
              Text(tr.artist.ifEmpty { tr("Неизвестный исполнитель") }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = Dim)
            }
            Text(mmss(tr.durationMs), fontSize = 13.sp, color = Dim)
          }
        }
        item { Spacer(Modifier.height(12.dp)) }
      }
    }
  }
}

private fun white(a: Float) = Color.White.copy(alpha = a)
