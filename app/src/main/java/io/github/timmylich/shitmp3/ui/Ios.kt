/** iOS-style replacements for Material menus, dialogs, text fields and buttons. */
package io.github.timmylich.shitmp3.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.imePadding
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/** iOS system red. */
val Danger = Color(0xFFFF453A)
private val Panel = Color(0xF52C2C2E)
/** Over a blurred window background the panel can be see-through. */
private val PanelGlass = Color(0xB82A2A2D)
private val Line = Color.White.copy(alpha = 0.12f)

/** Where a composable is, read only when needed (no recomposition while lists scroll). */
class Anchor {
  var coords: LayoutCoordinates? = null
  fun rect(): Rect = coords?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero
}

/** Frosts only what is right behind this dialog window (Android 12+ cross-window blur). Returns false where unsupported. */
@Composable
private fun frostWindow(corner: Dp, dim: Float): Boolean {
  val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return false
  val d = LocalDensity.current
  val ok = Build.VERSION.SDK_INT >= 31 && window.windowManager.isCrossWindowBlurEnabled
  SideEffect {
    window.setDimAmount(dim)
    if (ok) {
      // The blur takes the window's background shape, so give it the panel's rounded corners.
      window.setBackgroundDrawable(GradientDrawable().apply { cornerRadius = with(d) { corner.toPx() }; setColor(0) })
      window.setBackgroundBlurRadius(with(d) { 40.dp.roundToPx() })
    }
  }
  return ok
}

/** The open context menu; drawn by [MenuLayer] at the app root so it can frost (blur) exactly what is under it. */
class MenuRequest(val anchor: Rect, val onDismiss: () -> Unit, val content: @Composable ColumnScope.() -> Unit)

object Menus {
  var current by mutableStateOf<MenuRequest?>(null)
}

/** Context menu next to its anchor (the Box that holds the button). */
@Composable
fun BoxScope.IosMenu(open: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  val anchor = remember { Anchor() }
  Box(Modifier.matchParentSize().onGloballyPositioned { anchor.coords = it })
  if (!open) return
  val latestContent by rememberUpdatedState(content)
  val latestDismiss by rememberUpdatedState(onDismiss)
  DisposableEffect(Unit) {
    val req = MenuRequest(anchor.rect(), { latestDismiss() }) { latestContent() }
    Menus.current = req
    onDispose { if (Menus.current === req) Menus.current = null }
  }
}

/** Frosted glass of menus: a darker, stronger blur than the bars. */
val MenuGlass = HazeStyle(Color(0xFF1C1C1E), HazeTint(Color(0xFF2C2C2E).copy(alpha = 0.55f)), 26.dp, 0.03f)

/** Root layer for the open menu: tap outside or Back closes it; the panel sits below the button, or above if there is no room. */
@Composable
fun MenuLayer(haze: HazeState) {
  val req = Menus.current ?: return
  BackHandler { req.onDismiss() }
  val shown = remember(req) { Animatable(0f) }
  LaunchedEffect(req) { shown.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 600f)) }
  Box(Modifier.fillMaxSize().pointerInput(req) { detectTapGestures { req.onDismiss() } })
  Layout(
    content = {
      Column(
        Modifier.width(260.dp)
          .graphicsLayer {
            val k = 0.6f + 0.4f * shown.value
            scaleX = k; scaleY = k; alpha = shown.value.coerceIn(0f, 1f)
            transformOrigin = TransformOrigin(1f, 0f)
            shadowElevation = 20.dp.toPx(); shape = RoundedCornerShape(14.dp); clip = true
          }
          .hazeEffect(haze, MenuGlass)
          .heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
      ) {
        // Items draw a hairline above themselves; tuck the first one out of sight.
        Column(
          Modifier.layout { m, c ->
            val k = 0.5.dp.roundToPx().coerceAtLeast(1)
            val p = m.measure(c)
            layout(p.width, p.height - k) { p.place(0, -k) }
          },
          content = req.content,
        )
      }
    },
    modifier = Modifier.fillMaxSize(),
  ) { ms, c ->
    val p = ms[0].measure(Constraints(maxWidth = c.maxWidth, maxHeight = c.maxHeight))
    val margin = 8.dp.roundToPx()
    val a = req.anchor
    val x = (a.right.toInt() - p.width).coerceIn(margin, (c.maxWidth - p.width - margin).coerceAtLeast(margin))
    val below = a.bottom.toInt() + margin / 2
    val y = if (below + p.height > c.maxHeight - margin) (a.top.toInt() - p.height - margin / 2).coerceAtLeast(margin) else below
    layout(c.maxWidth, c.maxHeight) { p.place(x, y) }
  }
}

