package com.kingzcheung.xime.dictionary

import android.content.Context
import android.util.Log
import com.kingzcheung.xime.R
import com.kingzcheung.xime.i18n.tr
import com.kingzcheung.xime.settings.DictEntry
import com.kingzcheung.xime.settings.DictionaryHelper
import com.kingzcheung.xime.settings.RimeExportManager
import com.kingzcheung.xime.settings.SchemaManager
import com.kingzcheung.xime.settings.UserDictIoManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 词库备份：把用户攒下来的三类词条合并成**一个**文本词库，写入系统「下载」目录，
 * 随时可在「词库管理 → 导入词库」里原样再导入：
 *
 * 1. **导入词库**：`xime_import_*.dict.yaml`（外部词库转换来的派生词典）；
 * 2. **用户词库**：`<词典名>.userdb`（输入时自动积累的词条，经 JNI 读成文本码表）；
 * 3. **快捷短语**：`custom_phrase*.txt`（「快捷短语」页维护的码表）。
 *
 * 为什么不是直接打包派生词典：
 * - 派生词典是 app 内部格式（`name/sort/use_preset_vocabulary` 头 + 制表符词条），
 *   导入入口只认注册表里的格式，塞回去也进不来；
 * - 一个方案挂几本词库就有几个 `.dict.yaml`，用户拿到的应该是一份「能直接导入」的东西。
 *
 * 导出的行格式是 `词<TAB>拼音<TAB>词频`，音节用 `'` 连接（`ni'hao`）：制表符分列不会被
 * 拼音里的空格干扰，而且 libime 文本词库与通用拼音文本词库两个解析器都能认。
 * 重复词条不在这里合并（几十万条做去重表会顶到内存），导入管线本来就会按「词 + 码」去重。
 */
object DictExportManager {

    private const val TAG = "DictExport"

    /** rime 词典头结束标记，之后才是词条。 */
    private const val DICT_HEADER_END = "..."

    private const val DOWNLOAD_MIME = "text/plain"

    data class DictBackup(
        val fileName: String,
        /** 全部词条数（导入词库 + 用户词库 + 快捷短语）。 */
        val entryCount: Int,
        /** 导入词库（派生词典）的本数。 */
        val dictCount: Int,
        /** 用户词库的本数。 */
        val userDictCount: Int,
        /** 用户词库读到的词条数。 */
        val userDictEntryCount: Int,
        /** 快捷短语条数。 */
        val phraseCount: Int,
        val savedToDownloads: Boolean,
    )

