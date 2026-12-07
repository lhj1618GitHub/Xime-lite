package com.kingzcheung.xime.lexicon

import java.nio.charset.Charset

/**
 * 微软拼音扩展词库（.dctx，XML）解析器。
 *
 * 词条形如：
 * ```
 * <ns1:DictionaryEntry>
 *   <ns1:InputString>an1 xin1 le4 yi4</ns1:InputString>
 *   <ns1:OutputString>安心乐意</ns1:OutputString>
 * </ns1:DictionaryEntry>
 * ```
 * 拼音带 1~5 声调数字，逐音节去掉；只保留能归一成合法拼音的词条。
 */
object MicrosoftDctxLexiconParser : LexiconParser {

    override val id: String = "microsoft-dctx"
    override val displayName: String = "微软拼音扩展词库"
    override val extensions: List<String> = listOf(".dctx")
    override val maxBytes: Int = 64 * 1024 * 1024

    private const val SNIFF_BYTES = 64 * 1024

    private val entryRegex = Regex(
        "<[^>]*DictionaryEntry[^>]*>(.*?)</[^>]*DictionaryEntry>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val inputRegex = Regex(
        "<[^>]*InputString[^>]*>(.*?)</[^>]*InputString>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val outputRegex = Regex(
        "<[^>]*OutputString[^>]*>(.*?)</[^>]*OutputString>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val toneRegex = Regex("[1-5]")

    override fun looksLike(bytes: ByteArray): Boolean {
        val head = if (bytes.size > SNIFF_BYTES) bytes.copyOf(SNIFF_BYTES) else bytes
        val text = String(head, Charsets.UTF_8)
        return text.contains("OutputString", ignoreCase = true) &&
            text.contains("InputString", ignoreCase = true)
    }

    override fun parse(fileName: String, bytes: ByteArray): ParsedLexicon {
        val text = decodeText(bytes)
        var skipped = 0
        val rows = ArrayList<TextLexiconSupport.Row>()
        val matches = entryRegex.findAll(text).toList()
        if (matches.isEmpty()) {
            throw LexiconFormatException("没有找到 DictionaryEntry，不是有效的 .dctx")
        }
        for (match in matches) {
            val body = match.groupValues[1]
            val code = inputRegex.find(body)?.groupValues?.get(1)?.trim()
            val word = outputRegex.find(body)?.groupValues?.get(1)?.trim()
            if (code.isNullOrEmpty() || word.isNullOrEmpty()) {
                skipped++
                continue
            }
            val syllables = code.replace(toneRegex, "")
                .replace(',', ' ')
                .split(' ')
                .filter { it.isNotEmpty() }
            val normalized = TextLexiconSupport.pinyinCode(syllables)
            if (normalized.isEmpty() || !TextLexiconSupport.containsCjk(word)) {
                skipped++
                continue
            }
            rows += TextLexiconSupport.Row(unescapeXml(word), normalized)
        }
        val built = TextLexiconSupport.build(rows)
        return ParsedLexicon(
            formatId = id,
            formatName = displayName,
            codeSystem = LexiconCodeSystem.PINYIN,
            entries = built.entries,
            skipped = built.skipped + skipped,
            duplicates = built.duplicates,
        )
    }

    private fun decodeText(bytes: ByteArray): String {
        val head = if (bytes.size > SNIFF_BYTES) bytes.copyOf(SNIFF_BYTES) else bytes
        return TextLexiconSupport.decodeStrict(head, Charsets.UTF_8)
            ?: TextLexiconSupport.decodeStrict(head, Charset.forName("GBK"))
            ?: String(bytes, Charsets.UTF_8)
    }

    private fun unescapeXml(value: String): String =
        value.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
}
