/** Theme, navigation and shared composables. */
package io.github.timmylich.shitmp3.ui

import io.github.timmylich.shitmp3.tr

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material.icons.rounded.UnfoldMore
import io.github.timmylich.shitmp3.lib.deleteTrack
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.Typography
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameMillis
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.timmylich.shitmp3.data.Playlist
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.lib.Covers
import io.github.timmylich.shitmp3.lib.mmss
import io.github.timmylich.shitmp3.media.Playback

val ACCENTS = listOf(
  0xFFFF2D55, 0xFFFF375F, 0xFFFF453A, 0xFFFF7A00, 0xFFFF9F0A, 0xFFFFD400,
  0xFF30D158, 0xFF00C2A8, 0xFF40C8E0, 0xFF64D2FF, 0xFF3D8BFF, 0xFF5E5CE6,
  0xFF7C5CFF, 0xFFBF5AF2, 0xFFFF6FD8, 0xFFE5E5EA,
).map { Color(it) }

/** Accent from settings: a palette colour, or any hue picked on the slider. */
fun accentOf(s: io.github.timmylich.shitmp3.data.Settings): Color =
  if (s.accentHue >= 0f) Color.hsv(s.accentHue % 360f, 0.72f, 1f) else ACCENTS[s.accent.coerceIn(ACCENTS.indices)]

@Composable
fun AppTheme(content: @Composable () -> Unit) {
  val s = Store.data.settings
  val accent = accentOf(s)
  val bg = if (s.background == "black") Color.Black else Color(0xFF111113)
  // iOS-like heavy type: Medium body, Bold titles.
  val t = Typography()
  MaterialTheme(
    colorScheme = darkColorScheme(
      primary = accent,
      onPrimary = if (accent.luminance() > 0.5f) Color.Black else Color.White,
      secondaryContainer = accent.copy(alpha = 0.22f),
      onSecondaryContainer = Color.White,
      background = bg,
      surface = bg,
      surfaceContainer = Color(0xFF242426),
      surfaceContainerHigh = Color(0xFF2C2C2E),
      surfaceContainerHighest = Color(0xFF3A3A3C),
    ),
    typography = t.copy(
      bodyLarge = t.bodyLarge.copy(fontWeight = FontWeight.Medium, fontSize = 17.sp, letterSpacing = (-0.2).sp),
      bodyMedium = t.bodyMedium.copy(fontWeight = FontWeight.Medium),
      bodySmall = t.bodySmall.copy(fontWeight = FontWeight.Medium),
      labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
      titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
      headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp),
    ),
    content = content,
  )
}

/** Translucent fills: controls sit on a gradient or a blurred picture, so they tint it instead of hiding it. */
val Fill = Color.White.copy(alpha = 0.11f)
val Fill2 = Color.White.copy(alpha = 0.18f)

/** Height of the frosted bottom bar; lists end with [BottomSpace] so their last row can scroll above it. */
val LocalBottomPad = compositionLocalOf { 0.dp }

@Composable
fun BottomSpace() = Spacer(Modifier.height(LocalBottomPad.current + 16.dp))

/** App background chosen in settings: solid, accent gradient, blurred current cover or a blurred picture. */
@Composable
fun AppBackground() {
  val s = Store.data.settings
  val ctx = LocalContext.current
  val accent = MaterialTheme.colorScheme.primary
  when (s.background) {
    "black" -> Box(Modifier.fillMaxSize().background(Color.Black))
    "dark" -> Box(Modifier.fillMaxSize().background(Color(0xFF111113)))
    "cover", "image" -> {
      val track = if (s.background == "cover") Store.track(Playback.currentId) else s.bgImage?.let { Track(uri = it, title = "", cover = it) }
      val bmp by produceState<Bitmap?>(null, track?.uri, track?.cover) {
        // A few pixels stretched with bilinear filtering = a strong blur on every Android version.
        value = track?.let { Covers.load(ctx, it, 96) }?.let { Bitmap.createScaledBitmap(it, 12, 12, true) }
      }
      Box(Modifier.fillMaxSize().background(Color(0xFF111113))) {
        Crossfade(bmp, animationSpec = tween(700), label = "bg") { b ->
          if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize().blur(24.dp), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.6f)))))
      }
    }
    else -> {
      val colors = gradientColors(s.gradientPreset, accent)
      var ph by remember { mutableFloatStateOf(0f) }
      LaunchedEffect(s.gradientMotion) {
        if (!s.gradientMotion) return@LaunchedEffect
        var last = 0L
        while (true) withFrameMillis { now -> if (last != 0L) ph += (now - last) / 1000f; last = now }
      }
      GradientCanvas(colors, s.gradientStrength, ph, Modifier.fillMaxSize())
    }
  }
}

