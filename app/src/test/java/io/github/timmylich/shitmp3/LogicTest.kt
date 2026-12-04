package io.github.timmylich.shitmp3

import io.github.timmylich.shitmp3.data.Settings
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.data.pendingMilestone
import io.github.timmylich.shitmp3.data.sorted
import io.github.timmylich.shitmp3.lib.LrcLine
import io.github.timmylich.shitmp3.lib.lrcStamp
import io.github.timmylich.shitmp3.lib.parseLrc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogicTest {
  @Test fun lrc() {
    val text = "[ar:Someone]\n[00:12.5]First\n[01:02.34][01:30.000] Chorus | Припев\nplain line\n[00:00]"
    assertEquals(
      listOf(LrcLine(0, ""), LrcLine(12_500, "First"), LrcLine(62_340, "Chorus", "Припев"), LrcLine(90_000, "Chorus", "Припев")),
      parseLrc(text),
    )
    assertEquals(emptyList<LrcLine>(), parseLrc("just words [00:10] inside"))
    assertEquals("[01:02.34]", lrcStamp(62_345))
  }

  @Test fun milestones() {
    assertNull(pendingMilestone(2, emptyList()))
    assertEquals(3, pendingMilestone(3, emptyList()))
    assertEquals(7, pendingMilestone(9, listOf(3)))
    assertNull(pendingMilestone(9, listOf(3, 7)))
    assertEquals(30, pendingMilestone(59, listOf(3, 7, 14)))
    assertEquals(90, pendingMilestone(95, listOf(60)))
  }

  @Test fun sorting() {
    val a = Track(uri = "a", title = "b", artist = "Z", addedAt = 1, plays = 5)
    val b = Track(uri = "b", title = "A", artist = "y", addedAt = 2, plays = 1)
    assertEquals(listOf(b, a), listOf(a, b).sorted(Settings(sort = "title", sortDesc = false)))
    assertEquals(listOf(b, a), listOf(a, b).sorted(Settings(sort = "artist", sortDesc = false)))
    assertEquals(listOf(b, a), listOf(a, b).sorted(Settings(sort = "added", sortDesc = true)))
    assertEquals(listOf(a, b), listOf(a, b).sorted(Settings(sort = "plays", sortDesc = true)))
  }
}
