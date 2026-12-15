package com.wordpick.app.vm

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wordpick.app.data.Bank
import com.wordpick.app.data.BankMeta
import com.wordpick.app.data.ImportedWord
import com.wordpick.app.data.ProgressStore
import com.wordpick.app.data.WordEntry
import com.wordpick.app.data.WordRepository
import com.wordpick.app.engine.FeedPlanner
import com.wordpick.app.engine.QuizChoice
import com.wordpick.app.engine.WordEngine
import com.wordpick.app.engine.WordState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

const val MODE_QUIZ = 1
const val MODE_DONE = 3
const val ANSWER_NONE = 0
const val ANSWER_CORRECT = 1
const val ANSWER_WRONG = 2

data class CardUi(
    val uid: Long,
    val wordKey: String,
    val wordId: Int,
    val mode: Int,
    val word: String,
    val phonetic: String = "",
    val translation: String,
    val example: String = "",
    val exampleCn: String = "",
    val example2: String = "",
    val example2Cn: String = "",
    val options: List<String> = emptyList(),
    val optionWords: List<String?> = emptyList(),
    val correctIndex: Int = -1,
    val answerState: Int = ANSWER_NONE,
    val chosen: Int = -1,
    val hint: String? = null,
    val isNew: Boolean = false,
    val seenMarked: Boolean = false,
    val rep: Int = 1,
    val sourceBankId: String = "cet4"
)

data class BankStat(val meta: BankMeta, val seen: Int, val mastered: Int) {
    val name: String get() = meta.name
    val total: Int get() = meta.count
}
data class WrongBookUi(val bankId: String, val bankName: String, val word: String, val translation: String, val wrong: Int)
data class ImportPreviewRow(val word: String, val translation: String, val matched: Boolean = translation.isNotBlank())

private data class ReviewItem(val bankId: String, val entry: WordEntry)

/** Coordinates the quiz feed, wrongbook, user books, preferences, and daily statistics. */
class FeedViewModel(private val app: Context) {
    private val repo = WordRepository(app)
    private val store = ProgressStore(app)
    private val prefs = app.getSharedPreferences("wordpick_prefs", Context.MODE_PRIVATE)
    private val rng = Random(System.currentTimeMillis())
    private val statesByBank = HashMap<String, MutableMap<String, WordState>>()
    private val recentIds = ArrayDeque<Int>()
    private val reviewQueue = ArrayDeque<ReviewItem>()
    private var wrongReviewMode = false
    private var exhausted = false
    private var uidSeq = 0L
    private var scope: CoroutineScope? = null
    private var today = dayString()

    val banks = mutableStateListOf<BankMeta>()
    val cards = mutableStateListOf<CardUi>()
    val wrongBookEntries = mutableStateListOf<WrongBookUi>()
    val importPreview = mutableStateListOf<ImportPreviewRow>()
    val customBooks get() = banks.filter { it.id.startsWith("custom_") }
    val stats get() = statsSnapshot()

    var bankId by mutableStateOf(prefs.getString("bank", "cet4") ?: "cet4")
        private set
    var bank by mutableStateOf<Bank?>(null)
        private set
    var sessionId by mutableStateOf(0)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var dailyNew by mutableStateOf(prefs.getInt("daily_new", 30))
        private set
    var autoNextDelayMs by mutableStateOf(prefs.getInt("auto_next_delay_ms", 1200).coerceIn(500, 3000).toLong())
        private set
    var masteryStreak by mutableStateOf(prefs.getInt("mastery_streak", 2).let { if (it == 3) 3 else 2 })
        private set
    var reinsertionDistance by mutableStateOf(prefs.getInt("reinsertion_distance", 4).coerceIn(2, 8))
        private set
    /** once: one correct answer, streak: two consecutive correct answers, manual: never automatic. */
    var wrongBookRemovalMode by mutableStateOf(prefs.getString("wrongbook_removal_mode", "once") ?: "once")
        private set
    var fontScale by mutableStateOf(prefs.getFloat("font_scale", 1f).coerceIn(0.85f, 1.45f))
        private set
    var themeMode by mutableStateOf(prefs.getString("theme_mode", "system") ?: "system")
        private set

