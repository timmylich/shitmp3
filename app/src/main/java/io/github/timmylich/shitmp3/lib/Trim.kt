/** A real trimmed copy of a track: a new file "Name (1).ext" next to the others; the original is untouched. */
package io.github.timmylich.shitmp3.lib

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** MP3, AAC (M4A), Opus and Vorbis are cut without re-encoding; anything else (FLAC, WAV…) becomes AAC 256 kbit/s. */
suspend fun saveTrimmedCopy(ctx: Context, t: Track, startMs: Long, endMs: Long): Track = withContext(Dispatchers.IO) {
  require(startMs in 0..Long.MAX_VALUE / 1000 && (endMs == 0L || endMs > startMs && endMs <= Long.MAX_VALUE / 1000))
  val src = Uri.parse(t.uri)
  val tmp = File.createTempFile("trim-", ".tmp", ctx.cacheDir)
  try {
    val ex = MediaExtractor()
    try {
      ex.setDataSource(ctx, src, null)
      val i = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
        ?: error(tr("в файле нет звука"))
      ex.selectTrack(i)
      val fmt = ex.getTrackFormat(i)
      val startUs = startMs * 1000
      val endUs = if (endMs > 0) endMs * 1000 else Long.MAX_VALUE
      ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
      val (ext, mime) = when (fmt.getString(MediaFormat.KEY_MIME)) {
        MediaFormat.MIMETYPE_AUDIO_MPEG -> { writeMp3(ctx, src, ex, startUs, endUs, tmp); "mp3" to "audio/mpeg" }
        MediaFormat.MIMETYPE_AUDIO_AAC -> { remux(ex, fmt, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4, startUs, endUs, tmp); "m4a" to "audio/mp4" }
        MediaFormat.MIMETYPE_AUDIO_OPUS -> { remux(ex, fmt, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG, startUs, endUs, tmp); "ogg" to "audio/ogg" }
        MediaFormat.MIMETYPE_AUDIO_VORBIS -> { remux(ex, fmt, MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM, startUs, endUs, tmp); "webm" to "audio/webm" }
        else -> { reencode(ex, fmt, startUs, endUs, tmp); "m4a" to "audio/mp4" }
      }
      val base = sourceName(ctx, src, t).substringBeforeLast('.').replace(Regex("""\s\(\d+\)$"""), "")
      val (name, n) = freeName(ctx, base, ext)
      val trimmed = copyToMusic(ctx, name, mime) { tmp.inputStream() }
      val lrc = Regex("""^\[\d+:\d{2}""", RegexOption.MULTILINE).containsMatchIn(t.lyrics)
      trimmed.copy(
        title = "${t.title} ($n)", artist = t.artist, album = t.album, genre = t.genre, year = t.year, cover = t.cover,
        // Timed lyrics would be off by the cut; plain text still fits.
        lyrics = if (lrc) "" else t.lyrics, speed = t.speed, reverb = t.reverb, source = t.source,
      )
    } finally { ex.release() }
  } finally {
    tmp.delete()
  }
}

