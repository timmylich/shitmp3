package io.github.timmylich.shitmp3.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Loop
import io.github.timmylich.shitmp3.media.Clock
import io.github.timmylich.shitmp3.media.SpectrumTap
import android.widget.Toast
import android.os.SystemClock
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.CornerRadius
import io.github.timmylich.shitmp3.tr

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.lib.Covers
import io.github.timmylich.shitmp3.lib.mmss
import io.github.timmylich.shitmp3.lib.palette
import io.github.timmylich.shitmp3.media.Modes
import io.github.timmylich.shitmp3.lib.Waves
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.draw.drawBehind
import io.github.timmylich.shitmp3.media.Fx
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Equalizer
import io.github.timmylich.shitmp3.media.Playback
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private fun white(a: Float) = Color.White.copy(alpha = a)

/** Frosted glass used by the floating mini player and the tab bar. */
val Glass = HazeStyle(Color(0xFF121214), HazeTint(Color(0xFF1C1C1E).copy(alpha = 0.62f)), 30.dp, 0.04f)

/** Next track slides in from the right, previous from the left. */
private fun AnimatedContentTransitionScope<*>.trackSlide(): ContentTransform {
  val d = Playback.dir
  return (slideInHorizontally(tween(380)) { it * d } + fadeIn(tween(380))) togetherWith (slideOutHorizontally(tween(380)) { -it * d } + fadeOut(tween(250)))
}

/** Player cover: travels from one screen edge to the other (not clipped to its own box). */
private fun AnimatedContentTransitionScope<*>.coverSlide(screen: Int): ContentTransform {
  val d = Playback.dir
  return (slideInHorizontally(tween(420)) { screen * d } togetherWith slideOutHorizontally(tween(420)) { -screen * d }) using SizeTransform(clip = false)
}

/** Player title: forward — the new one fades in just left of the ••• button while the old one leaves to the left;
 *  back — the new one comes in from the left edge. */
private fun AnimatedContentTransitionScope<*>.titleSlide(screen: Int): ContentTransform =
  if (Playback.dir > 0) (slideInHorizontally(tween(450)) { it / 6 } + fadeIn(tween(450, 120))) togetherWith (slideOutHorizontally(tween(380)) { -screen } + fadeOut(tween(300))) using SizeTransform(clip = false)
  else (slideInHorizontally(tween(420)) { -screen } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(tween(380)) { screen } + fadeOut(tween(300))) using SizeTransform(clip = false)

/** Playback position; [smooth] polls every frame (karaoke fill), otherwise 4 times a second. */
@Composable
internal fun playbackPosition(smooth: Boolean): Pair<Long, Long> {
  var pos by remember { mutableLongStateOf(Playback.positionMs) }
  var dur by remember { mutableLongStateOf(0L) }
  LaunchedEffect(Playback.controller, Playback.currentId, smooth, Playback.playing) {
    while (Playback.controller != null) {
      pos = Playback.positionMs
      dur = Playback.durationMs
      if (smooth && Playback.playing) withFrameMillis { } else delay(250)
    }
  }
  return pos to dur
}

/** Floating glass card above the tab bar: swipe sideways to stop the music, up (or tap) to open the player.
 *  Below it a strip of the next 6 tracks: tap a title to jump to it, anywhere else to open the queue. */