@Composable
fun MenuItem(text: String, icon: ImageVector? = null, danger: Boolean = false, onClick: () -> Unit) {
  val c = if (danger) Danger else Color.White
  Box(Modifier.fillMaxWidth().height(0.5.dp).background(Line))
  Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f), color = c, fontSize = 17.sp, fontWeight = FontWeight.Normal)
    if (icon != null) Icon(icon, null, Modifier.size(21.dp), tint = c)
  }
}

data class AlertButton(val text: String, val bold: Boolean = false, val danger: Boolean = false, val onClick: () -> Unit)

/** An open alert; drawn by [AlertLayer] at the app root so its panel can frost what is behind it. */
class AlertRequest(
  val title: () -> String, val message: () -> String?, val onDismiss: () -> Unit,
  val buttons: () -> List<AlertButton>, val content: @Composable ColumnScope.() -> Unit,
)

object Alerts {
  val stack = mutableStateListOf<AlertRequest>()
}

/** iOS alert: centred bold title, message, optional content, buttons split by hairlines (side by side when two). */
@Composable
fun IosAlert(title: String, message: String? = null, onDismiss: () -> Unit, buttons: List<AlertButton>, content: @Composable ColumnScope.() -> Unit = {}) {
  val t by rememberUpdatedState(title)
  val m by rememberUpdatedState(message)
  val d by rememberUpdatedState(onDismiss)
  val b by rememberUpdatedState(buttons)
  val c by rememberUpdatedState(content)
  DisposableEffect(Unit) {
    val req = AlertRequest({ t }, { m }, { d() }, { b }) { c() }
    Alerts.stack.add(req)
    onDispose { Alerts.stack.remove(req) }
  }
}

/** Root layer for alerts: dims the app, the panel blurs what is under it; Back or a tap outside dismisses. */
@Composable
fun AlertLayer(haze: HazeState) {
  val req = Alerts.stack.lastOrNull() ?: return
  BackHandler { req.onDismiss() }
  val shown = remember(req) { Animatable(0f) }
  LaunchedEffect(req) { shown.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 500f)) }
  Box(
    Modifier.fillMaxSize().graphicsLayer { alpha = shown.value.coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.35f))
      .pointerInput(req) { detectTapGestures { req.onDismiss() } }
      .imePadding(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      Modifier.width(300.dp)
        .graphicsLayer {
          val k = 1.1f - 0.1f * shown.value
          scaleX = k; scaleY = k
          shadowElevation = 24.dp.toPx(); shape = RoundedCornerShape(16.dp); clip = true
        }
        .hazeEffect(haze, MenuGlass)
        .pointerInput(Unit) { detectTapGestures { } }, // taps on the panel must not dismiss
    ) {
      Column(
        Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(req.title(), fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        req.message()?.let { Text(it, fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center) }
        req.content(this)
      }
      val accent = MaterialTheme.colorScheme.primary
      @Composable
      fun Btn(b: AlertButton, m: Modifier) = Box(m.clickable(onClick = b.onClick).padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
        Text(b.text, color = if (b.danger) Danger else accent, fontSize = 17.sp, fontWeight = if (b.bold) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, maxLines = 1)
      }
      val buttons = req.buttons()
      if (buttons.size == 2) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Line))
        Row(Modifier.height(IntrinsicSize.Min)) {
          Btn(buttons[0], Modifier.weight(1f))
          Box(Modifier.width(0.5.dp).fillMaxHeight().background(Line))
          Btn(buttons[1], Modifier.weight(1f))
        }
      } else for (b in buttons) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Line))
        Btn(b, Modifier.fillMaxWidth())
      }
    }
  }
}