/** Background gradient presets: name + three blob colours. Index 0 follows the accent colour. */
val GRADIENTS: List<Pair<String, List<Color>>> get() = listOf(
  tr("Акцент") to emptyList(),
  tr("Закат") to listOf(Color(0xFFFF7A3D), Color(0xFFFF2D78), Color(0xFF7C3CFF)),
  tr("Океан") to listOf(Color(0xFF00C6FF), Color(0xFF2050FF), Color(0xFF3A1C9C)),
  tr("Аврора") to listOf(Color(0xFF3DFFB0), Color(0xFF00A0A0), Color(0xFF8A3CFF)),
  tr("Неон") to listOf(Color(0xFFFF2BD6), Color(0xFF00E5FF), Color(0xFF3D3DFF)),
  tr("Лес") to listOf(Color(0xFF6BD16B), Color(0xFF1E7A4A), Color(0xFF0E4A5A)),
  tr("Персик") to listOf(Color(0xFFFFB38A), Color(0xFFFF6F91), Color(0xFFC75BFF)),
  tr("Огонь") to listOf(Color(0xFFFFD23D), Color(0xFFFF5A1F), Color(0xFFB0102A)),
  tr("Ночь") to listOf(Color(0xFF3C3CB0), Color(0xFF6A2C8C), Color(0xFF101848)),
  tr("Лёд") to listOf(Color(0xFFBFEFFF), Color(0xFF6FA8FF), Color(0xFF4A4AA8)),
)

/** Preset index of the user's own three colours. */
const val CUSTOM_GRADIENT = 99

fun gradientColors(preset: Int, accent: Color): List<Color> =
  (if (preset == CUSTOM_GRADIENT) Store.data.settings.gradientCustom.map { Color(it.toULong() shl 32) }.takeIf { it.size == 3 } else null)
    ?: GRADIENTS.getOrNull(preset)?.second?.takeIf { it.isNotEmpty() }
    ?: listOf(accent, Color.hsv((accent.hue() + 40f) % 360f, 0.75f, 0.6f), Color.hsv((accent.hue() + 300f) % 360f, 0.6f, 0.45f))

/** Three soft blobs on near-black; [phase] (seconds) makes them drift. Also used for the small previews in settings. */
@Composable
fun GradientCanvas(colors: List<Color>, strength: Float, phase: Float, modifier: Modifier) = Canvas(modifier) {
  drawRect(Color(0xFF0C0C10))
  val k = strength.coerceIn(0.1f, 1f)
  val spots = listOf(Offset(0.05f, 0.05f), Offset(0.95f, 0.7f), Offset(0.3f, 1.0f))
  spots.forEachIndexed { i, o ->
    val c = colors[i % colors.size]
    val dx = 0.12f * sin(phase * (0.13f + 0.04f * i) + i * 2f)
    val dy = 0.1f * cos(phase * (0.11f + 0.05f * i) + i * 1.3f)
    val center = Offset(size.width * (o.x + dx), size.height * (o.y + dy))
    val r = size.maxDimension * (0.75f - 0.1f * i)
    drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.6f * k), Color.Transparent), center, r), r, center)
  }
}

private fun Color.hue(): Float = FloatArray(3).also { android.graphics.Color.colorToHSV(toArgb(), it) }[0]

sealed interface Route {
  data class Edit(val id: String) : Route
  data class PlaylistView(val id: String) : Route
  data object Support : Route
  data class PlaylistAdd(val id: String) : Route
  /** Artist ("artists") or album ("albums") page. */
  data class Group(val kind: String, val name: String) : Route
  data class Smart(val kind: String) : Route
}

object Nav {
  var tab by mutableStateOf(0)
  val stack = mutableStateListOf<Route>()
  var player by mutableStateOf(false)
  fun push(r: Route) { player = false; stack.add(r) }
  fun pop() = stack.removeAt(stack.lastIndex)
}

