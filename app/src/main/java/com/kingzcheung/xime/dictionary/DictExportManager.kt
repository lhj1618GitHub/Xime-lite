package com.kingzcheung.xime.dictionary

import android.content.Context
import android.util.Log
import com.kingzcheung.xime.R
import com.kingzcheung.xime.i18n.tr
import com.kingzcheung.xime.settings.RimeExportManager
import com.kingzcheung.xime.settings.SchemaManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 词库备份：把「导入词库」生成的派生词典（`xime_import_*.dict.yaml`）合并成**一个**
 * 文本词库，写入系统「下载」目录，随时可在「词库管理 → 导入词库」里原样再导入。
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
        val entryCount: Int,
        val dictCount: Int,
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

    /**
     * 合并所有派生词典导出到「下载」目录。
     *
     * 没有可导出的词库时返回失败（消息为「还没有可备份的词库…」，UI 直接展示）。
     */
    suspend fun export(context: Context): Result<DictBackup> = runCatching {
        val rimeDir = SchemaManager.getRimeDir(context)
        val records = ImportedDictManager.list(context)
            .filter { File(rimeDir, "${it.id}.dict.yaml").isFile }
        if (records.isEmpty()) {
            throw IllegalStateException(tr(R.string.s_meiyoukebeifendeciku))
        }

        val now = System.currentTimeMillis()
        val name = fileName(now)
        val header = buildString {
            append("# Xime 词库备份\n")
            append("# 生成时间：")
            append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now)))
            append('\n')
            append("# 来源：")
            append(records.joinToString("、") { it.displayName })
            append("（共 ")
            append(records.size)
            append(" 个词库）\n")
            append("# 格式：每行「词 拼音 词频」，拼音音节用 ' 分隔；")
            append("可直接在「词库管理 → 导入词库」里重新导入\n")
        }

        val temp = File(context.cacheDir, name)
        try {
            val entryCount = temp.bufferedWriter(Charsets.UTF_8).use { writer ->
                writeMerged(rimeDir, records.map { it.id }, header, writer)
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
            Log.i(TAG, "dict backup ok entries=$entryCount dicts=${records.size} file=$name")
            DictBackup(
                fileName = name,
                entryCount = entryCount,
                dictCount = records.size,
                savedToDownloads = true,
            )
        } finally {
            temp.delete()
        }
    }
}