@Composable
private fun FieldBox(label: String?, empty: Boolean, placeholder: String, modifier: Modifier, inner: @Composable () -> Unit) {
  Column(modifier) {
    if (label != null) Text(label, Modifier.padding(start = 4.dp, bottom = 6.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Dim)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Fill).padding(horizontal = 14.dp, vertical = 12.dp)) {
      if (empty) Text(placeholder, color = Color.White.copy(alpha = 0.3f), fontSize = 17.sp)
      inner()
    }
  }
}

private val fieldText = TextStyle(color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)

/** Filled rounded text field with a small label above, as in iOS forms. */
@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String?, modifier: Modifier = Modifier, placeholder: String = "", number: Boolean = false) {
  BasicTextField(
    value, onChange, modifier, singleLine = true, textStyle = fieldText, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
    keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
    decorationBox = { FieldBox(label, value.isEmpty(), placeholder, Modifier, it) },
  )
}

@Composable
fun Field(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, label: String?, modifier: Modifier = Modifier, placeholder: String = "", minLines: Int = 1) {
  BasicTextField(
    value, onChange, modifier, minLines = minLines, textStyle = fieldText.copy(lineHeight = 24.sp), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
    decorationBox = { FieldBox(label, value.text.isEmpty(), placeholder, Modifier, it) },
  )
}

/** Plain accent text, the iOS borderless button. */
@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
  Text(
    text, modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
    color = if (danger) Danger else MaterialTheme.colorScheme.primary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
  )
}

/** Row with an iOS-green switch. */
@Composable
fun Toggle(title: String, hint: String?, on: Boolean, set: (Boolean) -> Unit) {
  Row(Modifier.fillMaxWidth().clickable { set(!on) }, verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title)
      if (hint != null) Text(hint, fontSize = 13.sp, color = Dim)
    }
    Switch(
      on, set,
      colors = SwitchDefaults.colors(
        checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF34C759), checkedBorderColor = Color.Transparent,
        uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFF39393D), uncheckedBorderColor = Color.Transparent,
      ),
    )
  }
}

/** Thin rounded progress bar; [progress] null = indeterminate (a segment sweeping across). */
@Composable
fun Bar(progress: Float?, modifier: Modifier = Modifier) {
  val accent = MaterialTheme.colorScheme.primary
  val sweep = if (progress == null) rememberInfiniteTransition(label = "bar").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "sweep").value else 0f
  Canvas(modifier.fillMaxWidth().height(5.dp)) {
    val r = CornerRadius(size.height / 2)
    drawRoundRect(Fill, cornerRadius = r)
    if (progress != null) drawRoundRect(accent, size = Size(size.width * progress.coerceIn(0f, 1f), size.height), cornerRadius = r)
    else {
      val w = size.width * 0.3f
      val x = -w + (size.width + w) * sweep
      drawRoundRect(accent, Offset(x.coerceAtLeast(0f), 0f), Size((x + w).coerceAtMost(size.width) - x.coerceAtLeast(0f), size.height), r)
    }
  }
}

/** iOS slider: thin track, accent fill, round white thumb. [onDone] fires when the finger lifts. */
@Composable
fun IosSlider(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier, onDone: () -> Unit = {}) {
  val accent = MaterialTheme.colorScheme.primary
  val span = range.endInclusive - range.start
  fun at(x: Float, w: Float) = (range.start + (x / w).coerceIn(0f, 1f) * span)
  BoxWithConstraints(
    modifier.fillMaxWidth().height(32.dp)
      .pointerInput(range) { detectTapGestures { onChange(at(it.x, size.width.toFloat())); onDone() } }
      .pointerInput(range) {
        detectHorizontalDragGestures(onDragEnd = onDone, onDragCancel = onDone) { ch, _ -> onChange(at(ch.position.x, size.width.toFloat())) }
      },
    contentAlignment = Alignment.CenterStart,
  ) {
    val f = ((value - range.start) / span).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Fill2))
    Box(Modifier.fillMaxWidth(f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(accent))
    Box(Modifier.offset(x = (maxWidth - 26.dp) * f).size(26.dp).shadow(4.dp, CircleShape).background(Color.White, CircleShape))
  }
}
