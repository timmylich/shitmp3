/** Settings: library, equalizer, design, support, about; plus the support prompt. */
package io.github.timmylich.shitmp3.ui

import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import io.github.timmylich.shitmp3.ui.AlertButton
import io.github.timmylich.shitmp3.data.AppData
import io.github.timmylich.shitmp3.tr

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.graphics.Bitmap
import androidx.compose.material.icons.rounded.Image
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.height
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import io.github.timmylich.shitmp3.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.pendingMilestone
import io.github.timmylich.shitmp3.lib.treeToFolder
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Code
import io.github.timmylich.shitmp3.lib.AUDIO_PERMISSION
import io.github.timmylich.shitmp3.lib.appScope
import io.github.timmylich.shitmp3.lib.hasAudioPermission
import io.github.timmylich.shitmp3.lib.scanFolder
import io.github.timmylich.shitmp3.lib.setCover
import androidx.activity.result.PickVisualMediaRequest
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.timmylich.shitmp3.media.Fx
import kotlinx.coroutines.launch

private val BACKGROUNDS get() = listOf("gradient" to tr("Градиент"), "cover" to tr("Обложка"), "image" to tr("Картинка"), "dark" to tr("Тёмный"), "black" to tr("Чёрный"))

const val REPO_URL = "https://github.com/timmylich/shitmp3"
const val TELEGRAM_URL = "https://t.me/shitmp3"
private const val TRIBUTE_TELEGRAM_URL = "https://t.me/tribute/app?startapp=dRVs"
private const val TRIBUTE_WEB_URL = "https://web.tribute.tg/d/RVs"

private data class Wallet(val name: String, val networks: String, val address: String)

