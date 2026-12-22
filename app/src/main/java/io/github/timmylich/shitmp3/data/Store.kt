/** Persisted library: one JSON file in app storage, mutated only through Store. */
package io.github.timmylich.shitmp3.data

import io.github.timmylich.shitmp3.tr

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.time.LocalDate
import java.util.UUID

@Serializable
data class Track(
  val id: String = UUID.randomUUID().toString(),
  val uri: String,
  val title: String,
  val artist: String = "",
  val album: String = "",
  val genre: String = "",
  val year: String = "",
  val durationMs: Long = 0,
  val addedAt: Long = System.currentTimeMillis(),
  val plays: Int = 0,
  /** Plain text or LRC ("[01:23.45] line") for synced lyrics. */
  val lyrics: String = "",
  /** Custom cover file in app storage; otherwise the embedded picture is used. */
  val cover: String? = null,
  /** The file lives in Music/<app folder> and survives deletion of the original. */
  val copied: Boolean = false,
  /** Page the track was downloaded from. */
  val source: String? = null,
  /** Found by the library-folder scan; dropped again when the file disappears. */
  val scanned: Boolean = false,
  /** Live effects for this track: speed 0.5..2 (pitch follows, like a record) and reverb amount 0..1. */
  val speed: Float = 1f,
  val reverb: Float = 0f,
  /** Non-destructive trim: play only [clipStartMs]..[clipEndMs] (0 = to the end). The file is untouched. */
  val clipStartMs: Long = 0,
  val clipEndMs: Long = 0,
  /** Measured loudness (RMS, dBFS) for volume levelling; null until measured. */
  val loudDb: Float? = null,
)

@Serializable
data class Playlist(val id: String = UUID.randomUUID().toString(), val name: String, val trackIds: List<String> = emptyList())

@Serializable
data class Settings(
  val copyByDefault: Boolean = true,
  /** MediaStore relative path for copies and downloads ("Music/", "Music/Rock/", "Download/…"). */
  val folder: String = "Music/",
  val sort: String = "added",
  val sortDesc: Boolean = true,
  val accent: Int = 0,
  /** Own accent hue 0..360 from the slider; -1 = use the palette colour [accent]. */
  val accentHue: Float = -1f,
  val gradient: Boolean = true,
  /** App background: dark, black, gradient, cover (blurred current cover) or image ([bgImage], blurred). */
  val background: String = "gradient",
  val bgImage: String? = null,
  /** Gradient background: preset index (0 = from the accent), strength 0..1, slow drift on/off. */
  val gradientPreset: Int = 0,
  val gradientStrength: Float = 0.7f,
  val gradientMotion: Boolean = false,
  /** Own gradient (preset [io.github.timmylich.shitmp3.ui.CUSTOM_GRADIENT]): three ARGB colours. */
  val gradientCustom: List<Long> = listOf(0xFFFF7A3D, 0xFF7C3CFF, 0xFF00C6FF),
  /** Launcher icon variant (an activity-alias). */
  val icon: String = "warm",
  val eqOn: Boolean = false,
  val eqLevels: List<Int> = emptyList(),
  /** System equalizer preset picked with the player button; -1 = none. */
  val eqPreset: Int = -1,
  /** Last non-neutral speed / reverb, for the one-tap Slowed button. */
  val lastSpeed: Float = 0.8f,
  val lastReverb: Float = 0.3f,
  /** Effects for every track that has none of its own. */
  val globalSpeed: Float = 1f,
  val globalReverb: Float = 0f,
  /** Right-hand notification button: "repeat" (repeat this track N times) or "effects" (slowed / reverb on-off). */
  val notifButton: String = "repeat",
  /** Interface language code from [io.github.timmylich.shitmp3.LANGUAGES]; "" = as on the phone. */
  val language: String = "",
  /** Fade-out at the end of a track, seconds (0 = off); the next one fades in a third as long. */
  val fadeSec: Float = 0f,
  /** Level loud and quiet tracks to the same loudness. */
  val normalize: Boolean = false,
  /** Look up lyrics on LRCLIB for tracks without them. */
  val autoLyrics: Boolean = true,
  /** Spectrum bars over the cover in the player. */
  val visualizer: Boolean = false,
)

