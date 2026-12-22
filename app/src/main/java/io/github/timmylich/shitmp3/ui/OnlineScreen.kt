package io.github.timmylich.shitmp3.ui

import io.github.timmylich.shitmp3.tr

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.timmylich.shitmp3.lib.Hit
import io.github.timmylich.shitmp3.lib.Online
import io.github.timmylich.shitmp3.lib.Thumbs
import io.github.timmylich.shitmp3.lib.folder
import io.github.timmylich.shitmp3.lib.isUrl
import io.github.timmylich.shitmp3.lib.mmss
import kotlinx.coroutines.launch

/** Text shared into the app (a link from YouTube/VK/SoundCloud). */
object Shared { var text by mutableStateOf("") }

@Composable
fun OnlineScreen() {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  val focus = LocalFocusManager.current
  var query by remember { mutableStateOf("") }
  var source by remember { mutableStateOf(Online.SOURCES[0].first) }
  var hits by remember { mutableStateOf<List<Hit>>(emptyList()) }
  var searched by remember { mutableStateOf("") }
  var error by remember { mutableStateOf("") }
  var searching by remember { mutableStateOf(false) }
  LaunchedEffect(Shared.text) { if (Shared.text.isNotEmpty()) { query = Shared.text; Shared.text = "" } }
  // Previews stop when the user leaves the tab.
  DisposableEffect(Unit) { onDispose { Online.stopPreview() } }
  val url = isUrl(query) || Online.isSpotifyUrl(query.trim())
  fun search(q: String) {
    if (q.isBlank() || searching) return
    scope.launch {
      searching = true
      error = ""
      searched = q
      hits = try {
        Online.search(ctx, source, q)
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (e: Exception) {
        error = tr("Поиск не удался: {0}", e.message?.lineSequence()?.lastOrNull { it.isNotBlank() })
        emptyList()
      }
      searching = false
      // Resolve the top results now, so their preview starts almost at once.
      Online.prefetch(ctx, hits.take(3))
    }
  }
  val go = {
    focus.clearFocus()
    if (url) { Online.download(ctx, query.trim(), query.trim()); query = "" } else search(query.trim())
  }

  Column(Modifier.fillMaxSize()) {
    Header(tr("Онлайн"))
    LazyColumn(Modifier.fillMaxSize()) {
      item {
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SearchField(query, { query = it }, tr("Поиск или ссылка"), icon = if (url) Icons.Rounded.Download else Icons.Rounded.Search, ime = if (url) ImeAction.Go else ImeAction.Search, onGo = go)
          Text(tr("Ссылки: YouTube, SoundCloud, Spotify (трек, альбом, плейлист), видео VK и сотни других сайтов"), fontSize = 12.sp, color = Dim)
          if (!url) Segmented(Online.SOURCES, source, Modifier.fillMaxWidth()) {
            if (!searching && it != source) {
              source = it
              // Same query, other site.
              searched.ifBlank { query.trim() }.let { q -> if (q.isNotBlank()) { hits = emptyList(); search(q) } }
            }
          }
          PillButton(if (url) tr("Скачать") else tr("Найти"), if (url) Icons.Rounded.Download else Icons.Rounded.Search, Modifier.fillMaxWidth(), filled = true, enabled = query.isNotBlank() && !searching, onClick = go)
          val status = Online.state.ifEmpty { if (searching) tr("Поиск…") else "" }
          if (status.isNotEmpty()) { Text(status, color = Dim); if (searching || Online.state.endsWith("…")) Bar(null) }
          if (error.isNotEmpty()) Text(error, color = Danger, fontSize = 13.sp)
          if (Online.jobs.isNotEmpty()) Text(tr("Загрузки"), Modifier.padding(top = 6.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
      }
      items(Online.jobs.size, key = { Online.jobs[it].id }) { i ->
        val j = Online.jobs[i]
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(j.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(j.status, fontSize = 12.sp, color = if (j.failed) Danger else Dim, maxLines = 3)
            if (!j.done && !j.failed) Bar(j.progress.takeIf { it >= 0f }, Modifier.padding(top = 6.dp))
          }
          IconButton({ Online.cancel(j) }, enabled = !j.saving) { Icon(Icons.Rounded.Close, if (j.done || j.failed) tr("Убрать") else tr("Отменить"), tint = Dim) }
        }
      }
      if (hits.isNotEmpty()) item { Text(tr("Результаты"), Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold) }
      items(hits.size) { i -> HitRow(hits[i]) }
      item {
        Text(
          tr("Скачивание через yt-dlp: поддерживаются YouTube, SoundCloud, VK (видео и клипы) и сотни других сайтов. Ссылки Spotify: названия берутся из Spotify, а звук — с YouTube. Треки сохраняются в {0} и появляются в библиотеке. Нажмите на обложку, чтобы послушать до скачивания. Скачивайте только то, на что у вас есть права.", folder()),
          Modifier.padding(20.dp), fontSize = 12.sp, color = Color.White.copy(alpha = 0.4f),
        )
        BottomSpace()
      }
    }
  }
}

/** Result row: the thumbnail doubles as the preview button. */
@Composable
private fun HitRow(h: Hit) {
  val ctx = LocalContext.current
  val thumb by produceState<Bitmap?>(null, h.thumb) { value = Thumbs.load(h.thumb) }
  val playing = Online.previewing == h.url
  Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(64.dp, 48.dp).clip(RoundedCornerShape(8.dp)).background(Fill).press { Online.preview(ctx, h) }, contentAlignment = Alignment.Center) {
      val b = thumb
      if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
      else Icon(Icons.Rounded.MusicNote, null, Modifier.size(22.dp), tint = Dim)
      Box(Modifier.size(28.dp).background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        if (playing && Online.previewLoading) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
        else Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, if (playing) tr("Остановить") else tr("Послушать"), Modifier.size(20.dp), tint = Color.White)
      }
    }
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
      Text(h.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = if (playing) MaterialTheme.colorScheme.primary else Color.Unspecified)
      Text(listOf(h.author, if (h.durationS > 0) mmss(h.durationS * 1000L) else "").filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 13.sp, color = Dim)
    }
    IconButton({ Online.download(ctx, h.url, h.title) }) { Icon(Icons.Rounded.Download, tr("Скачать"), tint = MaterialTheme.colorScheme.primary) }
  }
}