fun openUrl(ctx: Context, url: String) = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

@Composable
fun CoverArt(t: Track?, modifier: Modifier, px: Int, corner: Int = 8) {
  val ctx = LocalContext.current
  val bmp by produceState<Bitmap?>(null, t?.uri, t?.cover, px) { value = t?.let { Covers.load(ctx, it, px) } }
  val hue = ((t?.title?.hashCode() ?: 0) and 0xFFFF) % 360f
  Box(
    modifier.clip(RoundedCornerShape(corner.dp))
      .background(Brush.linearGradient(listOf(Color.hsv(hue, 0.6f, 0.45f), Color.hsv((hue + 50) % 360, 0.7f, 0.25f)))),
    contentAlignment = Alignment.Center,
  ) {
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(0.45f), tint = Color.White.copy(alpha = 0.75f))
  }
}

/** iOS-style large title; with [back] a compact title behind an accent chevron. */
@Composable
fun Header(title: String, back: Boolean = false, actions: @Composable () -> Unit = {}) {
  Row(Modifier.fillMaxWidth().padding(start = if (back) 4.dp else 20.dp, end = 8.dp, top = if (back) 4.dp else 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    if (back) IconButton({ Nav.pop() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, tr("Назад"), Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary) }
    Text(title, Modifier.weight(1f), fontSize = if (back) 20.sp else 34.sp, fontWeight = if (back) FontWeight.Bold else FontWeight.ExtraBold, letterSpacing = if (back) 0.sp else (-0.6).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) { actions() }
  }
}

/** iOS secondary label colour. */
val Dim = Color(0x99EBEBF5)

/** Rounded filled search field (iOS search bar). */
@Composable
fun SearchField(
  value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
  icon: ImageVector = Icons.Rounded.Search, ime: ImeAction = ImeAction.Search, onGo: () -> Unit = {},
) {
  BasicTextField(
    value, onChange, modifier.fillMaxWidth(), singleLine = true,
    textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
    keyboardOptions = KeyboardOptions(imeAction = ime),
    keyboardActions = KeyboardActions { onGo() },
    decorationBox = { inner ->
      Row(Modifier.height(40.dp).background(Fill, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = Dim)
        Box(Modifier.weight(1f).padding(horizontal = 6.dp)) {
          if (value.isEmpty()) Text(placeholder, color = Dim, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          inner()
        }
        if (value.isNotEmpty()) Icon(Icons.Rounded.Cancel, tr("Очистить"), Modifier.size(18.dp).clickable { onChange("") }, tint = Dim)
      }
    },
  )
}

/** Grey rounded button with accent icon and text (Apple Music "Play" / "Shuffle"). */
@Composable
fun PillButton(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, filled: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
  val accent = MaterialTheme.colorScheme.primary
  val fg = if (filled) MaterialTheme.colorScheme.onPrimary else accent
  Row(
    modifier.height(48.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f }.clip(RoundedCornerShape(12.dp))
      .background(if (filled) accent else Fill)
      .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp),
    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = fg)
    Text(text, Modifier.padding(start = if (icon != null) 8.dp else 0.dp), color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
  }
}

/** iOS segmented control. */
@Composable
fun Segmented(options: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
  // One highlight that slides to the picked option.
  BoxWithConstraints(modifier.height(34.dp).background(Fill, RoundedCornerShape(9.dp)).padding(2.dp)) {
    val w = maxWidth / options.size.coerceAtLeast(1)
    val index = options.indexOfFirst { it.first == selected }
    val x by animateDpAsState(w * index.coerceAtLeast(0), spring(dampingRatio = 0.8f, stiffness = 500f), label = "seg")
    if (index >= 0) Box(Modifier.offset(x = x).width(w).fillMaxHeight().shadow(3.dp, RoundedCornerShape(7.dp)).background(Color(0xFF636366), RoundedCornerShape(7.dp)))
    Row(Modifier.fillMaxSize()) {
      for ((id, label) in options) Box(
        Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { onSelect(id) },
        contentAlignment = Alignment.Center,
      ) { Text(label, fontSize = 13.sp, fontWeight = if (id == selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1) }
    }
  }
}

/** iOS tab bar (sits in the frosted bottom bar): the selected icon turns accent and pops. */
@Composable
fun TabBar(tabs: List<Pair<String, ImageVector>>, selected: Int, onSelect: (Int) -> Unit) {
  Row(Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp)) {
    tabs.forEachIndexed { i, (label, icon) ->
      val on = i == selected
      val c by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else Color(0xFF8E8E93), tween(250), label = "tab")
      val k by animateFloatAsState(if (on) 1f else 0.9f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "tabk")
      Column(
        Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { onSelect(i) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
      ) {
        Icon(icon, null, Modifier.size(27.dp).graphicsLayer { scaleX = k; scaleY = k }, tint = c)
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c)
      }
    }
  }
}

