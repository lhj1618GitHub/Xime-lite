package com.kingzcheung.xime.lexicon

import com.github.luben.zstd.ZstdInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption

/**
 * Fcitx5 / libime 二进制拼音词库（`.dict`）解析器。
 *
 * 文件布局（libime `pinyin/pinyindictionary.cpp`）：
 * - 0x00: Big-Endian Int32 magic `0x000fc613`；
 * - 0x04: Big-Endian Int32 版本，1 = 未压缩，2 = zstd 压缩（可多帧）；
 * - 0x08: `DATrie<float>` 序列化数据。
 *
 * DATrie 布局（libime `core/datrie.cpp`）：
 * `[be32 tailLen][be32 nodeCount][tail][nodeCount * (be32 base, be32 check)]
 * [be32 bheadF/bheadC/bheadO][nodeCount * (u8 sibling, u8 child)][blockCount * 20B]`，
 * 其中 blockCount = nodeCount / 256。
 *
 * 键为「每音节 2 字节拼音编码 + '!' + UTF-8 汉字」，值为 float 词频。
 *
 * **内存策略**：这类词库解压后动辄上百 MB、几十万到上百万条词条。整块读进
 * 堆里（byte[] + tail 副本 + 词条列表）在 256 MB 堆的设备上必然 OOM，所以：
 * 1. zstd 解压直接落临时文件，再 `mmap` 成只读 [ByteBuffer]，堆里不留副本；
 * 2. DATrie 的数组不预加载，按节点随机读取文件页缓存；
 * 3. 词条经 [LexiconEntrySink] 逐条流出（写到派生词典），不构造全量列表；
 * 4. 去重用只存 64 位指纹的 [LongHashSet]，不再为每条词条留一个字符串键。
 */
object LibimeBinLexiconParser : LexiconParser {

    override val id: String = "libimebin"
    override val displayName: String = "Fcitx5/libime 二进制词库"
    override val extensions: List<String> = listOf(".dict")
    override val maxBytes: Int = 64 * 1024 * 1024

    /** 只认完整 8 字节头 + libime magic，避免别的 `.dict` 被误认为 libime 词库。 */
    override fun looksLike(bytes: ByteArray): Boolean =
        bytes.size >= LibimeBinFormat.HEADER_BYTES &&
            LibimeBinFormat.readMagic(bytes) == LibimeBinFormat.MAGIC

    override fun parse(fileName: String, bytes: ByteArray): ParsedLexicon {
        val entries = ArrayList<LexiconEntry>()
        val stats = parseStreaming(
            fileName = fileName,
            bytes = bytes,
            workDir = LibimeBinFormat.fallbackWorkDir(),
            sink = LexiconEntrySink { entries += it },
        )
        return ParsedLexicon(
            formatId = id,
            formatName = displayName,
            codeSystem = LexiconCodeSystem.PINYIN,
            entries = entries,
            skipped = stats.skipped,
            duplicates = stats.duplicates,
        )
    }

    override fun parseStreaming(
        fileName: String,
        bytes: ByteArray,
        workDir: File,
        sink: LexiconEntrySink,
    ): LexiconStreamResult = LibimeBinFormat.withDatrie(bytes, workDir) { datrie ->
        val counts = stream(CedarFloatTrie.load(datrie).entries(), sink)
        LexiconStreamResult(
            formatId = id,
            formatName = displayName,
            codeSystem = LexiconCodeSystem.PINYIN,
            entryCount = counts.entryCount,
            skipped = counts.skipped,
            duplicates = counts.duplicates,
        )
    }

    internal data class Conversion(
        val entries: List<LexiconEntry>,
        val skipped: Int,
        val duplicates: Int,
    )

    internal data class Counts(
        val entryCount: Int,
        val skipped: Int,
        val duplicates: Int,
    )

    /** 收集版本，单测用；正式导入走 [parseStreaming]。 */
    internal fun convert(raw: Sequence<Pair<ByteArray, Float>>): Conversion {
        val entries = ArrayList<LexiconEntry>()
        val counts = stream(raw, LexiconEntrySink { entries += it })
        return Conversion(entries, counts.skipped, counts.duplicates)
    }

