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
import androidx.core.net.toUri
import io.github.timmylich.shitmp3.data.Playlist
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object M3u {
  internal fun singleLine(value: String) = value.replace('\r', ' ').replace('\n', ' ')

  internal fun entries(reader: java.io.Reader) = reader.readLimited(4 * 1024 * 1024)
    .lineSequence().map { it.trim().removePrefix("\uFEFF").trim() }
    .filter { it.isNotEmpty() && !it.startsWith("#") }.toList()

  /** Writes the playlist with full file paths, so other players and computers can read it. */
  suspend fun write(ctx: Context, out: Uri, p: Playlist) = withContext(Dispatchers.IO) {
    val all = Store.data.tracks.associateBy { it.id }
    val text = buildString {
      append("#EXTM3U\n")
      for (id in p.trackIds) {
        val t = all[id] ?: continue
        append("#EXTINF:${t.durationMs / 1000},${singleLine(listOf(t.artist, t.title).filter { it.isNotBlank() }.joinToString(" - "))}\n")
        append(singleLine(path(ctx, t))).append('\n')
      }
    }
    ctx.contentResolver.openOutputStream(out, "wt")!!.use { it.write(text.toByteArray()) }
  }

  private fun path(ctx: Context, t: Track): String = runCatching {
    ctx.contentResolver.query(t.uri.toUri(), arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
      if (it.moveToFirst() && it.getString(0) != null) "/storage/emulated/0/${it.getString(0)}${it.getString(1)}" else null
    }
  }.getOrNull() ?: t.uri

  /** Reads a playlist file: entries are matched to files on the phone by file name. Returns the new playlist and how many were not found. */
  suspend fun read(ctx: Context, file: Uri): Pair<Playlist, Int> {
    val (name, resolved, additions) = withContext(Dispatchers.IO) {
      val cr = ctx.contentResolver
      val name = cr.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        ?.substringBeforeLast('.') ?: tr("Плейлист")
      val lines = cr.openInputStream(file)!!.bufferedReader().use(::entries)
      val byName = HashMap<String, Uri>()
      cr.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME), null, null, null)?.use { c ->
        while (c.moveToNext()) byName[c.getString(1)?.lowercase() ?: continue] = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0))
      } ?: error("MediaStore index query failed")
      val known = Store.data.tracks.mapTo(HashSet()) { it.uri }
      val resolved = lines.map { line ->
        if (line.startsWith("content://")) line.takeIf { it in known }
        else {
          val leaf = line.replace('\\', '/').substringAfterLast('/')
          (byName[leaf.lowercase()] ?: byName[Uri.decode(leaf).lowercase()])?.toString()
        }
      }
      val additions = resolved.filterNotNull().distinct().filterNot { it in known }.mapNotNull { uri ->
        val media = uri.toUri()
        runCatching { readTrack(ctx, media, displayName(ctx, media)) }.getOrNull()
      }
      Triple(name, resolved, additions)
    }
    val tracks = Store.data.tracks.associateByTo(HashMap()) { it.uri }
    val fresh = additions.filter { tracks.putIfAbsent(it.uri, it) == null }
    val ids = resolved.mapNotNull { tracks[it]?.id }
    val missing = resolved.size - ids.size
    val p = Playlist(name = name, trackIds = ids)
    Store.update { it.copy(tracks = it.tracks + fresh, playlists = it.playlists + p) }
    return p to missing
  }
}

/** Sets the track as the phone's ringtone; a trimmed track becomes a trimmed copy first. Returns what to show. */
suspend fun setRingtone(ctx: Context, t: Track): String {
  if (!Settings.System.canWrite(ctx)) {
    ctx.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    return tr("Разрешите менять системные настройки и нажмите ещё раз")
  }
  val src = if (t.clipStartMs > 0 || t.clipEndMs > 0) saveTrimmedCopy(ctx, t, t.clipStartMs, t.clipEndMs).let(Store::addTrack) else t
  return withContext(Dispatchers.IO) {
    val uri = src.uri.toUri().let { if (it.authority == MediaStore.AUTHORITY) it else runCatching { MediaStore.getMediaUri(ctx, it) }.getOrNull() }
      ?: return@withContext tr("Файл не в медиатеке Android. Добавьте трек с копией в папку библиотеки.")
    // Shows up in the system ringtone list too (only possible for files the app created).
    runCatching { ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_RINGTONE, 1) }, null, null) }
    RingtoneManager.setActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE, uri)
    tr("Рингтон: {0}", src.title)
  }
}