@Composable
fun MiniPlayer(haze: HazeState) {
  val t = Store.track(Playback.currentId) ?: return
  val scope = rememberCoroutineScope()
  var x by remember { mutableFloatStateOf(0f) }
  var w by remember { mutableFloatStateOf(1f) }
  val anchor = remember { Anchor() }
  val all = remember(Store.data.tracks) { Store.data.tracks.associateBy { it.id } }
  val next = Playback.queue.take(6).mapIndexedNotNull { i, id -> all[id]?.let { IndexedValue(i, it) } }
  Column(
    Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth()
      .onSizeChanged { w = it.width.toFloat() }
      .onGloballyPositioned { anchor.coords = it }
      // Shadow, clip and the swipe offset in one layer, so the shadow moves with the card.
      .graphicsLayer {
        translationX = x
        alpha = 1f - (abs(x) / w).coerceIn(0f, 1f) * 0.8f
        shadowElevation = 18.dp.toPx()
        shape = RoundedCornerShape(18.dp)
        clip = true
      }
      .hazeEffect(haze, Glass)
      .pointerInput(Unit) {
        detectHorizontalDragGestures(
          onDragEnd = {
            val gone = abs(x) > w * 0.35f
            scope.launch {
              animate(x, if (gone) w * 1.1f * (if (x > 0) 1 else -1) else 0f, animationSpec = tween(220)) { v, _ -> x = v }
              if (gone) { Playback.stop(); x = 0f }
            }
          },
          onDragCancel = { scope.launch { animate(x, 0f) { v, _ -> x = v } } },
        ) { _, dx -> x += dx }
      }
      .pointerInput(Unit) { detectVerticalDragGestures { _, dy -> if (dy < -8) Nav.player = true } },
  ) {
    Row(Modifier.fillMaxWidth().clickable { Nav.player = true }.padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      AnimatedContent(t, transitionSpec = { trackSlide() }, contentKey = { it.id }, label = "mini", modifier = Modifier.weight(1f)) { tr ->
        Row(verticalAlignment = Alignment.CenterVertically) {
          CoverArt(tr, Modifier.size(46.dp), 138, 9)
          Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(tr.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (tr.artist.isNotEmpty()) Text(tr.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Dim)
          }
        }
      }
      Icon(Icons.Rounded.FastRewind, tr("Предыдущий"), Modifier.size(30.dp).press { Playback.prev() })
      Spacer(Modifier.width(12.dp))
      Icon(if (Playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Пауза/играть"), Modifier.size(36.dp).press { Playback.toggle() })
      Spacer(Modifier.width(12.dp))
      Icon(Icons.Rounded.FastForward, tr("Следующий"), Modifier.size(30.dp).press { Playback.next() })
    }
    MiniSeek()
    if (next.isNotEmpty()) NextStrip(next) { QueueUi.show(anchor.rect()) }
  }
}

/** Thin seek line in the mini player: tap or drag to move; position read 4 times a second only here. */
@Composable
private fun MiniSeek() {
  val (pos, dur) = playbackPosition(false)
  var drag by remember { mutableStateOf<Float?>(null) }
  val f = drag ?: if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
  val accent = androidx.compose.material3.MaterialTheme.colorScheme.primary
  val shown = drag?.let { (it * dur).toLong() } ?: pos
  Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
  Text(mmss(shown), Modifier.width(34.dp), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Dim)
  Canvas(
    Modifier.weight(1f).height(16.dp)
      .pointerInput(dur) { detectTapGestures { if (dur > 0) Playback.seek((it.x / size.width * dur).toLong()) } }
      .pointerInput(dur) {
        detectHorizontalDragGestures(
          onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
          onDragEnd = { drag?.let { Playback.seek((it * dur).toLong()) }; drag = null },
          onDragCancel = { drag = null },
        ) { ch, dx -> ch.consume(); drag = ((drag ?: 0f) + dx / size.width).coerceIn(0f, 1f) }
      },
  ) {
    val h = (if (drag != null) 5.dp else 3.dp).toPx()
    val y = size.height / 2 - h / 2
    val r = androidx.compose.ui.geometry.CornerRadius(h / 2)
    drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(0f, y), Size(size.width, h), r)
    drawRoundRect(if (drag != null) Color.White else accent, Offset(0f, y), Size(size.width * f, h), r)
  }
  Text("-" + mmss((dur - shown).coerceAtLeast(0)), Modifier.width(38.dp), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Dim, textAlign = TextAlign.End)
  }
}

