package com.wordpick.app.data

/** 一个单词条目，索引顺序与 assets 中 JSON 数组一致 */
data class WordEntry(
    val id: Int,
    val word: String,
    val phonetic: String,
    val translation: String,
    val example: String,
    val exampleCn: String,
    val example2: String,
    val example2Cn: String
)

/** 一个词库 */
data class Bank(
    val id: String,
    val name: String,
    val desc: String,
    val words: List<WordEntry>
)

/** 词库元信息（用于首屏快速展示） */
data class BankMeta(
    val id: String,
    val name: String,
    val desc: String,
    val count: Int
)

/** 用户创建的词书。id 在持久层中使用 custom_ 前缀。 */
data class CustomBook(
    val id: String,
    val name: String,
    val createdAt: Long,
    val count: Int
)

/** 可导入的双语词条。词性、音标等可在本地词典查询后补充。 */
data class ImportedWord(
    val word: String,
    val translation: String,
    val phonetic: String = "",
    val example: String = "",
    val exampleCn: String = "",
    val example2: String = "",
    val example2Cn: String = ""
)

/** 导入解析结果；lookupWords 是待由调用方查询本地词典的英文单词。 */
data class WordImportResult(
    val entries: List<ImportedWord>,
    val lookupWords: List<String>
)

/** 错词本中的词及其当前学习状态。 */
data class WrongBookEntry(
    val bankId: String,
    val word: String,
    val state: com.wordpick.app.engine.WordState
)
