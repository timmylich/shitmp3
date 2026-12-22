package io.github.timmylich.shitmp3.media

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/** Freeverb-style reverb inside the player's audio pipeline (system reverb effects are often refused for CPU limits).
 *  [amount] 0..1 can change while playing; 0 passes audio through untouched. */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class ReverbProcessor : BaseAudioProcessor() {
  @Volatile var amount = 0f

  private class Comb(size: Int) {
    val buf = FloatArray(size)
    var i = 0
    var store = 0f
    fun process(x: Float, feedback: Float, damp: Float): Float {
      val out = buf[i]
      store = out * (1 - damp) + store * damp
      buf[i] = x + store * feedback
      if (++i == buf.size) i = 0
      return out
    }
    fun clear() { buf.fill(0f); store = 0f }
  }

  private class AllPass(size: Int) {
    val buf = FloatArray(size)
    var i = 0
    fun process(x: Float): Float {
      val b = buf[i]
      buf[i] = x + b * 0.5f
      if (++i == buf.size) i = 0
      return b - x
    }
    fun clear() = buf.fill(0f)
  }

  private var channels = 2
  private var combs: List<List<Comb>> = emptyList()
  private var allPasses: List<List<AllPass>> = emptyList()

  override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
    if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount <= 0 || inputAudioFormat.sampleRate <= 0) throw UnhandledAudioFormatException(inputAudioFormat)
    return inputAudioFormat
  }

  override fun queueInput(inputBuffer: ByteBuffer) {
    val size = inputBuffer.remaining()
    if (size == 0) return
    val out = replaceOutputBuffer(size)
    val a = amount.coerceIn(0f, 1f)
    if (a <= 0.001f) {
      clearTail()
      out.put(inputBuffer)
      out.flip()
      return
    }
    wetTail = true
    val wet = 0.15f + 0.5f * a
    val feedback = 0.74f + 0.16f * a
    val damp = 0.25f
    while (inputBuffer.remaining() >= 2 * channels) {
      for (c in 0 until channels) {
        val s = inputBuffer.short / 32768f
        val y = if (c < 2) {
          var acc = 0f
          val x = s * 0.015f
          for (comb in combs[c]) acc += comb.process(x, feedback, damp)
          for (ap in allPasses[c]) acc = ap.process(acc)
          s * (1f - wet * 0.35f) + acc * 3f * wet
        } else s
        out.putShort((y.coerceIn(-1f, 0.99997f) * 32768f).toInt().toShort())
      }
    }
    inputBuffer.position(inputBuffer.limit())
    out.flip()
  }

  override fun onFlush(streamMetadata: StreamMetadata) {
    if (inputAudioFormat.sampleRate <= 0) return
    if (rate == inputAudioFormat.sampleRate && channels == inputAudioFormat.channelCount) {
      clearTail()
      return
    }
    rate = inputAudioFormat.sampleRate
    channels = inputAudioFormat.channelCount
    val k = inputAudioFormat.sampleRate / 44100f
    // Classic Freeverb tunings; the right channel is offset a little for width.
    combs = List(minOf(channels, 2)) { c -> listOf(1116, 1188, 1277, 1356, 1422, 1491).map { Comb(((it + 23 * c) * k).toInt().coerceAtLeast(1)) } }
    allPasses = List(minOf(channels, 2)) { c -> listOf(556, 441, 341).map { AllPass(((it + 23 * c) * k).toInt().coerceAtLeast(1)) } }
  }

  private var rate = 0
  private var wetTail = false

  private fun clearTail() {
    if (!wetTail) return
    combs.forEach { bank -> bank.forEach { it.clear() } }
    allPasses.forEach { bank -> bank.forEach { it.clear() } }
    wetTail = false
  }
}