private fun sourceName(ctx: Context, src: Uri, t: Track): String =
  runCatching { ctx.contentResolver.query(src, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }
    .getOrNull() ?: listOf(t.artist, t.title).filter { it.isNotBlank() }.joinToString(" - ")

/** "Name (1).mp3", or (2), (3)… if that is taken in the library folder. */
private fun freeName(ctx: Context, base: String, ext: String): Pair<String, Int> {
  val taken = HashSet<String>()
  ctx.contentResolver.query(
    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
    "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf(folder(), "$base (%"), null,
  )?.use { while (it.moveToNext()) taken += it.getString(0).lowercase() }
  val n = generateSequence(1) { it + 1 }.first { "$base ($it).$ext".lowercase() !in taken }
  return "$base ($n).$ext" to n
}

/** Stream the tag so a large embedded picture never needs a second copy in memory. */
internal fun copyId3(input: DataInputStream, out: java.io.DataOutput) {
  val header = ByteArray(10)
  input.readFully(header)
  if (String(header, 0, 3, Charsets.US_ASCII) != "ID3") return
  var remaining = 0
  for (i in 6..9) {
    require(header[i] >= 0)
    remaining = (remaining shl 7) or header[i].toInt()
  }
  if (header[3].toInt() == 4 && header[5].toInt() and 0x10 != 0) remaining += 10
  out.write(header)
  val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
  while (remaining > 0) {
    val count = minOf(remaining, buffer.size)
    input.readFully(buffer, 0, count)
    out.write(buffer, 0, count)
    remaining -= count
  }
}

/** MP3 frames copied as they are, behind the original ID3 tag (title, cover) and a fresh Xing header,
 *  so players get the right length and can seek in VBR files. */
private fun writeMp3(ctx: Context, src: Uri, ex: MediaExtractor, startUs: Long, endUs: Long, out: File) {
  val buf = ByteBuffer.allocateDirect(1 shl 16)
  val bytes = ByteArray(1 shl 16)
  RandomAccessFile(out, "rw").use { f ->
    f.setLength(0)
    ctx.contentResolver.openInputStream(src)!!.use { copyId3(DataInputStream(it), f) }
    var xingAt = -1L
    var xing = ByteArray(0)
    var frames = 0
    var audioBytes = 0L
    while (true) {
      buf.clear()
      val n = ex.readSampleData(buf, 0)
      if (n < 4) break
      val tm = ex.sampleTime
      if (tm >= endUs) break
      if (tm >= startUs) {
        buf.get(bytes, 0, n)
        if (xingAt < 0) {
          // Xing frame: same header as the first audio frame (no CRC), same size, data after the side info.
          xing = ByteArray(n)
          bytes.copyInto(xing, 0, 0, 4)
          xing[1] = (xing[1].toInt() or 1).toByte()
          xingAt = f.filePointer
          f.write(xing)
        }
        f.write(bytes, 0, n)
        frames++
        audioBytes += n
      }
      ex.advance()
    }
    if (frames == 0) error(tr("пустой отрезок"))
    val mpeg1 = (xing[1].toInt() shr 3 and 3) == 3
    val mono = (xing[3].toInt() shr 6 and 3) == 3
    val off = if (mpeg1) (if (mono) 21 else 36) else (if (mono) 13 else 21)
    if (xing.size >= off + 16) {
      val tag = ByteBuffer.allocate(16).put("Xing".toByteArray()).putInt(3).putInt(frames).putInt((audioBytes + xing.size).toInt()).array()
      f.seek(xingAt + off)
      f.write(tag)
    }
  }
}

/** Same compressed frames into a new container. */
private fun remux(ex: MediaExtractor, fmt: MediaFormat, container: Int, startUs: Long, endUs: Long, out: File) {
  val m = MediaMuxer(out.path, container)
  try {
    val track = m.addTrack(fmt)
    m.start()
    val buf = ByteBuffer.allocateDirect(fmt.maxInput())
    val info = MediaCodec.BufferInfo()
    var any = false
    while (true) {
      val n = ex.readSampleData(buf, 0)
      if (n < 0) break
      check(n > 0)
      val tm = ex.sampleTime
      if (tm >= endUs) break
      if (tm >= startUs) {
        info.set(0, n, tm - startUs, MediaCodec.BUFFER_FLAG_KEY_FRAME)
        m.writeSampleData(track, buf, info)
        any = true
      }
      ex.advance()
    }
    if (!any) error(tr("пустой отрезок"))
    m.stop()
  } finally {
    m.release()
  }
}

private fun MediaFormat.maxInput() = if (containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceIn(1 shl 16, 16 shl 20) else 1 shl 20

/** Decode → AAC for formats Android cannot put into a new file as they are. */
private fun reencode(ex: MediaExtractor, fmt: MediaFormat, startUs: Long, endUs: Long, out: File) {
  val rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
  val ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
  val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
  var encoder: MediaCodec? = null
  var muxer: MediaMuxer? = null
  var muxTrack = -1
  val info = MediaCodec.BufferInfo()
  val encInfo = MediaCodec.BufferInfo()
  val eos = MediaCodec.BUFFER_FLAG_END_OF_STREAM
  try {
    val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also { encoder = it }
    val mux = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
    var wroteAudio = false
    dec.configure(fmt, null, null, 0)
    dec.start()
    enc.configure(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, ch).apply {
      setInteger(MediaFormat.KEY_BIT_RATE, 256_000)
      setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
      setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 16)
    }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    enc.start()
    var encDone = false
    fun drain() {
      while (true) {
        val o = enc.dequeueOutputBuffer(encInfo, 0)
        when {
          o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { muxTrack = mux.addTrack(enc.outputFormat); mux.start() }
          o < 0 -> return
          else -> {
            if (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && encInfo.size > 0 && muxTrack >= 0) {
              mux.writeSampleData(muxTrack, enc.getOutputBuffer(o)!!, encInfo)
              wroteAudio = true
            }
            enc.releaseOutputBuffer(o, false)
            if (encInfo.flags and eos != 0) { encDone = true; return }
          }
        }
      }
    }
    /** Hands PCM to the encoder in pieces that fit its buffers. */
    fun feed(pcm: ByteBuffer, ptsUs: Long, last: Boolean) {
      var done = 0L
      while (true) {
        val i = enc.dequeueInputBuffer(10_000)
        if (i < 0) { drain(); continue }
        val dst = enc.getInputBuffer(i)!!
        val n = minOf(dst.remaining(), pcm.remaining())
        val slice = pcm.duplicate().apply { limit(position() + n) }
        dst.put(slice)
        pcm.position(pcm.position() + n)
        val pts = ptsUs + done * 1_000_000 / (2L * ch * rate)
        done += n
        enc.queueInputBuffer(i, 0, n, pts, if (last && !pcm.hasRemaining()) eos else 0)
        drain()
        if (!pcm.hasRemaining()) break
      }
    }
    var inDone = false
    var decDone = false
    while (!decDone) {
      if (!inDone) {
        val i = dec.dequeueInputBuffer(10_000)
        if (i >= 0) {
          val n = ex.readSampleData(dec.getInputBuffer(i)!!, 0)
          val tm = ex.sampleTime
          if (n < 0 || tm >= endUs) { dec.queueInputBuffer(i, 0, 0, 0, eos); inDone = true }
          else { dec.queueInputBuffer(i, 0, n, tm, 0); ex.advance() }
        }
      }
      val o = dec.dequeueOutputBuffer(info, 10_000)
      if (o >= 0) {
        val last = info.flags and eos != 0
        val pcm = dec.getOutputBuffer(o)!!.apply { position(info.offset); limit(info.offset + info.size) }
        val keep = info.presentationTimeUs >= startUs && info.presentationTimeUs < endUs
        if (keep || last) feed(if (keep) pcm else ByteBuffer.allocate(0), (info.presentationTimeUs - startUs).coerceAtLeast(0), last)
        dec.releaseOutputBuffer(o, false)
        decDone = last
      }
    }
    while (!encDone) { drain(); if (!encDone) Thread.sleep(5) }
    if (!wroteAudio) error(tr("пустой отрезок"))
    mux.stop()
  } finally {
    runCatching { dec.release() }
    runCatching { encoder?.release() }
    runCatching { muxer?.release() }
  }
}
