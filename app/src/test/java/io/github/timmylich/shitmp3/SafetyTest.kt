package io.github.timmylich.shitmp3

import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.Track
import io.github.timmylich.shitmp3.data.mergeImport
import io.github.timmylich.shitmp3.lib.M3u
import io.github.timmylich.shitmp3.lib.Waves
import io.github.timmylich.shitmp3.lib.Online
import io.github.timmylich.shitmp3.lib.copyId3
import io.github.timmylich.shitmp3.lib.isUrl
import io.github.timmylich.shitmp3.lib.readLimited
import io.github.timmylich.shitmp3.media.page
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File

class SafetyTest {
  private fun backup(text: String) = Store.decodeLibrary(text, File("files"))

  @Test fun rejectsUnrelatedJsonAndDuplicateIds() {
    val track = """{"id":"a","title":"Song","uri":"content://media/external/audio/media/1"}"""
    for (text in listOf("""{"other":1}""", """{"tracks":[$track,$track]}""", """{"settings":{"gradientCustom":[]}}""")) {
      assertThrows(IllegalArgumentException::class.java) { backup(text) }
    }
  }

  @Test fun restoreKeepsMetadataButCannotGrantFileDeletion() {
    val data = backup("""{"tracks":[{"title":"Song","uri":"content://other/document/1","copied":true,"cover":"files/library.json","plays":7}]}""")
    val track = data.tracks.single()
    assertFalse(track.copied)
    assertNull(track.cover)
    assertEquals(7, track.plays)
  }

  @Test fun olderMediaStoreCopiesAndUnknownFieldsSurvive() {
    val data = backup("""{"tracks":[{"title":"Song","uri":"content://media/external_primary/audio/media/1","copied":true}],"future":1}""")
    assertTrue(data.tracks.single().copied)
    assertEquals("Music/", data.settings.folder)
  }

  @Test fun browserPagesCannotOverflow() {
    val items = listOf(1, 2, 3)
    assertEquals(items, items.page(0, Int.MAX_VALUE))
    assertEquals(listOf(3), items.page(1, 2))
    assertTrue(items.page(Int.MAX_VALUE, Int.MAX_VALUE).isEmpty())
    assertTrue(items.page(-1, 2).isEmpty())
    assertTrue(items.page(0, -1).isEmpty())
  }

  @Test fun remoteInputsAreWebLinks() {
    assertTrue(isUrl("https://example.org/watch?v=42"))
    for (input in listOf("--version", "file:///music", "https:///path", "https://user@example.org", "ytsearch1:test")) {
      assertFalse(isUrl(input))
    }
    assertFalse(Online.isSpotifyUrl("https://example.org/open.spotify.com/track"))
    assertTrue(Online.isSpotifyUrl("spotify:track:123"))
  }

  @Test fun responseLimitIsInclusive() {
    assertEquals("abc", "abc".reader().readLimited(3))
    assertThrows(IllegalArgumentException::class.java) { "abcd".reader().readLimited(3) }
  }

  @Test fun tagCopyStopsAtFirstAudioFrame() {
    val tag = byteArrayOf(73, 68, 51, 4, 0, 0, 0, 0, 1, 1) + ByteArray(129) { 7 }
    val source = DataInputStream((tag + byteArrayOf(42)).inputStream())
    val out = ByteArrayOutputStream()
    copyId3(source, DataOutputStream(out))
    assertArrayEquals(tag, out.toByteArray())
    assertEquals(42, source.read())
  }

  @Test fun oversizedTruncatedTagFailsWithoutAllocatingItsDeclaredSize() {
    val header = byteArrayOf(73, 68, 51, 4, 0, 0, 127, 127, 127, 127)
    assertThrows(EOFException::class.java) {
      copyId3(DataInputStream(header.inputStream()), DataOutputStream(ByteArrayOutputStream()))
    }
  }

  @Test fun importUsesTheIdAlreadyReferencedByPlaylists() {
    val scan = Track(id = "scan", title = "file", uri = "content://media/external/audio/media/1", scanned = true, plays = 2)
    val copy = Track(id = "new", title = "edited", uri = scan.uri, copied = true)
    assertEquals(copy.copy(id = "scan", plays = 2), copy.mergeImport(scan))
    assertEquals(copy, scan.mergeImport(copy))
    assertEquals(copy, copy.mergeImport(null))
  }

  @Test fun rejectsInvalidClipAndFolder() {
    for (json in listOf(
      """{"settings":{"folder":"Other/"}}""",
      """{"settings":{"folder":"Music/../Download/"}}""",
      """{"playlists":[{"id":"bad|id","name":"list"}]}""",
      """{"tracks":[{"uri":"content://music/1","title":"t","clipStartMs":20,"clipEndMs":10}]}""",
    )) assertThrows(IllegalArgumentException::class.java) { backup(json) }
  }

  @Test fun playlistMetadataCannotInsertAnotherEntry() {
    val label = M3u.singleLine("Title\r\nextra.mp3")
    val lines = M3u.entries("\uFEFF#EXTM3U\n#EXTINF:1,$label\nsong.mp3\nsong.mp3\n".reader())
    assertEquals(listOf("song.mp3", "song.mp3"), lines)
  }

  @Test fun loudnessIncludesRightChannelAndSkipsInvalidPcm() {
    val sq = DoubleArray(1)
    val count = IntArray(1)
    val stereo = java.nio.ByteBuffer.allocate(4).putShort(0).putShort(16384)
    stereo.flip()
    Waves.accumulate(stereo, false, 2, 0, sq, count)
    val invalid = java.nio.ByteBuffer.allocate(4).putFloat(Float.NaN)
    invalid.flip()
    Waves.accumulate(invalid, true, 1, 0, sq, count)
    assertEquals(2, count[0])
    assertEquals(0.25, sq[0], 0.0)
  }
}
