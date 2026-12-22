package io.github.timmylich.shitmp3.media

import io.github.timmylich.shitmp3.tr

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import io.github.timmylich.shitmp3.data.smartTracks
import io.github.timmylich.shitmp3.data.SMART
import io.github.timmylich.shitmp3.data.sorted
import io.github.timmylich.shitmp3.data.search
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import java.io.File

internal fun <T> List<T>.page(index: Int, size: Int): List<T> {
  if (index < 0 || size <= 0) return emptyList()
  val start = index.toLong() * size
  if (start >= this.size) return emptyList()
  return subList(start.toInt(), minOf(start + size, this.size.toLong()).toInt())
}

/** Browse tree for Android Auto and other media browsers: all tracks, smart lists, playlists. */
object Browse {
  private const val ROOT = "root"

  fun root() = folder(ROOT, "Shit MP3")

  private fun folder(id: String, title: String) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
    MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false).setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build(),
  ).build()

  private fun lists(): List<Pair<String, String>> =
    listOf("all" to tr("Все треки")) + SMART.map { "smart:${it.first}" to it.second } + Store.data.playlists.map { "pl:${it.id}" to it.name }

  private fun tracksOf(list: String): List<Track>? = when {
    list == "all" -> Store.data.tracks.sorted(Store.data.settings)
    list.startsWith("smart:") -> Store.data.smartTracks(list.removePrefix("smart:"))
    list.startsWith("pl:") -> Store.data.playlists.firstOrNull { it.id == list.removePrefix("pl:") }?.let { p ->
      val all = Store.data.tracks.associateBy { it.id }
      p.trackIds.mapNotNull { all[it] }
    }
    else -> null
  }

  /** Track in a list: the id says which list it came from ("list|trackId"), so tapping it queues the whole list. */
  private fun playable(list: String, t: Track): MediaItem {
    val i = t.item()
    return i.buildUpon().setMediaId("$list|${t.id}")
      .setMediaMetadata(i.mediaMetadata.buildUpon().setIsPlayable(true).setIsBrowsable(false).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()).build()
  }

  fun children(parent: String, page: Int, pageSize: Int): List<MediaItem> =
    if (parent == ROOT) lists().page(page, pageSize).map { folder(it.first, it.second) }
    else tracksOf(parent)?.page(page, pageSize)?.map { playable(parent, it) } ?: emptyList()

  fun item(id: String): MediaItem? = when {
    id == ROOT -> root()
    '|' in id -> Store.track(id.substringAfter('|'))?.let { playable(id.substringBefore('|'), it) }
    else -> lists().firstOrNull { it.first == id }?.let { folder(it.first, it.second) } ?: Store.track(id)?.item()
  }

  fun resolve(items: List<MediaItem>, local: Boolean): List<MediaItem> {
    if (local && items.all { it.localConfiguration != null }) return items
    items.singleOrNull()?.requestMetadata?.searchQuery?.let { query ->
      return Store.data.tracks.search(query).sorted(Store.data.settings).map { it.item() }
    }
    val library = Store.data.tracks.associateBy { it.id }
    return items.mapNotNull { library[it.mediaId.substringAfter('|')]?.item() }
  }

  fun queueFor(id: String): Pair<List<MediaItem>, Int>? {
    if ('|' !in id) return null
    val list = tracksOf(id.substringBefore('|')) ?: return null
    val i = list.indexOfFirst { it.id == id.substringAfter('|') }
    return if (i < 0) null else list.map { it.item() } to i
  }
}

fun Track.item(): MediaItem = MediaItem.Builder()
  .setMediaId(id)
  .setUri(uri)
  .apply {
    if (clipStartMs > 0 || clipEndMs > 0) setClippingConfiguration(
      MediaItem.ClippingConfiguration.Builder().setStartPositionMs(clipStartMs)
        .apply { if (clipEndMs > clipStartMs) setEndPositionMs(clipEndMs) }.build(),
    )
  }
  .setMediaMetadata(
    MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album)
      .apply { if (durationMs > 0) setDurationMs(((if (clipEndMs > clipStartMs) clipEndMs else durationMs) - clipStartMs).coerceAtLeast(1)) }
      // MIUI's media card drops the seek bar for tracks without artwork, so cover-less tracks get the placeholder.
      // A cover embedded in the file still wins: the system prefers picture data over this uri.
      .setArtworkUri(cover?.let { Uri.fromFile(File(it)) } ?: Playback.placeholder).build(),
  )
  .build()