@Serializable
data class Meta(val usageDays: List<String> = emptyList(), val donationShown: List<Int> = emptyList())

@Serializable
data class AppData(
  val tracks: List<Track> = emptyList(),
  val playlists: List<Playlist> = emptyList(),
  val settings: Settings = Settings(),
  val meta: Meta = Meta(),
  /** Uris removed from the library by hand; the folder scan skips them. */
  val hidden: List<String> = emptyList(),
)

private val mediaCopy = Regex("content://media/external(_primary)?/audio/media/[0-9]+")
internal val audioRoots = setOf("Music", "Download", "Podcasts", "Audiobooks", "Ringtones", "Alarms", "Notifications", "Recordings")

// A scan may have seen a just-published copy before the importer returned to main.
internal fun Track.mergeImport(existing: Track?): Track = when {
  existing == null -> this
  copied && existing.scanned -> copy(id = existing.id, plays = existing.plays)
  else -> existing
}

internal fun isMediaCopy(uri: String) = mediaCopy.matches(uri)

object Store {
  private lateinit var file: File
  private var writable = true
  private lateinit var app: Context
  private var writeFailed = false
  private val json = Json { ignoreUnknownKeys = true }

  var data by mutableStateOf(AppData())
    private set

  var ready by mutableStateOf(false)
    private set

  suspend fun load(ctx: Context) {
    app = ctx.applicationContext
    data = withContext(Dispatchers.IO) {
      file = File(ctx.filesDir, "library.json")
      if (!file.exists()) return@withContext AppData()
      try {
        val saved = json.decodeFromString<AppData>(file.readText())
        // Older editors could save a negative start for a sub-second clip.
        val fixed = saved.copy(tracks = saved.tracks.map { t -> if (t.clipStartMs < 0) t.copy(clipStartMs = 0) else t })
        // The strict checks are for imported backups: one odd field must not hide the user's own library.
        try {
          validate(fixed, ctx.filesDir)
        } catch (e: IllegalArgumentException) {
          Log.w("Store", "library.json has unexpected values", e)
          fixed
        }
      } catch (e: Exception) {
        // Never overwrite the only copy if recovery fails (for example, on a full disk).
        Log.e("Store", "library.json unreadable", e)
        writable = file.renameTo(File(file.path + ".bad-${System.currentTimeMillis()}"))
        if (!writable) Log.e("Store", "Cannot preserve library, writes disabled")
        AppData()
      }
    }
    if (!writable) notifyWriteFailure()
    ready = true
  }

  private fun notifyWriteFailure() {
    if (writeFailed) return
    writeFailed = true
    app.mainExecutor.execute { Toast.makeText(app, tr("Не удалось сохранить файл"), Toast.LENGTH_LONG).show() }
  }

  /** One background writer; a burst of updates collapses into a single write of the latest state. */
  private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()
  private val pending = java.util.concurrent.atomic.AtomicReference<AppData?>(null)

  fun update(f: (AppData) -> AppData) {
    data = f(data)
    if (!writable || pending.getAndSet(data) != null) return
    writer.execute {
      val snapshot = pending.getAndSet(null) ?: return@execute
      try {
        val tmp = File(file.path + ".tmp")
        val bytes = json.encodeToString(snapshot).toByteArray()
        tmp.outputStream().use { it.write(bytes); it.fd.sync() }
        Files.move(tmp.toPath(), file.toPath(), ATOMIC_MOVE)
        writeFailed = false
      } catch (e: Exception) {
        Log.e("Store", "library.json not saved", e)
        notifyWriteFailure()
      }
    }
  }

  // Keep export and restore limits identical.
  const val MAX_BACKUP_CHARS = 16 * 1024 * 1024

