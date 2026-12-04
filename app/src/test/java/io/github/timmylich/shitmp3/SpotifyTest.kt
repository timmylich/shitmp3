package io.github.timmylich.shitmp3

import io.github.timmylich.shitmp3.lib.Online
import org.junit.Assert.assertEquals
import org.junit.Test

class SpotifyTest {
  private fun page(entity: String) = """<html><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":$entity}}}}}</script></html>"""

  @Test fun playlist() {
    val l = Online.parseSpotify(page("""{"type":"playlist","name":"Top","trackList":[{"title":"Babydoll","subtitle":"Jamie Miller"},{"title":"BbY WOW","subtitle":"KAROL G, Judeline"}]}"""))
    assertEquals("Top", l.name)
    assertEquals(listOf("Jamie Miller" to "Babydoll", "KAROL G, Judeline" to "BbY WOW"), l.tracks)
  }

  @Test fun track() {
    val l = Online.parseSpotify(page("""{"type":"track","name":"Never Gonna Give You Up","artists":[{"name":"Rick Astley"}]}"""))
    assertEquals(listOf("Rick Astley" to "Never Gonna Give You Up"), l.tracks)
  }
}