/** "Далее:" stays put; the titles after it scroll sideways. */
@Composable
private fun NextStrip(next: List<IndexedValue<Track>>, openQueue: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().clickable(onClick = openQueue).padding(start = 12.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, Modifier.size(15.dp), tint = Dim)
    Text(tr("Далее:"), Modifier.padding(start = 6.dp, end = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Dim)
    LazyRow(
      Modifier.weight(1f).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.05f to Color.Black, 0.9f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
      },
      // Leaves room for the soft left edge so the first title starts fully visible.
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      items(next.size) { i ->
        Text(
          next[i].value.title, Modifier.clip(CircleShape).background(Fill).clickable { Playback.jumpTo(next[i].index, next[i].value.id) }.padding(horizontal = 10.dp, vertical = 4.dp),
          fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, color = white(0.9f),
        )
      }
    }
  }
}

/** Under the controls in the player: what plays next; tap grows the queue out of it. */
@Composable
private fun NextCard() {
  val next = Playback.queue.firstOrNull()?.let { Store.track(it) } ?: return
  val anchor = remember { Anchor() }
  val topInset = WindowInsets.statusBars.getTop(LocalDensity.current)
  Row(
    Modifier.fillMaxWidth().onGloballyPositioned { anchor.coords = it }
      .clip(RoundedCornerShape(16.dp)).background(white(0.1f)).clickable { QueueUi.show(anchor.rect()) }
      // Pull up: the queue grows out of this card and follows the finger.
      .pointerInput(Unit) {
        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
        detectVerticalDragGestures(
          onDragStart = { tracker.resetTracking(); QueueUi.beginDrag(anchor.rect()) },
          onDragEnd = { QueueUi.endDrag(-tracker.calculateVelocity().y) },
          onDragCancel = { QueueUi.endDrag() },
        ) { ch, dy ->
          ch.consume()
          tracker.addPosition(ch.uptimeMillis, ch.position)
          val distance = (anchor.rect().top - topInset).coerceAtLeast(200f)
          QueueUi.dragBy(-dy / distance)
        }
      }
      .padding(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    CoverArt(next, Modifier.size(42.dp), 126, 8)
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
      Text(tr("Далее"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = white(0.55f))
      Text(next.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
    Icon(Icons.AutoMirrored.Rounded.QueueMusic, tr("Очередь"), Modifier.size(24.dp), tint = white(0.7f))
  }
}

/** Player as an iOS sheet with two states, open and closed: it follows the finger and then always snaps to one of them. */
@Composable
fun PlayerSheet() {
  val h = LocalWindowInfo.current.containerSize.height.toFloat().coerceAtLeast(1f)
  val y = remember { Animatable(h) }
  var drag by remember { mutableFloatStateOf(0f) }
  var shown by remember { mutableStateOf(false) }
  val open = Nav.player && Playback.currentId != null
  LaunchedEffect(open) {
    if (open) {
      shown = true
      y.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 380f))
    } else if (shown) {
      y.animateTo(h, tween(260, easing = FastOutLinearInEasing))
      shown = false
    }
  }
  if (!shown) return
  val offset = { (y.value + drag).coerceAtLeast(0f) }
  // The app behind dims while the sheet is up.
  Box(Modifier.fillMaxSize().graphicsLayer { alpha = (1f - offset() / h).coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.55f)))
  val state = rememberDraggableState { dy -> drag = (drag + dy).coerceAtLeast(-y.value) }
  NowPlaying(
    offset,
    Modifier.draggable(state, Orientation.Vertical, onDragStopped = { v ->
      // Fold the finger offset into the animation, then settle: never left half-open.
      y.snapTo(offset())
      drag = 0f
      if (y.value > h * 0.15f || v > 1200f) {
        if (Nav.player) Nav.player = false else y.animateTo(h, tween(220))
      } else y.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
    }),
  )
}

