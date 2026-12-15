package com.wordpick.app.engine

import kotlin.math.abs
import kotlin.random.Random

/** The only learning stage is multiple-choice quiz. */
const val STAGE_QUIZ = 1

/** Learning state for one word. [shouldReinsert] is an answer outcome for ViewModel queue handling. */
data class WordState(
    val stage: Int = STAGE_QUIZ,
    val weight: Int = 10,
    val correct: Int = 0,
    val wrong: Int = 0,
    val mastered: Boolean = false,
    val level: Int = 0,
    val dueAt: Long = 0L,
    val seen: Int = 0,
    val firstDay: String = "",
    val lastAt: Long = 0L,
    val streak: Int = 0,
    val wrongBook: Boolean = false,
    val shouldReinsert: Boolean = false
)

data class QuizOptions(val options: List<String>, val correctIndex: Int)
data class QuizChoice(val word: String, val translation: String, val score: Double)

object WordEngine {
    const val DEFAULT_MASTERY_STREAK = 2
    const val DEFAULT_WEIGHT = 10
    const val WEIGHT_MIN = 2
    const val WEIGHT_MAX = 100

    private const val HOUR = 60L * 60_000L
    private val intervalHours = longArrayOf(1, 6, 24, 72, 168, 360, 720)
    private val commonPrefixes = listOf("anti", "auto", "dis", "inter", "mis", "over", "pre", "re", "sub", "un")
    private val commonSuffixes = listOf("able", "al", "ed", "er", "est", "ful", "ing", "ion", "ive", "less", "ly", "ment", "ness", "ous", "s", "tion")
    private val posPattern = Regex("(?i)\\b(n|v|adj|adv|prep|pron|conj|vt|vi)\\.\\s*")
    private val hanRunPattern = Regex("[\\p{IsHan}]{2,}")

    /** Seven spaced-repetition intervals: 1h, 6h, 1d, 3d, 7d, 15d, and 30d. */
    fun intervalMs(level: Int, quickMode: Boolean = false): Long =
        intervalHours[level.coerceIn(0, intervalHours.lastIndex)] * HOUR

    /** Apply one quiz result. Correct answers advance the interval curve after the threshold. */
    fun onQuizAnswer(
        state: WordState,
        now: Long,
        isCorrect: Boolean,
        masteryStreak: Int = DEFAULT_MASTERY_STREAK,
        wrongBookRemovalCorrect: Int = masteryStreak
    ): WordState {
        val required = masteryStreak.coerceAtLeast(1)
        if (!isCorrect) {
            return state.copy(
                stage = STAGE_QUIZ,
                correct = 0,
                streak = 0,
                wrong = state.wrong + 1,
                wrongBook = true,
                mastered = false,
                level = 0,
                weight = (state.weight + 22).coerceAtMost(WEIGHT_MAX),
                dueAt = now + intervalMs(0),
                lastAt = now,
                shouldReinsert = true
            )
        }

        val nextStreak = state.streak + 1
        val mastered = nextStreak >= required
        val nextLevel = if (mastered) {
            if (state.mastered) (state.level + 1).coerceAtMost(intervalHours.lastIndex) else 0
        } else {
            0
        }
        val clearWrongBook = state.wrongBook && nextStreak >= wrongBookRemovalCorrect.coerceAtLeast(1)
        return state.copy(
            stage = STAGE_QUIZ,
            correct = nextStreak,
            streak = nextStreak,
            mastered = mastered,
            wrongBook = state.wrongBook && !clearWrongBook,
            level = nextLevel,
            weight = (state.weight - 6).coerceAtLeast(WEIGHT_MIN),
            dueAt = now + intervalMs(if (mastered) nextLevel else 0),
            lastAt = now,
            shouldReinsert = false
        )
    }

    /** Build choices from word/meaning pairs, excluding ambiguous meanings and related stems. */
    fun buildQuizOptions(
        targetWord: String,
        correct: String,
        pool: List<QuizChoice>,
        rng: Random,
        optionCount: Int = 4
    ): QuizOptions {
        val correctText = shortMeaning(correct)
        val candidates = pool.asSequence()
            .filter { it.word.isNotBlank() && it.translation.isNotBlank() }
            .filterNot { it.word.trim().equals(targetWord.trim(), ignoreCase = true) }
            .filter { shortMeaning(it.translation) != correctText }
            .filterNot { isStemRelated(targetWord, it.word) }
            .filterNot { hasAmbiguousChineseCore(correct, it.translation) }
            .sortedWith(
                compareByDescending<QuizChoice> { abs(it.word.length - targetWord.length) <= 2 }
                    .thenByDescending { similarity(targetWord, it.word) + it.score }
                    .thenBy { shortMeaning(it.translation) }
            )
            .distinctBy { shortMeaning(it.translation) }
            .take((optionCount - 1).coerceAtLeast(0))
            .map { shortMeaning(it.translation) }
            .toList()
        return shuffledOptions(correctText, candidates, rng, optionCount)
    }

