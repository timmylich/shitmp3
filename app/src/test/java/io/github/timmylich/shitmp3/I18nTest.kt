package io.github.timmylich.shitmp3

import org.junit.Assert.assertEquals
import org.junit.Test

class I18nTest {
  private val token = Regex("""\{\d}|%[-+ 0#]*[\d.]*[a-zA-Z%]""")

  @Test fun translationsKeepPlaceholders() {
    for ((ru, langs) in T) {
      val want = token.findAll(ru).map { it.value }.sorted().toList()
      langs.forEachIndexed { i, s -> assertEquals("$ru [$i]", want, token.findAll(s).map { it.value }.sorted().toList()) }
    }
  }

  @Test fun fillsArgsAndTransliterates() {
    I18n.lang = "en"
    assertEquals("Tracks: 5", tr("Треков: {0}", 5))
    I18n.lang = "sr-Latn"
    assertEquals("Pesama: 5", tr("Треков: {0}", 5))
    I18n.lang = "ru"
    assertEquals("Треков: 5", tr("Треков: {0}", 5))
  }
}
