/** Search and download via yt-dlp (YouTube, SoundCloud, VK and everything else yt-dlp supports). */
package io.github.timmylich.shitmp3.lib

import io.github.timmylich.shitmp3.tr

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withPermit
import java.net.HttpURLConnection
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import io.github.timmylich.shitmp3.data.Store
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import io.github.timmylich.shitmp3.media.Playback
import java.net.URL
import java.io.File
import java.util.UUID

data class Hit(val url: String, val title: String, val author: String, val durationS: Int, val thumb: String = "")

class Job(val url: String, val title: String) {
  val id = UUID.randomUUID().toString()
  /** 0..1, or -1 while the stage has no percentage (extraction, conversion). */
  var progress by mutableStateOf(-1f)
  var status by mutableStateOf(tr("В очереди"))
  var task: kotlinx.coroutines.Job? = null
  var saving by mutableStateOf(false)
  var done by mutableStateOf(false)
  var failed by mutableStateOf(false)
}

object Online {
  val SOURCES = listOf("ytsearch" to "YouTube", "scsearch" to "SoundCloud")

  var state by mutableStateOf("")
  val jobs = mutableStateListOf<Job>()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private val initLock = Mutex()
  private var ready = false
  private var updated = false

  /** Unpacks Python/yt-dlp/ffmpeg once, then updates yt-dlp (sites break old versions often). */
  private suspend fun ensure(ctx: Context) = initLock.withLock {
    val app = ctx.applicationContext
    if (ready && updated) return@withLock
    try {
      if (!ready) {
        state = tr("Подготовка загрузчика…")
        withContext(Dispatchers.IO) {
          YoutubeDL.getInstance().init(app)
          FFmpeg.getInstance().init(app)
        }
        ready = true
      }
      state = tr("Обновление yt-dlp…")
      withContext(Dispatchers.IO) {
        runCatching { YoutubeDL.getInstance().updateYoutubeDL(app, YoutubeDL.UpdateChannel.STABLE) }
          .onFailure { Log.w("Online", "Using installed yt-dlp", it) }
      }
      updated = true
    } finally {
      state = ""
    }
  }

  private fun JSONObject.pageUrl() = listOf(optString("webpage_url"), optString("url")).firstOrNull(::isUrl)

  suspend fun search(ctx: Context, source: String, query: String): List<Hit> {
    require(SOURCES.any { it.first == source })
    ensure(ctx)
    return withContext(Dispatchers.IO) {
      val req = YoutubeDLRequest("${source}20:$query").apply {
        addOption("--flat-playlist")
        addOption("-J")
      }
      val entries = JSONObject(YoutubeDL.getInstance().execute(req).out).optJSONArray("entries") ?: return@withContext emptyList()
      (0 until entries.length()).map { entries.optJSONObject(it) }.filterNotNull().mapNotNull { e ->
        val url = e.pageUrl() ?: return@mapNotNull null
        // Flat results carry a thumbnails list (YouTube) or a single thumbnail; take a mid-size one.
        val thumbs = e.optJSONArray("thumbnails")
        val thumb = thumbs?.let { a -> (0 until a.length()).map { a.optJSONObject(it) }.filterNotNull().filter { it.optInt("width", 0) in 1..480 }.maxByOrNull { it.optInt("width") } ?: a.optJSONObject(a.length() - 1) }
          ?.optString("url").orEmpty().ifEmpty { e.optString("thumbnail") }
        Hit(url, e.optString("title"), e.optString("uploader").ifEmpty { e.optString("channel") }, e.optDouble("duration", 0.0).toInt(), thumb)
      }
    }
  }

  /** SoundCloud sets, YouTube playlists and the like. */
  fun isPlaylistUrl(url: String) = Regex("""soundcloud\.com/[^/]+/sets/|[?&]list=|/playlist""").containsMatchIn(url)

