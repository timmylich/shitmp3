package io.github.timmylich.shitmp3

import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.lib.LrcLib
import io.github.timmylich.shitmp3.media.SpectrumTap
import io.github.timmylich.shitmp3.ui.groupsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

class FeaturesTest {
  @Test fun fftFindsTheTone() {
    val n = 1024
    val re = DoubleArray(n) { sin(2 * PI * 50 * it / n) }
    val im = DoubleArray(n)
    SpectrumTap.fft(re, im)
    val peak = (1 until n / 2).maxBy { hypot(re[it], im[it]) }
    assertEquals(50, peak)
  }

  @Test fun lyricsNamesDropVideoNoise() {
    assertEquals("Artist" to "Song", LrcLib.names(Track(uri = "", title = "Artist - Song (Official Video)")))
    assertEquals("A" to "Song", LrcLib.names(Track(uri = "", title = "Song [HD]", artist = "A")))
  }

  @Test fun artistsSplit() {
    val t = Track(uri = "u", title = "x", artist = "KAROL G, Judeline feat. rusowsky")
    val names = groupsOf(listOf(t), "artists").map { it.first }
    assertEquals(listOf("Judeline", "KAROL G", "rusowsky"), names)
    assertTrue(groupsOf(listOf(t), "albums").isEmpty())
  }
}
