/** Playlists as .m3u8 files and the "set as ringtone" action. */
package io.github.timmylich.shitmp3.lib

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import io.github.timmylich.shitmp3.data.Playlist
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object M3u {
  /** Writes the playlist with full file paths, so other players and computers can read it. */
  suspend fun write(ctx: Context, out: Uri, p: Playlist) = withContext(Dispatchers.IO) {
    val all = Store.data.tracks.associateBy { it.id }
    val text = buildString {
      append("#EXTM3U\n")
      for (id in p.trackIds) {
        val t = all[id] ?: continue
        append("#EXTINF:${t.durationMs / 1000},${listOf(t.artist, t.title).filter { it.isNotBlank() }.joinToString(" - ")}\n")
        append(path(ctx, t)).append('\n')
      }
    }
    ctx.contentResolver.openOutputStream(out, "wt")!!.use { it.write(text.toByteArray()) }
  }

  private fun path(ctx: Context, t: Track): String = runCatching {
    ctx.contentResolver.query(Uri.parse(t.uri), arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
      if (it.moveToFirst() && it.getString(0) != null) "/storage/emulated/0/${it.getString(0)}${it.getString(1)}" else null
    }
  }.getOrNull() ?: t.uri

  /** Reads a playlist file: entries are matched to files on the phone by file name. Returns the new playlist and how many were not found. */
  suspend fun read(ctx: Context, file: Uri): Pair<Playlist, Int> {
    val (name, lines, byName) = withContext(Dispatchers.IO) {
      val cr = ctx.contentResolver
      val name = cr.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        ?.substringBeforeLast('.') ?: tr("Плейлист")
      val lines = cr.openInputStream(file)!!.bufferedReader().use { it.readLines() }.map { it.trim().removePrefix("﻿") }.filter { it.isNotEmpty() && !it.startsWith("#") }
      val byName = HashMap<String, Uri>()
      cr.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME), null, null, null)?.use { c ->
        while (c.moveToNext()) byName[c.getString(1)?.lowercase() ?: continue] = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0))
      }
      Triple(name, lines, byName)
    }
    val ids = mutableListOf<String>()
    var missing = 0
    for (line in lines) {
      val file = Uri.decode(line.replace('\\', '/').substringAfterLast('/')).lowercase()
      val uri = byName[file]?.toString()
      if (uri == null) { missing++; continue }
      val t = Store.data.tracks.firstOrNull { it.uri == uri }
        ?: withContext(Dispatchers.IO) { runCatching { readTrack(ctx, Uri.parse(uri), file) }.getOrNull() }?.also { Store.addTracks(listOf(it)) }
      if (t == null) missing++ else ids += t.id
    }
    val p = Playlist(name = name, trackIds = ids)
    Store.savePlaylist(p)
    return p to missing
  }
}

/** Sets the track as the phone's ringtone; a trimmed track becomes a trimmed copy first. Returns what to show. */
suspend fun setRingtone(ctx: Context, t: Track): String {
  if (!Settings.System.canWrite(ctx)) {
    ctx.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    return tr("Разрешите менять системные настройки и нажмите ещё раз")
  }
  val src = if (t.clipStartMs > 0 || t.clipEndMs > 0) saveTrimmedCopy(ctx, t, t.clipStartMs, t.clipEndMs).also { Store.addTracks(listOf(it)) } else t
  val uri = Uri.parse(src.uri).let { if (it.authority == MediaStore.AUTHORITY) it else runCatching { MediaStore.getMediaUri(ctx, it) }.getOrNull() }
    ?: return tr("Файл не в медиатеке Android. Добавьте трек с копией в папку библиотеки.")
  // Shows up in the system ringtone list too (only possible for files the app created).
  runCatching { ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_RINGTONE, 1) }, null, null) }
  RingtoneManager.setActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE, uri)
  return tr("Рингтон: {0}", src.title)
}