  /** Downloads every track of a playlist link into the library and gathers them in an app playlist of the same name. */
  private fun downloadPlaylist(ctx: Context, url: String) {
    val app = ctx.applicationContext
    scope.launch {
      try {
        ensure(app)
        state = tr("Чтение плейлиста…")
        val (playlistName, valid) = withContext(Dispatchers.IO) {
          val json = JSONObject(YoutubeDL.getInstance().execute(YoutubeDLRequest(url).apply {
            addOption("--flat-playlist")
            addOption("-J")
          }).out)
          val entries = json.optJSONArray("entries") ?: error(tr("в плейлисте нет треков"))
          val valid = (0 until entries.length()).mapNotNull { i ->
            val e = entries.optJSONObject(i) ?: return@mapNotNull null
            val link = e.pageUrl() ?: return@mapNotNull null
            link to e.optString("title").ifBlank { link }
          }
          if (valid.isEmpty()) error(tr("в плейлисте нет треков"))
          json.optString("title").ifBlank { tr("Плейлист") } to valid
        }
        val list = io.github.timmylich.shitmp3.data.Playlist(name = playlistName)
        Store.savePlaylist(list)
        for ((link, title) in valid) download(app, link, title, list.id)
        state = ""
      } catch (e: Exception) {
        state = tr("Плейлист не прочитан: ") + (e.message?.lineSequence()?.lastOrNull { it.isNotBlank() } ?: e.javaClass.simpleName).take(140)
      }
    }
  }

  /** Spotify gives no audio (DRM). Its track names are read from the public embed page and each track is fetched from YouTube. */
  fun isSpotifyUrl(url: String) = url.startsWith("spotify:") || runCatching { URL(url).host.equals("open.spotify.com", true) }.getOrDefault(false)

  /** [tracks]: artist to title. */
  class SpotifyList(val name: String, val album: Boolean, val tracks: List<Pair<String, String>>)

