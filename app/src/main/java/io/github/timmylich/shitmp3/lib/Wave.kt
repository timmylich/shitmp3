/** Loudness outline of a track (where it is loud — chorus, drops — and where it is quiet), for the scrubber and the trim editor. */
package io.github.timmylich.shitmp3.lib

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import io.github.timmylich.shitmp3.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.sqrt

object Waves {
  const val BARS = 120
  /** Outline 0..1 per bar, and the loudness of the whole track (RMS, dBFS) for volume levelling. */
  class Wave(val levels: FloatArray, val db: Float)
  private val mem = HashMap<String, Wave>()
  // One decode at a time: they are CPU-heavy and the user only looks at one track.
  private val lock = Mutex()

  /** 0..1 per bar over the whole file; decoded once, then kept in memory and on disk. */
  suspend fun load(ctx: Context, t: Track): FloatArray? = wave(ctx, t)?.levels

  suspend fun wave(ctx: Context, t: Track): Wave? = withContext(Dispatchers.IO) {
    mem[t.uri]?.let { return@withContext it }
    lock.withLock {
      mem[t.uri]?.let { return@withLock it }
      // File: BARS bytes of outline, then the loudness as a float. Older files without it are decoded again.
      val file = File(File(ctx.cacheDir, "waves").apply { mkdirs() }, "${t.uri.hashCode().toUInt()}.bin")
      val cached = runCatching {
        file.readBytes().takeIf { it.size == BARS + 4 }?.let { b ->
          Wave(FloatArray(BARS) { (b[it].toInt() and 0xFF) / 255f }, java.nio.ByteBuffer.wrap(b, BARS, 4).float)
        }
      }.getOrNull()
      val w = cached ?: decode(ctx, Uri.parse(t.uri))?.also { w ->
        runCatching { file.writeBytes(ByteArray(BARS) { (w.levels[it] * 255).toInt().toByte() } + java.nio.ByteBuffer.allocate(4).putFloat(w.db).array()) }
      }
      w?.also { mem[t.uri] = it }
    }
  }

  /** RMS per time slice of the decoded PCM, normalised to the loudest slice. */
  private fun decode(ctx: Context, uri: Uri): Wave? {
    val ex = MediaExtractor()
    var codec: MediaCodec? = null
    try {
      ex.setDataSource(ctx, uri, null)
      val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
      ex.selectTrack(track)
      val fmt = ex.getTrackFormat(track)
      val durUs = fmt.getLong(MediaFormat.KEY_DURATION).takeIf { it > 0 } ?: return null
      val c = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
      codec = c
      c.configure(fmt, null, null, 0)
      c.start()
      val sq = DoubleArray(BARS)
      val n = IntArray(BARS)
      val info = MediaCodec.BufferInfo()
      var inputDone = false
      var float = false
      while (true) {
        if (!inputDone) {
          val i = c.dequeueInputBuffer(5_000)
          if (i >= 0) {
            val size = ex.readSampleData(c.getInputBuffer(i)!!, 0)
            if (size < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
            else { c.queueInputBuffer(i, 0, size, ex.sampleTime, 0); ex.advance() }
          }
        }
        val o = c.dequeueOutputBuffer(info, 5_000)
        if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          float = c.outputFormat.let { it.containsKey(MediaFormat.KEY_PCM_ENCODING) && it.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT }
        } else if (o >= 0) {
          val buf = c.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
          val bar = ((info.presentationTimeUs * BARS) / durUs).toInt().coerceIn(0, BARS - 1)
          // Every 16th sample is plenty for a loudness outline and keeps this fast.
          if (float) {
            val fb = buf.asFloatBuffer()
            var k = 0
            while (k < fb.limit()) { val v = fb.get(k).toDouble(); sq[bar] += v * v; n[bar]++; k += 16 }
          } else {
            val sb = buf.asShortBuffer()
            var k = 0
            while (k < sb.limit()) { val v = sb.get(k) / 32768.0; sq[bar] += v * v; n[bar]++; k += 16 }
          }
          c.releaseOutputBuffer(o, false)
          if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
      }
      val rms = FloatArray(BARS) { if (n[it] > 0) sqrt(sq[it] / n[it]).toFloat() else 0f }
      val max = rms.maxOrNull()?.takeIf { it > 0f } ?: return null
      val all = sq.sum() / n.sum().coerceAtLeast(1)
      val db = (10 * kotlin.math.log10(all.coerceAtLeast(1e-9))).toFloat()
      return Wave(FloatArray(BARS) { (rms[it] / max).coerceIn(0f, 1f) }, db)
    } catch (e: Exception) {
      Log.w("Waves", "no outline for $uri", e)
      return null
    } finally {
      runCatching { codec?.stop() }
      runCatching { codec?.release() }
      ex.release()
    }
  }
}