    /**
     * DATrie 键值 -> Rime 词条，逐条喂给 [sink]。
     *
     * 键必须是「偶数个拼音字节 + '!' + 非空汉字」；音节解不出、键结构不对的整条跳过。
     */
    internal fun stream(raw: Sequence<Pair<ByteArray, Float>>, sink: LexiconEntrySink): Counts {
        val seen = LongHashSet()
        var skipped = 0
        var duplicates = 0
        var count = 0

        for ((key, value) in raw) {
            var separator = -1
            for (index in key.indices) {
                if (key[index] == HANZI_SEPARATOR) {
                    separator = index
                    break
                }
            }
            if (separator <= 0 || separator % 2 != 0 || separator == key.size - 1) {
                skipped++
                continue
            }
            val word = String(key, separator + 1, key.size - separator - 1, Charsets.UTF_8)
            val syllables = LibimePinyinTable.decodeFullPinyin(key, separator)
            if (word.isEmpty() || syllables == null) {
                skipped++
                continue
            }
            if (!seen.add(fingerprint(word, syllables))) {
                duplicates++
                continue
            }
            sink.accept(LexiconEntry(word = word, code = syllables.joinToString(" "), weight = weightOf(value)))
            count++
        }
        return Counts(count, skipped, duplicates)
    }

    /** 「词 + 码」的 64 位指纹；不拼接字符串，避免每条词条多分配一次码串。 */
    private fun fingerprint(word: String, syllables: List<String>): Long {
        var hash = FNV_OFFSET
        for (char in word) {
            hash = (hash xor char.code.toLong()) * FNV_PRIME
        }
        hash = (hash xor SEPARATOR_SALT) * FNV_PRIME
        for (syllable in syllables) {
            for (char in syllable) {
                hash = (hash xor char.code.toLong()) * FNV_PRIME
            }
            hash = (hash xor SYLLABLE_SALT) * FNV_PRIME
        }
        return hash
    }

    /** libime 存 float 词频；非正/非有限值视为没有词频，用默认权重。 */
    private fun weightOf(value: Float): Int {
        if (!value.isFinite() || value <= 1f) return DEFAULT_WEIGHT
        return value.toInt().coerceAtMost(MAX_WEIGHT)
    }

    private const val DEFAULT_WEIGHT = 1
    private const val MAX_WEIGHT = 1_000_000
    private const val FNV_OFFSET = -3750763034362895579L
    private const val FNV_PRIME = 1099511628211L
    private const val SEPARATOR_SALT = 0x1FL
    private const val SYLLABLE_SALT = 0x20L
    private val HANZI_SEPARATOR = '!'.code.toByte()
}

/** libime 二进制容器头读取、zstd 解压与临时文件映射。 */
internal object LibimeBinFormat {

    const val MAGIC: Int = 0x000fc613
    const val HEADER_BYTES: Int = 8

    private const val VERSION_LEGACY = 1
    private const val VERSION_ZSTD = 2
    private const val MAX_DATRIE_BYTES = 256L * 1024 * 1024
    private const val ZSTD_BUFFER_BYTES = 64 * 1024

    fun readMagic(bytes: ByteArray): Int =
        if (bytes.size >= 4) readInt32BigEndian(bytes, 0) else 0

    /** 校验文件头并返回未压缩的 DATrie 字节流（单测/小文件用，大词库走 [withDatrie]）。 */
    fun readDatrie(bytes: ByteArray): ByteArray {
        val version = versionOf(bytes)
        return when (version) {
            VERSION_LEGACY -> bytes.copyOfRange(HEADER_BYTES, bytes.size)
            else -> unzstd(bytes, HEADER_BYTES)
        }
    }

