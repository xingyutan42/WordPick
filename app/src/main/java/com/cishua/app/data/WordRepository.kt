package com.wordpick.app.data

import android.content.Context
import org.json.JSONObject

/** 从 assets 读取内置词库，并提供用户词书/错词本的数据访问入口。 */
class WordRepository(private val context: Context) {
    private val progressStore by lazy { ProgressStore(context) }
    private val wordIndex: Map<String, String> by lazy {
        runCatching {
            val root = JSONObject(context.assets.open("word_index.json").bufferedReader().use { it.readText() })
            val result = HashMap<String, String>(root.length())
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                result[key.lowercase()] = root.optString(key)
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun lookupTranslation(word: String): String? = wordIndex[word.trim().lowercase()]


    fun loadBankMetas(): List<BankMeta> {
        val text = context.assets.open("banks.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val arr = root.getJSONArray("banks")
        val out = ArrayList<BankMeta>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                BankMeta(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    desc = o.optString("desc"),
                    count = o.optInt("count")
                )
            )
        }
        out.addAll(progressStore.customBookMetas())
        return out
    }

    fun loadBank(id: String): Bank {
        progressStore.getCustomBook(id)?.let { return it }
        val text = context.assets.open("words_$id.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val arr = root.getJSONArray("words")
        val words = ArrayList<WordEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val value = arr.get(i)
            val entry = if (value is JSONObject) {
                WordEntry(
                    id = value.optInt("id", i + 1),
                    word = value.optString("word"),
                    phonetic = "",
                    translation = value.optString("translation"),
                    example = "",
                    exampleCn = "",
                    example2 = "",
                    example2Cn = ""
                )
            } else {
                val a = arr.getJSONArray(i)
                WordEntry(
                    id = i,
                    word = a.optString(0),
                    phonetic = a.optString(1),
                    translation = a.optString(2),
                    example = a.optString(3),
                    exampleCn = a.optString(4),
                    example2 = a.optString(5),
                    example2Cn = a.optString(6)
                )
            }
            words.add(entry)
        }
        return Bank(
            id = root.optString("id", id),
            name = root.optString("name"),
            desc = root.optString("desc"),
            words = words
        )
    }

    fun createCustomBook(name: String): CustomBook = progressStore.createCustomBook(name)

    fun listCustomBooks(): List<CustomBook> = progressStore.listCustomBooks()

    fun renameCustomBook(bookId: String, name: String): Boolean = progressStore.renameCustomBook(bookId, name)

    fun deleteCustomBook(bookId: String): Boolean = progressStore.deleteCustomBook(bookId)

    fun addCustomEntries(bookId: String, entries: Iterable<ImportedWord>): Int =
        progressStore.addCustomEntries(bookId, entries)

    fun removeCustomEntry(bookId: String, word: String): Boolean =
        progressStore.removeCustomEntry(bookId, word)

    /** Parses pasted text, TXT lines, or CSV/TSV; unresolved words are returned for dictionary lookup. */
    fun parseWordImport(text: String): WordImportResult = WordImportParser.parse(text)

    fun listWrongBook(bankId: String? = null): List<WrongBookEntry> = progressStore.listWrongBook(bankId)

    fun removeFromWrongBook(bankId: String, word: String): Boolean =
        progressStore.removeFromWrongBook(bankId, word)
}
