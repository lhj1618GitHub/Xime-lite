package com.kingzcheung.xime.lexicon

/**
 * 百度手机输入法分类词库（.bcd）解析器。
 *
 * 与 PC 版 `.bdict` 同为百度自有容器，但手机版词条区从 0x350 起、按
 * 「拼音长(1B) 词长(1B) 词频(UInt16)」开头，拼音用声母/韵母索引压缩：
 * 声母索引 < 24、韵母索引 < 33，声母 0xFF 表示英文字母。
 * 另有「编码和词等长的另一种形态」：`拼音长, 词频, 0x0000, 词长, 编码(UTF-16LE), 词`。
 *
 * 带拼音表头魔数的文件（部分导出工具会套用 PC 容器）先按 `.bdict` 解析。
 */
object BaiduBcdLexiconParser : LexiconParser {

    override val id: String = "baidu-bcd"
    override val displayName: String = "百度手机分类词库"
    override val extensions: List<String> = listOf(".bcd")
    override val maxBytes: Int = 32 * 1024 * 1024

    internal const val DEFAULT_WEIGHT = 1

    override fun parse(fileName: String, bytes: ByteArray): ParsedLexicon {
        val raw = BaiduBcdBinaryParser.parse(bytes)
        val built = TextLexiconSupport.build(
            raw.map { TextLexiconSupport.Row(it.word, it.code, it.weight) }
        )
        return ParsedLexicon(
            formatId = id,
            formatName = displayName,
            codeSystem = LexiconCodeSystem.PINYIN,
            entries = built.entries,
            skipped = built.skipped,
            duplicates = built.duplicates,
        )
    }
}

/** 解析后的一行原始词条。 */
internal data class RawBcdEntry(val word: String, val code: String, val weight: Int)

internal object BaiduBcdBinaryParser {

    private const val HEADER_SIZE = 0x350
    private const val MAX_SYLLABLES = 64
    private const val MAX_ENTRIES = 500_000
    private const val INITIAL_ENGLISH = 0xFF

    private val MAGICS = listOf("biptbdsw", "bdict")

    private val INITIALS = arrayOf(
        "c", "d", "b", "f", "g", "h", "ch", "j", "k", "l",
        "m", "n", "", "p", "q", "r", "s", "t", "sh", "zh",
        "w", "x", "y", "z",
    )

    private val FINALS = arrayOf(
        "uang", "iang", "iong", "ang", "eng", "ian", "iao", "ing", "ong", "uai",
        "uan", "ai", "an", "ao", "ei", "en", "er", "ua", "ie", "in",
        "iu", "ou", "ia", "ue", "ui", "un", "uo", "a", "e", "i",
        "o", "u", "v",
    )

    fun parse(bytes: ByteArray): List<RawBcdEntry> {
        if (bytes.size <= HEADER_SIZE) throw LexiconFormatException("文件太小，不是有效的 .bcd")
        return try {
            if (hasBdictMagic(bytes)) {
                BaiduBdictBinaryParser.parse(bytes).map {
                    RawBcdEntry(it.word, it.code, BaiduBcdLexiconParser.DEFAULT_WEIGHT)
                }
            } else {
                parseMobile(bytes)
            }
        } catch (e: LexiconFormatException) {
            throw e
        } catch (e: Exception) {
            throw LexiconFormatException("解析 .bcd 失败：${e.message ?: "格式不完整"}")
        }
    }

    private fun hasBdictMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val magic = String(bytes, 0, 8, Charsets.US_ASCII)
        return MAGICS.any { magic.startsWith(it) }
    }

    private fun parseMobile(bytes: ByteArray): List<RawBcdEntry> {
        val entries = ArrayList<RawBcdEntry>()
        var pos = HEADER_SIZE
        while (pos + 4 < bytes.size) {
            val pinyinLen = bytes[pos].toInt() and 0xFF
            val wordLen = bytes[pos + 1].toInt() and 0xFF
            if (pinyinLen == 0 || pinyinLen > MAX_SYLLABLES) break
            val freq = readUInt16(bytes, pos + 2)
            pos += 4

            val marker = readUInt16(bytes, pos)
            if (marker == 0) {
                // 编码和词不等长：直接存 UTF-16LE 的整串拼音。
                pos += 2
                val realWordLen = readUInt16(bytes, pos)
                pos += 2
                if (realWordLen !in 1..MAX_SYLLABLES * 4) break
                val codeBytes = pinyinLen * 2
                val wordBytes = realWordLen * 2
                if (pos + codeBytes + wordBytes > bytes.size) break
                val code = String(bytes, pos, codeBytes, Charsets.UTF_16LE)
                pos += codeBytes
                val word = String(bytes, pos, wordBytes, Charsets.UTF_16LE)
                pos += wordBytes
                val normalized = TextLexiconSupport.pinyinCode(code.trim().split(' '))
                addIfPinyin(entries, word, normalized, freq)
                continue
            }

            // 声母/韵母索引：每音节两字节。
            val code = StringBuilder(pinyinLen * 3)
            var mixed = false
            for (index in 0 until pinyinLen) {
                val initial = bytes[pos + index * 2].toInt() and 0xFF
                val final = bytes[pos + index * 2 + 1].toInt() and 0xFF
                if (initial == INITIAL_ENGLISH) {
                    mixed = true
                } else if (initial < INITIALS.size && final < FINALS.size) {
                    if (index > 0) code.append(' ')
                    code.append(INITIALS[initial]).append(FINALS[final])
                } else {
                    mixed = true
                }
            }
            pos += pinyinLen * 2
            val wordBytes = pinyinLen * 2
            if (pos + wordBytes > bytes.size) break
            val word = String(bytes, pos, wordBytes, Charsets.UTF_16LE)
            pos += wordBytes
            if (mixed) {
                // 含英文字母的混排词：拼音码不可用，按跳过处理。
                addIfPinyin(entries, word, "", freq)
            } else {
                addIfPinyin(entries, word, code.toString(), freq)
            }
            if (entries.size > MAX_ENTRIES) throw LexiconFormatException("词条数异常")
        }
        if (entries.isEmpty()) throw LexiconFormatException("没有解析出可用的拼音词条")
        return entries
    }

    private fun addIfPinyin(
        out: MutableList<RawBcdEntry>,
        word: String,
        code: String,
        freq: Int,
    ) {
        val w = word.trim()
        if (w.isEmpty() || code.isEmpty() || !TextLexiconSupport.containsCjk(w)) return
        out += RawBcdEntry(w, code, TextLexiconSupport.weightOf(freq))
    }

    private fun readUInt16(bytes: ByteArray, offset: Int): Int {
        if (offset + 2 > bytes.size) throw LexiconFormatException("数据提前结束")
        return (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }
}
