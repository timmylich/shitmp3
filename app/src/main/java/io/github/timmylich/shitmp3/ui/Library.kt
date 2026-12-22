/** Library, groups and playlists. */
package io.github.timmylich.shitmp3.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import io.github.timmylich.shitmp3.data.SMART
import io.github.timmylich.shitmp3.data.smartTracks
import io.github.timmylich.shitmp3.lib.M3u
import io.github.timmylich.shitmp3.lib.setRingtone
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.foundation.lazy.items
import io.github.timmylich.shitmp3.tr

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.timmylich.shitmp3.data.Playlist
import io.github.timmylich.shitmp3.data.SORTS
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.data.search
import io.github.timmylich.shitmp3.data.sorted
import io.github.timmylich.shitmp3.lib.Importing
import io.github.timmylich.shitmp3.lib.deleteTrack
import io.github.timmylich.shitmp3.lib.folder
import io.github.timmylich.shitmp3.lib.importUris
import io.github.timmylich.shitmp3.lib.appScope
import io.github.timmylich.shitmp3.media.Playback
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen() {
  val ctx = LocalContext.current
  val s = Store.data.settings
  var query by rememberSaveable { mutableStateOf("") }
  var picked by remember { mutableStateOf<List<Uri>>(emptyList()) }
  var sortOpen by remember { mutableStateOf(false) }
  var mode by rememberSaveable { mutableStateOf("tracks") }
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked = it }
  val tracks = Store.data.tracks
  // Re-sorted only when the library, the query or the sort changes, not on every recomposition.
  val list = remember(tracks, query, s.sort, s.sortDesc) { tracks.search(query).sorted(s) }

  Column(Modifier.fillMaxSize()) {
    Header(tr("Библиотека")) {
      Box {
        IconButton({ sortOpen = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, tr("Сортировка")) }
        IosMenu(sortOpen, { sortOpen = false }) {
          for ((id, label) in SORTS) MenuItem(
            label + if (s.sort == id) (if (s.sortDesc) "  ↓" else "  ↑") else "",
            if (s.sort == id) Icons.Rounded.Check else null,
          ) { Store.settings { it.copy(sort = id, sortDesc = if (it.sort == id) !it.sortDesc else id in setOf("added", "plays")) }; sortOpen = false }
        }
      }
      IconButton({ pick.launch(arrayOf("audio/*")) }, enabled = !Importing.active) { Icon(Icons.Rounded.Add, tr("Добавить треки")) }
    }
    // Search and the switch stay put; the list under them slides sideways towards the chosen tab.
    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      SearchField(query, { query = it }, tr("Поиск по библиотеке"), Modifier.padding(horizontal = 20.dp))
      Segmented(MODES.map { it to tr(MODE_NAMES.getValue(it)) }, mode, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) { mode = it }
    }
    AnimatedContent(
      mode, Modifier.fillMaxSize(),
      transitionSpec = {
        val d = if (MODES.indexOf(targetState) > MODES.indexOf(initialState)) 1 else -1
        (slideInHorizontally(tween(320)) { it * d / 3 } + fadeIn(tween(260, 60))) togetherWith (slideOutHorizontally(tween(320)) { -it * d / 3 } + fadeOut(tween(160)))
      },
      label = "libraryMode",
    ) { m ->
    if (m != "tracks") GroupList(m, query)
    else Tracks(list, if (query.isEmpty()) tr("Пусто. Треки из {0} появляются здесь сами (нужно разрешение на доступ к музыке). Ещё можно нажать «+» или скачать во вкладке «Онлайн».", folder()) else tr("Ничего не найдено"), top = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (query.isEmpty() && Store.data.playlists.isNotEmpty()) PlaylistCards()
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (list.isNotEmpty()) PlayButtons(list)
          if (Importing.active) {
            Text(tr("Добавление {0} из {1}…", Importing.done, Importing.total), color = Dim)
            Bar(Importing.done.toFloat() / Importing.total)
          }
        }
        Spacer(Modifier.height(2.dp))
      }
    }) { t, _, close -> TrackMenu(t, close) }
    }
  }

  if (picked.isNotEmpty()) {
    var copy by remember { mutableStateOf(s.copyByDefault) }
    IosAlert(
      tr("Добавить треков: {0}", picked.size), null, { picked = emptyList() },
      listOf(
        AlertButton(tr("Отмена")) { picked = emptyList() },
        AlertButton(tr("Добавить"), bold = true) {
          val uris = picked
          picked = emptyList()
          Store.settings { it.copy(copyByDefault = copy) }
          val app = ctx.applicationContext
          importUris(app, uris, copy) { n -> Toast.makeText(app, tr("Добавлено: {0}", n), Toast.LENGTH_SHORT).show() }
        },
      ),
    ) {
      Toggle(tr("Копия в {0}", folder()), tr("Трек останется, даже если оригинал удалят. Файлы, которые уже лежат в {0}, не копируются.", folder()), copy) { copy = it }
    }
  }
}

