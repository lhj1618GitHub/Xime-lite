package com.kingzcheung.xime.lexicon

import java.nio.charset.Charset

/**
 * 通用拼音文本词库解析器（.txt）。
 *
 * 兜底格式：各家输入法（谷歌、微软、手心、QQ/搜狗/百度导出的文本、以及
 * 深蓝词库转换的「词 拼音 词频」）导出的纯文本词库，列序和分隔符都不统一，
 * 这里按内容认列：含汉字的列当词，能归一成拼音的列当码，纯数字列当词频。
 *
 * 支持分隔符：制表符、英文逗号、分号、空格；拼音音节用空格或 `'` 分隔，
 * 允许带 1~5 声调数字。
 */
object UniversalTextLexiconParser : LexiconParser {

    override val id: String = "universal-text"
    override val displayName: String = "通用拼音文本词库"
    override val extensions: List<String> = listOf(".txt")
    override val maxBytes: Int = 32 * 1024 * 1024

    private const val SNIFF_BYTES = 64 * 1024
    private val weightRegex = Regex("\\d{1,7}")

    override fun looksLike(bytes: ByteArray): Boolean {
        val head = if (bytes.size > SNIFF_BYTES) bytes.copyOf(SNIFF_BYTES) else bytes
        val text = decode(head) ?: return false
        var lines = 0
        var matched = 0
        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            lines++
            if (parseLine(trimmed) != null) matched++
            if (lines > 200) break
        }
        return lines > 0 && matched * 10 >= lines * 6
    }

    override fun parse(fileName: String, bytes: ByteArray): ParsedLexicon {
        val text = decode(bytes)
            ?: throw LexiconFormatException("无法识别文本编码（支持 UTF-8 / GBK）")
        var skipped = 0
        val rows = ArrayList<TextLexiconSupport.Row>()
        for (raw in text.removePrefix("\uFEFF").lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val row = parseLine(line)
            if (row == null) {
                skipped++
            } else {
                rows += row
            }
        }
        val built = TextLexiconSupport.build(rows)
        if (built.entries.isEmpty()) {
            throw LexiconFormatException("没有解析出「词 + 拼音」词条")
        }
        return ParsedLexicon(
            formatId = id,
            formatName = displayName,
            codeSystem = LexiconCodeSystem.PINYIN,
            entries = built.entries,
            skipped = built.skipped + skipped,
            duplicates = built.duplicates,
        )
    }

    /**
     * 逐行解析直接写出去：几十万行的导出词库不会在堆上堆 rows + entries 两份列表。
     * 文本本身只有一份（≤ [maxBytes]），解析完即可回收。
     */
    override fun parseStreaming(
        fileName: String,
        bytes: ByteArray,
        workDir: java.io.File,
        sink: LexiconEntrySink,
    ): LexiconStreamResult {
        val text = decode(bytes)
            ?: throw LexiconFormatException("无法识别文本编码（支持 UTF-8 / GBK）")
        var malformed = 0
        val rows = sequence {
            for (raw in text.removePrefix("\uFEFF").lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val row = parseLine(line)
                if (row == null) malformed++ else yield(row)
            }
        }
        val counts = TextLexiconSupport.stream(rows, sink)
        return LexiconStreamResult(
            formatId = id,
            formatName = displayName,
            codeSystem = LexiconCodeSystem.PINYIN,
            entryCount = counts.entryCount,
            skipped = counts.skipped + malformed,
            duplicates = counts.duplicates,
        )
    }

    /** 一行 -> (词, 拼音码, 词频)；认不出返回 null。 */
    internal fun parseLine(line: String): TextLexiconSupport.Row? {
        val fields = when {
            '\t' in line -> line.split('\t')
            ',' in line -> line.split(',')
            ';' in line -> line.split(';')
            else -> line.split(Regex("\\s+"))
        }.map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
        if (fields.size < 2 || fields.size > 6) return null

        val wordIndex = fields.indexOfFirst { TextLexiconSupport.containsCjk(it) }
        if (wordIndex < 0) return null
        val word = fields[wordIndex].trim()
        if (word.isEmpty() || word.length > 40) return null

        var weight = 0
        val codeParts = ArrayList<String>()
        for ((index, field) in fields.withIndex()) {
            if (index == wordIndex) continue
            if (weightRegex.matches(field)) {
                weight = field.toIntOrNull() ?: 0
                continue
            }
            codeParts += field
        }
        if (codeParts.isEmpty()) return null

        val syllables = codeParts.joinToString(" ")
            .replace('，', ' ')
            .split(' ', '\'')
            .map { it.trim().replace(Regex("[1-5]"), "") }
            .filter { it.isNotEmpty() }
        val code = TextLexiconSupport.pinyinCode(syllables)
        if (code.isEmpty()) return null
        if (syllables.size != word.codePointCount(0, word.length)) return null
        return TextLexiconSupport.Row(word, code, weight)
    }

    private fun decode(bytes: ByteArray): String? =
        TextLexiconSupport.decodeStrict(bytes, Charsets.UTF_8, Int.MAX_VALUE)
            ?: TextLexiconSupport.decodeStrict(bytes, Charset.forName("GBK"), Int.MAX_VALUE)
}
