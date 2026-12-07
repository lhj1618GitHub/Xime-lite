package com.kingzcheung.xime.lexicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class OpenFormatLexiconParserTest {

    @Test
    fun `bcd mobile layout reads initial-final indices`() {
        val parsed = BaiduBcdLexiconParser.parse("手机.bcd", bcdIndexed())
        assertEquals("baidu-bcd", parsed.formatId)
        assertEquals(1, parsed.entries.size)
        assertEquals("你好", parsed.entries[0].word)
        assertEquals("ni hao", parsed.entries[0].code)
    }

    @Test
    fun `bcd mobile layout reads utf16 code variant`() {
        val parsed = BaiduBcdLexiconParser.parse("手机.bcd", bcdUtf16Code())
        assertEquals(1, parsed.entries.size)
        assertEquals("中国", parsed.entries[0].word)
        assertEquals("zhong guo", parsed.entries[0].code)
    }

    @Test
    fun `dctx strips tone digits and keeps xml entities`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <Dictionary>
              <ns1:DictionaryEntry>
                <ns1:InputString>an1 xin1 le4 yi4</ns1:InputString>
                <ns1:OutputString>安心乐意</ns1:OutputString>
              </ns1:DictionaryEntry>
              <ns1:DictionaryEntry>
                <ns1:InputString>ni3 hao3</ns1:InputString>
                <ns1:OutputString>你好</ns1:OutputString>
              </ns1:DictionaryEntry>
              <ns1:DictionaryEntry>
                <ns1:InputString>hello</ns1:InputString>
                <ns1:OutputString>abc</ns1:OutputString>
              </ns1:DictionaryEntry>
            </Dictionary>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val parsed = MicrosoftDctxLexiconParser.parse("扩展词库.dctx", xml)
        assertEquals("microsoft-dctx", parsed.formatId)
        assertEquals(2, parsed.entries.size)
        assertEquals("安心乐意", parsed.entries[0].word)
        assertEquals("an xin le yi", parsed.entries[0].code)
        assertEquals("ni hao", parsed.entries[1].code)
        assertTrue(parsed.skipped >= 1)
    }

    @Test
    fun `universal text accepts either column order and weights`() {
        val text = """
            # 谷歌拼音导出
            你好	ni hao	100
            zhong'guo,中国,50
            北京 bei jing
            guang zhou 广州
            只有词
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val parsed = UniversalTextLexiconParser.parse("导出.txt", text)
        val byWord = parsed.entries.associateBy { it.word }
        assertEquals(4, parsed.entries.size)
        assertEquals("ni hao", byWord.getValue("你好").code)
        assertEquals(100, byWord.getValue("你好").weight)
        assertEquals("zhong guo", byWord.getValue("中国").code)
        assertEquals(50, byWord.getValue("中国").weight)
        assertEquals("bei jing", byWord.getValue("北京").code)
        assertEquals("guang zhou", byWord.getValue("广州").code)
    }

    @Test
    fun `universal text streams the same entries as parse`() {
        val text = """
            # 谷歌拼音导出
            你好	ni hao	100
            zhong'guo,中国,50
            北京 bei jing
            guang zhou 广州
            只有词
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val streamed = ArrayList<LexiconEntry>()
        val stats = UniversalTextLexiconParser.parseStreaming(
            fileName = "导出.txt",
            bytes = text,
            workDir = java.io.File(System.getProperty("java.io.tmpdir")),
            sink = LexiconEntrySink { streamed += it },
        )

        assertEquals(4, stats.entryCount)
        assertEquals(4, streamed.size)
        assertEquals(
            listOf("ni hao", "zhong guo", "bei jing", "guang zhou"),
            streamed.map { it.code },
        )
    }

    @Test
    fun `universal text decodes gbk and rejects plain prose`() {
        val gbk = "你好 ni hao\n".toByteArray(charset("GBK"))
        assertEquals(1, UniversalTextLexiconParser.parse("a.txt", gbk).entries.size)
        assertTrue(!UniversalTextLexiconParser.looksLike("这是一段普通的话。\n没有拼音。\n".toByteArray()))
    }

    // ── 造样本 ──

    private fun bcdIndexed(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(ByteArray(0x350))
        // 你好：n(11)+i(29)，h(5)+ao(13)
        out.write(byteArrayOf(2, 2))
        out.write(byteArrayOf(0x0A, 0x00)) // 词频 10
        out.write(byteArrayOf(11, 29, 5, 13))
        out.write("你好".toByteArray(Charsets.UTF_16LE))
        return out.toByteArray()
    }

    private fun bcdUtf16Code(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(ByteArray(0x350))
        val code = "zhong guo"
        out.write(byteArrayOf(code.length.toByte(), 2))
        out.write(byteArrayOf(0x05, 0x00)) // 词频 5
        out.write(byteArrayOf(0, 0))       // 标记：编码用 UTF-16LE
        out.write(byteArrayOf(2, 0))       // 词长 2
        out.write(code.toByteArray(Charsets.UTF_16LE))
        out.write("中国".toByteArray(Charsets.UTF_16LE))
        return out.toByteArray()
    }

    private fun charset(name: String) = java.nio.charset.Charset.forName(name)
}