    /** 导出文件名：`Xime词库备份-<yyyy-MM-dd-HHmm>.txt`，同一分钟内重复导出会覆盖同名文件。 */
    internal fun fileName(now: Long): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date(now))
        return "Xime词库备份-$stamp.txt"
    }

    /**
     * 派生词典的一行 `词<TAB>码<TAB>权重` 转成导出行 `词<TAB>码（音节用 ' 连接）<TAB>权重`。
     * 空行、注释行、列数不足或码为空的行返回 null（跳过）。
     */
    internal fun convertLine(line: String): String? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#")) return null
        val columns = trimmed.split('\t')
        if (columns.size < 2) return null
        val word = columns[0].trim()
        val rawCode = columns[1].trim()
        if (word.isEmpty() || rawCode.isEmpty()) return null
        val syllables = rawCode.replace('\'', ' ')
            .split(' ')
            .filter { it.isNotEmpty() }
        if (syllables.isEmpty()) return null
        val code = syllables.joinToString("'")
        val weight = columns.getOrNull(2)?.trim()?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        return "$word\t$code\t$weight"
    }

    /**
     * 把 [ids] 对应的派生词典合并写进 [out]，返回写入的词条数。
     *
     * 逐本流式读写：单词库几十万条也不在堆上留列表。
     */
    internal fun writeMerged(
        rimeDir: File,
        ids: List<String>,
        header: String,
        out: Appendable,
    ): Int {
        header.lineSequence().filter { it.isNotEmpty() }.forEach {
            out.append(it).append('\n')
        }
        var count = 0
        for (id in ids) {
            val file = File(rimeDir, "$id.dict.yaml")
            if (!file.isFile) continue
            var inEntries = false
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    if (!inEntries) {
                        if (line.trim() == DICT_HEADER_END) inEntries = true
                        continue
                    }
                    val converted = convertLine(line) ?: continue
                    out.append(converted).append('\n')
                    count++
                }
            }
        }
        return count
    }

    /** 快捷短语码表：rime 目录下的 `custom_phrase*.txt`（每套方案可能各一份）。 */
    internal fun quickPhraseFiles(rimeDir: File): List<File> {
        val files = rimeDir.listFiles() ?: return emptyList()
        return files
            .filter { it.isFile && it.name.startsWith("custom_phrase") && it.name.endsWith(".txt") }
            .sortedBy { it.name }
    }

    /**
     * 用户词库（`<词典名>.userdb`）的词条。
     *
     * 主路径是 JNI 把 leveldb 遍历成文本码表（librime 没有"读词条"的 C 接口）；
     * 引擎没起来时（比如冷启动只进了设置页）读不到，退回去读 `sync/<安装ID>/<词典名>.userdb.txt`
     * 快照——那是上次同步时导出的同一份文本码表，宁可拿旧一点的数据也别静默丢。
     */
    private fun loadUserDictEntries(context: Context, rimeDir: File): Pair<Int, List<DictEntry>> {
        val dicts = UserDictIoManager.list(context)
        if (dicts.isEmpty()) return 0 to emptyList()
        val entries = ArrayList<DictEntry>()
        var readDicts = 0
        for (dict in dicts) {
            val fromEngine = runCatching { UserDictIoManager.readEntries(dict.name) }
                .getOrDefault(emptyList())
            val rows = fromEngine.ifEmpty { readSyncSnapshot(rimeDir, dict.name) }
            if (rows.isEmpty()) continue
            readDicts++
            entries += rows
        }
        return readDicts to entries
    }

    /** `sync/<installation_id>/<词典名>.userdb.txt` 里的词条（没有快照返回空）。 */
    internal fun readSyncSnapshot(rimeDir: File, dictName: String): List<DictEntry> {
        val syncDir = File(rimeDir, "sync")
        val dirs = syncDir.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        for (dir in dirs) {
            val snapshot = File(dir, "$dictName.userdb.txt")
            if (!snapshot.isFile) continue
            val rows = runCatching {
                DictionaryHelper.parseCodeTable(snapshot.readText(Charsets.UTF_8))
            }.getOrDefault(emptyList())
            if (rows.isNotEmpty()) return rows
        }
        return emptyList()
    }

    /** 把词条列表写成导出格式（`词<TAB>拼音<TAB>词频`），返回写入条数。 */
    internal fun writeEntries(entries: List<DictEntry>, out: Appendable): Int {
        var count = 0
        for (entry in entries) {
            val line = convertLine(
                "${entry.word}\t${entry.code}\t${entry.weight ?: 1}"
            ) ?: continue
            out.append(line).append('\n')
            count++
        }
        return count
    }

    /**
     * 把三类词条（导入词库 / 用户词库 / 快捷短语）合并导出到「下载」目录。
     *
     * 三类全空时返回失败（消息为「还没有可备份的词库…」，UI 直接展示）。
     */
    suspend fun export(context: Context): Result<DictBackup> = runCatching {
        val rimeDir = SchemaManager.getRimeDir(context)
        val records = ImportedDictManager.list(context)
            .filter { File(rimeDir, "${it.id}.dict.yaml").isFile }
        val (userDictCount, userDictEntries) = loadUserDictEntries(context, rimeDir)
        val phraseFiles = quickPhraseFiles(rimeDir)
        // 直接按码表解析：快捷短语文件本身就是 `词\t码\t权重` 文本，跳开方案解析更稳
        val phrases = phraseFiles.flatMap { file ->
            runCatching {
                DictionaryHelper.parseCodeTable(file.readText(Charsets.UTF_8))
            }.getOrDefault(emptyList())
        }
        if (records.isEmpty() && userDictEntries.isEmpty() && phrases.isEmpty()) {
            throw IllegalStateException(tr(R.string.s_meiyoukebeifendeciku))
        }

        val now = System.currentTimeMillis()
        val name = fileName(now)
        val header = buildString {
            append("# Xime 词库备份\n")
            append("# 生成时间：")
            append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now)))
            append('\n')
            append("# 导入词库：")
            append(
                if (records.isEmpty()) "无"
                else "${records.joinToString("、") { it.displayName }}（共 ${records.size} 个词库）"
            )
            append('\n')
            append("# 用户词库：")
            append(if (userDictCount == 0) "无" else "$userDictCount 个（${userDictEntries.size} 条）")
            append('\n')
            append("# 快捷短语：")
            append(if (phrases.isEmpty()) "无" else "${phrases.size} 条")
            append('\n')
            append("# 格式：每行「词 拼音 词频」，拼音音节用 ' 分隔；")
            append("可直接在「词库管理 → 导入词库」里重新导入\n")
        }

        val temp = File(context.cacheDir, name)
        try {
            var derivativeCount = 0
            val entryCount = temp.bufferedWriter(Charsets.UTF_8).use { writer ->
                derivativeCount = writeMerged(rimeDir, records.map { it.id }, header, writer)
                derivativeCount += writeEntries(userDictEntries, writer)
                derivativeCount + writeEntries(phrases, writer)
            }
            if (entryCount <= 0) {
                throw IllegalStateException(tr(R.string.s_meiyoukebeifendeciku))
            }
            val saved = try {
                RimeExportManager.saveFileToDownloads(context, temp, name, DOWNLOAD_MIME)
            } catch (e: Exception) {
                Log.e(TAG, "save dict backup failed", e)
                false
            }
            if (!saved) {
                throw IllegalStateException(tr(R.string.s_xierudaoxiazaimulushibai))
            }
            Log.i(
                TAG,
                "dict backup ok entries=$entryCount dicts=${records.size} " +
                    "userDicts=$userDictCount phrases=${phrases.size} file=$name"
            )
            DictBackup(
                fileName = name,
                entryCount = entryCount,
                dictCount = records.size,
                userDictCount = userDictCount,
                userDictEntryCount = userDictEntries.size,
                phraseCount = phrases.size,
                savedToDownloads = true,
            )
        } finally {
            temp.delete()
        }
    }
}
