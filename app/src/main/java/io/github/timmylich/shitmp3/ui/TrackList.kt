package io.github.timmylich.shitmp3.ui

import io.github.timmylich.shitmp3.tr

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
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.lib.mmss
import io.github.timmylich.shitmp3.media.Playback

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
fun Tracks(list: List<Track>, empty: String, top: @Composable () -> Unit = {}, menu: @Composable ColumnScope.(Track, Int, () -> Unit) -> Unit) {
  var selected by remember { mutableStateOf(emptySet<String>()) }
  val selecting = selected.isNotEmpty()
  BackHandler(selecting) { selected = emptySet() }
  fun toggle(id: String) { selected = if (id in selected) selected - id else selected + id }
  Column(Modifier.fillMaxSize()) {
    AnimatedVisibility(selecting) { SelectionBar(list, selected) { selected = it } }
    LazyColumn(Modifier.fillMaxSize()) {
      item { top() }
      if (list.isEmpty()) item { Text(empty, Modifier.fillMaxWidth().padding(32.dp), color = Dim) }
      items(list.size, key = { "${list[it].id}#$it" }) { i ->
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
        ) { close -> menu(t, i, close) }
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
