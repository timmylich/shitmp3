/** Lyrics from LRCLIB (lrclib.net): a free, open database of synced (LRC) and plain lyrics; no account or key. */
package io.github.timmylich.shitmp3.lib

import android.util.Log
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

object LrcLib {
  private const val API = "https://lrclib.net/api"
  // Tried this session: a track with no lyrics on LRCLIB is not asked about again on every play.
  private val tried = HashSet<String>()

  /** Synced lyrics if LRCLIB has them, else plain text; null if nothing was found. */
  suspend fun find(t: Track): String? = withContext(Dispatchers.IO) {
    val (artist, title) = names(t)
    if (title.isBlank()) return@withContext null
    val q = "artist_name=${enc(artist)}&track_name=${enc(title)}" + if (t.durationMs > 0) "&duration=${t.durationMs / 1000}" else ""
    get("$API/get?$q")?.let { pick(JSONObject(it)) }?.let { return@withContext it }
    // No exact match: search and take the closest length, synced lyrics first.
    val arr = get("$API/search?track_name=${enc(title)}" + if (artist.isNotBlank()) "&artist_name=${enc(artist)}" else "")?.let(::JSONArray) ?: return@withContext null
    val all = (0 until arr.length()).map { arr.getJSONObject(it) }
    val near = all.filter { t.durationMs <= 0 || abs(it.optDouble("duration", 0.0) * 1000 - t.durationMs) < 8000 }
    near.sortedBy { if (it.optString("syncedLyrics").isNotBlank() && it.optString("syncedLyrics") != "null") 0 else 1 }.firstNotNullOfOrNull(::pick)
  }

  /** On track start: looks up lyrics for a track that has none, if the setting allows. */
  fun auto(id: String) {
    val t = Store.track(id) ?: return
    if (!Store.data.settings.autoLyrics || t.lyrics.isNotBlank() || !tried.add(id)) return
    appScope.launch {
      val text = runCatching { find(t) }.onFailure { Log.w("LrcLib", "lookup failed", it) }.getOrNull() ?: return@launch
      val cur = Store.track(id) ?: return@launch
      if (cur.uri == t.uri && cur.lyrics.isBlank() && Store.data.settings.autoLyrics) Store.saveTrack(cur.copy(lyrics = text))
    }
  }

  /** Artist and title without video noise: "(Official Video)", "[HD]", "Artist - Title" in the title field. */
  internal fun names(t: Track): Pair<String, String> {
    val noise = Regex("""\s*[(\[][^)\]]*(official|video|audio|lyric|clip|visuali[sz]er|remaster|hd|4k|mv|премьера|клип)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    var title = t.title.replace(noise, "").trim()
    var artist = t.artist.trim()
    if (artist.isEmpty() && " - " in title) { artist = title.substringBefore(" - ").trim(); title = title.substringAfter(" - ").trim() }
    return artist to title
  }

  private fun pick(o: JSONObject): String? {
    fun s(k: String) = o.optString(k).takeIf { it.isNotBlank() && it != "null" }
    return s("syncedLyrics") ?: s("plainLyrics")
  }

  private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

  private fun get(url: String): String? {
    val c = URL(url).openConnection() as HttpURLConnection
    return try {
      c.setRequestProperty("User-Agent", "ShitMP3 (https://github.com/timmylich/shitmp3)")
      c.connectTimeout = 10_000
      c.readTimeout = 10_000
      when (val status = c.responseCode) {
        200 -> c.inputStream.bufferedReader().use { it.readLimited(4 * 1024 * 1024) }
        404 -> null
        else -> error("LRCLIB HTTP $status")
      }
    } finally {
      c.disconnect()
    }
  }
}
