/** Adding tracks, the app's Music folder, covers and LRC lyrics. */
package io.github.timmylich.shitmp3.lib

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.util.LruCache
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/** Where copies and downloads go; set in settings, Music/ by default. */
fun folder() = Store.data.settings.folder

/** Top-level folders MediaStore accepts for audio files. */
private val AUDIO_ROOTS = setOf("Music", "Download", "Podcasts", "Audiobooks", "Ringtones", "Alarms", "Notifications", "Recordings")

/** Folder picked in the system tree picker → MediaStore relative path, or null outside Music/, Download/ etc. on the phone storage. */
fun treeToFolder(tree: Uri): String? {
  val id = runCatching { android.provider.DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return null
  if (!id.startsWith("primary:")) return null
  val path = id.removePrefix("primary:").trim('/')
  return if (path.substringBefore('/') in AUDIO_ROOTS) "$path/" else null
}

/** Outlives screens: an import keeps going when the user switches tabs. */
val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

/** Progress of the running import, for the library screen. */
object Importing {
  var done by mutableIntStateOf(0)
  var total by mutableIntStateOf(0)
  val active get() = total > 0
}

/** Adds picked files one by one. With [copy] files outside the library folder are duplicated into it first;
 *  files already inside it are added as they are. */
fun importUris(ctx: Context, uris: List<Uri>, copy: Boolean, onDone: (Int) -> Unit) {
  if (Importing.active) return
  Importing.done = 0
  Importing.total = uris.size
  appScope.launch {
    var added = 0
    for (uri in uris) {
      val t = withContext(Dispatchers.IO) { runCatching { importOne(ctx, uri, copy) }.onFailure { Log.w("Library", "skip $uri", it) }.getOrNull() }
      if (t != null && Store.data.tracks.none { it.uri == t.uri }) { Store.unhide(t.uri); Store.addTracks(listOf(t)); added++ }
      Importing.done++
    }
    Importing.total = 0
    onDone(added)
  }
}

private fun importOne(ctx: Context, uri: Uri, copy: Boolean): Track {
  val cr = ctx.contentResolver
  // Keeps access to the original across restarts.
  runCatching { cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
  val name = displayName(ctx, uri)
  val media = runCatching { MediaStore.getMediaUri(ctx, uri) }.getOrNull()
  val path = media?.let { m -> cr.query(m, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }
  return when {
    media != null && path?.startsWith(folder()) == true -> readTrack(ctx, media, name).copy(scanned = true)
    copy -> readTrack(ctx, copyToMusic(ctx, name, cr.getType(uri)) { cr.openInputStream(uri)!! }, name).copy(copied = true)
    else -> readTrack(ctx, uri, name)
  }
}

/** Downloaded file → the chosen folder → library. */
suspend fun importFile(ctx: Context, file: File, source: String?): Track = withContext(Dispatchers.IO) {
  val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension) ?: "audio/mpeg"
  val uri = copyToMusic(ctx, file.name, mime) { file.inputStream() }
  val t = readTrack(ctx, uri, file.name).copy(copied = true, source = source)
  withContext(Dispatchers.Main) { Store.addTracks(listOf(t)) }
  t
}

fun hasAudioPermission(ctx: Context) = ctx.checkSelfPermission(AUDIO_PERMISSION) == PackageManager.PERMISSION_GRANTED

val AUDIO_PERMISSION = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

/** Library = everything in the library folder (subfolders included) + files added by hand. Cheap: MediaStore columns only. */
suspend fun scanFolder(ctx: Context): Unit = withContext(Dispatchers.IO) {
  if (!hasAudioPermission(ctx)) return@withContext
  val f = folder()
  val coll = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
  val found = mutableListOf<Track>()
  ctx.contentResolver.query(
    coll,
    arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
      MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.YEAR, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.RELATIVE_PATH),
    "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Audio.Media.IS_PENDING} = 0", arrayOf("$f%"), null,
  )?.use { c ->
    while (c.moveToNext()) {
      val name = c.getString(1) ?: continue
      val parts = name.substringBeforeLast('.').split(" - ", limit = 2)
      fun tag(i: Int) = c.getString(i)?.trim()?.takeIf { it.isNotEmpty() && it != MediaStore.UNKNOWN_STRING }
      // Untagged files get the folder name as album from MediaStore.
      val album = tag(4)?.takeIf { it != c.getString(8)?.trimEnd('/')?.substringAfterLast('/') }
      found += Track(
        uri = ContentUris.withAppendedId(coll, c.getLong(0)).toString(),
        title = tag(2)?.takeIf { it != name.substringBeforeLast('.') } ?: parts.last(),
        artist = tag(3) ?: if (parts.size == 2) parts[0] else "",
        album = album.orEmpty(),
        durationMs = c.getLong(5),
        year = c.getInt(6).takeIf { it > 0 }?.toString().orEmpty(),
        addedAt = c.getLong(7) * 1000,
        scanned = true,
      )
    }
  }
  // Library entries whose files were deleted, and hand-added files that MediaStore also knows (to merge duplicates).
  val existing = HashSet<Long>()
  ctx.contentResolver.query(coll, arrayOf(MediaStore.Audio.Media._ID), null, null, null)?.use { c -> while (c.moveToNext()) existing += c.getLong(0) }
  val gone = HashSet<String>()
  val alias = HashMap<String, String>()
  for (t in Store.data.tracks) {
    val u = Uri.parse(t.uri)
    if (u.authority == MediaStore.AUTHORITY) {
      val id = runCatching { ContentUris.parseId(u) }.getOrNull() ?: continue
      if (id !in existing) gone += t.uri
      // Copies were saved as content://media/external_primary/…, the scan sees content://media/external/… — same file.
      else ContentUris.withAppendedId(coll, id).toString().let { if (it != t.uri) alias[t.uri] = it }
    } else if (u.scheme == "content") {
      runCatching { MediaStore.getMediaUri(ctx, u) }.getOrNull()?.let { m -> alias[t.uri] = ContentUris.withAppendedId(coll, ContentUris.parseId(m)).toString() }
    }
  }
  withContext(Dispatchers.Main) { Store.syncFolder(found, gone, alias) }
}

/** Removes the track; with [deleteFile] also its copy in the chosen folder. */
fun deleteTrack(ctx: Context, t: Track, deleteFile: Boolean) {
  if (deleteFile && t.copied) runCatching { ctx.contentResolver.delete(Uri.parse(t.uri), null, null) }
    .onFailure { Log.w("Library", "copy not deleted (not owned after reinstall?)", it) }
  t.cover?.let { File(it).delete() }
  Store.removeTrack(t.id, hide = !(deleteFile && t.copied))
}

/** Saves a picked image as the track's cover. */
suspend fun setCover(ctx: Context, t: Track, image: Uri): String = withContext(Dispatchers.IO) {
  val dir = File(ctx.filesDir, "covers").apply { mkdirs() }
  // New name each time so cached bitmaps of the old cover are not reused.
  val f = File(dir, "${t.id}-${System.currentTimeMillis()}.jpg")
  ctx.contentResolver.openInputStream(image)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
  t.cover?.let { File(it).delete() }
  f.path
}

internal fun copyToMusic(ctx: Context, name: String, mime: String?, open: () -> InputStream): Uri {
  val cr = ctx.contentResolver
  val values = ContentValues().apply {
    put(MediaStore.Audio.Media.DISPLAY_NAME, name)
    put(MediaStore.Audio.Media.MIME_TYPE, mime ?: "audio/mpeg")
    put(MediaStore.Audio.Media.RELATIVE_PATH, folder())
    put(MediaStore.Audio.Media.IS_PENDING, 1)
  }
  val uri = cr.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: error("MediaStore insert failed")
  try {
    open().use { i -> cr.openOutputStream(uri)!!.use { i.copyTo(it) } }
    cr.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
  } catch (e: Exception) {
    cr.delete(uri, null, null)
    throw e
  }
  // One spelling for MediaStore uris, so the folder scan recognises its own copies.
  return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, ContentUris.parseId(uri))
}