private val WALLETS get() = listOf(
  Wallet("EVM", "Ethereum · BNB Chain · Base · Arbitrum · Optimism · Polygon", "0xe790989b801ddbc706f391b10bec0e6c1a1fd334"),
  Wallet("Solana", "SOL, USDC, USDT", "HJq4ocLn8eua95WKQs82N4hZ2S7VABANefTrSoUqo6rb"),
  Wallet("TRON", "TRX, USDT TRC-20", "TMKejJ5a5unasnZiVZ1Vz8GvkXsDj7mvPE"),
  Wallet("TON", tr("TON · Gram (кошелёк W5)"), "UQCOymZAvj5ho73JlD1s1-qo-pD-bqIQ-H_Y4FEjX7Sp68rI"),
)

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
  Text(title, Modifier.padding(start = 32.dp, top = 24.dp, bottom = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
  Column(
    Modifier.padding(horizontal = 16.dp).fillMaxWidth().background(Fill, RoundedCornerShape(14.dp)).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
  )
}

@Composable
fun SettingsScreen() {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  val s = Store.data.settings
  val rescan = {
    val before = Store.data.tracks.size
    appScope.launch {
      scanFolder(ctx.applicationContext)
      Toast.makeText(ctx, if (hasAudioPermission(ctx)) tr("Треков в библиотеке: {0} (новых: {1})", Store.data.tracks.size, (Store.data.tracks.size - before).coerceAtLeast(0)) else tr("Нет доступа к музыке: разрешите его в настройках Android"), Toast.LENGTH_LONG).show()
    }
    Unit
  }
  val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { rescan() }
  var shortcutName by remember { mutableStateOf("") }
  var shortcutIcon by remember { mutableStateOf<Bitmap?>(null) }
  val pickShortcutIcon = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) scope.launch { shortcutIcon = squareIcon(ctx, uri) }
  }
  val pickBg = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) scope.launch {
      val path = setCover(ctx, io.github.timmylich.shitmp3.data.Track(id = "background", uri = "", title = "", cover = s.bgImage), uri)
      Store.settings { it.copy(background = "image", bgImage = path) }
    }
  }
  val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
    if (uri != null) appScope.launch {
      val ok = runCatching { withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Store.exportJson().toByteArray()) } } }.isSuccess
      Toast.makeText(ctx, if (ok) tr("Резервная копия сохранена") else tr("Не удалось сохранить файл"), Toast.LENGTH_SHORT).show()
    }
  }
  var restoring by remember { mutableStateOf<AppData?>(null) }
  val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) appScope.launch {
      runCatching { withContext(Dispatchers.IO) { Store.parseBackup(ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }) } }
        .onSuccess { restoring = it }
        .onFailure { Toast.makeText(ctx, tr("Это не резервная копия Shit MP3"), Toast.LENGTH_LONG).show() }
    }
  }
  restoring?.let { d ->
    IosAlert(
      tr("Восстановить из копии?"), tr("Треков: {0}, плейлистов: {1}. Текущая библиотека и настройки заменятся.", d.tracks.size, d.playlists.size), { restoring = null },
      listOf(
        AlertButton(tr("Отмена")) { restoring = null },
        AlertButton(tr("Восстановить"), bold = true) {
          restoring = null
          Store.replace(d)
          io.github.timmylich.shitmp3.I18n.lang = io.github.timmylich.shitmp3.I18n.resolve(d.settings.language)
          Fx.apply(); Fx.applyTrack()
          rescan()
        },
      ),
    )
  }
  val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
    if (tree == null) return@rememberLauncherForActivityResult
    val f = treeToFolder(tree)
    if (f == null) Toast.makeText(ctx, tr("Выберите папку внутри Music или Download во внутренней памяти"), Toast.LENGTH_LONG).show()
    else { Store.settings { it.copy(folder = f) }; rescan() }
  }
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
    Header(tr("Настройки"))
    Section(tr("Библиотека")) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(tr("Папка библиотеки"))
          Text(s.folder, fontSize = 13.sp, color = Dim)
        }
        if (s.folder != "Music/") TextAction(tr("Сбросить")) { Store.settings { it.copy(folder = "Music/") }; rescan() }
      }
      Text(tr("Все треки из этой папки и её подпапок появляются в библиотеке сами. Сюда же сохраняются копии и загрузки."), fontSize = 13.sp, color = Dim)
      PillButton(tr("Выбрать папку"), Icons.Rounded.Folder, Modifier.fillMaxWidth()) { pickFolder.launch(null) }
      Toggle(tr("Сохранять копию при добавлении"), tr("Галочка по умолчанию. Копия в {0} не пропадёт, если удалить оригинал.", s.folder), s.copyByDefault) { v -> Store.settings { it.copy(copyByDefault = v) } }
      PillButton(tr("Обновить библиотеку"), Icons.Rounded.Restore, Modifier.fillMaxWidth()) { permission.launch(AUDIO_PERMISSION) }
      if (Store.data.hidden.isNotEmpty()) PillButton(tr("Вернуть скрытые треки ({0})", Store.data.hidden.size), null, Modifier.fillMaxWidth()) {
        Store.update { it.copy(hidden = emptyList()) }; rescan()
      }
    }
    Section(tr("Эквалайзер")) {
      Toggle(tr("Включить"), null, s.eqOn) { v -> Store.settings { it.copy(eqOn = v) }; Fx.apply() }
      if (Fx.bands.isEmpty()) Text(tr("Начните воспроизведение, чтобы настроить эквалайзер."), fontSize = 13.sp, color = Dim)
      if (Fx.presets.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((i, name) in Fx.presets.withIndex()) Text(
          name, Modifier.clip(RoundedCornerShape(16.dp)).background(Fill).clickable { Fx.usePreset(i); Store.settings { it.copy(eqOn = true) }; Fx.apply() }.padding(horizontal = 14.dp, vertical = 7.dp),
          fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        )
      }
      // Dragging changes the live equalizer only; the settings file is written when the finger lifts.
      var live by remember(s.eqLevels, Fx.bands) { mutableStateOf(Fx.bands.indices.map { s.eqLevels.getOrElse(it) { 0 } }) }
      for ((i, band) in Fx.bands.withIndex()) {
        val level = live[i]
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(if (band.hz >= 1000) tr("{0} кГц", band.hz / 1000) else tr("{0} Гц", band.hz), Modifier.width(64.dp), fontSize = 13.sp)
          Slider(
            level.toFloat(), { v ->
              val mb = (v / 100f).roundToInt() * 100 // whole dB
              if (mb != level) { live = live.toMutableList().also { it[i] = mb }; Fx.setBand(i, mb) }
            }, Modifier.weight(1f),
            valueRange = Fx.range.first.toFloat()..Fx.range.last.toFloat(),
            onValueChangeFinished = { Store.settings { it.copy(eqLevels = live, eqOn = true) }; Fx.apply() },
          )
          Text(tr("%+d дБ").format(level / 100), Modifier.width(52.dp), fontSize = 12.sp, textAlign = TextAlign.End)
        }
      }
      if (Fx.bands.isNotEmpty()) TextAction(tr("Сбросить")) { Store.settings { it.copy(eqLevels = Fx.bands.map { 0 }) }; Fx.apply() }
    }
    Section(tr("Дизайн")) {
      Text(tr("Акцентный цвет"))
      // Palette: 2 rows of round swatches; the ring marks the current one.
      for (row in ACCENTS.indices.chunked(8)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (i in row) {
          val on = s.accentHue < 0f && s.accent == i
          Box(
            Modifier.size(32.dp).clip(CircleShape).background(ACCENTS[i])
              .border(if (on) 3.dp else 0.dp, if (on) Color.White else Color.Transparent, CircleShape)
              .clickable { Store.settings { it.copy(accent = i, accentHue = -1f) } },
          )
        }
      }
      var hue by remember(s.accentHue) { mutableStateOf(s.accentHue.coerceAtLeast(0f)) }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Свой оттенок"), Modifier.weight(1f), fontSize = 15.sp)
        Box(Modifier.size(22.dp).clip(CircleShape).background(Color.hsv(hue % 360f, 0.72f, 1f)))
      }
      // Rainbow track so the slider shows what each position gives.
      Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 0.72f, 1f) })))
      IosSlider(hue, { hue = it }, 0f..359f, onDone = { Store.settings { it.copy(accentHue = hue) } })
      Text(tr("Фон приложения"))
      Segmented(BACKGROUNDS, if (s.background == "image" && s.bgImage == null) "gradient" else s.background, Modifier.fillMaxWidth()) { id ->
        if (id == "image") pickBg.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        else Store.settings { it.copy(background = id) }
      }
      if (s.background == "image" && s.bgImage != null) PillButton(tr("Другая картинка"), null, Modifier.fillMaxWidth()) {
        pickBg.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      }
      if (s.background == "gradient") {
        Text(tr("Градиент"))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          val accent = MaterialTheme.colorScheme.primary
          for ((i, g) in GRADIENTS.withIndex()) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GradientCanvas(
              gradientColors(i, accent), 1f, 0f,
              Modifier.size(58.dp).clip(RoundedCornerShape(14.dp))
                .border(2.5.dp, if (s.gradientPreset == i) Color.White else Color.Transparent, RoundedCornerShape(14.dp))
                .clickable { Store.settings { it.copy(gradientPreset = i) } },
            )
            Text(g.first, Modifier.padding(top = 4.dp), fontSize = 11.sp, color = if (s.gradientPreset == i) Color.White else Dim)
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GradientCanvas(
              gradientColors(CUSTOM_GRADIENT, accent), 1f, 0f,
              Modifier.size(58.dp).clip(RoundedCornerShape(14.dp))
                .border(2.5.dp, if (s.gradientPreset == CUSTOM_GRADIENT) Color.White else Color.Transparent, RoundedCornerShape(14.dp))
                .clickable { Store.settings { it.copy(gradientPreset = CUSTOM_GRADIENT) } },
            )
            Text(tr("Свой"), Modifier.padding(top = 4.dp), fontSize = 11.sp, color = if (s.gradientPreset == CUSTOM_GRADIENT) Color.White else Dim)
          }
        }
        if (s.gradientPreset == CUSTOM_GRADIENT) CustomGradientEditor(s.gradientCustom)
        var strength by remember(s.gradientStrength) { mutableStateOf(s.gradientStrength) }
        Row {
          Text(tr("Яркость"), Modifier.weight(1f))
          Text("${(strength * 100).roundToInt()}%", color = Dim)
        }
        IosSlider(strength, { strength = it; Store.settings { s2 -> s2.copy(gradientStrength = it) } }, 0.1f..1f)
        Toggle(tr("Плавное движение"), tr("Пятна градиента медленно плывут"), s.gradientMotion) { v -> Store.settings { it.copy(gradientMotion = v) } }
      }
      Toggle(tr("Живой фон плеера"), tr("Переливающийся градиент из цветов обложки"), s.gradient) { v -> Store.settings { it.copy(gradient = v) } }
    }
    Section(tr("Язык")) {
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((code, name) in listOf("" to tr("Как в системе")) + io.github.timmylich.shitmp3.LANGUAGES) {
          val on = s.language == code
          Text(
            name,
            Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) MaterialTheme.colorScheme.primary else Fill)
              .clickable {
                Store.settings { it.copy(language = code) }
                io.github.timmylich.shitmp3.I18n.lang = io.github.timmylich.shitmp3.I18n.resolve(code)
                Fx.onEffectsChanged() // notification buttons in the new language
              }
              .padding(horizontal = 14.dp, vertical = 8.dp),
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) MaterialTheme.colorScheme.onPrimary else Color.White,
          )
        }
      }
    }
    Section(tr("Воспроизведение")) {
      var fade by remember(s.fadeSec) { mutableStateOf(s.fadeSec) }
      Row {
        Text(tr("Плавные переходы"), Modifier.weight(1f))
        Text(if (fade < 0.5f) tr("выкл") else tr("{0} с", fade.roundToInt()), color = Dim)
      }
      IosSlider(fade, { fade = it }, 0f..12f, onDone = { Store.settings { it.copy(fadeSec = if (fade < 0.5f) 0f else fade.roundToInt().toFloat()) } })
      Text(tr("Конец трека затихает, следующий плавно нарастает."), fontSize = 13.sp, color = Dim)
      Toggle(tr("Выравнивать громкость"), tr("Громкие и тихие треки звучат одинаково. Громкость трека измеряется один раз при первом запуске."), s.normalize) { v ->
        Store.settings { it.copy(normalize = v) }
        Fx.applyTrack()
      }
      Toggle(tr("Искать тексты песен"), tr("Для треков без текста он ищется в открытой базе LRCLIB (lrclib.net), туда уходят название и исполнитель."), s.autoLyrics) { v -> Store.settings { it.copy(autoLyrics = v) } }
      Toggle(tr("Визуализатор"), tr("Полосы спектра поверх обложки в плеере"), s.visualizer) { v -> Store.settings { it.copy(visualizer = v) } }
    }
    Section("Slowed / Reverb") {
      val g = if (s.globalSpeed != 1f || s.globalReverb > 0f) tr("скорость ×%.2f, реверб %d%%").format(s.globalSpeed, (s.globalReverb * 100).roundToInt()) else tr("выключено")
      Text(tr("Для всего плеера: {0}", g), fontSize = 15.sp)
      Text(tr("Действует на треки без своих настроек. Свои настройки трека задаются в плеере или для выбранных треков."), fontSize = 13.sp, color = Dim)
      PillButton(tr("Настроить для всего плеера"), null, Modifier.fillMaxWidth()) { showEffects(null) }
    }
    Section(tr("Уведомление")) {
      Text(tr("Правая кнопка в уведомлении"))
      Segmented(listOf("repeat" to tr("Повтор трека ×N"), "effects" to "Slowed / Reverb"), s.notifButton, Modifier.fillMaxWidth()) { v ->
        Store.settings { it.copy(notifButton = v) }
        Fx.onEffectsChanged()
      }
    }
    Section(tr("Ярлык на рабочий стол")) {
      Text(tr("Android не даёт приложению менять свою иконку и название на произвольные. Зато можно добавить на рабочий стол ярлык со своей картинкой и своим названием."), fontSize = 13.sp, color = Dim)
      Field(shortcutName, { shortcutName = it }, tr("Название"), Modifier.fillMaxWidth(), placeholder = "Shit MP3")
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val b = shortcutIcon
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Fill), contentAlignment = Alignment.Center) {
          if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        PillButton(tr("Картинка"), Icons.Rounded.Image, Modifier.weight(1f)) { pickShortcutIcon.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
      }
      PillButton(tr("Добавить ярлык"), null, Modifier.fillMaxWidth(), filled = true, enabled = shortcutIcon != null) {
        val ok = pinShortcut(ctx, shortcutName.ifBlank { "Shit MP3" }, shortcutIcon!!)
        Toast.makeText(ctx, if (ok) tr("Подтвердите добавление ярлыка") else tr("Рабочий стол не поддерживает ярлыки"), Toast.LENGTH_LONG).show()
      }
    }
    Section(tr("Иконка приложения")) {
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((id, name) in ICONS) Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Image(
            painterResource(ICON_PREVIEWS.getValue(id)), name,
            Modifier.size(62.dp).clip(RoundedCornerShape(16.dp))
              .border(2.5.dp, if (s.icon == id) Color.White else Color.Transparent, RoundedCornerShape(16.dp))
              .clickable { if (s.icon != id) { setIcon(ctx, id); Toast.makeText(ctx, tr("Иконка сменится через несколько секунд"), Toast.LENGTH_SHORT).show() } },
          )
          Text(name, Modifier.padding(top = 4.dp), fontSize = 11.sp, color = if (s.icon == id) Color.White else Dim)
        }
      }
    }
    Section(tr("Данные")) {
      Text(tr("Библиотека, плейлисты, тексты, обрезка и настройки в одном файле. Сами треки в него не входят: они лежат в папке библиотеки."), fontSize = 13.sp, color = Dim)
      PillButton(tr("Сохранить резервную копию"), Icons.Rounded.Backup, Modifier.fillMaxWidth()) {
        backup.launch("shitmp3-backup-${java.time.LocalDate.now()}.json")
      }
      PillButton(tr("Восстановить из копии"), Icons.Rounded.SettingsBackupRestore, Modifier.fillMaxWidth()) { restore.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
    }
    Section(tr("Поддержать проект")) {
      Text(tr("Shit MP3 — бесплатный плеер с открытым кодом, без рекламы и трекеров. Если он вам нравится:"), color = Color.White.copy(alpha = 0.7f))
      SupportButtons()
    }
    Section(tr("О приложении")) {
      Text("Shit MP3 ${versionName(ctx)}", fontWeight = FontWeight.Bold)
      Text(tr("Открытый код, лицензия AGPL-3.0. Никакой аналитики: сеть нужна только для поиска и скачивания треков и для поиска текстов песен."), fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
      PillButton(tr("Исходный код на GitHub"), Icons.Rounded.Code, Modifier.fillMaxWidth()) { openUrl(ctx, REPO_URL) }
    }
    BottomSpace()
  }
}