@Composable
private fun NowPlaying(offset: () -> Float, modifier: Modifier) {
  val t = Store.track(Playback.currentId) ?: return
  BackHandler { Nav.player = false }
  val ctx = LocalContext.current
  val bmp by produceState<Bitmap?>(null, t.uri, t.cover) { value = Covers.load(ctx, t, 900) }
  val pal = remember(bmp) { bmp?.let(::palette) ?: listOf(Color(0xFF4A1C3A), Color(0xFF1C2450), Color(0xFF5A1C24), Color(0xFF1C3A44), Color(0xFF241C30)) }
  val hasLyrics = t.lyrics.isNotBlank()
  var lyricsOn by remember(t.id) { mutableStateOf(hasLyrics) }
  val showLyrics = lyricsOn && hasLyrics
  val coverFrac by animateFloatAsState(if (showLyrics) 0.62f else 1f, tween(450), label = "cover")
  val coverK by animateFloatAsState(if (Playback.playing || showLyrics) 1f else 0.84f, spring(dampingRatio = 0.6f, stiffness = 300f), label = "coverk")
  var effects by remember(t.id) { mutableStateOf(false) }

  CompositionLocalProvider(LocalContentColor provides Color.White) {
    Box(
      Modifier.fillMaxSize()
        .graphicsLayer {
          val y = offset()
          translationY = y
          shape = RoundedCornerShape(if (y > 1f) 28.dp else 0.dp)
          clip = true
        }
        .then(modifier),
    ) {
      Gradient(pal, Store.data.settings.gradient && Playback.playing)
      Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp)) {
        // Grabber, as on iOS sheets.
        Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp).clickable { Nav.player = false }, contentAlignment = Alignment.Center) {
          Box(Modifier.size(38.dp, 5.dp).background(white(0.35f), CircleShape))
        }
        val screen = LocalWindowInfo.current.containerSize.width
        val visualize = Store.data.settings.visualizer && !showLyrics
        DisposableEffect(visualize) {
          Fx.spectrum.active = visualize
          onDispose { Fx.spectrum.active = false }
        }
        val px = (screen - with(LocalDensity.current) { 56.dp.roundToPx() }).coerceAtLeast(1)
        AnimatedContent(t, Modifier.fillMaxWidth(), transitionSpec = { coverSlide(screen) }, contentKey = { it.id }, label = "cover") { tr ->
          Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
              Modifier.fillMaxWidth(coverFrac).aspectRatio(1f)
                .graphicsLayer { scaleX = coverK; scaleY = coverK }
                .shadow(30.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(14.dp)),
            ) {
              CoverArt(tr, Modifier.fillMaxSize(), px, 14)
              if (visualize) Visualizer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.45f))
            }
          }
        }
        if (!showLyrics) Spacer(Modifier.weight(1f)) else Spacer(Modifier.height(22.dp))
        TitleRow(t, { lyricsOn = !lyricsOn }, { effects = true })
        Spacer(Modifier.height(16.dp))
        androidx.compose.runtime.key(t.id) { Scrubber(t) }
        Controls()
        if (showLyrics) androidx.compose.runtime.key(t.id) { Lyrics(t, Modifier.weight(1f)) }
        else {
          Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { NextCard() }
          BottomRow(t, hasLyrics) { lyricsOn = true }
        }
      }
    }
  }
  if (effects) EffectsDialog(listOf(t.id)) { effects = false }
}

