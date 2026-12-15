package com.wordpick.app.data

/** Pure parser for pasted text and TXT/CSV rows containing English and Chinese. */
object WordImportParser {
    private val englishWord = Regex("^[A-Za-z]+(?:['’-][A-Za-z]+)*$")
    private val englishPrefix = Regex("[A-Za-z][A-Za-z'’\\-]*(?:\\s+[A-Za-z][A-Za-z'’\\-]*)*")
    private val han = Regex("\\p{IsHan}")

    /**
     * Parses tab-separated, comma-separated/CSV, or whitespace-separated bilingual rows.
     * English-only single-word lines are returned in [WordImportResult.lookupWords] for the
     * caller to resolve against its bundled dictionary.
     */
    fun parse(text: String): WordImportResult {
        val entries = ArrayList<ImportedWord>()
        val lookups = LinkedHashMap<String, String>()
        val seenEntries = HashSet<String>()

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim().removePrefix("﻿")
            if (line.isEmpty()) return@forEach
            val fields = when {
                '\t' in line -> line.split('\t').map(String::trim)
                ',' in line -> splitCsvLine(line).map(String::trim)
                else -> emptyList()
            }

            if (fields.isNotEmpty()) {
                addDelimitedRow(fields, entries, lookups, seenEntries)
            } else {
                addWhitespaceRow(line, entries, lookups, seenEntries)
            }
        }

        return WordImportResult(entries, lookups.values.toList())
    }

    private fun addDelimitedRow(
        fields: List<String>,
        entries: MutableList<ImportedWord>,
        lookups: LinkedHashMap<String, String>,
        seenEntries: MutableSet<String>
    ) {
        val nonEmpty = fields.filter(String::isNotBlank)
        if (nonEmpty.isEmpty()) return
        if (nonEmpty.size == 1) {
            addWhitespaceRow(nonEmpty.single(), entries, lookups, seenEntries)
            return
        }
        val englishIndex = nonEmpty.indexOfFirst { containsLatin(it) }
        val chineseIndex = nonEmpty.indices.firstOrNull { it != englishIndex && han.containsMatchIn(nonEmpty[it]) }
        if (englishIndex >= 0 && chineseIndex != null) {
            addEntry(nonEmpty[englishIndex], nonEmpty[chineseIndex], entries, seenEntries)
            return
        }
        nonEmpty.forEach { addLookupTokens(it, lookups) }
    }

    private fun addWhitespaceRow(
        line: String,
        entries: MutableList<ImportedWord>,
        lookups: LinkedHashMap<String, String>,
        seenEntries: MutableSet<String>
    ) {
        if (!containsLatin(line)) return
        val match = englishPrefix.find(line)
        val prefix = match?.value?.trim().orEmpty()
        val suffix = if (match == null) "" else line.substring(match.range.last + 1).trim().trim(',', '\t')
        if (prefix.isNotEmpty() && han.containsMatchIn(suffix)) {
            addEntry(prefix, suffix, entries, seenEntries)
        } else if (match != null && match.range.first > 0) {
            val translation = line.substring(0, match.range.first).trim()
            if (han.containsMatchIn(translation)) {
                addEntry(prefix, translation, entries, seenEntries)
            } else {
                addLookupTokens(line, lookups)
            }
        } else {
            addLookupTokens(line, lookups)
        }
    }

    private fun addEntry(
        rawWord: String,
        rawTranslation: String,
        entries: MutableList<ImportedWord>,
        seenEntries: MutableSet<String>
    ) {
        val word = rawWord.trim().trim('"', '\'')
        val translation = rawTranslation.trim().trim('"', '\'')
        if (word.isEmpty() || translation.isEmpty() || !containsLatin(word)) return
        val key = word.lowercase()
        if (seenEntries.add(key)) entries += ImportedWord(word = word, translation = translation)
    }

    private fun addLookupTokens(text: String, lookups: LinkedHashMap<String, String>) {
        Regex("[A-Za-z]+(?:['’-][A-Za-z]+)*").findAll(text).forEach { match ->
            val word = match.value
            if (englishWord.matches(word) && !lookups.containsKey(word.lowercase())) {
                lookups[word.lowercase()] = word
            }
        }
    }

    private fun containsLatin(value: String): Boolean = value.any { it in 'A'..'Z' || it in 'a'..'z' }

    /** Handles commas inside quoted CSV fields and escaped double quotes. */
    private fun splitCsvLine(line: String): List<String> {
        val fields = ArrayList<String>()
        val current = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                char == '"' && quoted && index + 1 < line.length && line[index + 1] == '"' -> {
                    current.append('"')
                    index++
                }
                char == '"' -> quoted = !quoted
                char == ',' && !quoted -> {
                    fields += current.toString()
                    current.setLength(0)
                }
                else -> current.append(char)
            }
            index++
        }
        fields += current.toString()
        return fields
    }
}
