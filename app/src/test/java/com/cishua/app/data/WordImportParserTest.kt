package com.wordpick.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WordImportParserTest {
    @Test
    fun parsesTabCommaAndWhitespaceSeparatedBilingualRows() {
        val result = WordImportParser.parse(
            "apple\t苹果\nbook,书\nwater 水\n橙子 orange"
        )

        assertEquals(
            listOf("apple" to "苹果", "book" to "书", "water" to "水", "orange" to "橙子"),
            result.entries.map { it.word to it.translation }
        )
        assertEquals(emptyList<String>(), result.lookupWords)
    }

    @Test
    fun returnsSingleEnglishWordsForCallerLookupAndDeduplicatesCaseInsensitively() {
        val result = WordImportParser.parse("Apple\napple\nbanana,香蕉\ncherry")

        assertEquals(listOf("banana" to "香蕉"), result.entries.map { it.word to it.translation })
        assertEquals(listOf("Apple", "cherry"), result.lookupWords)
    }

    @Test
    fun preservesCommasInsideQuotedCsvTranslation() {
        val result = WordImportParser.parse("apple,\"苹果，水果\"\nbook,\"书,本子\"")

        assertEquals(listOf("苹果，水果", "书,本子"), result.entries.map { it.translation })
    }
}