    /**
     * 把 DATrie 落到 [workDir] 下的临时文件再映射成只读 [ByteBuffer]。
     *
     * 堆里只留 [bytes] 本身（≤ 64 MB 上限），解压结果与节点数组都以文件页
     * 缓存的形式访问，不会再占一份等效大小的 java 堆。
     */
    fun <T> withDatrie(bytes: ByteArray, workDir: File, block: (ByteBuffer) -> T): T {
        val version = versionOf(bytes)
        val work = createWorkFile(workDir)
        try {
            when (version) {
                VERSION_LEGACY -> writeRaw(bytes, work)
                else -> unzstdToFile(bytes, work)
            }
            if (work.length() < HEADER_BYTES) corrupt("libime 词库解压后为空")
            val channel = FileChannel.open(work.toPath(), StandardOpenOption.READ)
            val mapped = try {
                channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size())
            } finally {
                channel.close()
            }
            return block(mapped)
        } finally {
            // Linux/Android 上映射仍在时删除文件是安全的：页缓存在映射释放前保持有效。
            runCatching { work.delete() }
        }
    }

    /** 解析器自带的兜底临时目录（单测或没有 cacheDir 的场景）。 */
    fun fallbackWorkDir(): File =
        File(System.getProperty("java.io.tmpdir") ?: ".").takeIf { it.isDirectory } ?: File(".")

    private fun versionOf(bytes: ByteArray): Int {
        if (bytes.size < HEADER_BYTES) {
            corrupt("文件太小，不是有效的 libime 二进制词库")
        }
        val magic = readInt32BigEndian(bytes, 0)
        if (magic != MAGIC) {
            corrupt("不是 libime 二进制词库：magic=0x%08x".format(magic))
        }
        return when (val version = readInt32BigEndian(bytes, 4)) {
            VERSION_LEGACY, VERSION_ZSTD -> version
            else -> corrupt("不支持的 libime 二进制版本：${version.toLong() and 0xffffffffL}")
        }
    }

    private fun createWorkFile(workDir: File): File {
        val dir = workDir.takeIf { it.isDirectory || runCatching { it.mkdirs() }.getOrDefault(false) }
            ?: fallbackWorkDir()
        return try {
            Files.createTempFile(dir.toPath(), "xime-libime-", ".datrie").toFile()
        } catch (e: IOException) {
            File(dir, "xime-libime-${System.nanoTime()}.datrie").also { it.createNewFile() }
        }
    }

    private fun writeRaw(bytes: ByteArray, target: File) {
        try {
            FileOutputStream(target).use { out ->
                out.write(bytes, HEADER_BYTES, bytes.size - HEADER_BYTES)
            }
        } catch (e: IOException) {
            corrupt("libime 词库写入临时文件失败：${e.message ?: "磁盘不可写"}")
        }
    }

    /** 解压时直接写文件；超过上限立刻中止，避免磁盘被写爆。 */
    private fun unzstdToFile(bytes: ByteArray, target: File) {
        try {
            ZstdInputStream(
                ByteArrayInputStream(bytes, HEADER_BYTES, bytes.size - HEADER_BYTES),
            ).setContinuous(true).use { stream ->
                FileOutputStream(target).use { out ->
                    val buffer = ByteArray(ZSTD_BUFFER_BYTES)
                    var total = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_DATRIE_BYTES) {
                            corrupt("libime 词库解压后超过上限：$MAX_DATRIE_BYTES 字节")
                        }
                        out.write(buffer, 0, read)
                    }
                }
            }
        } catch (e: LexiconFormatException) {
            throw e
        } catch (e: IOException) {
            corrupt("zstd 解压失败：${e.message ?: "压缩数据损坏"}")
        } catch (e: RuntimeException) {
            corrupt("zstd 解压失败：${e.message ?: "压缩数据损坏"}")
        } catch (e: UnsatisfiedLinkError) {
            corrupt("当前设备缺少 zstd 运行库：${e.message ?: "native 加载失败"}")
        }
    }

    private fun unzstd(bytes: ByteArray, offset: Int): ByteArray {
        try {
            ZstdInputStream(
                ByteArrayInputStream(bytes, offset, bytes.size - offset),
            ).setContinuous(true).use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(ZSTD_BUFFER_BYTES)
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    if (out.size().toLong() + read > MAX_DATRIE_BYTES) {
                        corrupt("libime 词库解压后超过上限：$MAX_DATRIE_BYTES 字节")
                    }
                    out.write(buffer, 0, read)
                }
                return out.toByteArray()
            }
        } catch (e: LexiconFormatException) {
            throw e
        } catch (e: IOException) {
            corrupt("zstd 解压失败：${e.message ?: "压缩数据损坏"}")
        } catch (e: RuntimeException) {
            corrupt("zstd 解压失败：${e.message ?: "压缩数据损坏"}")
        } catch (e: UnsatisfiedLinkError) {
            corrupt("当前设备缺少 zstd 运行库：${e.message ?: "native 加载失败"}")
        }
    }

    private fun readInt32BigEndian(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xff) shl 24) or
            ((bytes[offset + 1].toInt() and 0xff) shl 16) or
            ((bytes[offset + 2].toInt() and 0xff) shl 8) or
            (bytes[offset + 3].toInt() and 0xff)
}

/**
 * libime `DATrie<float>` 的只读移植（cedar 双数组 Trie），数组直接读映射文件。
 *
 * 只保留 Load / Enumerate 路径：构建期的 block 链表与 bhead 只校验长度后跳过，
 * 遍历只用 `base`、`check`、`sibling`、`child` 与 `tail`。
 */