@Composable
private fun TitleRow(t: Track, toggleLyrics: () -> Unit, openEffects: () -> Unit) {
  var menu by remember { mutableStateOf(false) }
  val ctx = LocalContext.current
  Row(verticalAlignment = Alignment.CenterVertically) {
    val screen = LocalWindowInfo.current.containerSize.width
    AnimatedContent(t, Modifier.weight(1f), transitionSpec = { titleSlide(screen) }, contentKey = { it.id }, label = "title") { tr ->
      Column {
        Text(tr.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(tr.artist.ifEmpty { tr("Неизвестный исполнитель") }, fontSize = 19.sp, fontWeight = FontWeight.Medium, color = white(0.62f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (tr.speed != 1f || tr.reverb > 0f) Text(
          listOfNotNull(if (tr.speed != 1f) tr("скорость ×%.2f").format(tr.speed) else null, if (tr.reverb > 0f) "reverb ${(tr.reverb * 100).toInt()}%" else null).joinToString(" · "),
          fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = white(0.5f),
        )
      }
    }
    Box {
      Box(Modifier.size(32.dp).background(white(0.16f), CircleShape).press { menu = true }, contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.MoreHoriz, tr("Ещё"), Modifier.size(22.dp))
      }
      IosMenu(menu, { menu = false }) {
        MenuItem("Slowed / Reverb", Icons.Rounded.GraphicEq) { menu = false; openEffects() }
        MenuItem(if (Modes.repeatLeft > 0) tr("Повторить ещё: {0}", Modes.repeatLeft) else tr("Повторить трек N раз"), Icons.Rounded.RepeatOne) { Playback.cycleRepeatN() }
        MenuItem(tr("Очередь"), Icons.AutoMirrored.Rounded.QueueMusic) { menu = false; QueueUi.show() }
        if (t.lyrics.isNotBlank()) MenuItem(tr("Титры: показать / скрыть"), Icons.Rounded.FormatQuote) { toggleLyrics(); menu = false }
        else MenuItem(tr("Найти текст песни"), Icons.Rounded.Search) {
          menu = false
          findLyrics(ctx, t)
        }
        MenuItem(
          when { Clock.loopB >= 0 -> tr("Повтор куска: выключить"); Clock.loopA >= 0 -> tr("Повтор куска: отметить конец"); else -> tr("Повтор куска: отметить начало") },
          Icons.Rounded.Loop,
        ) { menu = false; Toast.makeText(ctx, Clock.cycleLoop(), Toast.LENGTH_SHORT).show() }
        MenuItem(tr("Редактировать трек и титры"), Icons.Rounded.Edit) { menu = false; Nav.push(Route.Edit(t.id)) }
      }
    }
  }
}

/** The part of the outline that the trim keeps. */
fun clipLevels(levels: FloatArray, t: Track): FloatArray {
  if (levels.isEmpty() || t.durationMs <= 0 || (t.clipStartMs <= 0 && t.clipEndMs <= 0)) return levels
  val n = levels.size
  val a = (t.clipStartMs * n / t.durationMs).toInt().coerceIn(0, n - 1)
  val b = ((if (t.clipEndMs > t.clipStartMs) t.clipEndMs else t.durationMs) * n / t.durationMs).toInt().coerceIn(a + 1, n)
  return levels.copyOfRange(a, b)
}

/** Thin iOS scrubber: tap or drag anywhere on it; it thickens while dragging.
 *  After a seek it keeps showing the target until playback gets there, so the thumb never jumps back. */
@Composable
private fun Scrubber(t: Track) {
  val (pos, dur) = playbackPosition(false)
  var drag by remember { mutableStateOf<Float?>(null) }
  val ctx = LocalContext.current
  // Loudness outline, loaded as soon as the player shows the track, so it is ready when the finger goes down.
  val levels by produceState<FloatArray?>(null, t.uri) { value = Waves.load(ctx, t) }
  val waveAlpha by animateFloatAsState(if (drag != null && levels != null) 1f else 0f, tween(220), label = "wave")
  val bars = remember(levels, t.clipStartMs, t.clipEndMs, t.durationMs) { levels?.let { clipLevels(it, t) } }
  var target by remember { mutableStateOf<Long?>(null) }
  LaunchedEffect(pos, target) { target?.let { if (abs(pos - it) < 1200) target = null } }
  LaunchedEffect(target) { if (target != null) { delay(2500); target = null } }
  fun seek(ms: Long) { target = ms; Playback.seek(ms) }
  val shownMs = drag?.let { (it * dur).toLong() } ?: target ?: pos
  val f = if (dur > 0) (shownMs.toFloat() / dur).coerceIn(0f, 1f) else 0f
  val h by animateDpAsState(if (drag != null) 12.dp else 7.dp, label = "h")
  Box(
    Modifier.fillMaxWidth().height(24.dp)
      // While dragging, the outline rises above the bar: loud parts (chorus, drop) are easy to spot.
      .drawBehind {
        val b = bars ?: return@drawBehind
        if (waveAlpha <= 0f) return@drawBehind
        val maxH = 46.dp.toPx()
        val bottom = -6.dp.toPx()
        val step = size.width / b.size
        val played = drag ?: 0f
        b.forEachIndexed { i, v ->
          val h = (0.08f + 0.92f * v) * maxH * waveAlpha
          val x = i * step
          drawRoundRect(
            Color.White.copy(alpha = (if (x / size.width <= played) 0.95f else 0.35f) * waveAlpha),
            Offset(x + step * 0.2f, bottom - h), Size(step * 0.6f, h), androidx.compose.ui.geometry.CornerRadius(step * 0.3f),
          )
        }
      }
      .pointerInput(dur) { detectTapGestures { if (dur > 0) seek((it.x / size.width * dur).toLong()) } }
      .pointerInput(dur) {
        detectHorizontalDragGestures(
          onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
          onDragEnd = { drag?.let { seek((it * dur).toLong()) }; drag = null },
          onDragCancel = { drag = null },
        ) { _, dx -> drag = ((drag ?: 0f) + dx / size.width).coerceIn(0f, 1f) }
      },
    contentAlignment = Alignment.CenterStart,
  ) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
      Modifier.fillMaxWidth().height(h).clip(CircleShape).background(white(0.27f)).drawBehind {
        // A-B loop: the repeated part is tinted.
        if (Clock.loopA >= 0 && dur > 0) {
          val a = Clock.loopA.toFloat() / dur * size.width
          val b = if (Clock.loopB > Clock.loopA) Clock.loopB.toFloat() / dur * size.width else a + 3.dp.toPx()
          drawRect(accent.copy(alpha = 0.9f), Offset(a, 0f), Size((b - a).coerceAtLeast(2f), size.height))
        }
      },
    ) {
      Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(white(if (drag != null) 1f else 0.86f)))
    }
  }
  Row {
    Text(mmss(shownMs), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = white(0.58f))
    Spacer(Modifier.weight(1f))
    Text("-" + mmss((dur - shownMs).coerceAtLeast(0)), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = white(0.58f))
  }
}