private val ICONS get() = listOf("warm" to tr("Тёплая"), "ocean" to tr("Океан"), "violet" to tr("Фиалка"), "mint" to tr("Мята"), "night" to tr("Ночь"), "sun" to tr("Солнце"))
private val ICON_PREVIEWS = mapOf(
  "warm" to R.drawable.icon_preview_warm, "ocean" to R.drawable.icon_preview_ocean, "violet" to R.drawable.icon_preview_violet,
  "mint" to R.drawable.icon_preview_mint, "night" to R.drawable.icon_preview_night, "sun" to R.drawable.icon_preview_sun,
)

/** Exactly one launcher alias enabled; DONT_KILL_APP keeps the app running while the launcher refreshes. */
private fun setIcon(ctx: Context, id: String) {
  val pm = ctx.packageManager
  for ((other, _) in ICONS) pm.setComponentEnabledSetting(
    ComponentName(ctx, "io.github.timmylich.shitmp3.Icon_$other"),
    if (other == id) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
    PackageManager.DONT_KILL_APP,
  )
  Store.settings { it.copy(icon = id) }
}

/** Picked image → 432 px square (adaptive icon size), centre-cropped. */
private suspend fun squareIcon(ctx: Context, uri: android.net.Uri): Bitmap? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
  runCatching {
    val src = ctx.contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it) }
    val side = minOf(src.width, src.height)
    val crop = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
    Bitmap.createScaledBitmap(crop, 432, 432, true)
  }.getOrNull()
}

