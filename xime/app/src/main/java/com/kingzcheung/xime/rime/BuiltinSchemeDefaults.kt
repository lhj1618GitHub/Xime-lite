package com.kingzcheung.xime.rime

import android.content.Context
import com.kingzcheung.xime.settings.SettingsPreferences
import com.kingzcheung.xime.util.FileLogger
import java.io.File

/**
 * 内置方案的手机适配修正。
 *
 * 内置方案包（rime-wubi release）按 PC 版发布，直接拿来用有几处不适配手机：
 *
 * 1. `menu/page_size: 5` —— 候选栏只会拿到 5 个候选，候选词短的时候一行填不满，
 *    右侧留一大片空白；
 * 2. 简体拼音（`pinyin_simp`）的 translator 没有 `spelling_hints` —— librime 只有在
 *    开启该配置时才会把候选读音当 comment 返回，于是「编码注释」打开也一片空白
 *    （九键方案自带 `spelling_hints`，所以九键有注释、简体拼音没有）；
 * 3. 只有 `spelling_hints` 还不够：librime 在 `spelling == preedit` 时会**丢掉**注释
 *    （`ScriptTranslation::Peek`）。单字母音节 `e/a/o/n/m` 的读音就是输入本身，
 *    这几个键出的候选旁永远没有注释；补 `always_show_comments: true` 才会显示。
 *
 * 这里按内容幂等修正（不靠"只跑一次"的记账，rime 目录被清理/换机恢复后照样生效），
 * 只改仍是方案包默认值的内容，用户自定义过的保留。
 */
internal object BuiltinSchemeDefaults {

    /** 候选栏每页候选数：与 [SettingsPreferences.DEFAULT_PAGE_SIZE] 保持一致。 */
    const val TARGET_PAGE_SIZE = 20

    /** 候选拼音注释长度上限（音节数）。 */
    const val SPELLING_HINTS = 9

    private const val KEY_VERSION = "builtin_scheme_defaults_version"
    private const val VERSION = 2
    private const val TAG = "BuiltinSchemeDefaults"

    /** 需要修正的内置方案：文件名 + 是否强制显示注释。 */
    private data class Target(val fileName: String, val alwaysShowComments: Boolean)

    private val TARGETS = listOf(
        // 简体拼音：spelling_hints + always_show_comments（单字母音节也要有注释）
        Target("pinyin_simp.schema.yaml", alwaysShowComments = true),
        // 九键：自带 spelling_hints，且注释同时被 T9 用来还原预编辑串，
        // 不能改成"永远显示"，只补缺失的 menu/page_size
        Target("t9_pinyin.schema.yaml", alwaysShowComments = false),
    )

    /** 就地修正用户数据目录里的内置方案文件；返回是否有改动。 */
    fun ensure(context: Context, rimeDir: File): Boolean {
        var changed = false
        for (target in TARGETS) {
            val file = File(rimeDir, target.fileName)
            if (!file.isFile) continue
            try {
                val before = file.readText()
                val after = patchSchemaYaml(
                    text = before,
                    pageSize = TARGET_PAGE_SIZE,
                    spellingHints = SPELLING_HINTS,
                    alwaysShowComments = target.alwaysShowComments,
                )
                if (after != before) {
                    file.writeText(after)
                    changed = true
                    FileLogger.i(TAG, "patched ${target.fileName}")
                }
            } catch (e: Exception) {
                FileLogger.e(TAG, "patch ${target.fileName} failed", e)
            }
        }
        if (changed) {
            SettingsPreferences.getPrefsPublic(context)
                .edit().putInt(KEY_VERSION, VERSION).apply()
        }
        return changed
    }

    /**
     * 纯文本改写，便于单元测试：
     * - `page_size: 5`（PC 默认）改成 [pageSize]，其它值不动；整份文件没有 page_size
     *   （九键就是这种）时补一段 `menu:`；
     * - translator 下缺 `spelling_hints` 就补；
     * - [alwaysShowComments] 为真时再补 `always_show_comments: true`。
     */
    fun patchSchemaYaml(
        text: String,
        pageSize: Int = TARGET_PAGE_SIZE,
        spellingHints: Int = SPELLING_HINTS,
        alwaysShowComments: Boolean = false,
    ): String {
        var out = text
        if (pageSize > 0) {
            out = Regex("(?m)^(\\s*)page_size:\\s*5(\\s*(?:#.*)?)$")
                .replace(out) { m -> "${m.groupValues[1]}page_size: $pageSize${m.groupValues[2]}" }
            if (!Regex("(?m)^\\s*page_size:").containsMatchIn(out)) {
                out = out.trimEnd() + "\n\nmenu:\n  page_size: $pageSize\n"
            }
        }
        val additions = buildList {
            if (spellingHints > 0 && !Regex("(?m)^\\s*spelling_hints:").containsMatchIn(out)) {
                add("spelling_hints: $spellingHints")
            }
            if (alwaysShowComments &&
                !Regex("(?m)^\\s*always_show_comments:").containsMatchIn(out)
            ) {
                add("always_show_comments: true")
            }
        }
        if (additions.isNotEmpty()) {
            val translator = Regex("(?m)^translator:\\s*$").find(out)
            if (translator != null) {
                val insertAt = translator.range.last + 1
                val block = additions.joinToString("") { "\n  $it" }
                out = out.substring(0, insertAt) + block + out.substring(insertAt)
            }
        }
        return out
    }
}