private fun displayName(ctx: Context, uri: Uri): String =
  ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
    if (c.moveToFirst()) c.getString(0) else null
  } ?: uri.lastPathSegment ?: "track"

internal fun readTrack(ctx: Context, uri: Uri, fileName: String): Track {
  val r = MediaMetadataRetriever()
  try {
    r.setDataSource(ctx, uri)
    fun m(k: Int) = r.extractMetadata(k)?.trim().orEmpty()
    // Untagged files: "Artist - Title.mp3".
    val base = fileName.substringBeforeLast('.')
    val parts = base.split(" - ", limit = 2)
    return Track(
      uri = uri.toString(),
      title = m(MediaMetadataRetriever.METADATA_KEY_TITLE).ifEmpty { parts.last() },
      artist = m(MediaMetadataRetriever.METADATA_KEY_ARTIST).ifEmpty { if (parts.size == 2) parts[0] else "" },
      album = m(MediaMetadataRetriever.METADATA_KEY_ALBUM),
      genre = m(MediaMetadataRetriever.METADATA_KEY_GENRE),
      year = m(MediaMetadataRetriever.METADATA_KEY_YEAR),
      durationMs = m(MediaMetadataRetriever.METADATA_KEY_DURATION).toLongOrNull() ?: 0,
    )
  } finally {
    r.release()
  }
}