/** Home-screen shortcut with the user's own picture and name; the launcher asks the user to confirm. */
private fun pinShortcut(ctx: Context, name: String, icon: Bitmap): Boolean {
  if (!androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(ctx)) return false
  val info = androidx.core.content.pm.ShortcutInfoCompat.Builder(ctx, "custom-${System.currentTimeMillis()}")
    .setShortLabel(name)
    .setIcon(androidx.core.graphics.drawable.IconCompat.createWithAdaptiveBitmap(icon))
    .setIntent(android.content.Intent(ctx, io.github.timmylich.shitmp3.MainActivity::class.java).setAction(android.content.Intent.ACTION_MAIN))
    .build()
  return androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(ctx, info, null)
}

/** Three colour swatches; the picked one is tuned with hue and brightness sliders. */
@Composable
private fun CustomGradientEditor(colors: List<Long>) {
  var edit by remember { mutableIntStateOf(0) }
  val hsv = remember(colors, edit) { FloatArray(3).also { android.graphics.Color.colorToHSV(colors.getOrElse(edit) { 0xFFFFFFFF }.toInt(), it) } }
  var hue by remember(colors, edit) { mutableStateOf(hsv[0]) }
  var value by remember(colors, edit) { mutableStateOf(hsv[2]) }
  fun save() = Store.settings { s -> s.copy(gradientCustom = s.gradientCustom.toMutableList().also { it[edit] = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.8f, value)).toLong() and 0xFFFFFFFFL }) }
  Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(tr("Цвета"), Modifier.weight(1f))
    for (i in 0..2) Box(
      Modifier.size(34.dp).clip(CircleShape).background(Color(colors.getOrElse(i) { 0xFFFFFFFF }.toInt()))
        .border(if (edit == i) 3.dp else 0.dp, if (edit == i) Color.White else Color.Transparent, CircleShape)
        .clickable { edit = i },
    )
  }
  Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 0.8f, value.coerceAtLeast(0.2f)) })))
  IosSlider(hue, { hue = it }, 0f..359f, onDone = ::save)
  Text(tr("Яркость цвета"), fontSize = 13.sp, color = Dim)
  IosSlider(value, { value = it }, 0.15f..1f, onDone = ::save)
}