/** Press feedback without a ripple: the control shrinks a little. */
@Composable
fun Modifier.press(onClick: () -> Unit): Modifier {
  val src = remember { MutableInteractionSource() }
  val pressed by src.collectIsPressedAsState()
  val k by animateFloatAsState(if (pressed) 0.82f else 1f, label = "press")
  return graphicsLayer { scaleX = k; scaleY = k }.clickable(src, null, onClick = onClick)
}

/** Tap plays, double tap plays and opens the player, long press starts selection. In selection mode a check replaces the menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
  t: Track, onClick: () -> Unit, onDouble: () -> Unit = onClick, onLong: (() -> Unit)? = null, selected: Boolean? = null,
  menu: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
  val active = Playback.currentId == t.id
  var open by remember { mutableStateOf(false) }
  val bg by animateColorAsState(if (selected == true) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent, label = "sel")
  Row(
    Modifier.fillMaxWidth().background(bg)
      .combinedClickable(onClick = onClick, onDoubleClick = if (selected == null) onDouble else null, onLongClick = onLong)
      .padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    CoverArt(t, Modifier.size(48.dp), 144, 6)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(t.title, color = if (active) MaterialTheme.colorScheme.primary else Color.Unspecified, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (t.copied) Icon(Icons.Rounded.Shield, tr("Копия в памяти приложения"), Modifier.size(12.dp).padding(end = 2.dp), tint = Color.White.copy(alpha = 0.5f))
        Text(listOf(t.artist.ifEmpty { tr("Неизвестный исполнитель") }, mmss(t.durationMs)).joinToString(" · "), fontSize = 13.sp, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    if (selected != null) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
      Icon(
        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, Modifier.size(24.dp),
        tint = if (selected) MaterialTheme.colorScheme.primary else Dim,
      )
    } else Box {
      IconButton({ open = true }) { Icon(Icons.Rounded.MoreHoriz, tr("Меню"), tint = Dim) }
      IosMenu(open, { open = false }) { menu { open = false } }
    }
  }
}

/** Library track list; empty state when nothing matches. Long press selects tracks for bulk actions. */
@Composable
fun Tracks(list: List<Track>, empty: String, top: @Composable () -> Unit = {}, menu: @Composable ColumnScope.(Track, () -> Unit) -> Unit) {
  var selected by remember { mutableStateOf(emptySet<String>()) }
  val selecting = selected.isNotEmpty()
  BackHandler(selecting) { selected = emptySet() }
  fun toggle(id: String) { selected = if (id in selected) selected - id else selected + id }
  Column(Modifier.fillMaxSize()) {
    AnimatedVisibility(selecting) { SelectionBar(list, selected) { selected = it } }
    LazyColumn(Modifier.fillMaxSize()) {
      item { top() }
      if (list.isEmpty()) item { Text(empty, Modifier.fillMaxWidth().padding(32.dp), color = Dim) }
      items(list.size, key = { list[it].id }) { i ->
        val t = list[i]
        TrackRow(
          t,
          onClick = { if (selecting) toggle(t.id) else Playback.play(list, i) },
          onDouble = {
            if (Playback.currentId != t.id) Playback.play(list, i)
            Nav.player = true
          },
          onLong = { toggle(t.id) },
          selected = if (selecting) t.id in selected else null,
        ) { close -> menu(t, close) }
        if (i < list.lastIndex) Box(Modifier.padding(start = 80.dp).fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.1f)))
      }
      item { BottomSpace() }
    }
  }
}