internal class CedarFloatTrie private constructor(
    private val data: ByteBuffer,
    private val nodeCount: Int,
    private val tailBase: Int,
    private val tailLength: Int,
    private val nodesBase: Int,
    private val flagsBase: Int,
) {

    private class Cursor(
        var index: Int = 0,
        var offset: Int = 0,
        var length: Int = 0,
    )

    /** 按 cedar 的 DFS 顺序枚举全部键值；值保存的是 float 位模式。 */
    fun entries(): Sequence<Pair<ByteArray, Float>> = sequence {
        val cursor = Cursor()
        val maxSteps = nodeCount.toLong() * 4L + 1024L
        var steps = 0L
        var raw = begin(cursor)
        while (raw != NO_PATH) {
            if (raw != NO_VALUE) {
                yield(suffix(cursor) to Float.fromBits(raw))
            }
            if (++steps > maxSteps) {
                corrupt("DATrie 遍历没有终止，数据可能已损坏")
            }
            raw = next(cursor)
        }
    }

    private fun begin(cursor: Cursor): Int {
        var from = cursor.index
        var nodeBase = if (cursor.offset != 0) -cursor.offset else baseAt(from)
        if (nodeBase >= 0) {
            var label = childAt(from)
            if (from == 0) {
                label = siblingAt(nodeBase xor label)
                if (label == 0) return NO_PATH
            }
            while (label != 0 && nodeBase >= 0) {
                from = nodeBase xor label
                nodeBase = baseAt(from)
                label = childAt(from)
                if (++cursor.length > MAX_KEY_BYTES) {
                    corrupt("DATrie 键长度异常")
                }
            }
            if (nodeBase >= 0) {
                cursor.index = from
                return baseAt(nodeBase xor label)
            }
        }
        cursor.index = from
        val tailLength = strLen(-nodeBase)
        cursor.offset = -nodeBase + tailLength
        cursor.length += tailLength
        return loadTailValue(-nodeBase + tailLength + 1)
    }

    private fun next(cursor: Cursor): Int {
        var label = 0
        if (cursor.offset != 0) {
            val offset = cursor.offset
            cursor.offset = 0
            cursor.length -= offset - (-baseAt(cursor.index))
        } else {
            label = siblingAt(baseAt(cursor.index))
        }
        while (label == 0 && !(cursor.offset == 0 && cursor.index == 0)) {
            label = siblingAt(cursor.index)
            cursor.index = checkAt(cursor.index)
            if (--cursor.length < 0) {
                corrupt("DATrie 回溯越界，数据可能已损坏")
            }
        }
        if (label == 0) return NO_PATH
        cursor.index = baseAt(cursor.index) xor label
        cursor.length++
        return begin(cursor)
    }

    private fun suffix(cursor: Cursor): ByteArray {
        var length = cursor.length
        if (length !in 0..MAX_KEY_BYTES) {
            corrupt("DATrie 键长度异常：$length")
        }
        val key = ByteArray(length)
        var to = cursor.index
        val offset = cursor.offset
        if (offset != 0) {
            var segment = strLen(-baseAt(to))
            if (length > segment) {
                length -= segment
            } else {
                segment = length
                length = 0
            }
            val start = offset - segment
            if (start < 0 || start + segment > tailLength) {
                corrupt("DATrie tail 越界")
            }
            for (index in 0 until segment) {
                key[length + index] = tailByte(start + index)
            }
        }
        while (length > 0) {
            length--
            val from = checkAt(to)
            key[length] = (baseAt(from) xor to).toByte()
            to = from
        }
        return key
    }

    private fun strLen(offset: Int): Int {
        if (offset < 0 || offset >= tailLength) {
            corrupt("DATrie tail 偏移越界：$offset")
        }
        var length = 0
        while (offset + length < tailLength) {
            if (tailByte(offset + length).toInt() == 0) return length
            length++
        }
        corrupt("DATrie tail 字符串未结束")
    }

    private fun loadTailValue(offset: Int): Int {
        if (offset < 0 || offset + VALUE_SIZE > tailLength) {
            corrupt("DATrie tail 词频越界：$offset")
        }
        return (tailByte(offset).toInt() and 0xff) or
            ((tailByte(offset + 1).toInt() and 0xff) shl 8) or
            ((tailByte(offset + 2).toInt() and 0xff) shl 16) or
            ((tailByte(offset + 3).toInt() and 0xff) shl 24)
    }

    private fun tailByte(offset: Int): Byte = data.get(tailBase + offset)

    private fun baseAt(node: Int): Int =
        if (node in 0 until nodeCount) data.getInt(nodesBase + node * 8) else corrupt("DATrie 节点越界：$node")

    private fun checkAt(node: Int): Int =
        if (node in 0 until nodeCount) data.getInt(nodesBase + node * 8 + 4) else corrupt("DATrie 节点越界：$node")

    /** 每个节点两个字节，按 (sibling, child) 交错存放。 */
    private fun siblingAt(node: Int): Int =
        if (node in 0 until nodeCount) data.get(flagsBase + node * 2).toInt() and 0xff else corrupt("DATrie 节点越界：$node")

    private fun childAt(node: Int): Int =
        if (node in 0 until nodeCount) data.get(flagsBase + node * 2 + 1).toInt() and 0xff else corrupt("DATrie 节点越界：$node")

    companion object {
        private const val VALUE_SIZE = 4
        private const val NO_VALUE = 0x7fc00001
        private const val NO_PATH = 0x7fc00002
        private const val BLOCK_SIZE = 256
        private const val BLOCK_BYTES = 20
        private const val MAX_NODES = 8 * 1024 * 1024
        private const val MAX_TAIL_BYTES = 64 * 1024 * 1024
        private const val MAX_KEY_BYTES = 4096

        /** 读取 DATrie 序列化数据；长度或节点数不符立即失败。 */
        fun load(data: ByteBuffer): CedarFloatTrie {
            if (data.capacity() < 8) corrupt("DATrie 数据提前结束")
            val tailLength = data.getInt(0)
            val nodeCount = data.getInt(4)

            if (tailLength < VALUE_SIZE || tailLength > MAX_TAIL_BYTES) {
                corrupt("DATrie tail 长度异常：$tailLength")
            }
            if (nodeCount < BLOCK_SIZE || nodeCount % BLOCK_SIZE != 0 || nodeCount > MAX_NODES) {
                corrupt("DATrie 节点数异常：$nodeCount")
            }
            val blockCount = nodeCount / BLOCK_SIZE
            val expected = 8L + tailLength.toLong() +
                nodeCount.toLong() * 8L + 12L +
                nodeCount.toLong() * 2L + blockCount.toLong() * BLOCK_BYTES
            if (expected != data.capacity().toLong()) {
                corrupt("DATrie 长度不符：期望 $expected 字节，实际 ${data.capacity()} 字节")
            }

            val nodesBase = 8 + tailLength
            // bheadF/bheadC/bheadO（12 字节）只用于构建期节点分配，遍历不读取。
            val flagsBase = nodesBase + nodeCount * 8 + 12
            return CedarFloatTrie(
                data = data,
                nodeCount = nodeCount,
                tailBase = 8,
                tailLength = tailLength,
                nodesBase = nodesBase,
                flagsBase = flagsBase,
            )
        }
    }
}

