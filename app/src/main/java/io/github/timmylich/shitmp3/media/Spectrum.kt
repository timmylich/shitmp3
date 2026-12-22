package io.github.timmylich.shitmp3.media

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/** Spectrum for the visualizer, taken from the player's own audio (the system Visualizer would need microphone permission).
 *  Audio passes through untouched; the analysis runs only while [active]. */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class SpectrumTap : BaseAudioProcessor() {
  @Volatile var active = false

  /** Band levels 0..1, low to high; the UI reads them every frame. */
  private val bands = FloatArray(BANDS)
  private val levels = FloatArray(BANDS)
  fun readBands(out: FloatArray) = synchronized(bands) { bands.copyInto(out) }

  private var channels = 2
  private var rate = 44100
  private val re = DoubleArray(N)
  private val im = DoubleArray(N)
  private val window = DoubleArray(N) { 0.5 - 0.5 * cos(2 * PI * it / (N - 1)) }
  private var fill = 0

  override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
    if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount <= 0 || inputAudioFormat.sampleRate <= 0) throw UnhandledAudioFormatException(inputAudioFormat)
    return inputAudioFormat
  }

  override fun queueInput(inputBuffer: ByteBuffer) {
    val size = inputBuffer.remaining()
    if (size == 0) return
    if (active) {
      val b = inputBuffer.duplicate().order(inputBuffer.order())
      while (b.remaining() >= 2 * channels) {
        var sum = 0
        for (c in 0 until channels) sum += b.short
        re[fill++] = sum / (channels * 32768.0)
        if (fill == N) { analyse(); fill = 0 }
      }
    }
    replaceOutputBuffer(size).put(inputBuffer).flip()
  }

  private fun analyse() {
    for (i in 0 until N) { re[i] *= window[i]; im[i] = 0.0 }
    fft(re, im)
    for (k in 0 until BANDS) {
      // Log-spaced bands from 40 Hz to 16 kHz.
      val lo = (40.0 * (400.0).pow(k.toDouble() / BANDS) * N / rate).toInt().coerceIn(1, N / 2 - 1)
      val hi = (40.0 * (400.0).pow((k + 1).toDouble() / BANDS) * N / rate).toInt().coerceIn(lo + 1, N / 2)
      var m = 0.0
      for (i in lo until hi) m = maxOf(m, hypot(re[i], im[i]))
      val db = 20 * log10(m / (N / 4) + 1e-9)
      levels[k] = ((db + 60) / 60).toFloat().coerceIn(0f, 1f)
    }
    synchronized(bands) { levels.copyInto(bands) }
  }

  override fun onFlush(streamMetadata: StreamMetadata) {
    synchronized(bands) { bands.fill(0f) }
    fill = 0
    if (inputAudioFormat.sampleRate <= 0) return
    channels = inputAudioFormat.channelCount
    rate = inputAudioFormat.sampleRate
  }

  companion object {
    const val BANDS = 28
    private const val N = 1024

    /** In-place radix-2 FFT; [re] and [im] have a power-of-two size. */
    fun fft(re: DoubleArray, im: DoubleArray) {
      val n = re.size
      var j = 0
      for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
        j = j xor bit
        if (i < j) { re[i] = re[j].also { re[j] = re[i] }; im[i] = im[j].also { im[j] = im[i] } }
      }
      var len = 2
      while (len <= n) {
        val ang = -2 * PI / len
        for (i in 0 until n step len) for (k in 0 until len / 2) {
          val wr = cos(ang * k); val wi = sin(ang * k)
          val a = i + k; val b = a + len / 2
          val xr = re[b] * wr - im[b] * wi
          val xi = re[b] * wi + im[b] * wr
          re[b] = re[a] - xr; im[b] = im[a] - xi
          re[a] += xr; im[a] += xi
        }
        len = len shl 1
      }
    }
  }
}