  fun exportJson(): String = json.encodeToString(data).also { require(it.length <= MAX_BACKUP_CHARS) }

  /** Parses a backup; throws if it is not one. */
  fun parseBackup(text: String): AppData = decodeLibrary(text, file.parentFile!!)

  internal fun decodeLibrary(text: String, filesDir: File): AppData {
    val obj = json.parseToJsonElement(text).jsonObject
    require(obj.keys.any { it in setOf("tracks", "playlists", "settings", "meta", "hidden") })
    return validate(json.decodeFromJsonElement(AppData.serializer(), obj), filesDir)
  }

  private fun validate(d: AppData, filesDir: File): AppData {
    val covers = File(filesDir, "covers")
    fun safeImage(path: String?) = path?.takeIf {
      val image = File(it)
      image.parentFile == covers && image.extension == "jpg" && image.canonicalFile.parentFile == covers.canonicalFile
    }
    val s = d.settings
    require(s.gradientCustom.size == 3 && s.eqPreset >= -1)
    require(s.folder.substringBefore('/') in audioRoots)
    require(s.folder.endsWith('/') && s.folder.split('/').none { it == "." || it == ".." })
    require(d.tracks.distinctBy { it.id }.size == d.tracks.size)
    require(d.playlists.all { it.id.isNotBlank() && '|' !in it.id })
    require(d.playlists.distinctBy { it.id }.size == d.playlists.size)
    val tracks = d.tracks.map { t ->
      require(t.id.isNotBlank() && '|' !in t.id)
      require(t.uri.startsWith("content://") && t.uri.substringAfter("content://").substringBefore('/').isNotBlank())
      require(t.clipStartMs in 0..Long.MAX_VALUE / 1000 && t.clipEndMs in 0..Long.MAX_VALUE / 1000)
      require(t.clipEndMs == 0L || t.clipEndMs > t.clipStartMs)
      require(t.durationMs <= 0 || t.clipStartMs < t.durationMs)
      require(t.loudDb?.isFinite() != false)
      t.copy(cover = safeImage(t.cover), copied = t.copied && isMediaCopy(t.uri))
    }
    return d.copy(tracks = tracks, settings = s.copy(bgImage = safeImage(s.bgImage)))
  }

  fun replace(d: AppData) = update { d }

  fun settings(f: (Settings) -> Settings) = update { it.copy(settings = f(it.settings)) }

  fun track(id: String?) = data.tracks.firstOrNull { it.id == id }

  fun addTrack(track: Track): Track {
    val existing = data.tracks.firstOrNull { it.uri == track.uri }
    val result = track.mergeImport(existing)
    if (existing == null) update { it.copy(tracks = it.tracks + result) }
    else if (result !== existing) saveTrack(result)
    return result
  }

  fun saveTrack(t: Track) = update { d -> d.copy(tracks = d.tracks.map { if (it.id == t.id) t else it }) }

  /** With [hide] the file stays on disk and the folder scan will not bring it back. */
  fun removeTrack(id: String, hide: Boolean = false) = update { d ->
    val uri = d.tracks.firstOrNull { it.id == id }?.uri
    d.copy(
      tracks = d.tracks.filter { it.id != id },
      playlists = d.playlists.map { p -> p.copy(trackIds = p.trackIds.filterNot { it == id }) },
      hidden = if (hide && uri != null) d.hidden + uri else d.hidden,
    )
  }

