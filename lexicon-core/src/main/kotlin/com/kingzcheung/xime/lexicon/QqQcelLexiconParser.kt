package com.kingzcheung.xime.lexicon

/**
 * QQ 拼音细胞词库（.qcel）解析器。
 *
 * QQ 拼音 6.0 以后改用 .qcel，结构与搜狗 .scel 完全相同（同一套细胞词库容器），
 * 所以直接复用 [SogouScelBinaryParser]，只是格式名和扩展名不同。
 */
object QqQcelLexiconParser : LexiconParser {

    override val id: String = "qq-qcel"
    override val displayName: String = "QQ 拼音细胞词库"
    override val extensions: List<String> = listOf(".qcel")
    override val maxBytes: Int = 32 * 1024 * 1024

    override fun looksLike(bytes: ByteArray): Boolean = bytes.size > 0x1548

    override fun parse(fileName: String, bytes: ByteArray): ParsedLexicon {
        val raw = SogouScelBinaryParser.parse(bytes)
        val converted = SogouScelLexiconParser.convert(raw)
        return ParsedLexicon(
            formatId = id,
            formatName = displayName,
            codeSystem = LexiconCodeSystem.PINYIN,
            entries = converted.entries,
            skipped = converted.skipped,
            duplicates = converted.duplicates,
        )
    }
}