    var todayAnswers by mutableStateOf(0)
        private set
    var todayCorrect by mutableStateOf(0)
    var todayNew by mutableStateOf(0)
        private set
    var todayReview by mutableStateOf(0)
        private set
    var todayMastered by mutableStateOf(0)
        private set
    var totalMastered by mutableStateOf(0)
        private set
    var studyStreakDays by mutableStateOf(prefs.getInt("study_streak_days", 0))
        private set
    val todayAccuracy: Float get() = if (todayAnswers == 0) 0f else todayCorrect.toFloat() / todayAnswers

    fun attach(scope: CoroutineScope) {
        if (this.scope != null) return
        this.scope = scope
        refreshDailyStats()
        loadCurrentBank()
    }

    fun loadCurrentBank() {
        val activeScope = scope ?: return
        loading = true
        error = null
        activeScope.launch {
            runCatching {
                val metas = withContext(Dispatchers.IO) { repo.loadBankMetas() }
                val loaded = withContext(Dispatchers.IO) { repo.loadBank(bankId) }
                val states = withContext(Dispatchers.IO) { loadStates(bankId) }
                banks.clear()
                banks.addAll(metas)
                bank = loaded
                statesByBank[bankId] = states
                startSession()
                refreshWrongBook()
            }.onFailure { error = "词库加载失败：${it.message}" }
            loading = false
        }
    }

    private fun loadStates(id: String): MutableMap<String, WordState> =
        statesByBank[id] ?: store.loadAll(id).also { statesByBank[id] = it }

    private fun stateMap(id: String): MutableMap<String, WordState> = loadStates(id)

    private fun startSession() {
        today = dayString()
        cards.clear()
        recentIds.clear()
        reviewQueue.clear()
        wrongReviewMode = false
        exhausted = false
        uidSeq = 0
        sessionId++
        todayNew = store.countNewToday(bankId, today)
        todayReview = 0
        todayMastered = 0
        totalMastered = store.masteredCount(bankId)
        ensureCards(3)
    }

    fun switchBank(id: String) {
        if (id == bankId || banks.none { it.id == id }) return
        bankId = id
        prefs.edit().putString("bank", id).apply()
        loadCurrentBank()
    }

    fun changeDailyNew(value: Int) {
        dailyNew = value.coerceIn(1, 200)
        prefs.edit().putInt("daily_new", dailyNew).apply()
    }

    fun changeAutoNextDelay(value: Long) {
        autoNextDelayMs = (value.toInt().coerceIn(500, 3000) / 100 * 100).toLong()
        prefs.edit().putInt("auto_next_delay_ms", autoNextDelayMs.toInt()).apply()
    }

    fun updateAutoNextDelayMs(value: Long) = changeAutoNextDelay(value)

    fun changeMasteryStreak(value: Int) {
        masteryStreak = if (value == 3) 3 else 2
        prefs.edit().putInt("mastery_streak", masteryStreak).apply()
    }

    fun updateMasteryStreak(value: Int) = changeMasteryStreak(value)

    fun changeReinsertionDistance(value: Int) {
        reinsertionDistance = value.coerceIn(2, 8)
        prefs.edit().putInt("reinsertion_distance", reinsertionDistance).apply()
    }

    fun updateReinsertionDistance(value: Int) = changeReinsertionDistance(value)

    fun changeWrongBookRemovalMode(value: String) {
        wrongBookRemovalMode = value.takeIf { it in setOf("once", "streak", "manual") } ?: "once"
        prefs.edit().putString("wrongbook_removal_mode", wrongBookRemovalMode).apply()
    }

    fun updateWrongBookRemovalMode(value: String) = changeWrongBookRemovalMode(value)

    fun changeFontScale(value: Float) {
        fontScale = listOf(0.85f, 1f, 1.15f, 1.3f, 1.45f).minBy { kotlin.math.abs(it - value) }
        prefs.edit().putFloat("font_scale", fontScale).apply()
    }

    fun updateFontScale(value: Float) = changeFontScale(value)

    fun changeThemeMode(value: String) {
        themeMode = value.takeIf { it in setOf("system", "light", "dark") } ?: "system"
        prefs.edit().putString("theme_mode", themeMode).apply()
    }

    fun updateThemeMode(value: String) = changeThemeMode(value)

    fun resetBank(id: String = bankId) {
        store.resetBank(id)
        statesByBank.remove(id)
        if (id == bankId) loadCurrentBank()
        else totalMastered = store.masteredCount(bankId)
    }

    fun continueMore() {
        dailyNew = (dailyNew + 20).coerceAtMost(200)
        prefs.edit().putInt("daily_new", dailyNew).apply()
        exhausted = false
        cards.removeAll { it.mode == MODE_DONE }
        ensureCards(cards.size + 2)
    }