@Composable
private fun Controls() {
  Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Rounded.FastRewind, tr("Предыдущий"), Modifier.size(52.dp).press { Playback.prev() })
    Icon(if (Playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Пауза/играть"), Modifier.size(76.dp).press { Playback.toggle() })
    Icon(Icons.Rounded.FastForward, tr("Следующий"), Modifier.size(52.dp).press { Playback.next() })
  }
}

@Composable
private fun BottomRow(t: Track, hasLyrics: Boolean, openLyrics: () -> Unit) {
  // Short note above the buttons after Slowed / equalizer taps.
  var hint by remember { mutableStateOf("") }
  LaunchedEffect(hint) { if (hint.isNotEmpty()) { delay(1600); hint = "" } }
  val hintAlpha by animateFloatAsState(if (hint.isNotEmpty()) 1f else 0f, label = "hint")
  val cur = Store.track(t.id) ?: t
  Text(hint.ifEmpty { " " }, Modifier.fillMaxWidth().graphicsLayer { alpha = hintAlpha }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = white(0.7f), textAlign = TextAlign.Center)
  Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
    Icon(Icons.Rounded.Shuffle, tr("Перемешать"), Modifier.size(26.dp).press { Playback.toggleShuffle() }, tint = white(if (Playback.shuffle) 1f else 0.45f))
    Icon(Icons.Rounded.FormatQuote, tr("Титры"), Modifier.size(26.dp).press { if (hasLyrics) openLyrics() }, tint = white(if (hasLyrics) 0.85f else 0.25f))
    Icon(Icons.Rounded.SlowMotionVideo, "Slowed", Modifier.size(26.dp).press { showEffects(listOf(cur.id)) }, tint = white(if (cur.speed != 1f || cur.reverb > 0f) 1f else 0.45f))
    Icon(Icons.Rounded.Equalizer, tr("Пресет эквалайзера"), Modifier.size(26.dp).press { hint = Fx.nextPreset() }, tint = white(if (Store.data.settings.eqOn) 1f else 0.45f))
    Box {
      var sleepMenu by remember { mutableStateOf(false) }
      val sleeping = Clock.sleepAt > 0 || Clock.sleepAfterTrack
      Icon(Icons.Rounded.Bedtime, tr("Таймер сна"), Modifier.size(26.dp).press { sleepMenu = true }, tint = white(if (sleeping) 1f else 0.45f))
      IosMenu(sleepMenu, { sleepMenu = false }) {
        if (sleeping) MenuItem(
          if (Clock.sleepAfterTrack) tr("Выключить таймер (после трека)")
          else tr("Выключить таймер (ещё {0} мин)", (Clock.sleepAt - SystemClock.elapsedRealtime()) / 60_000 + 1),
          danger = true,
        ) { Clock.sleepOff(); sleepMenu = false; hint = tr("Таймер сна выключен") }
        for (m in listOf(15, 30, 45, 60, 90)) MenuItem(tr("{0} мин", m)) { Clock.sleepIn(m); sleepMenu = false; hint = tr("Пауза через {0} мин", m) }
        MenuItem(tr("После этого трека")) { Clock.sleepAtTrackEnd(); sleepMenu = false; hint = tr("Пауза после этого трека") }
      }
    }
    Icon(
      if (Playback.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, tr("Повтор"),
      Modifier.size(26.dp).press { Playback.cycleRepeat() }, tint = white(if (Playback.repeat != Player.REPEAT_MODE_OFF) 1f else 0.45f),
    )
  }
}