  internal fun parseSpotify(html: String): SpotifyList {
    val raw = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1)
      ?: error(tr("Spotify не отдал список треков"))
    val e = JSONObject(raw).getJSONObject("props").getJSONObject("pageProps").getJSONObject("state").getJSONObject("data").getJSONObject("entity")
    fun clean(s: String) = s.replace('\u00a0', ' ').trim()
    val list = e.optJSONArray("trackList")
    val tracks = if (list != null) (0 until list.length()).map { list.getJSONObject(it).let { t -> clean(t.optString("subtitle")) to clean(t.optString("title")) } }
    else {
      val a = e.optJSONArray("artists")
      listOf(clean((0 until (a?.length() ?: 0)).joinToString(", ") { a!!.getJSONObject(it).optString("name") }) to clean(e.optString("title").ifEmpty { e.optString("name") }))
    }
    return SpotifyList(clean(e.optString("name").ifEmpty { e.optString("title") }), e.optString("type") == "album", tracks.filter { it.second.isNotEmpty() })
  }

  // The public embed only exposes the first part of long playlists.
  private fun downloadSpotify(ctx: Context, url: String) {
    val app = ctx.applicationContext
    scope.launch {
      try {
        state = tr("Чтение Spotify…")
        val m = Regex("""(track|album|playlist)[/:]([A-Za-z0-9]{22})""").find(url) ?: error(tr("неизвестная ссылка Spotify"))
        val list = withContext(Dispatchers.IO) {
          val c = URL("https://open.spotify.com/embed/${m.groupValues[1]}/${m.groupValues[2]}").openConnection() as java.net.HttpURLConnection
          c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
          c.connectTimeout = 15_000
          c.readTimeout = 15_000
          try {
            check(c.responseCode in 200..299) { "HTTP ${c.responseCode}" }
            parseSpotify(c.inputStream.bufferedReader().use { it.readLimited(8 * 1024 * 1024) })
          } finally { c.disconnect() }
        }
        if (list.tracks.isEmpty()) error(tr("в плейлисте нет треков"))
        val pl = if (list.tracks.size > 1) io.github.timmylich.shitmp3.data.Playlist(name = list.name.ifBlank { "Spotify" }).also { Store.savePlaylist(it) } else null
        for ((artist, title) in list.tracks) {
          val name = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ")
          download(app, "ytsearch1:$name audio", name, pl?.id) { t ->
            t.copy(title = title, artist = artist, album = if (list.album) list.name else t.album, source = url)
          }
        }
        state = ""
      } catch (e: Exception) {
        state = tr("Spotify не прочитан: ") + (e.message?.lineSequence()?.lastOrNull { it.isNotBlank() } ?: e.javaClass.simpleName).take(140)
      }
    }
  }

  // At most two yt-dlp downloads at once, so a 50-track playlist does not choke the phone.
  private val slots = kotlinx.coroutines.sync.Semaphore(2)

  /** [retag]: fixes the tags of the imported track (names from Spotify instead of the YouTube video's). */
  fun download(ctx: Context, url: String, title: String, playlistId: String? = null, retag: ((io.github.timmylich.shitmp3.data.Track) -> io.github.timmylich.shitmp3.data.Track)? = null) {
    val app = ctx.applicationContext
    if (playlistId == null && retag == null && isSpotifyUrl(url)) return downloadSpotify(app, url)
    if (playlistId == null && retag == null && isUrl(url) && isPlaylistUrl(url)) return downloadPlaylist(app, url)
    val job = Job(url, title)
    jobs.add(0, job)
    job.task = scope.launch {
      try {
        require(isUrl(url) || (retag != null && url.startsWith("ytsearch1:")))
        slots.withPermit {
          ensure(app)
          job.status = tr("Получение данных…")
          val dir = File(app.cacheDir, "dl/${job.id}")
          try {
            val file = withContext(Dispatchers.IO) { extract(job, dir) }
            job.saving = true
            job.status = tr("Сохранение")
            val t = importFile(app, file, url).let { t -> retag?.invoke(t)?.also { Store.saveTrack(it) } ?: t }
            if (playlistId != null) Store.data.playlists.firstOrNull { it.id == playlistId }?.let { p ->
              Store.savePlaylist(p.copy(trackIds = p.trackIds + t.id))
            }
            job.status = tr("Готово")
            job.progress = 1f
            job.done = true
          } finally {
            job.saving = false
            withContext(NonCancellable + Dispatchers.IO) {
              if (!dir.deleteRecursively()) Log.w("Online", "Temporary download cleanup failed")
            }
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        job.failed = true
        job.status = tr("Ошибка: ") + (e.message?.lineSequence()?.lastOrNull { it.isNotBlank() } ?: e.javaClass.simpleName).take(160)
      } finally {
        job.task = null
      }
    }
  }

  private fun extract(job: Job, dir: File): File {
    check(dir.mkdirs())
    val req = YoutubeDLRequest(job.url).apply {
      addOption("--no-playlist")
      addOption("-x")
      addOption("--audio-format", "mp3")
      addOption("--audio-quality", "0")
      addOption("--embed-metadata")
      addOption("--embed-thumbnail")
      addOption("--convert-thumbnails", "jpg")
      // Artist only from "Artist - Title" in the video name, never the channel name.
      addOption("--parse-metadata", ":(?P<meta_artist>)")
      addOption("--parse-metadata", "title:(?P<meta_artist>.+?)\\s+[-–—]\\s+(?P<meta_title>.+)")
      addOption("--newline")
      addOption("-o", "${dir.absolutePath}/%(title).150B.%(ext)s")
    }
    YoutubeDL.getInstance().execute(req, job.id) { p, eta, line ->
      scope.launch { if (!job.saving && job.task?.isActive == true && !job.done) job.stage(p, eta, line) }
    }
    return dir.listFiles()?.firstOrNull { it.isFile && it.extension == "mp3" && it.length() > 0 }
      ?: error(tr("файл не найден"))
  }

  /** Readable stage from yt-dlp's output line; percentage only while the file itself downloads. */
  private fun Job.stage(p: Float, eta: Long, line: String) {
    when {
      line.startsWith("[download]") && p > 0 -> {
        progress = (p / 100f).coerceIn(0f, 1f)
        status = tr("Загрузка {0}%", p.toInt()) + if (eta > 0) tr(" · ещё {0} с", eta) else ""
      }
      line.startsWith("[ExtractAudio]") -> { progress = -1f; status = tr("Конвертация в mp3…") }
      line.startsWith("[EmbedThumbnail]") || line.startsWith("[ThumbnailsConvertor]") -> { progress = -1f; status = tr("Обложка…") }
      line.startsWith("[Metadata]") -> { progress = -1f; status = tr("Теги…") }
      line.startsWith("[download]") && progress < 0 -> status = tr("Начало загрузки…")
    }
  }

  private class Stream(val url: String, val headers: Map<String, String>)

  /** Resolved stream links (they live for hours), shared by prefetch and preview. */
  private val streams = LinkedHashMap<String, kotlinx.coroutines.Deferred<Stream>>()

  /** android_vr gives direct links without deciphering YouTube's player script, the slow part on a phone; the default clients are the fallback. */
  private fun streamInfo(url: String, fast: Boolean) = YoutubeDL.getInstance().getInfo(YoutubeDLRequest(url).apply {
    addOption("--no-playlist")
    addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
    if (fast) addOption("--extractor-args", "youtube:player_client=android_vr")
  })

  private fun resolve(app: Context, url: String): kotlinx.coroutines.Deferred<Stream> = streams.getOrPut(url) {
    if (streams.size >= 32) streams.remove(streams.keys.first())
    scope.async {
      ensure(app)
      withContext(Dispatchers.IO) {
        val info = runCatching { streamInfo(url, true) }.getOrNull()?.takeIf { it.url != null } ?: streamInfo(url, false)
        Stream(info.url?.takeIf(::isUrl) ?: error(tr("нет ссылки на поток")), info.httpHeaders ?: emptyMap())
      }
    }.also { d -> d.invokeOnCompletion { if (it != null) scope.launch { streams.remove(url, d) } } }
  }

  /** Resolves the first results ahead of time, so tapping them starts almost at once. */
  fun prefetch(ctx: Context, hits: List<Hit>) {
    val app = ctx.applicationContext
    hits.forEach { resolve(app, it.url) }
  }

  /** Hit being previewed (url), and whether its stream is still being resolved. */
  var previewing by mutableStateOf<String?>(null); private set
  var previewLoading by mutableStateOf(false); private set
  private var previewPlayer: ExoPlayer? = null
  private var previewJob: kotlinx.coroutines.Job? = null

  /** Streams the hit without downloading it; the main player pauses meanwhile. Tapping the same hit again stops. */
  @androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
  fun preview(ctx: Context, hit: Hit) {
    val same = previewing == hit.url
    stopPreview()
    if (same) return
    val app = ctx.applicationContext
    previewing = hit.url
    previewLoading = true
    previewJob = scope.launch {
      try {
        val info = resolve(app, hit.url).await()
        val stream = info.url
        Playback.controller?.pause()
        val http = DefaultHttpDataSource.Factory().setDefaultRequestProperties(info.headers)
        val player = ExoPlayer.Builder(app)
          .setMediaSourceFactory(DefaultMediaSourceFactory(http))
          .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
          .build()
        previewPlayer = player
        player.apply {
          setMediaItem(MediaItem.fromUri(stream))
          addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { if (previewPlayer === player && state == Player.STATE_ENDED) stopPreview() }
            override fun onPlayerError(error: PlaybackException) {
              if (previewPlayer !== player) return
              streams.remove(hit.url)
              state = tr("Не удалось воспроизвести превью")
              stopPreview()
            }
          })
          prepare()
          play()
        }
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (e: Exception) {
        state = tr("Превью недоступно: ") + (e.message?.lineSequence()?.lastOrNull { it.isNotBlank() } ?: e.javaClass.simpleName).take(120)
        stopPreview()
      } finally {
        if (previewJob === coroutineContext[kotlinx.coroutines.Job]) previewLoading = false
      }
    }
  }

  fun stopPreview() {
    previewJob?.cancel()
    previewJob = null
    previewPlayer?.release()
    previewPlayer = null
    previewing = null
    previewLoading = false
  }

  fun cancel(job: Job) {
    if (job.saving) return
    job.task?.cancel()
    if (!job.done && !job.failed) scope.launch(Dispatchers.IO) {
      runCatching { YoutubeDL.getInstance().destroyProcessById(job.id) }
        .onFailure { Log.w("Online", "Could not stop download", it) }
    }
    jobs.remove(job)
  }
}