    fun ensureCards(target: Int) {
        val activeBank = bank ?: return
        var guard = 0
        while (cards.size <= target && !exhausted && guard++ < 80) {
            val card = if (wrongReviewMode) buildReviewCard() else buildNextCard(activeBank)
            if (card == null) {
                exhausted = true
                if (cards.lastOrNull()?.mode != MODE_DONE) cards.add(doneCard())
                break
            }
            cards.add(card)
        }
    }

    private fun newLeft(): Int = (dailyNew - store.countNewToday(bankId, dayString())).coerceAtLeast(0)

    private fun buildNextCard(activeBank: Bank): CardUi? {
        val now = System.currentTimeMillis()
        val bankStates = stateMap(activeBank.id)
        val wordStates = activeBank.words.map { bankStates[it.word.lowercase()] ?: WordState() }
        val choice = FeedPlanner.choose(wordStates, newLeft(), recentIds.toSet(), now, rng) ?: return null
        val entry = activeBank.words[choice.index]
        val state = wordStates[choice.index]
        recentIds.addLast(choice.index)
        while (recentIds.size > 24) recentIds.removeFirst()
        return makeCard(activeBank.id, entry, state, activeBank.words, choice.index)
    }

    private fun buildReviewCard(): CardUi? {
        val item = reviewQueue.removeFirstOrNull() ?: return null
        val states = stateMap(item.bankId)
        val state = states[item.entry.word.lowercase()] ?: WordState(wrongBook = true)
        val sourceWords = runCatching { repo.loadBank(item.bankId).words }.getOrDefault(bank?.words.orEmpty())
        return makeCard(item.bankId, item.entry, state, sourceWords, item.entry.id)
    }

    private fun makeCard(bank: String, entry: WordEntry, state: WordState, localWords: List<WordEntry>, id: Int): CardUi {
        val candidateWords = (localWords + if (bank == "cet4") emptyList() else cet4Words()).distinctBy { it.word.lowercase() }
        val choices = candidateWords.map { QuizChoice(it.word, it.translation, 0.0) }
        val result = WordEngine.buildQuizOptions(entry.word, entry.translation, choices, rng)
        val labels = result.options.mapIndexed { optionIndex, meaning ->
            if (optionIndex == result.correctIndex) null
            else choices.firstOrNull { WordEngine.shortMeaning(it.translation) == meaning }?.word
        }
        val current = stateMap(bank)[entry.word.lowercase()] ?: state
        return CardUi(
            uid = ++uidSeq,
            wordKey = entry.word.lowercase(),
            wordId = id,
            mode = MODE_QUIZ,
            word = entry.word,
            translation = entry.translation,
            options = result.options,
            optionWords = labels,
            correctIndex = result.correctIndex,
            isNew = current.seen == 0,
            rep = current.seen + 1,
            sourceBankId = bank
        )
    }

    private var cet4Fallback: List<WordEntry>? = null
    private fun cet4Words(): List<WordEntry> = cet4Fallback ?: runCatching { repo.loadBank("cet4").words }.getOrDefault(emptyList()).also { cet4Fallback = it }

    private fun doneCard(): CardUi = CardUi(
        uid = ++uidSeq, wordKey = "__done__", wordId = -1, mode = MODE_DONE,
        word = "", translation = "", seenMarked = true
    )

    fun onPageShown(index: Int) {
        val card = cards.getOrNull(index) ?: return
        if (card.mode == MODE_DONE || card.seenMarked) return
        val now = System.currentTimeMillis()
        val day = dayString()
        if (day != today) {
            today = day
            refreshDailyStats()
            todayNew = store.countNewToday(bankId, day)
            todayReview = 0
            todayMastered = 0
        }
        val states = stateMap(card.sourceBankId)
        val state = states[card.wordKey] ?: WordState()
        val wasNew = state.seen == 0
        val updated = state.copy(
            seen = state.seen + 1,
            firstDay = state.firstDay.ifEmpty { day },
            lastAt = now,
            dueAt = if (state.dueAt == 0L) now + WordEngine.intervalMs(0) else state.dueAt
        )
        states[card.wordKey] = updated
        store.save(card.sourceBankId, card.wordKey, updated)
        if (wasNew) todayNew++ else todayReview++
        cards[index] = card.copy(seenMarked = true, isNew = wasNew, rep = updated.seen)
    }