  /** [gone]: track uris whose files no longer exist. [alias]: hand-added file uri → MediaStore uri of the same file.
   *  The same file added twice (by hand and by the scan) collapses into one entry, keeping the one with history. */
  fun syncFolder(found: List<Track>, gone: Set<String> = emptySet(), alias: Map<String, String> = emptyMap()) {
    val d = data
    val uris = found.mapTo(HashSet()) { it.uri }
    val kept = d.tracks
      .filter { it.uri !in gone && (!it.scanned || it.uri in uris) }
      .map { t -> alias[t.uri]?.takeIf { it in uris }?.let { t.copy(uri = it, scanned = true) } ?: t }
    val inPlaylists = d.playlists.flatMapTo(HashSet()) { it.trackIds }
    fun score(t: Track) = (if (t.id in inPlaylists) 10_000 else 0) + (if (t.lyrics.isNotEmpty() || t.cover != null) 1_000 else 0) + t.plays
    val best = kept.groupBy { it.uri }.mapValues { (_, g) -> g.maxBy(::score) }
    val merged = kept.filter { best[it.uri] === it }
    val remap = kept.filter { best[it.uri] !== it }.associate { it.id to best.getValue(it.uri).id }
    val have = merged.mapTo(HashSet()) { it.uri }
    val added = found.filter { it.uri !in have && it.uri !in d.hidden }
    if (added.isEmpty() && merged.size == d.tracks.size && merged == d.tracks) return
    update {
      it.copy(
        tracks = merged + added,
        playlists = if (remap.isEmpty()) it.playlists else it.playlists.map { p -> p.copy(trackIds = p.trackIds.map { id -> remap[id] ?: id }.distinct()) },
      )
    }
  }

  fun unhide(uri: String) { if (uri in data.hidden) update { it.copy(hidden = it.hidden - uri) } }

  fun bumpPlays(id: String) = update { d -> d.copy(tracks = d.tracks.map { if (it.id == id) it.copy(plays = it.plays + 1) else it }) }

  fun savePlaylist(p: Playlist) = update { d ->
    d.copy(playlists = if (d.playlists.any { it.id == p.id }) d.playlists.map { if (it.id == p.id) p else it } else d.playlists + p)
  }

  fun removePlaylist(id: String) = update { d -> d.copy(playlists = d.playlists.filter { it.id != id }) }

  /** Records today as a usage day (drives the support prompt). */
  fun touchUsage() {
    val today = LocalDate.now().toString()
    if (today !in data.meta.usageDays) update { it.copy(meta = it.meta.copy(usageDays = it.meta.usageDays + today)) }
  }

  fun markDonationShown(m: Int) = update { it.copy(meta = it.meta.copy(donationShown = it.meta.donationShown + m)) }
}

val SORTS get() = listOf("added" to tr("Дата добавления"), "title" to tr("Название"), "artist" to tr("Исполнитель"), "album" to tr("Альбом"), "duration" to tr("Длительность"), "plays" to tr("Прослушивания"))

fun List<Track>.sorted(s: Settings): List<Track> {
  val c: Comparator<Track> = when (s.sort) {
    "title" -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    "artist" -> compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.artist }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    "album" -> compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.album }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    "duration" -> compareBy { it.durationMs }
    "plays" -> compareBy { it.plays }
    else -> compareBy { it.addedAt }
  }
  return sortedWith(if (s.sortDesc) c.reversed() else c)
}

fun List<Track>.search(query: String): List<Track> {
  val q = query.trim().lowercase()
  return if (q.isEmpty()) this else filter { "${it.title} ${it.artist} ${it.album} ${it.genre}".lowercase().contains(q) }
}

/** Support prompt on usage-day milestones: 3, 7, 14, 30, then every 30 days. */
fun pendingMilestone(days: Int, shown: List<Int>): Int? =
  (listOf(3, 7, 14, 30) + (60..maxOf(60, days) step 30)).lastOrNull { it <= days }?.takeIf { it !in shown }

/** Built-in lists made from play counts and dates: id to name. */
val SMART get() = listOf("top" to tr("Часто слушаю"), "new" to tr("Недавно добавлено"), "unplayed" to tr("Ещё не слушал"))

fun AppData.smartTracks(kind: String): List<Track> = when (kind) {
  "top" -> tracks.filter { it.plays > 0 }.sortedByDescending { it.plays }.take(100)
  "new" -> tracks.sortedByDescending { it.addedAt }.take(100)
  "unplayed" -> tracks.filter { it.plays == 0 }.sortedByDescending { it.addedAt }
  else -> emptyList()
}
