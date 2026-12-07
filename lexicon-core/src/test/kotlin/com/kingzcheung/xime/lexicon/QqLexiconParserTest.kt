package com.kingzcheung.xime.lexicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater

class QqLexiconParserTest {

    @Test
    fun `qpyd inflates index and entries`() {
        val parsed = QqQpydLexiconParser.parse("日常.qpyd", qpyd(listOf("ni'hao" to "你好", "zhong'guo" to "中国")))
        assertEquals("qq-qpyd", parsed.formatId)
        assertEquals(2, parsed.entries.size)
        assertEquals("你好", parsed.entries[0].word)
        assertEquals("ni hao", parsed.entries[0].code)
        assertEquals("中国", parsed.entries[1].word)
        assertEquals("zhong guo", parsed.entries[1].code)
    }

    @Test
    fun `qpyd skips english and malformed codes`() {
        val parsed = QqQpydLexiconParser.parse(
            "mix.qpyd",
            qpyd(listOf("hello" to "hello", "ni'hao" to "你好")),
        )
        assertEquals(1, parsed.entries.size)
        assertEquals("你好", parsed.entries[0].word)
        assertTrue(parsed.skipped >= 1)
    }

    @Test
    fun `qcel shares the scel container`() {
        val bytes = javaClass.classLoader!!.getResourceAsStream("scel/errenzhuan.scel")!!
            .use { it.readBytes() }
        val parsed = QqQcelLexiconParser.parse("二人转.qcel", bytes)
        assertEquals("qq-qcel", parsed.formatId)
        assertEquals(2615, parsed.entries.size)
        assertEquals("矮子步", parsed.entries.first().word)
        assertEquals("ai zi bu", parsed.entries.first().code)
    }

    @Test
    fun `registry resolves qq extensions`() {
        assertEquals("qq-qcel", LexiconFormats.findByFileName("a.qcel")?.id)
        assertEquals("qq-qpyd", LexiconFormats.findByFileName("A.QPYD")?.id)
        assertTrue(LexiconFormats.detect("a.qpyd", qpyd(listOf("ni'hao" to "你好")))!!.id == "qq-qpyd")
    }

    /** 造一个最小 .qpyd：0x48 起是 zlib 流，解压后是 10 字节索引 + 词条本体。 */
    private fun qpyd(pairs: List<Pair<String, String>>): ByteArray {
        val indexEnd = pairs.size * 10
        val body = ByteArrayOutputStream()
        val index = ByteBuffer.allocate(indexEnd).order(ByteOrder.LITTLE_ENDIAN)
        pairs.forEachIndexed { i, (code, word) ->
            val codeBytes = code.toByteArray(Charsets.US_ASCII)
            val wordBytes = word.toByteArray(Charsets.UTF_16LE)
            index.put(i * 10, codeBytes.size.toByte())
            index.put(i * 10 + 1, wordBytes.size.toByte())
            repeat(4) { index.put(i * 10 + 2 + it, if (it == 1) 0x80.toByte() else 0) }
            index.putInt(i * 10 + 6, indexEnd + body.size())
            body.write(codeBytes)
            body.write(wordBytes)
        }
        val raw = index.array() + body.toByteArray()

        val deflater = Deflater()
        deflater.setInput(raw)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!deflater.finished()) {
            val n = deflater.deflate(buffer)
            out.write(buffer, 0, n)
        }
        deflater.end()

        val header = ByteBuffer.allocate(0x48).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(0x38, 0x48)
        header.putInt(0x44, pairs.size)
        return header.array() + out.toByteArray()
    }
}