    fun onQuizAnswer(index: Int, choice: Int) {
        val card = cards.getOrNull(index) ?: return
        if (card.mode != MODE_QUIZ || card.answerState != ANSWER_NONE) return
        val correct = choice == card.correctIndex
        val now = System.currentTimeMillis()
        val states = stateMap(card.sourceBankId)
        val old = states[card.wordKey] ?: WordState()
        val removalThreshold = if (!wrongReviewMode) Int.MAX_VALUE else when (wrongBookRemovalMode) {
            "once" -> 1
            "streak" -> 2
            else -> Int.MAX_VALUE
        }
        val updated = WordEngine.onQuizAnswer(old, now, correct, masteryStreak, removalThreshold)
        states[card.wordKey] = updated
        store.save(card.sourceBankId, card.wordKey, updated)
        if (updated.mastered && !old.mastered) {
            todayMastered++
            if (card.sourceBankId == bankId) totalMastered = store.masteredCount(bankId)
        }
        recordAnswer(correct)
        cards[index] = card.copy(
            chosen = choice,
            answerState = if (correct) ANSWER_CORRECT else ANSWER_WRONG,
            hint = if (correct) "答对了 · 连对 ${updated.streak}/$masteryStreak" else "答错了 · 已加入错题本"
        )
        if (!correct) scheduleReinsert(index, card)
        if (wrongReviewMode && wrongBookRemovalMode == "streak" && correct && updated.wrongBook) {
            // The user chose "two consecutive correct" or manual removal: keep a retry in this review session.
            val bankData = runCatching { repo.loadBank(card.sourceBankId) }.getOrNull()
            val entry = bankData?.words?.firstOrNull { it.word.equals(card.word, ignoreCase = true) }
            if (entry != null) {
                val retry = makeCard(card.sourceBankId, entry, updated, bankData.words, card.wordId).copy(uid = ++uidSeq)
                val doneIndex = cards.indexOfFirst { it.mode == MODE_DONE }
                val position = if (doneIndex >= 0) doneIndex else cards.size
                cards.add(position, retry)
            }
        }
        refreshWrongBook()
    }

    private fun scheduleReinsert(index: Int, card: CardUi) {
        val insertAt = (index + reinsertionDistance).coerceAtLeast(index + 1)
        ensureCards(insertAt)
        val bankData = runCatching { repo.loadBank(card.sourceBankId) }.getOrNull() ?: return
        val entry = bankData.words.firstOrNull { it.word.equals(card.word, ignoreCase = true) } ?: return
        val state = stateMap(card.sourceBankId)[card.wordKey] ?: WordState(wrongBook = true)
        val retry = makeCard(card.sourceBankId, entry, state, bankData.words, card.wordId).copy(uid = ++uidSeq)
        val doneIndex = cards.indexOfFirst { it.mode == MODE_DONE }
        val end = if (doneIndex >= 0) doneIndex else cards.size
        val position = insertAt.coerceAtMost(end)
        cards.add(position, retry)
    }

    fun advanceAfterWrong(index: Int) {
        val card = cards.getOrNull(index) ?: return
        if (card.answerState != ANSWER_WRONG) return
        // The UI owns pager navigation; this hook enables it to lock all other gestures.
        ensureCards(index + 1)
    }

    fun refreshWrongBook() {
        val rows = repo.listWrongBook().sortedByDescending { it.state.wrong }
        val bankNames = banks.associate { it.id to it.name }
        val translatedByBank = rows.map { it.bankId }.distinct().associateWith { id ->
            runCatching { repo.loadBank(id).words.associate { it.word.lowercase() to it.translation } }.getOrDefault(emptyMap())
        }
        wrongBookEntries.clear()
        wrongBookEntries.addAll(rows.map { row ->
            WrongBookUi(
                row.bankId,
                bankNames[row.bankId] ?: row.bankId,
                row.word,
                translatedByBank[row.bankId]?.get(row.word.lowercase()).orEmpty(),
                row.state.wrong
            )
        })
    }

    fun removeWrongBookEntry(bank: String, word: String) {
        repo.removeFromWrongBook(bank, word)
        val states = stateMap(bank)
        val updated = (states[word.lowercase()] ?: WordState()).copy(wrongBook = false)
        states[word.lowercase()] = updated
        store.save(bank, word.lowercase(), updated)
        refreshWrongBook()
    }