/** Actions for the selected tracks; "Между" fills everything between the first and last selected one. */
@Composable
private fun SelectionBar(list: List<Track>, selected: Set<String>, set: (Set<String>) -> Unit) {
  val ctx = LocalContext.current
  val chosen = list.filter { it.id in selected }
  @Composable
  fun Chip(text: String, icon: ImageVector, danger: Boolean = false, onClick: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(18.dp)).background(Fill).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val c = if (danger) Danger else MaterialTheme.colorScheme.primary
    Icon(icon, null, Modifier.size(18.dp), tint = c)
    Text(text, Modifier.padding(start = 6.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c)
  }
  Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(tr("Выбрано: {0}", selected.size), Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold)
      TextAction(tr("Готово")) { set(emptySet()) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Chip(tr("Между"), Icons.Rounded.UnfoldMore) {
        val idx = list.indices.filter { list[it].id in selected }
        if (idx.isNotEmpty()) set(selected + (idx.min()..idx.max()).map { list[it].id })
      }
      Chip(tr("Все"), Icons.Rounded.DoneAll) { set(if (selected.size == list.size) emptySet() else list.mapTo(HashSet()) { it.id }) }
      Chip(tr("Играть"), Icons.Rounded.PlayArrow) { Playback.play(chosen, 0); set(emptySet()) }
      Chip(tr("Следующими"), Icons.Rounded.SubdirectoryArrowRight) { Playback.playNext(chosen); set(emptySet()) }
      Chip(tr("В плейлист"), Icons.AutoMirrored.Rounded.PlaylistAdd) { Overlay.show { AddToPlaylistDialog(chosen, Overlay::hide) } }
      Chip("Slowed / Reverb", Icons.Rounded.GraphicEq) { showEffects(chosen.map { it.id }) }
      Chip(tr("Удалить"), Icons.Rounded.Delete, danger = true) {
        Overlay.show {
          IosAlert(
            tr("Удалить из библиотеки: {0}?", chosen.size), tr("Файлы останутся на месте. Свои копии приложения можно удалить вместе с треками."), Overlay::hide,
            listOf(
              AlertButton(tr("Удалить с копиями"), danger = true) { chosen.forEach { deleteTrack(ctx, it, true) }; set(emptySet()); Overlay.hide() },
              AlertButton(tr("Только из библиотеки")) { chosen.forEach { deleteTrack(ctx, it, false) }; set(emptySet()); Overlay.hide() },
              AlertButton(tr("Отмена"), bold = true, onClick = Overlay::hide),
            ),
          )
        }
      }
    }
  }
}

/** One dialog at a time, drawn at the app root so it outlives the menu that opened it. */
object Overlay {
  var content by mutableStateOf<(@Composable () -> Unit)?>(null)
  fun show(c: @Composable () -> Unit) { content = c }
  fun hide() { content = null }
}

@Composable
fun TextDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
  var v by remember { mutableStateOf(initial) }
  IosAlert(
    title, null, onDismiss,
    listOf(AlertButton(tr("Отмена"), onClick = onDismiss), AlertButton("OK", bold = true) { if (v.isNotBlank()) { onOk(v.trim()); onDismiss() } }),
  ) { Field(v, { v = it }, null, Modifier.fillMaxWidth().padding(top = 4.dp), placeholder = tr("Название")) }
}

@Composable
fun AddToPlaylistDialog(t: Track, onDismiss: () -> Unit) = AddToPlaylistDialog(listOf(t), onDismiss)

@Composable
fun AddToPlaylistDialog(tracks: List<Track>, onDismiss: () -> Unit) {
  var create by remember { mutableStateOf(false) }
  val ids = tracks.map { it.id }
  if (create) return TextDialog(tr("Новый плейлист"), "", onDismiss) { Store.savePlaylist(Playlist(name = it, trackIds = ids)) }
  IosAlert(
    tr("Добавить в плейлист"), if (tracks.size == 1) tracks[0].title else tr("Треков: {0}", tracks.size), onDismiss,
    Store.data.playlists.map { p ->
      AlertButton(p.name) {
        Store.savePlaylist(p.copy(trackIds = p.trackIds + ids.filter { it !in p.trackIds }))
        onDismiss()
      }
    } + AlertButton(tr("Новый плейлист…"), bold = true) { create = true } + AlertButton(tr("Отмена"), onClick = onDismiss),
  )
}
