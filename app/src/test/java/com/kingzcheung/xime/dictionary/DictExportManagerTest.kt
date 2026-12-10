package com.kingzcheung.xime.dictionary

import com.kingzcheung.xime.lexicon.LibimeTextLexiconParser
import com.kingzcheung.xime.settings.DictEntry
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

    @Test
    fun `quickPhraseFiles picks custom_phrase variants only`() {
        val rimeDir = tempFolder.newFolder("rime3")
        File(rimeDir, "custom_phrase.txt").writeText("你好\tni hao\t100\n", Charsets.UTF_8)
        File(rimeDir, "custom_phrase_double.txt").writeText("谢谢\txie xie\t80\n", Charsets.UTF_8)
        File(rimeDir, "custom_phrase_backup.txt.bak").writeText("x", Charsets.UTF_8)
        File(rimeDir, "other.txt").writeText("x", Charsets.UTF_8)
        File(rimeDir, "custom_phrase.txt.bak").writeText("x", Charsets.UTF_8)

        val names = DictExportManager.quickPhraseFiles(rimeDir).map { it.name }
        assertEquals(listOf("custom_phrase.txt", "custom_phrase_double.txt"), names)
    }

    @Test
    fun `writeEntries appends user dict and phrase rows in export format`() {
        val sink = StringBuilder()
        val count = DictExportManager.writeEntries(
            listOf(
                DictEntry("键盘", "jian pan", 42),
                DictEntry("输入法", "shu ru fa", null),
                DictEntry("坏行", "", 5),
            ),
            sink,
        )

        assertEquals(2, count)
        assertEquals("键盘\tjian'pan\t42\n输入法\tshu'ru'fa\t1\n", sink.toString())
    }

    @Test
    fun `three sources merge into one file that can be imported again`() {
        val rimeDir = tempFolder.newFolder("rime4")
        File(rimeDir, "xime_import_d.dict.yaml").writeText(
            "---\nname: xime_import_d\n...\n你好\tni hao\t100\n",
            Charsets.UTF_8,
        )
        File(rimeDir, "custom_phrase.txt").writeText(
            "# Rime table\n#@/db_name\tcustom_phrase\n...\n谢谢\txie xie\t80\n",
            Charsets.UTF_8,
        )

        val sink = StringBuilder()
        DictExportManager.writeMerged(rimeDir, listOf("xime_import_d"), "# Xime 词库备份\n", sink)
        DictExportManager.writeEntries(listOf(DictEntry("键盘", "jian pan", 30)), sink)
        DictExportManager.writeEntries(
            com.kingzcheung.xime.settings.DictionaryHelper.parseCodeTable(
                File(rimeDir, "custom_phrase.txt").readText(Charsets.UTF_8)
            ),
            sink,
        )

        val parsed = LibimeTextLexiconParser.parse(
            "Xime词库备份-2026-12-10.txt",
            sink.toString().toByteArray(Charsets.UTF_8),
        )
        assertEquals(listOf("你好", "键盘", "谢谢"), parsed.entries.map { it.word })
        assertEquals(30, parsed.entries[1].weight)
    }

    @Test
    fun `readSyncSnapshot falls back to synced userdb text`() {
        val rimeDir = tempFolder.newFolder("rime5")
        val syncDir = File(rimeDir, "sync/abc123")
        syncDir.mkdirs()
        File(syncDir, "luna_pinyin.userdb.txt").writeText(
            "键盘\tjian pan\t12\n谢谢\txie xie\t9\n",
            Charsets.UTF_8,
        )

        val rows = DictExportManager.readSyncSnapshot(rimeDir, "luna_pinyin")
        assertEquals(listOf("键盘", "谢谢"), rows.map { it.word })
        assertTrue(DictExportManager.readSyncSnapshot(rimeDir, "missing").isEmpty())
    }
}