/** Slowly drifting round blobs of cover colours, darker at the bottom. Drifts only while [animate] (playing), freezes on pause. */
@Composable
private fun Gradient(pal: List<Color>, animate: Boolean) {
  val colors = pal.map { animateColorAsState(it, tween(900), label = "c").value }
  var ph by remember { mutableFloatStateOf(3f) }
  LaunchedEffect(animate) {
    if (!animate) return@LaunchedEffect
    var last = 0L
    while (true) withFrameMillis { now ->
      if (last != 0L) ph += (now - last) / 1000f
      last = now
    }
  }
  Canvas(Modifier.fillMaxSize()) {
    drawRect(Color(0xFF0A0A0C))
    colors.forEachIndexed { i, c ->
      val cx = 0.5f + 0.45f * sin(ph * (0.25f + 0.07f * i) + i * 1.7f)
      val cy = 0.45f + 0.45f * cos(ph * (0.2f + 0.05f * i) + i * 2.3f)
      val r = size.width * 1.05f
      val center = Offset(size.width * cx, size.height * cy)
      drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), center, r), r, center)
    }
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), startY = size.height * 0.45f))
  }
}

/** Spectrum bars from the player's own audio over the lower part of the cover; they fall back to rest on pause. */
@Composable
private fun Visualizer(modifier: Modifier) {
  val b = remember { FloatArray(SpectrumTap.BANDS) }
  val shown = remember { FloatArray(SpectrumTap.BANDS) }
  var frame by remember { mutableLongStateOf(0L) }
  LaunchedEffect(Unit) { while (true) withFrameMillis { frame = it } }
  Canvas(modifier) {
    @Suppress("UNUSED_EXPRESSION") frame
    Fx.spectrum.readBands(b)
    val n = shown.size
    val w = size.width / n
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f))))
    for (i in 0 until n) {
      val target = if (Playback.playing) b[i] else 0f
      // Rise at once, fall slowly, like a level meter.
      shown[i] = if (target > shown[i]) target else shown[i] * 0.9f + target * 0.1f
      val h = (0.03f + 0.85f * shown[i]) * size.height
      drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(i * w + w * 0.18f, size.height - h - 6.dp.toPx()), Size(w * 0.64f, h), CornerRadius(w * 0.32f))
    }
  }
}
