package com.kingzcheung.xime.rime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内置方案配置修正测试（纯 JVM）。
 *
 * 覆盖：方案包的 `page_size: 5` 替换、`spelling_hints` 补写、已经改过/已存在时不动。
 */
class BuiltinSchemeDefaultsTest {

    private val pinyinSnippet = """
        translator:
          dictionary: pinyin_simp
          preedit_format:
            - xform/([nl])v/${'$'}1ü/

        menu:
          page_size: 5

        punctuator:
          import_preset: default
    """.trimIndent()

    @Test
    fun pageSizeFiveIsRaised() {
        val out = BuiltinSchemeDefaults.patchSchemaYaml(pinyinSnippet)
        assertTrue(out.contains("page_size: 20"))
        assertFalse(out.contains("page_size: 5"))
    }

    @Test
    fun spellingHintsInsertedUnderTranslator() {
        val out = BuiltinSchemeDefaults.patchSchemaYaml(pinyinSnippet)
        assertTrue(out.contains("translator:\n  spelling_hints: 9\n  dictionary: pinyin_simp"))
    }

    @Test
    fun existingSpellingHintsUntouched() {
        val source = """
            translator:
              spelling_hints: 100
              dictionary: pinyin_simp
            menu:
              page_size: 5
        """.trimIndent()
        val out = BuiltinSchemeDefaults.patchSchemaYaml(source)
        assertTrue(out.contains("spelling_hints: 100"))
        assertFalse(out.contains("spelling_hints: 9"))
    }

    @Test
    fun customPageSizeUntouched() {
        val source = """
            translator:
              spelling_hints: 100
            menu:
              page_size: 9
        """.trimIndent()
        assertEquals(source, BuiltinSchemeDefaults.patchSchemaYaml(source))
    }

    @Test
    fun inlineCommentPreserved() {
        val source = "menu:\n  page_size: 5                    # 候选词数量\n"
        val out = BuiltinSchemeDefaults.patchSchemaYaml(source, pageSize = 20, spellingHints = 0)
        assertTrue(out.contains("page_size: 20                    # 候选词数量"))
    }

    @Test
    fun alwaysShowCommentsAddedForSingleLetterSyllables() {
        // e/a/o/n/m 这类单字母音节，librime 在 spelling == preedit 时会丢掉注释，
        // 只有 always_show_comments 才能让注释出现
        val out = BuiltinSchemeDefaults.patchSchemaYaml(pinyinSnippet, alwaysShowComments = true)
        assertTrue(out.contains("translator:\n  spelling_hints: 9\n  always_show_comments: true"))
    }

    @Test
    fun alwaysShowCommentsNotAddedWhenAlreadyPresent() {
        val source = "translator:\n  spelling_hints: 9\n  always_show_comments: true\nmenu:\n  page_size: 20\n"
        assertEquals(
            source,
            BuiltinSchemeDefaults.patchSchemaYaml(source, alwaysShowComments = true)
        )
    }

    @Test
    fun alwaysShowCommentsSkippedWhenDisabled() {
        val out = BuiltinSchemeDefaults.patchSchemaYaml(pinyinSnippet, alwaysShowComments = false)
        assertFalse(out.contains("always_show_comments"))
    }

    @Test
    fun missingPageSizeGetsMenuAppended() {
        val source = "translator:\n  spelling_hints: 100\n  dictionary: pinyin_simp\n"
        val out = BuiltinSchemeDefaults.patchSchemaYaml(source)
        assertTrue(out.contains("menu:\n  page_size: 20"))
    }

    @Test
    fun noTranslatorBlockIsNoOp() {
        val source = "menu:\n  page_size: 5\n"
        val out = BuiltinSchemeDefaults.patchSchemaYaml(source)
        assertEquals("menu:\n  page_size: 20\n", out)
    }
}