package com.wordpick.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.wordpick.app.engine.WordState
import java.util.UUID

/** SQLite persistence for learning progress, custom books, and their entries. */
class ProgressStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    companion object {
        const val DB_NAME = "wordpick.db"
        const val DB_VERSION = 2
        const val TABLE = "progress"
        const val CUSTOM_BOOKS_TABLE = "custom_books"
        const val CUSTOM_ENTRIES_TABLE = "custom_book_entries"
    }

    override fun onCreate(db: SQLiteDatabase) {
        createProgressTable(db)
        createCustomBookTables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            addColumnIfMissing(db, "streak", "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "wrong_book", "INTEGER NOT NULL DEFAULT 0")
            // The old schema stored the current correct-answer streak in `correct`.
            db.execSQL("UPDATE $TABLE SET streak = correct")
            createCustomBookTables(db)
        }
    }

    private fun createProgressTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE (
                bank TEXT NOT NULL,
                word TEXT NOT NULL,
                stage INTEGER NOT NULL DEFAULT 0,
                weight INTEGER NOT NULL DEFAULT 10,
                correct INTEGER NOT NULL DEFAULT 0,
                wrong INTEGER NOT NULL DEFAULT 0,
                mastered INTEGER NOT NULL DEFAULT 0,
                level INTEGER NOT NULL DEFAULT 0,
                due_at INTEGER NOT NULL DEFAULT 0,
                seen INTEGER NOT NULL DEFAULT 0,
                first_day TEXT NOT NULL DEFAULT '',
                last_at INTEGER NOT NULL DEFAULT 0,
                streak INTEGER NOT NULL DEFAULT 0,
                wrong_book INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (bank, word)
            )
            """.trimIndent()
        )
    }

    private fun createCustomBookTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $CUSTOM_BOOKS_TABLE (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $CUSTOM_ENTRIES_TABLE (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                book_id TEXT NOT NULL,
                word TEXT NOT NULL,
                phonetic TEXT NOT NULL DEFAULT '',
                translation TEXT NOT NULL DEFAULT '',
                example TEXT NOT NULL DEFAULT '',
                example_cn TEXT NOT NULL DEFAULT '',
                example2 TEXT NOT NULL DEFAULT '',
                example2_cn TEXT NOT NULL DEFAULT '',
                UNIQUE (book_id, word COLLATE NOCASE)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_custom_entries_book ON $CUSTOM_ENTRIES_TABLE(book_id, id)")
    }

    private fun addColumnIfMissing(db: SQLiteDatabase, column: String, definition: String) {
        val exists = db.rawQuery("PRAGMA table_info($TABLE)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            nameIndex >= 0 && generateSequence { if (cursor.moveToNext()) cursor.getString(nameIndex) else null }
                .any { it.equals(column, ignoreCase = true) }
        }
        if (!exists) db.execSQL("ALTER TABLE $TABLE ADD COLUMN $column $definition")
    }

    fun loadAll(bank: String): MutableMap<String, WordState> {
        val out = HashMap<String, WordState>(2048)
        readableDatabase.rawQuery(
            "SELECT word, stage, weight, correct, wrong, mastered, level, due_at, seen, first_day, last_at, streak, wrong_book FROM $TABLE WHERE bank = ?",
            arrayOf(bank)
        ).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.toWordState(1)
        }
        return out
    }

    fun save(bank: String, word: String, s: WordState) {
        val cv = ContentValues().apply {
            put("bank", bank)
            put("word", word)
            put("stage", s.stage)
            put("weight", s.weight)
            put("correct", s.correct)
            put("wrong", s.wrong)
            put("mastered", if (s.mastered) 1 else 0)
            put("level", s.level)
            put("due_at", s.dueAt)
            put("seen", s.seen)
            put("first_day", s.firstDay)
            put("last_at", s.lastAt)
            put("streak", s.streak)
            put("wrong_book", if (s.wrongBook) 1 else 0)
        }
        writableDatabase.insertWithOnConflict(TABLE, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun masteredCount(bank: String): Int = scalarCount(
        "SELECT COUNT(*) FROM $TABLE WHERE bank = ? AND mastered = 1", arrayOf(bank)
    )

    fun masteredByBank(): Map<String, Int> {
        val out = HashMap<String, Int>()
        readableDatabase.rawQuery("SELECT bank, COUNT(*) FROM $TABLE WHERE mastered = 1 GROUP BY bank", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getInt(1)
        }
        return out
    }

    fun countNewToday(bank: String, day: String): Int = scalarCount(
        "SELECT COUNT(*) FROM $TABLE WHERE bank = ? AND first_day = ?", arrayOf(bank, day)
    )

    fun seenCount(bank: String): Int = scalarCount(
        "SELECT COUNT(*) FROM $TABLE WHERE bank = ? AND seen > 0", arrayOf(bank)
    )

    fun resetBank(bank: String) {
        writableDatabase.delete(TABLE, "bank = ?", arrayOf(bank))
    }

    fun resetAll() {
        writableDatabase.delete(TABLE, null, null)
    }

    fun createCustomBook(name: String): CustomBook {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Book name must not be blank" }
        val id = "custom_${UUID.randomUUID()}"
        val createdAt = System.currentTimeMillis()
        writableDatabase.insertOrThrow(
            CUSTOM_BOOKS_TABLE,
            null,
            ContentValues().apply {
                put("id", id)
                put("name", cleanName)
                put("created_at", createdAt)
            }
        )
        return CustomBook(id, cleanName, createdAt, 0)
    }

    fun listCustomBooks(): List<CustomBook> {
        val books = ArrayList<CustomBook>()
        readableDatabase.rawQuery(
            """
            SELECT b.id, b.name, b.created_at, COUNT(e.id)
            FROM $CUSTOM_BOOKS_TABLE b
            LEFT JOIN $CUSTOM_ENTRIES_TABLE e ON e.book_id = b.id
            GROUP BY b.id, b.name, b.created_at
            ORDER BY b.created_at, b.id
            """.trimIndent(), null
        ).use { c ->
            while (c.moveToNext()) books += CustomBook(c.getString(0), c.getString(1), c.getLong(2), c.getInt(3))
        }
        return books
    }

    fun getCustomBook(id: String): Bank? {
        val db = readableDatabase
        val name = db.rawQuery("SELECT name FROM $CUSTOM_BOOKS_TABLE WHERE id = ?", arrayOf(id)).use { c ->
            if (c.moveToFirst()) c.getString(0) else return null
        }
        val words = ArrayList<WordEntry>()
        db.rawQuery(
            "SELECT word, phonetic, translation, example, example_cn, example2, example2_cn FROM $CUSTOM_ENTRIES_TABLE WHERE book_id = ? ORDER BY id",
            arrayOf(id)
        ).use { c ->
            while (c.moveToNext()) {
                words += WordEntry(
                    id = words.size,
                    word = c.getString(0),
                    phonetic = c.getString(1),
                    translation = c.getString(2),
                    example = c.getString(3),
                    exampleCn = c.getString(4),
                    example2 = c.getString(5),
                    example2Cn = c.getString(6)
                )
            }
        }
        return Bank(id, name, "自定义词书", words)
    }

    fun renameCustomBook(id: String, name: String): Boolean {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Book name must not be blank" }
        return writableDatabase.update(
            CUSTOM_BOOKS_TABLE,
            ContentValues().apply { put("name", cleanName) },
            "id = ?",
            arrayOf(id)
        ) > 0
    }

    fun deleteCustomBook(id: String): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            db.delete(CUSTOM_ENTRIES_TABLE, "book_id = ?", arrayOf(id))
            db.delete(TABLE, "bank = ?", arrayOf(id))
            val deleted = db.delete(CUSTOM_BOOKS_TABLE, "id = ?", arrayOf(id)) > 0
            db.setTransactionSuccessful()
            deleted
        } finally {
            db.endTransaction()
        }
    }

    /** Inserts new words and ignores case-insensitive duplicates; returns the inserted row count. */
    fun addCustomEntries(bookId: String, entries: Iterable<ImportedWord>): Int {
        requireCustomBook(bookId)
        val db = writableDatabase
        var inserted = 0
        db.beginTransaction()
        try {
            for (entry in entries) {
                val word = entry.word.trim()
                if (word.isEmpty()) continue
                val values = ContentValues().apply {
                    put("book_id", bookId)
                    put("word", word)
                    put("phonetic", entry.phonetic)
                    put("translation", entry.translation)
                    put("example", entry.example)
                    put("example_cn", entry.exampleCn)
                    put("example2", entry.example2)
                    put("example2_cn", entry.example2Cn)
                }
                if (db.insertWithOnConflict(CUSTOM_ENTRIES_TABLE, null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L) {
                    inserted++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return inserted
    }

    fun removeCustomEntry(bookId: String, word: String): Boolean = writableDatabase.delete(
        CUSTOM_ENTRIES_TABLE,
        "book_id = ? AND word = ? COLLATE NOCASE",
        arrayOf(bookId, word.trim())
    ) > 0

    fun customBookMetas(): List<BankMeta> = listCustomBooks().map {
        BankMeta(it.id, it.name, "自定义词书", it.count)
    }

    fun listWrongBook(bank: String? = null): List<WrongBookEntry> {
        val out = ArrayList<WrongBookEntry>()
        val sql = "SELECT bank, word, stage, weight, correct, wrong, mastered, level, due_at, seen, first_day, last_at, streak, wrong_book FROM $TABLE WHERE wrong_book = 1" +
            (if (bank == null) " ORDER BY bank, word" else " AND bank = ? ORDER BY word")
        readableDatabase.rawQuery(sql, if (bank == null) null else arrayOf(bank)).use { c ->
            while (c.moveToNext()) out += WrongBookEntry(c.getString(0), c.getString(1), c.toWordState(2))
        }
        return out
    }

    /** Removes the wrongbook marker while preserving all other learning progress. */
    fun removeFromWrongBook(bank: String, word: String): Boolean = writableDatabase.update(
        TABLE,
        ContentValues().apply { put("wrong_book", 0) },
        "bank = ? AND word = ? AND wrong_book = 1",
        arrayOf(bank, word)
    ) > 0

    private fun requireCustomBook(id: String) {
        val found = readableDatabase.rawQuery(
            "SELECT 1 FROM $CUSTOM_BOOKS_TABLE WHERE id = ?", arrayOf(id)
        ).use { it.moveToFirst() }
        require(found) { "Custom book does not exist: $id" }
    }

    private fun scalarCount(sql: String, args: Array<String>): Int =
        readableDatabase.rawQuery(sql, args).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    private fun android.database.Cursor.toWordState(offset: Int): WordState = WordState(
        stage = getInt(offset),
        weight = getInt(offset + 1),
        correct = getInt(offset + 2),
        wrong = getInt(offset + 3),
        mastered = getInt(offset + 4) != 0,
        level = getInt(offset + 5),
        dueAt = getLong(offset + 6),
        seen = getInt(offset + 7),
        firstDay = getString(offset + 8) ?: "",
        lastAt = getLong(offset + 9),
        streak = getInt(offset + 10),
        wrongBook = getInt(offset + 11) != 0
    )
}
