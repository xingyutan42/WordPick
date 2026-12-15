package com.wordpick.app

import com.wordpick.app.engine.STAGE_QUIZ
import com.wordpick.app.engine.QuizChoice
import com.wordpick.app.engine.WordEngine
import com.wordpick.app.engine.WordState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** State-machine and distractor behavior tests for the quiz engine. */
class WordEngineTest {
    private val now = 1_700_000_000_000L

    @Test
    fun newWordUsesQuizStage() {
        assertEquals(STAGE_QUIZ, WordState().stage)
    }

    @Test
    fun defaultThresholdIsTwoConsecutiveCorrectAnswers() {
        val first = WordEngine.onQuizAnswer(WordState(), now, true)
        assertEquals(1, first.streak)
        assertFalse(first.mastered)
        assertEquals(WordEngine.intervalMs(0), first.dueAt - now)

        val second = WordEngine.onQuizAnswer(first, now, true)
        assertEquals(2, second.streak)
        assertTrue(second.mastered)
        assertEquals(STAGE_QUIZ, second.stage)
        assertEquals(WordEngine.intervalMs(0), second.dueAt - now)
    }

    @Test
    fun masteryThresholdCanBeConfigured() {
        var state = WordState()
        repeat(2) { state = WordEngine.onQuizAnswer(state, now, true, masteryStreak = 3) }
        assertFalse(state.mastered)
        state = WordEngine.onQuizAnswer(state, now, true, masteryStreak = 3)
        assertTrue(state.mastered)
    }

    @Test
    fun wrongAnswerResetsStreakCountsWrongMarksWrongBookAndRequestsReinsert() {
        val state = WordState(streak = 1, correct = 1, level = 3, mastered = true, weight = 20)
        val result = WordEngine.onQuizAnswer(state, now, false)
        assertEquals(0, result.streak)
        assertEquals(0, result.correct)
        assertEquals(1, result.wrong)
        assertTrue(result.wrongBook)
        assertFalse(result.mastered)
        assertEquals(0, result.level)
        assertTrue(result.shouldReinsert)
        assertEquals(STAGE_QUIZ, result.stage)
    }

    @Test
    fun wrongBookCorrectAnswerStartsAtOneAndClearsAfterSecondCorrect() {
        val first = WordEngine.onQuizAnswer(WordState(wrongBook = true), now, true)
        assertEquals(1, first.streak)
        assertTrue(first.wrongBook)
        assertFalse(first.mastered)

        val second = WordEngine.onQuizAnswer(first, now, true)
        assertEquals(2, second.streak)
        assertFalse(second.wrongBook)
        assertTrue(second.mastered)
    }

    @Test
    fun intervalCurveIsExactlyOneHourThroughThirtyDays() {
        val expected = listOf(1L, 6L, 24L, 72L, 168L, 360L, 720L).map { it * 60 * 60_000L }
        assertEquals(expected, (0..6).map { WordEngine.intervalMs(it) })
        assertEquals(expected.first(), WordEngine.intervalMs(-10))
        assertEquals(expected.last(), WordEngine.intervalMs(99))
        assertEquals(expected, (0..6).map { WordEngine.intervalMs(it, quickMode = true) })
    }

    @Test
    fun quizOptionsIncludeCorrectAnswerAndUniqueMeanings() {
        val pool = listOf(
            QuizChoice("canter", "小跑", 0.1),
            QuizChoice("cancer", "癌症", 0.2),
            QuizChoice("candle", "蜡烛", 0.1),
            QuizChoice("garden", "花园", 0.0)
        )
        val options = WordEngine.buildQuizOptions("cancel", "取消；撤销", pool, Random(4))
        assertEquals(4, options.options.size)
        assertEquals(4, options.options.distinct().size)
        assertEquals(WordEngine.shortMeaning("取消；撤销"), options.options[options.correctIndex])
    }

    @Test
    fun distractorFilterExcludesChineseCoreOverlapAndRelatedStems() {
        val pool = listOf(
            QuizChoice("cancelable", "可取消的", 100.0),
            QuizChoice("canceled", "已经取消", 100.0),
            QuizChoice("canter", "小跑", 1.0),
            QuizChoice("cancer", "癌症", 0.8),
            QuizChoice("candle", "蜡烛", 0.2),
            QuizChoice("garden", "花园", 0.0)
        )
        val options = WordEngine.buildQuizOptions("cancel", "取消", pool, Random(8))
        val distractors = options.options.filterIndexed { index, _ -> index != options.correctIndex }
        assertFalse(distractors.any { it.contains("取消") })
        assertTrue(options.options.contains("小跑") || options.options.contains("癌症"))
        assertEquals("取消", options.options[options.correctIndex])
    }

    @Test
    fun tooFewSafeDistractorsDoNotReintroduceUnsafeMeanings() {
        val pool = listOf(
            QuizChoice("playing", "正在玩", 10.0),
            QuizChoice("playful", "爱玩的", 9.0),
            QuizChoice("play", "玩", 8.0)
        )
        val options = WordEngine.buildQuizOptions("play", "玩", pool, Random(0))
        assertEquals(listOf("玩"), options.options)
        assertEquals(0, options.correctIndex)
    }
}
