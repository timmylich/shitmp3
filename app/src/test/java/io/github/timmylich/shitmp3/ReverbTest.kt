package io.github.timmylich.shitmp3

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import io.github.timmylich.shitmp3.media.ReverbProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ReverbTest {
  private fun run(amount: Float, samples: ShortArray): ShortArray {
    val r = ReverbProcessor().apply { this.amount = amount }
    r.configure(AudioProcessor.AudioFormat(44100, 1, C.ENCODING_PCM_16BIT))
    r.flush(AudioProcessor.StreamMetadata.DEFAULT)
    val inBuf = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
    samples.forEach { inBuf.putShort(it) }
    inBuf.flip()
    r.queueInput(inBuf)
    val out = r.output
    return ShortArray(out.remaining() / 2) { out.short }
  }

  @Test fun pendingStereoFormatDoesNotDropLastMonoSample() {
    val r = ReverbProcessor().apply { amount = 1f }
    r.configure(AudioProcessor.AudioFormat(44100, 1, C.ENCODING_PCM_16BIT))
    r.flush(AudioProcessor.StreamMetadata.DEFAULT)
    r.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
    r.queueInput(ByteBuffer.allocateDirect(2).order(ByteOrder.nativeOrder()).apply { putShort(500); flip() })
    assertEquals(2, r.output.remaining())
  }

  @Test fun offIsPassThrough() {
    val s = ShortArray(500) { (it * 37 % 2000 - 1000).toShort() }
    assertEquals(s.toList(), run(0f, s).toList())
  }

  @Test fun impulseLeavesATail() {
    val s = ShortArray(8000).also { it[0] = 20000 }
    val out = run(1f, s)
    assertEquals(s.size, out.size)
    // Silence after the click becomes an echo tail.
    assertTrue(out.drop(2000).any { it.toInt() != 0 })
  }
}