private fun versionName(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()

@Composable
private fun SupportButtons(then: () -> Unit = {}) {
  val ctx = LocalContext.current
  PillButton(tr("Поставить звезду на GitHub"), Icons.Rounded.Star, Modifier.fillMaxWidth()) { then(); openUrl(ctx, REPO_URL) }
  PillButton(tr("Пожертвовать"), Icons.Rounded.Favorite, Modifier.fillMaxWidth(), filled = true) { then(); Nav.push(Route.Support) }
  PillButton(tr("Подписаться на канал"), Icons.AutoMirrored.Rounded.Send, Modifier.fillMaxWidth()) { then(); openUrl(ctx, TELEGRAM_URL) }
}

@Composable
fun SupportScreen() {
  val ctx = LocalContext.current
  var copied by remember { mutableStateOf<String?>(null) }
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
    Header(tr("Пожертвовать"), back = true)
    Section("Tribute") {
      Text(tr("Карта или звёзды Telegram, разово или ежемесячно."), fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
      PillButton(tr("Через Telegram"), Icons.AutoMirrored.Rounded.Send, Modifier.fillMaxWidth(), filled = true) { openUrl(ctx, TRIBUTE_TELEGRAM_URL) }
      PillButton(tr("Через сайт"), Icons.Rounded.Language, Modifier.fillMaxWidth()) { openUrl(ctx, TRIBUTE_WEB_URL) }
    }
    Section(tr("Криптовалюта")) {
      Text(tr("Нажмите на адрес, чтобы скопировать."), fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
      for (w in WALLETS) Column(
        Modifier.fillMaxWidth().background(Fill, RoundedCornerShape(14.dp)).clickable {
          (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(w.name, w.address))
          copied = w.name
        }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(w.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
          Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(w.networks, fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f))
        Text(if (copied == w.name) tr("Скопировано") else w.address, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
      }
      Text(tr("Один EVM-адрес работает во всех EVM-сетях."), fontSize = 11.sp, color = Color.White.copy(alpha = 0.45f))
    }
    BottomSpace()
  }
}

/** Support request on usage-day milestones. */
@Composable
fun DonationPrompt() {
  val d = Store.data
  val milestone = pendingMilestone(d.meta.usageDays.size, d.meta.donationShown) ?: return
  val close = { Store.markDonationShown(milestone) }
  Dialog(onDismissRequest = close) {
    Column(
      Modifier.fillMaxWidth().heightIn(max = 640.dp).background(Color(0xFF242426), RoundedCornerShape(24.dp)).padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(Icons.Rounded.Favorite, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
      Text(tr("Вы слушаете музыку с Shit MP3 уже {0} {1}!", milestone, days(milestone)), fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
      Text(tr("Плеер бесплатный и с открытым кодом. Звезда на GitHub, подписка на канал или донат помогают развивать его дальше."), textAlign = TextAlign.Center, color = Color.White.copy(alpha = 0.7f))
      SupportButtons(close)
      TextAction(tr("Позже"), onClick = close)
    }
  }
}

private fun days(n: Int) = when {
  n % 100 in 11..14 -> tr("дней")
  n % 10 == 1 -> tr("день")
  n % 10 in 2..4 -> tr("дня")
  else -> tr("дней")
}