private val MODES = listOf("tracks", "artists", "albums")
private val MODE_NAMES = mapOf("tracks" to "Треки", "artists" to "Исполнители", "albums" to "Альбомы")

/** "A, B feat. C" → A, B, C: a track shows up on each of its artists' pages. */
private val ARTIST_SPLIT = Regex("""\s*(?:,|&|;|\bfeat\.?|\bft\.)\s*""", RegexOption.IGNORE_CASE)

fun groupsOf(tracks: List<Track>, kind: String): List<Pair<String, List<Track>>> = when (kind) {
  "artists" -> tracks.flatMap { t -> t.artist.split(ARTIST_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(tr("Неизвестный исполнитель")) }.distinct().map { it to t } }
    .groupBy({ it.first }, { it.second })
  else -> tracks.filter { it.album.isNotBlank() }.groupBy { it.album.trim() }
}.toList().sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.first })

@Composable
private fun GroupList(kind: String, query: String) {
  val tracks = Store.data.tracks
  val groups = remember(tracks, kind, query) { groupsOf(tracks, kind).filter { query.isBlank() || it.first.contains(query.trim(), true) } }
  LazyColumn(Modifier.fillMaxSize()) {
    if (groups.isEmpty()) item { Text(tr("Ничего не найдено"), Modifier.padding(32.dp), color = Dim) }
    items(groups, key = { it.first }) { (name, list) ->
      Row(Modifier.fillMaxWidth().clickable { Nav.push(Route.Group(kind, name)) }.padding(horizontal = 20.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverArt(list.first(), Modifier.size(56.dp), 168, if (kind == "artists") 28 else 8)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
          Text(name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          val sub = if (kind == "albums") listOfNotNull(list.map { it.artist }.filter { it.isNotBlank() }.distinct().singleOrNull(), tr("Треков: {0}", list.size)).joinToString(" · ")
          else tr("Треков: {0}", list.size)
          Text(sub, fontSize = 13.sp, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
    item { BottomSpace() }
  }
}

@Composable
fun GroupScreen(kind: String, name: String) {
  val s = Store.data.settings
  val list = remember(Store.data.tracks, kind, name, s.sort, s.sortDesc) { (groupsOf(Store.data.tracks, kind).firstOrNull { it.first == name }?.second ?: emptyList()).sorted(s) }
  Column(Modifier.fillMaxSize()) {
    Header(name, back = true)
    Tracks(list, tr("Пусто"), top = {
      Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { if (list.isNotEmpty()) PlayButtons(list) }
    }) { t, _, close -> TrackMenu(t, close) }
  }
}

@Composable
fun SmartScreen(kind: String) {
  val list = remember(Store.data.tracks, kind) { Store.data.smartTracks(kind) }
  Column(Modifier.fillMaxSize()) {
    Header(SMART.firstOrNull { it.first == kind }?.second.orEmpty(), back = true)
    Tracks(list, tr("Пока пусто: послушайте что-нибудь"), top = {
      Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { if (list.isNotEmpty()) PlayButtons(list) }
    }) { t, _, close -> TrackMenu(t, close) }
  }
}

/** Playlists as album-style cards in a horizontal row at the top of the library. */
@Composable
private fun PlaylistCards() {
  val all = remember(Store.data.tracks) { Store.data.tracks.associateBy { it.id } }
  val lists = Store.data.playlists
  Text(tr("Плейлисты"), Modifier.padding(start = 20.dp, top = 6.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
  LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    items(lists.size, key = { lists[it].id }) { i ->
      val p = lists[i]
      Column(Modifier.width(136.dp).press { Nav.push(Route.PlaylistView(p.id)) }) {
        CoverArt(p.trackIds.firstNotNullOfOrNull { all[it] }, Modifier.fillMaxWidth().aspectRatio(1f).shadow(10.dp, RoundedCornerShape(10.dp)), 408, 10)
        Text(p.name, Modifier.padding(top = 6.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(tr("Треков: {0}", p.trackIds.count { it in all }), fontSize = 12.sp, color = Dim)
      }
    }
    item {
      Column(Modifier.width(136.dp).press { Overlay.show { TextDialog(tr("Новый плейлист"), "", Overlay::hide) { Store.savePlaylist(Playlist(name = it)) } } }) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Fill, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
          Icon(Icons.Rounded.Add, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(tr("Новый"), Modifier.padding(top = 6.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@Composable
fun PlayButtons(list: List<Track>) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
  PillButton(tr("Слушать"), Icons.Rounded.PlayArrow, Modifier.weight(1f)) { Playback.play(list, 0, shuffle = false) }
  PillButton(tr("Перемешать"), Icons.Rounded.Shuffle, Modifier.weight(1f)) { if (list.isNotEmpty()) Playback.play(list, list.indices.random(), shuffle = true) }
}

@Composable
fun TrackMenu(t: Track, close: () -> Unit, extra: @Composable () -> Unit = {}) {
  val ctx = LocalContext.current
  MenuItem(tr("Играть следующим"), Icons.Rounded.SubdirectoryArrowRight) { Playback.playNext(t); close() }
  MenuItem(tr("В плейлист…"), Icons.AutoMirrored.Rounded.PlaylistAdd) { close(); Overlay.show { AddToPlaylistDialog(t, Overlay::hide) } }
  MenuItem(tr("Редактировать"), Icons.Rounded.Edit) { Nav.push(Route.Edit(t.id)); close() }
  MenuItem(tr("Поставить на звонок"), Icons.Rounded.RingVolume) {
    close()
    val app = ctx.applicationContext
    appScope.launch {
      val msg = runCatching { setRingtone(app, t) }.getOrElse { tr("Не удалось: {0}", it.message) }
      Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
    }
  }
  extra()
  MenuItem(tr("Удалить из библиотеки"), Icons.Rounded.Delete, danger = true) {
    close()
    Overlay.show {
      IosAlert(
        tr("Удалить «{0}»?", t.title),
        if (t.copied) tr("Копию в {0} можно оставить или удалить вместе с треком.", folder()) else tr("Файл останется на месте, а трек больше не появится в библиотеке."),
        Overlay::hide,
        if (t.copied) listOf(
          AlertButton(tr("Удалить с копией"), danger = true) { deleteTrack(ctx, t, true); Overlay.hide() },
          AlertButton(tr("Оставить файл")) { deleteTrack(ctx, t, false); Overlay.hide() },
          AlertButton(tr("Отмена"), bold = true, onClick = Overlay::hide),
        ) else listOf(
          AlertButton(tr("Отмена"), onClick = Overlay::hide),
          AlertButton(tr("Удалить"), danger = true) { deleteTrack(ctx, t, false); Overlay.hide() },
        ),
      )
    }
  }
}

@Composable
fun PlaylistsScreen() {
  val all = remember(Store.data.tracks) { Store.data.tracks.associateBy { it.id } }
  val ctx = LocalContext.current
  val importM3u = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) appScope.launch {
      runCatching { M3u.read(ctx.applicationContext, uri) }
        .onSuccess { (p, missing) -> Toast.makeText(ctx, tr("Плейлист «{0}»: {1} треков", p.name, p.trackIds.size) + if (missing > 0) tr(", не найдено: {0}", missing) else "", Toast.LENGTH_LONG).show() }
        .onFailure { Toast.makeText(ctx, tr("Не удалось: {0}", it.message), Toast.LENGTH_LONG).show() }
    }
  }
  Column(Modifier.fillMaxSize()) {
    Header(tr("Плейлисты")) {
      IconButton({ importM3u.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/vnd.apple.mpegurl", "application/x-mpegurl", "application/octet-stream", "text/plain")) }) {
        Icon(Icons.Rounded.FileOpen, tr("Импорт M3U"))
      }
      IconButton({ Overlay.show { TextDialog(tr("Новый плейлист"), "", Overlay::hide) { Store.savePlaylist(Playlist(name = it)) } } }) { Icon(Icons.Rounded.Add, tr("Новый плейлист")) }
    }
    LazyColumn {
      for ((kind, name) in SMART) item(key = "smart-$kind") {
        val list = remember(Store.data.tracks) { Store.data.smartTracks(kind) }
        Row(Modifier.fillMaxWidth().clickable { Nav.push(Route.Smart(kind)) }.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.size(64.dp)) {
            CoverArt(list.firstOrNull(), Modifier.fillMaxSize(), 192, 8)
            Icon(Icons.Rounded.AutoAwesome, null, Modifier.align(Alignment.BottomEnd).padding(4.dp).size(18.dp), tint = Color.White)
          }
          Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(name, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(tr("Треков: {0}", list.size), fontSize = 13.sp, color = Dim)
          }
        }
      }
      if (Store.data.playlists.isEmpty()) item { Text(tr("Своих плейлистов пока нет. Нажмите «+» или откройте файл M3U."), Modifier.padding(32.dp), color = Dim) }
      items(Store.data.playlists.size) { i ->
        val p = Store.data.playlists[i]
        Row(Modifier.fillMaxWidth().clickable { Nav.push(Route.PlaylistView(p.id)) }.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
          CoverArt(p.trackIds.firstNotNullOfOrNull { all[it] }, Modifier.size(64.dp), 192, 8)
          Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(p.name, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(tr("Треков: {0}", p.trackIds.count { it in all }), fontSize = 13.sp, color = Dim)
          }
          Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = Color.White.copy(alpha = 0.5f))
        }
      }
      item { BottomSpace() }
    }
  }
}

@Composable
fun PlaylistScreen(id: String) {
  val p = Store.data.playlists.firstOrNull { it.id == id } ?: return
  val all = remember(Store.data.tracks) { Store.data.tracks.associateBy { it.id } }
  val positions = remember(p.trackIds, all) { p.trackIds.indices.filter { p.trackIds[it] in all } }
  val list = positions.map { all.getValue(p.trackIds[it]) }
  var menu by remember { mutableStateOf(false) }
  val ctx = LocalContext.current
  val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
    if (uri != null) appScope.launch {
      val ok = runCatching { M3u.write(ctx.applicationContext, uri, p) }.isSuccess
      Toast.makeText(ctx, if (ok) tr("Плейлист сохранён") else tr("Не удалось сохранить файл"), Toast.LENGTH_SHORT).show()
    }
  }
  fun editEntry(index: Int, delta: Int) {
    val current = Store.data.playlists.firstOrNull { it.id == id } ?: return
    val ids = current.trackIds.toMutableList()
    val from = positions[index]
    val to = positions.getOrNull(index + delta) ?: return
    if (ids.getOrNull(from) != list[index].id || ids.getOrNull(to) != list[index + delta].id) return
    val entry = ids.removeAt(from)
    if (delta != 0) ids.add(to, entry)
    Store.savePlaylist(current.copy(trackIds = ids))
  }
  Column(Modifier.fillMaxSize()) {
    Header(p.name, back = true) {
      Box {
        IconButton({ menu = true }) { Icon(Icons.Rounded.MoreHoriz, tr("Меню")) }
        IosMenu(menu, { menu = false }) {
          MenuItem(tr("Переименовать"), Icons.Rounded.Edit) {
            menu = false
            Overlay.show { TextDialog(tr("Название"), p.name, Overlay::hide) { name ->
              Store.data.playlists.firstOrNull { it.id == id }?.let { Store.savePlaylist(it.copy(name = name)) }
            } }
          }
          MenuItem(tr("Сохранить в файл M3U"), Icons.Rounded.IosShare) { menu = false; export.launch("${p.name}.m3u8") }
          MenuItem(tr("Удалить плейлист"), Icons.Rounded.Delete, danger = true) {
            menu = false
            Overlay.show {
              IosAlert(
                tr("Удалить плейлист «{0}»?", p.name), tr("Треки останутся в библиотеке."), Overlay::hide,
                listOf(AlertButton(tr("Отмена"), onClick = Overlay::hide), AlertButton(tr("Удалить"), danger = true) { Overlay.hide(); Nav.pop(); Store.removePlaylist(p.id) }),
              )
            }
          }
        }
      }
    }
    Tracks(list, tr("Пусто. Нажмите «Добавить» и отметьте треки."), top = {
      Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PillButton(tr("Добавить"), Icons.Rounded.Add, Modifier.fillMaxWidth(), filled = list.isEmpty()) { Nav.push(Route.PlaylistAdd(p.id)) }
        if (list.isNotEmpty()) PlayButtons(list)
      }
    }) { t, index, close ->
      TrackMenu(t, close) {
        MenuItem(tr("Выше"), Icons.Rounded.ArrowUpward) { editEntry(index, -1); close() }
        MenuItem(tr("Ниже"), Icons.Rounded.ArrowDownward) { editEntry(index, 1); close() }
        MenuItem(tr("Убрать из плейлиста"), Icons.Rounded.RemoveCircleOutline) { editEntry(index, 0); close() }
      }
    }
  }
}

/** All tracks with check marks: tap adds to / removes from the playlist. */
@Composable
fun PlaylistAddScreen(id: String) {
  val p = Store.data.playlists.firstOrNull { it.id == id } ?: return
  var query by rememberSaveable { mutableStateOf("") }
  val list = remember(Store.data.tracks, query) { Store.data.tracks.search(query).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }) }
  val inList = p.trackIds.toSet()
  Column(Modifier.fillMaxSize()) {
    Header(tr("Добавить в «{0}»", p.name), back = true) { TextAction(tr("Готово")) { Nav.pop() } }
    LazyColumn {
      item { SearchField(query, { query = it }, tr("Поиск по библиотеке"), Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
      items(list.size, key = { list[it].id }) { i ->
        val t = list[i]
        val on = t.id in inList
        Row(
          Modifier.fillMaxWidth().clickable { Store.savePlaylist(p.copy(trackIds = if (on) p.trackIds - t.id else p.trackIds + t.id)) }
            .padding(horizontal = 20.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CoverArt(t, Modifier.size(44.dp), 132, 6)
          Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(t.artist.ifEmpty { tr("Неизвестный исполнитель") }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = Dim)
          }
          Icon(
            if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (on) tr("В плейлисте") else tr("Не в плейлисте"),
            Modifier.size(26.dp), tint = if (on) MaterialTheme.colorScheme.primary else Dim,
          )
        }
      }
      item { BottomSpace() }
    }
  }
}
