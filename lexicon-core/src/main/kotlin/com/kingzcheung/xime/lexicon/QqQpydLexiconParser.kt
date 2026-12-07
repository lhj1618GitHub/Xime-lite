package com.kingzcheung.xime.lexicon

/**
 * QQ 拼音分类词库（.qpyd，QQ 拼音 6.0 以下）解析器。
 *
 * 结构（与 nopdan 的格式笔记、深蓝词库转换一致）：
 * - 0x38: UInt32 压缩数据起始偏移；
 * - 0x44: UInt32 词条数；
 * - 压缩段是标准 zlib 流，解压后前半部分每 10 字节一条索引：
 *   [0] 编码字节长（ASCII，`'` 分隔音节）、[1] 词字节长、
 *   [2..5] 固定 0x3F800000、[6..9] UInt32 词条在解压数据里的偏移；
 * - 词条本体紧跟索引区：ASCII 编码 + UTF-16LE 词。
 */
object QqQpydLexiconParser : LexiconParser {

    override val id: String = "qq-qpyd"
    override val displayName: String = "QQ 拼音分类词库"
    override val extensions: List<String> = listOf(".qpyd")
    override val maxBytes: Int = 32 * 1024 * 1024

    internal const val DEFAULT_WEIGHT = 1

    override fun looksLike(bytes: ByteArray): Boolean {
        if (bytes.size < 0x48) return false
        val zipStart = readUInt32(bytes, 0x38).toLong()
        val count = readUInt32(bytes, 0x44)
        return zipStart in 0x48 until bytes.size.toLong() && count in 1..500_000
    }

    override fun parse(fileName: String, bytes: ByteArray): ParsedLexicon {
        val raw = QqQpydBinaryParser.parse(bytes)
        val built = TextLexiconSupport.build(
            raw.entries.map { TextLexiconSupport.Row(it.word, it.code) }
        )
        return ParsedLexicon(
            formatId = id,
            formatName = displayName,
            codeSystem = LexiconCodeSystem.PINYIN,
            entries = built.entries,
            skipped = built.skipped + raw.dropped,
            duplicates = built.duplicates,
        )
    }

    private fun readUInt32(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
}

/** 解析后的一行原始词条。 */
internal data class RawQpydEntry(val word: String, val code: String)

/** 解析结果：有效词条 + 被跳过的（英文词、非法编码等）。 */
internal data class QpydParseResult(val entries: List<RawQpydEntry>, val dropped: Int = 0)

/** .qpyd 二进制读取；失败统一转成 [LexiconFormatException]。 */
internal object QqQpydBinaryParser {

    private const val OFFSET_ZIP_START = 0x38
    private const val OFFSET_COUNT = 0x44
    private const val INDEX_SIZE = 10
    private const val MAX_ENTRIES = 500_000
    private const val MAX_CODE_LEN = 128
    private const val MAX_WORD_BYTES = 256
    private const val MAX_INFLATED = 96 * 1024 * 1024

    fun parse(bytes: ByteArray): QpydParseResult {
        if (bytes.size < 0x48) throw LexiconFormatException("文件太小，不是有效的 .qpyd")
        return try {
            parseInternal(bytes)
        } catch (e: LexiconFormatException) {
            throw e
        } catch (e: Exception) {
            throw LexiconFormatException("解析 .qpyd 失败：${e.message ?: "格式不完整"}")
        }
    }

    private fun parseInternal(bytes: ByteArray): QpydParseResult {
        val zipStart = readUInt32(bytes, OFFSET_ZIP_START)
        val count = readUInt32(bytes, OFFSET_COUNT)
        if (zipStart !in 0x48 until bytes.size) {
            throw LexiconFormatException("压缩数据偏移异常：$zipStart")
        }
        if (count !in 1..MAX_ENTRIES) throw LexiconFormatException("词条数异常：$count")

        val inflated = inflate(bytes, zipStart)
        val indexEnd = count.toLong() * INDEX_SIZE
        if (inflated.size < indexEnd) throw LexiconFormatException("索引区被截断")

        val entries = ArrayList<RawQpydEntry>(count)
        var dropped = 0
        repeat(count) { i ->
            val base = i * INDEX_SIZE
            val codeLen = inflated[base].toInt() and 0xFF
            val wordLen = inflated[base + 1].toInt() and 0xFF
            val offset = readUInt32(inflated, base + 6)
            if (codeLen == 0 || codeLen > MAX_CODE_LEN ||
                wordLen == 0 || wordLen > MAX_WORD_BYTES
            ) {
                throw LexiconFormatException("词条索引异常")
            }
            if (offset < 0 || offset.toLong() + codeLen + wordLen > inflated.size) {
                throw LexiconFormatException("词条偏移越界")
            }
            val code = String(inflated, offset, codeLen, Charsets.US_ASCII)
            val word = String(inflated, offset + codeLen, wordLen, Charsets.UTF_16LE)
            val normalized = TextLexiconSupport.pinyinCode(
                code.replace("'", " ").split(' ').filter { it.isNotEmpty() }
            )
            if (normalized.isNotEmpty() && TextLexiconSupport.containsCjk(word)) {
                entries += RawQpydEntry(word.trim(), normalized)
            } else {
                dropped++
            }
        }
        return QpydParseResult(entries, dropped)
    }

    private fun inflate(bytes: ByteArray, start: Int): ByteArray {
        val inflater = java.util.zip.Inflater()
        val out = java.io.ByteArrayOutputStream(bytes.size)
        try {
            inflater.setInput(bytes, start, bytes.size - start)
            val buffer = ByteArray(64 * 1024)
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_INFLATED) throw LexiconFormatException("解压数据过大")
                }
            }
        } finally {
            inflater.end()
        }
        return out.toByteArray()
    }

    private fun readUInt32(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) throw LexiconFormatException("文件头不完整")
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }
}