fun isUrl(s: String): Boolean = runCatching {
  val uri = java.net.URI(s.trim())
  uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrBlank() && uri.userInfo == null
}.getOrDefault(false)

internal fun java.io.Reader.readLimited(limit: Int): String = buildString {
  val buffer = CharArray(DEFAULT_BUFFER_SIZE)
  while (true) {
    val count = read(buffer)
    if (count < 0) break
    require(count <= limit - length) { "Response too large" }
    append(buffer, 0, count)
  }
}

/** Small in-memory cache of search-result thumbnails. */
object Thumbs {
  private val cache = LruCache<String, Bitmap>(80)

  suspend fun load(url: String): Bitmap? = withContext(Dispatchers.IO) {
    if (!isUrl(url)) return@withContext null
    cache.get(url)?.let { return@withContext it }
    runCatching {
      val c = URL(url).openConnection() as HttpURLConnection
      try {
        c.connectTimeout = 8000
        c.readTimeout = 8000
        if (c.responseCode !in 200..299) return@runCatching null
        val limit = 4 * 1024 * 1024
        val bytes = c.inputStream.use { input ->
          val out = java.io.ByteArrayOutputStream()
          val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
          while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (n > limit - out.size()) return@runCatching null
            out.write(buffer, 0, n)
          }
          out.toByteArray()
        }
        Covers.decode(256) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }
      } finally { c.disconnect() }
    }.getOrNull()?.also { cache.put(url, it) }
  }
}