    fun removeWrongBook(entry: WrongBookUi) = removeWrongBookEntry(entry.bankId, entry.word)

    fun startWrongBookReview() {
        val rows = repo.listWrongBook().sortedByDescending { it.state.wrong }
        reviewQueue.clear()
        rows.forEach { row ->
            val entry = runCatching { repo.loadBank(row.bankId).words.firstOrNull { it.word.equals(row.word, true) } }.getOrNull()
            if (entry != null) reviewQueue.addLast(ReviewItem(row.bankId, entry))
        }
        cards.clear()
        recentIds.clear()
        wrongReviewMode = true
        exhausted = false
        sessionId++
        ensureCards(3)
    }

    fun stopWrongBookReview() {
        startSession()
    }

    fun createCustomBook(name: String): String? {
        if (name.isBlank()) return null
        val created = repo.createCustomBook(name)
        refreshBanks()
        return created.id
    }

    fun addWordbook(name: String): String? {
        val id = createCustomBook(name)
        if (id != null) switchBank(id)
        return id
    }

    fun prepareImport(text: String) {
        val parsed = repo.parseWordImport(text)
        val rows = LinkedHashMap<String, ImportPreviewRow>()
        parsed.entries.forEach { rows[it.word.lowercase()] = ImportPreviewRow(it.word, it.translation, true) }
        parsed.lookupWords.forEach { word ->
            rows.putIfAbsent(word.lowercase(), ImportPreviewRow(word, repo.lookupTranslation(word).orEmpty(), repo.lookupTranslation(word) != null))
        }
        importPreview.clear()
        importPreview.addAll(rows.values)
    }

    fun previewImport(text: String) = prepareImport(text)

    fun updateImportTranslation(index: Int, translation: String) {
        val row = importPreview.getOrNull(index) ?: return
        importPreview[index] = row.copy(translation = translation, matched = translation.isNotBlank())
    }

    fun confirmImport(targetBookId: String? = null, newBookName: String? = null, skipUnmatched: Boolean = true): String? {
        val existing = targetBookId ?: bankId.takeIf { it.startsWith("custom_") }
        val bookId = existing ?: createCustomBook(newBookName?.takeIf(String::isNotBlank) ?: "导入词书") ?: return null
        val entries = importPreview.filter { it.translation.isNotBlank() || !skipUnmatched }.map {
            ImportedWord(it.word, it.translation)
        }
        repo.addCustomEntries(bookId, entries)
        importPreview.clear()
        refreshBanks()
        if (bookId == bankId) loadCurrentBank() else switchBank(bookId)
        return bookId
    }

    private fun refreshBanks() {
        banks.clear()
        banks.addAll(repo.loadBankMetas())
    }

    private fun recordAnswer(correct: Boolean) {
        val day = dayString()
        val previousDay = prefs.getString("last_study_day", "").orEmpty()
        val streak = prefs.getInt("study_streak_days", 0)
        val nextStreak = when (previousDay) {
            day -> streak
            yesterdayString() -> streak + 1
            else -> 1
        }
        studyStreakDays = nextStreak
        todayAnswers++
        if (correct) todayCorrect++
        prefs.edit()
            .putInt("answers_$day", todayAnswers)
            .putInt("correct_$day", todayCorrect)
            .putString("last_study_day", day)
            .putInt("study_streak_days", nextStreak)
            .apply()
    }

    private fun refreshDailyStats() {
        val day = dayString()
        todayAnswers = prefs.getInt("answers_$day", 0)
        todayCorrect = prefs.getInt("correct_$day", 0)
        studyStreakDays = prefs.getInt("study_streak_days", 0)
    }

    fun statsSnapshot(): List<BankStat> = banks.map { meta ->
        BankStat(meta, store.seenCount(meta.id), store.masteredCount(meta.id))
    }

    fun masteredCountForBank(id: String): Int = store.masteredCount(id)

    fun resetProgress() = resetBank(bankId)
    fun bankMetaFor(id: String): BankMeta? = banks.firstOrNull { it.id == id }
    fun testState(key: String): WordState = stateMap(bankId)[key] ?: WordState()
    fun testMakeDue(key: String) { stateMap(bankId)[key]?.let { stateMap(bankId)[key] = it.copy(dueAt = 0L) } }
    fun testRebuildQueue() { startSession() }
    fun testStore(): ProgressStore = store

    private fun dayString(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    private fun yesterdayString(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - 86_400_000L))
}