// ---- covers ------------------------------------------------------------------------------

object Covers {
  // Sized in bytes: a few big player covers or many small list thumbnails, ~1/8 of the app's memory.
  private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
  }
  private val missing = java.util.Collections.synchronizedSet(mutableSetOf<String>())

  suspend fun load(ctx: Context, t: Track, px: Int): Bitmap? = withContext(Dispatchers.IO) {
    val key = "${t.cover ?: t.uri}@$px"
    cache.get(key)?.let { return@withContext it }
    if (key in missing) return@withContext null
    val bytes = try {
      t.cover?.let { File(it).readBytes() } ?: MediaMetadataRetriever().run {
        try { setDataSource(ctx, Uri.parse(t.uri)); embeddedPicture } finally { release() }
      }
    } catch (e: Exception) { null }
    val bmp = bytes?.let { decode(it, px) }
    if (bmp == null) missing += key else cache.put(key, bmp)
    bmp
  }

  private fun decode(b: ByteArray, px: Int): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(b, 0, b.size, o)
    var s = 1
    while (o.outWidth / (s * 2) >= px && o.outHeight / (s * 2) >= px) s *= 2
    return BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s })
  }
}

/** Background blob colours from a cover: saturated, darkened (same recipe as tools/music_video.py). */
fun palette(b: Bitmap): List<Color> {
  val s = Bitmap.createScaledBitmap(b, 3, 3, true)
  return listOf(0 to 0, 2 to 0, 1 to 1, 0 to 2, 2 to 2).map { (x, y) ->
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(s.getPixel(x, y), hsv)
    if (hsv[1] > 0.15f) hsv[1] = minOf(1f, hsv[1] * 1.3f + 0.45f)
    hsv[2] = 0.16f + 0.34f * hsv[2]
    Color(android.graphics.Color.HSVToColor(hsv))
  }
}

// ---- lyrics ------------------------------------------------------------------------------

/** [tr] is the optional translation: "line | перевод" (same convention as tools/music_video.py). */
data class LrcLine(val ms: Long, val text: String, val tr: String = "")

/** Splits "line | translation". */
fun splitTr(line: String): Pair<String, String> = line.split('|', limit = 2).let { it[0].trim() to it.getOrElse(1) { "" }.trim() }

private val TAG = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

/** Timed lines of LRC text; empty when the lyrics have no timestamps. Several tags on a line repeat it. */
fun parseLrc(text: String): List<LrcLine> = text.lines().flatMap { line ->
  val tags = generateSequence(TAG.matchAt(line, 0)) { m -> TAG.matchAt(line, m.range.last + 1) }.toList()
  if (tags.isEmpty()) return@flatMap emptyList()
  val body = line.substring(tags.last().range.last + 1).trim()
  tags.map { m ->
    val (mm, ss, frac) = m.destructured
    val (text, tr) = splitTr(body)
    LrcLine(mm.toLong() * 60_000 + ss.toLong() * 1000 + frac.padEnd(3, '0').toLong(), text, tr)
  }
}.sortedBy { it.ms }

fun lrcStamp(ms: Long) = "[%02d:%02d.%02d]".format(ms / 60_000, ms / 1000 % 60, ms % 1000 / 10)

fun mmss(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)
