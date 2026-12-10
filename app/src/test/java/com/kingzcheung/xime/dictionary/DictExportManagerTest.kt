package com.kingzcheung.xime.dictionary

import com.kingzcheung.xime.lexicon.LibimeTextLexiconParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DictExportManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `convertLine turns rime code into apostrophe separated syllables`() {
        assertEquals("你好\tni'hao\t100", DictExportManager.convertLine("你好\tni hao\t100"))
        // 已有分隔符、缺词频、词频非数字都归一
        assertEquals("中国\tzhong'guo\t1", DictExportManager.convertLine("中国\tzhong'guo"))
        assertEquals("测试\tce'shi\t1", DictExportManager.convertLine("测试\tce shi\tabc"))
        // 注释、空行、列数不足、空码：跳过
        assertNull(DictExportManager.convertLine("# name: xime_import_ab12cd34"))
        assertNull(DictExportManager.convertLine("   "))
        assertNull(DictExportManager.convertLine("只有词"))
        assertNull(DictExportManager.convertLine("只有词\t   \t1"))
    }

    @Test
    fun `fileName carries a stable timestamp`() {
        // 2026-12-10 09:05 UTC+8
        val name = DictExportManager.fileName(1765328700000L)
        assertTrue(name.startsWith("Xime词库备份-"))
        assertTrue(name.endsWith(".txt"))
    }

    @Test
    fun `writeMerged merges every derived dict and skips rime headers`() {
        val rimeDir = tempFolder.newFolder("rime")
        File(rimeDir, "xime_import_a.dict.yaml").writeText(
            """
            # Rime dictionary
            ---
            name: xime_import_a
            sort: by_weight
            ...
            你好	ni hao	100
            中国	zhong guo	50
            """.trimIndent() + "\n",
            Charsets.UTF_8,
        )
        File(rimeDir, "xime_import_b.dict.yaml").writeText(
            """
            ---
            name: xime_import_b
            ...
            键盘	jian pan	20
            """.trimIndent() + "\n",
            Charsets.UTF_8,
        )

        val sink = StringBuilder()
        val count = DictExportManager.writeMerged(
            rimeDir = rimeDir,
            ids = listOf("xime_import_a", "xime_import_b"),
            header = "# Xime 词库备份\n",
            out = sink,
        )

        assertEquals(3, count)
        // 头信息不能把 rime 词典头（name/sort）带出来
        assertTrue(sink.startsWith("# Xime 词库备份\n"))
        assertTrue(sink.contains("你好\tni'hao\t100"))
        assertTrue(sink.contains("键盘\tjian'pan\t20"))
        assertTrue(!sink.contains("name: xime_import_a"))
    }

    @Test
    fun `exported text can be imported again by the text lexicon parser`() {
        val rimeDir = tempFolder.newFolder("rime2")
        File(rimeDir, "xime_import_c.dict.yaml").writeText(
            "---\nname: xime_import_c\n...\n你好\tni hao\t100\n中国\tzhong guo\t50\n",
            Charsets.UTF_8,
        )

        val sink = StringBuilder()
        DictExportManager.writeMerged(
            rimeDir = rimeDir,
            ids = listOf("xime_import_c"),
            header = "# Xime 词库备份\n# 格式：每行「词 拼音 词频」\n",
            out = sink,
        )

        val parsed = LibimeTextLexiconParser.parse(
            "Xime词库备份-2026-12-10.txt",
            sink.toString().toByteArray(Charsets.UTF_8),
        )
        assertEquals(2, parsed.entries.size)
        assertEquals("你好", parsed.entries[0].word)
        assertEquals("ni hao", parsed.entries[0].code)
        assertEquals(100, parsed.entries[0].weight)
        assertEquals("中国", parsed.entries[1].word)
    }
}