/**
 * libime 拼音编码表（`libime/pinyin/pinyindata.cpp` 规范条目）的解码方向。
 *
 * 每个音节存成 (声母, 韵母) 两个字符，取值从 'A' 起按 libime 枚举顺序编号。
 * `Letter_A..Letter_Z` 韵母对应大写单字母；Rime 拼音码统一小写，这里直接给小写。
 */
internal object LibimePinyinTable {

    private const val INITIAL_BASE = 65
    private const val FINAL_BASE = 65

    private val INITIALS = arrayOf(
        "b", "p", "m", "f", "d", "t", "n", "l", "g", "k", "h", "j", "q", "x", "zh", "ch", "sh", "r",
        "z", "c", "s", "y", "w", "",
    )

    private val FINALS = arrayOf(
        "a", "ai", "an", "ang", "ao", "e", "ei", "en", "eng", "er", "o", "ong", "ou", "i", "ia", "ie",
        "iao", "iu", "ian", "in", "iang", "ing", "iong", "u", "ua", "uo", "uai", "ui", "uan", "un",
        "uang", "v", "ve", "ue", "ng", "", "a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k",
        "l", "m", "n", "o", "p", "q", "r", "s", "t", "u", "v", "w", "x", "y", "z",
    )

    /** 解出全部音节；任一音节无法识别时返回 null（整条词目应跳过）。 */
    fun decodeFullPinyin(data: ByteArray, length: Int): List<String>? {
        if (length <= 0 || length % 2 != 0) return null
        val syllables = ArrayList<String>(length / 2)
        var offset = 0
        while (offset < length) {
            val initial = data[offset].toInt() and 0xff
            val final = data[offset + 1].toInt() and 0xff
            val syllable = initialText(initial) + finalText(final)
            if (syllable.isEmpty()) return null
            syllables += syllable
            offset += 2
        }
        return syllables
    }

    private fun initialText(value: Int): String {
        val index = value - INITIAL_BASE
        return if (index in INITIALS.indices) INITIALS[index] else ""
    }

    private fun finalText(value: Int): String {
        val index = value - FINAL_BASE
        return if (index in FINALS.indices) FINALS[index] else ""
    }
}

private fun corrupt(message: String): Nothing = throw LexiconFormatException(message)