    fun shortMeaning(translation: String): String {
        val clean = translation.replace('　', ' ').trim()
        val parts = clean.split('；', ';', '\n').map(String::trim).filter(String::isNotEmpty)
        val meaning = parts.take(2).joinToString("；").ifEmpty { clean }
        return if (meaning.length <= 40) meaning else meaning.take(39) + "…"
    }

    private fun shuffledOptions(correct: String, distractors: List<String>, rng: Random, optionCount: Int): QuizOptions {
        val answers = (distractors.distinct().take((optionCount - 1).coerceAtLeast(0)) + correct).shuffled(rng)
        return QuizOptions(answers, answers.indexOf(correct))
    }

    private fun hasAmbiguousChineseCore(targetMeaning: String, candidateMeaning: String): Boolean {
        val targetCores = chineseCores(targetMeaning)
        val candidateCores = chineseCores(candidateMeaning)
        return targetCores.any { target ->
            candidateCores.any { candidate ->
                minOf(target.length, candidate.length) >= 2 &&
                    (target.contains(candidate) || candidate.contains(target))
            }
        }
    }

    private fun chineseCores(text: String): List<String> =
        hanRunPattern.findAll(posPattern.replace(text, ""))
            .map { it.value }
            .toList()

    private fun isStemRelated(a: String, b: String): Boolean {
        val x = a.trim().lowercase().filter(Char::isLetter)
        val y = b.trim().lowercase().filter(Char::isLetter)
        if (x == y) return true
        if (x.length >= 3 && y.length >= 3 && (x.startsWith(y) || y.startsWith(x) || x.endsWith(y) || y.endsWith(x))) return true
        for (prefix in commonPrefixes) {
            if ((x.startsWith(prefix) && x.removePrefix(prefix) == y) ||
                (y.startsWith(prefix) && y.removePrefix(prefix) == x)
            ) return true
        }
        for (suffix in commonSuffixes) {
            if ((x.endsWith(suffix) && x.removeSuffix(suffix) == y) ||
                (y.endsWith(suffix) && y.removeSuffix(suffix) == x)
            ) return true
        }
        return false
    }

    private fun similarity(a: String, b: String): Double {
        val x = a.lowercase()
        val y = b.lowercase()
        val prefix = commonPrefixLength(x, y)
        val suffix = commonSuffixLength(x, y, prefix)
        val distance = levenshtein(x, y)
        val normalized = 1.0 - distance.toDouble() / maxOf(x.length, y.length, 1)
        val lengthPenalty = abs(x.length - y.length) * 0.12
        return normalized + prefix * 0.15 + suffix * 0.15 - lengthPenalty
    }

    private fun commonPrefixLength(a: String, b: String): Int {
        var i = 0
        while (i < minOf(a.length, b.length) && a[i] == b[i]) i++
        return i
    }

    private fun commonSuffixLength(a: String, b: String, prefixLength: Int): Int {
        var i = 0
        while (i < minOf(a.length, b.length) - prefixLength && a[a.lastIndex - i] == b[b.lastIndex - i]) i++
        return i
    }

    private fun levenshtein(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val current = IntArray(b.length + 1)
            current[0] = i + 1
            for (j in b.indices) {
                current[j + 1] = minOf(
                    current[j] + 1,
                    previous[j + 1] + 1,
                    previous[j] + if (a[i] == b[j]) 0 else 1
                )
            }
            previous = current
        }
        return previous[b.length]
    }
}

object FeedPlanner {
    data class Choice(val index: Int, val isNew: Boolean)

    fun dueScore(s: WordState, now: Long): Double =
        2.0 + s.weight + ((now - s.dueAt).coerceAtLeast(0) / 3_600_000.0).coerceAtMost(72.0) * 0.6

    fun choose(states: List<WordState>, newLeft: Int, recent: Set<Int>, now: Long, rng: Random, dueBias: Double = 0.6): Choice? {
        val due = states.indices.filter { it !in recent && states[it].seen > 0 && states[it].dueAt <= now }
        val fresh = states.indices.filter { it !in recent && states[it].seen == 0 }
        if (due.isEmpty() && (newLeft <= 0 || fresh.isEmpty())) return null
        if (due.isNotEmpty() && (newLeft <= 0 || fresh.isEmpty() || rng.nextDouble() < dueBias)) {
            val weights = due.map { dueScore(states[it], now) }
            var pick = rng.nextDouble() * weights.sum()
            due.forEachIndexed { i, index ->
                pick -= weights[i]
                if (pick <= 0) return Choice(index, false)
            }
            return Choice(due.last(), false)
        }
        return fresh.random(rng).let { Choice(it, true) }
    }
}
