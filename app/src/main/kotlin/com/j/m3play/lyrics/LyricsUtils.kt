/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play - Modern Music Player
 *
 * Copyright (c) 2026 JAY01-CYBER
 * Signature: M3PLAY::GENERAL::V1
 */

package com.j.m3play.lyrics

import android.text.format.DateUtils
import com.atilika.kuromoji.ipadic.Tokenizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.j.m3play.betterlyrics.TTMLParser
import com.j.m3play.betterlyrics.QRCParser

@Suppress("RegExpRedundantEscape")
object LyricsUtils {
    val LINE_REGEX = "((\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?\\] ?)+)(.+)".toRegex()
    val TIME_REGEX = "\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]".toRegex()
    
    
    val RICH_SYNC_WORD_REGEX = "<(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?>([^<]*)".toRegex()

    private val KANA_ROMAJI_MAP: Map<String, String> = mapOf(
        // Digraphs (Yōon - combinations like kya, sho)
        "キャ" to "kya", "キュ" to "kyu", "キョ" to "kyo",
        "シャ" to "sha", "シュ" to "shu", "ショ" to "sho",
        "チャ" to "cha", "チュ" to "chu", "チョ" to "cho",
        "ニャ" to "nya", "ニュ" to "nyu", "ニョ" to "nyo",
        "ヒャ" to "hya", "ヒュ" to "hyu", "ヒョ" to "hyo",
        "ミャ" to "mya", "ミュ" to "myu", "ミョ" to "myo",
        "リャ" to "rya", "リュ" to "ryu", "リョ" to "ryo",
        "ギャ" to "gya", "ギュ" to "gyu", "ギョ" to "gyo",
        "ジャ" to "ja", "ジュ" to "ju", "ジョ" to "jo",
        "ヂャ" to "ja", "ヂュ" to "ju", "ヂョ" to "jo", // ヂ variants, also commonly 'ja', 'ju', 'jo'
        "ビャ" to "bya", "ビュ" to "byu", "ビョ" to "byo",
        "ピャ" to "pya", "ピュ" to "pyu", "ピョ" to "pyo",

        // Basic Katakana Characters
        "ア" to "a", "イ" to "i", "ウ" to "u", "エ" to "e", "オ" to "o",
        "カ" to "ka", "キ" to "ki", "ク" to "ku", "ケ" to "ke", "コ" to "ko",
        "サ" to "sa", "シ" to "shi", "ス" to "su", "セ" to "se", "ソ" to "so",
        "タ" to "ta", "チ" to "chi", "ツ" to "tsu", "テ" to "te", "ト" to "to",
        "ナ" to "na", "ニ" to "ni", "ヌ" to "nu", "ネ" to "ne", "ノ" to "no",
        "ハ" to "ha", "ヒ" to "hi", "フ" to "fu", "ヘ" to "he", "ホ" to "ho",
        "マ" to "ma", "ミ" to "mi", "ム" to "mu", "メ" to "me", "モ" to "mo",
        "ヤ" to "ya", "ユ" to "yu", "ヨ" to "yo",
        "ラ" to "ra", "リ" to "ri", "ル" to "ru", "レ" to "re", "ロ" to "ro",
        "ワ" to "wa", "ヲ" to "o", // ヲ is pronounced 'o'
        "ン" to "n",

        // Dakuten (voiced consonants)
        "ガ" to "ga", "ギ" to "gi", "グ" to "gu", "ゲ" to "ge", "ゴ" to "go",
        "ザ" to "za", "ジ" to "ji", "ズ" to "zu", "ゼ" to "ze", "ゾ" to "zo",
        "ダ" to "da", "ヂ" to "ji", "ヅ" to "zu", "デ" to "de", "ド" to "do", // ヂ and ヅ are often 'ji' and 'zu'

        // Handakuten (p-sounds for 'h' group) / Dakuten for 'h' group
        "バ" to "ba", "ビ" to "bi", "ブ" to "bu", "ベ" to "be", "ボ" to "bo", // Dakuten for ハ행 (ha-row)
        "パ" to "pa", "ピ" to "pi", "プ" to "pu", "ペ" to "pe", "ポ" to "po", // Handakuten for ハ행 (ha-row)

        // Chōonpu (long vowel mark) - removed as per original logic
        "ー" to ""
    )

    private val HANGUL_ROMAJA_MAP: Map<String, Map<String, String>> = mapOf(
        "cho" to mapOf(
            "ᄀ" to "g",  "ᄁ" to "kk", "ᄂ" to "n",  "ᄃ" to "d", 
            "ᄄ" to "tt", "ᄅ" to "r",  "ᄆ" to "m",  "ᄇ" to "b",
            "ᄈ" to "pp", "ᄉ" to "s",  "ᄊ" to "ss", "ᄋ" to "",
            "ᄌ" to "j",  "ᄍ" to "jj", "ᄎ" to "ch", "ᄏ" to "k",
            "ᄐ" to "t",  "ᄑ" to "p",  "ᄒ" to "h"
        ),
        "jung" to mapOf(
            "ᅡ" to "a",  "ᅢ" to "ae", "ᅣ" to "ya",  "ᅤ" to "yae", 
            "ᅥ" to "eo", "ᅦ" to "e",  "ᅧ" to "yeo", "ᅨ" to "ye", 
            "ᅩ" to "o",  "ᅪ" to "wa", "ᅫ" to "wae", "ᅬ" to "oe",
            "ᅭ" to "yo", "ᅮ" to "u",  "ᅯ" to "wo",  "ᅰ" to "we",
            "ᅱ" to "wi", "ᅲ" to "yu", "ᅳ" to "eu",  "ᅴ" to "eui",
            "ᅵ" to "i"
        ),
        "jong" to mapOf(
            "ᆨ" to "k",     "ᆨᄋ" to "g",   "ᆨᄂ" to "ngn", "ᆨᄅ" to "ngn", "ᆨᄆ" to "ngm", "ᆨᄒ" to "kh",
            "ᆩ" to "kk",    "ᆩᄋ" to "kg",  "ᆩᄂ" to "ngn", "ᆩᄅ" to "ngn", "ᆩᄆ" to "ngm", "ᆩᄒ" to "kh",
            "ᆪ" to "k",     "ᆪᄋ" to "ks",  "ᆪᄂ" to "ngn", "ᆪᄅ" to "ngn", "ᆪᄆ" to "ngm", "ᆪᄒ" to "kch",
            "ᆫ" to "n",     "ᆫᄅ" to "ll",  "ᆬ" to "n",     "ᆬᄋ" to "nj",  "ᆬᄂ" to "nn",  "ᆬᄅ" to "nn",
            "ᆬᄆ" to "nm",  "ᆬㅎ" to "nch", "ᆭ" to "n",     "ᆭᄋ" to "nh",  "ᆭᄅ" to "nn",  "ᆮ" to "t",
            "ᆮᄋ" to "d",   "ᆮᄂ" to "nn",  "ᆮᄅ" to "nn",  "ᆮᄆ" to "nm",  "ᆮᄒ" to "th",  "ᆯ" to "l",
            "ᆯᄋ" to "r",   "ᆯᄂ" to "ll",  "ᆯᄅ" to "ll",  "ᆰ" to "k",     "ᆰᄋ" to "lg",  "ᆰᄂ" to "ngn",
            "ᆰᄅ" to "ngn", "ᆰᄆ" to "ngm", "ᆰᄒ" to "lkh", "ᆱ" to "m",     "ᆱᄋ" to "lm",  "ᆱᄂ" to "mn",
            "ᆱᄅ" to "mn",  "ᆱᄆ" to "mm",  "ᆱᄒ" to "lmh", "ᆲ" to "p",     "ᆲᄋ" to "lb",  "ᆲᄂ" to "mn",
            "ᆲᄅ" to "mn",  "ᆲᄆ" to "mm",  "ᆲᄒ" to "lph", "ᆳ" to "t",     "ᆳᄋ" to "ls",  "ᆳᄂ" to "nn",
            "ᆳᄅ" to "nn",  "ᆳᄆ" to "nm",  "ᆳᄒ" to "lsh", "ᆴ" to "t",     "ᆴᄋ" to "lt",  "ᆴᄂ" to "nn",
            "ᆴᄅ" to "nn",  "ᆴᄆ" to "nm",  "ᆴᄒ" to "lth", "ᆵ" to "p",     "ᆵᄋ" to "lp",  "ᆵᄂ" to "mn",
            "ᆵᄅ" to "mn",  "ᆵᄆ" to "mm",  "ᆵᄒ" to "lph", "ᆶ" to "l",     "ᆶᄋ" to "lh",  "ᆶᄂ" to "ll",
            "ᆶᄅ" to "ll",  "ᆶᄆ" to "lm",  "ᆶᄒ" to "lh",  "ᆷ" to "m",     "ᆷᄅ" to "mn",  "ᆸ" to "p",
            "ᆸᄋ" to "b",   "ᆸᄂ" to "mn",  "ᆸᄅ" to "mn",  "ᆸᄆ" to "mm",  "ᆸᄒ" to "ph",  "ᆹ" to "p",
            "ᆹᄋ" to "ps",  "ᆹᄂ" to "mn",  "ᆹᄅ" to "mn",  "ᆹᄆ" to "mm",  "ᆹᄒ" to "psh", "ᆺ" to "t",
            "ᆺᄋ" to "s",   "ᆺᄂ" to "nn",  "ᆺᄅ" to "nn",  "ᆺᄆ" to "nm",  "ᆺᄒ" to "sh",  "ᆻ" to "t",
            "ᆻᄋ" to "ss",  "ᆻᄂ" to "tn",  "ᆻᄅ" to "tn",  "ᆻᄆ" to "nm",  "ᆻᄒ" to "th",  "ᆼ" to "ng",
            "ᆽ" to "t",     "ᆽᄋ" to "j",   "ᆽᄂ" to "nn",  "ᆽᄅ" to "nn",  "ᆽᄆ" to "nm",  "ᆽᄒ" to "ch",
            "ᆾ" to "t",     "ᆾᄋ" to "ch",  "ᆾᄂ" to "nn",  "ᆾᄅ" to "nn",  "ᆾᄆ" to "nm",  "ᆾᄒ" to "ch",
            "ᆿ" to "k",     "ᆿᄋ" to "k",   "ᆿᄂ" to "ngn", "ᆿᄅ" to "ngn", "ᆿᄆ" to "ngm", "ᆿᄒ" to "kh",
            "ᇀ" to "t",     "ᇀᄋ" to "t",   "ᇀᄂ" to "nn",  "ᇀᄅ" to "nn",  "ᇀᄆ" to "nm",  "ᇀᄒ" to "th",
            "ᇁ" to "p",     "ᇁᄋ" to "p",   "ᇁᄂ" to "mn",  "ᇁᄅ" to "mn",  "ᇁᄆ" to "mm",  "ᇁᄒ" to "ph",
            "ᇂ" to "t",     "ᇂᄋ" to "h",   "ᇂᄂ" to "nn",  "ᇂᄅ" to "nn",  "ᇂᄆ" to "mm",  "ᇂᄒ" to "t",
            "ᇂᄀ" to "k",
        )
    )

    // Lazy initialized Tokenizer
    private val kuromojiTokenizer: Tokenizer by lazy {
        Tokenizer()
    }

    fun isTtml(lyrics: String): Boolean {
        val trimmed = lyrics.trim()
        if (!trimmed.startsWith("<")) return false

        return trimmed.contains("<tt", ignoreCase = true) || trimmed.contains("http://www.w3.org/ns/ttml", ignoreCase = true)
    }

    fun isQrc(lyrics: String): Boolean = QRCParser.isQrc(lyrics)

    fun isSyncedLyrics(lyrics: String): Boolean =
        isTtml(lyrics) || isQrc(lyrics) || TIME_REGEX.containsMatchIn(lyrics)

    fun hasWordSync(lyrics: String): Boolean {
        // A format can contain word-like markers without genuinely timing words.
        // Require at least two distinct timed segments on a line before calling it word-synced.
        val entries =
            runCatching {
                when {
                    isTtml(lyrics) -> parseTtml(lyrics)
                    isQrc(lyrics) -> parseLyrics(lyrics)
                    else -> parseLyrics(lyrics)
                }
            }.getOrDefault(emptyList())

        return entries.any { line ->
            val words = line.words.orEmpty().filter { it.text.isNotBlank() && it.endTime > it.startTime }
            words.size >= 2 && words.map { it.startTime }.distinct().size >= 2
        }
    }

    fun parseTtml(lyrics: String, durationSeconds: Int? = null): List<LyricsEntry> {
        val parsedLines = TTMLParser.parseTTML(lyrics)
        if (parsedLines.isEmpty()) return emptyList()
        val scale = 1.0

        return parsedLines.map { line ->
            val words =
                line.words
                    .filter { it.text.isNotEmpty() }
                    .map { word ->
                        WordTimestamp(
                            text = word.text,
                            startTime = word.startTime * scale,
                            endTime = word.endTime * scale,
                            isBackground = word.isBackground,
                        )
                    }.takeIf { it.isNotEmpty() }

            LyricsEntry(
                time = (line.startTime * scale * 1000.0).toLong(),
                text = line.text,
                words = words,
                agent = line.agent,
                providerTranslationText = line.providerTranslationText,
            ).also { entry ->
                if (!line.providerRomanizedText.isNullOrBlank()) {
                    entry.romanizedTextFlow.value = line.providerRomanizedText
                }
            }
        }.sorted()
    }

    fun parseLyrics(lyrics: String): List<LyricsEntry> {
        // QRC lyrics encode line and word timestamps in milliseconds. Parse them before
        // falling back to conventional LRC/rich-LRC parsing.
        if (QRCParser.isQrc(lyrics)) {
            val qrcLines = QRCParser.parseQrc(lyrics)
            if (qrcLines.isNotEmpty()) {
                return qrcLines.map { line ->
                    LyricsEntry(
                        time = (line.startTime * 1000.0).toLong(),
                        text = line.text,
                        words = line.words.map { word ->
                            WordTimestamp(
                                text = word.text,
                                startTime = word.startTime,
                                endTime = word.endTime,
                            )
                        }.takeIf { it.isNotEmpty() },
                        agent = line.agent,
                    )
                }.sorted()
            }
        }

        val lines = lyrics.lines()
        val result = mutableListOf<LyricsEntry>()

        for (line in lines) {
            val entries = parseLine(line)
            if (entries != null) {
                result.addAll(entries)
            }
        }
        return result.sorted()
    }

    private fun fractionToMillis(value: String): Long {
        val fraction = value.toLongOrNull() ?: return 0L
        return when (value.length) {
            1 -> fraction * 100L
            2 -> fraction * 10L
            else -> fraction
        }
    }

    private fun parseLine(line: String): List<LyricsEntry>? {
        if (line.isEmpty()) {
            return null
        }
        val matchResult = LINE_REGEX.matchEntire(line.trim()) ?: return null
        val times = matchResult.groupValues[1]
        var rawText = matchResult.groupValues[3]
        
        // Background tag check
        val isBackground = rawText.contains("{bg}")
        rawText = rawText.replace("{bg}", "")

        // Agent tag check (Naya Logic)
        var parsedAgent: String? = null
        val agentRegex = "\\{agent:([^}]+)\\}".toRegex()
        val agentMatch = agentRegex.find(rawText)
        if (agentMatch != null) {
            parsedAgent = agentMatch.groupValues[1] // Yeh "v1" ya "v2" nikal lega
            rawText = rawText.replace(agentRegex, "") // Phir text se tag ko saaf kar dega
        }

        val wordMatches = RICH_SYNC_WORD_REGEX.findAll(rawText).toList()
        var cleanText = rawText
        var words: List<WordTimestamp>? = null

        if (wordMatches.isNotEmpty()) {
            
            cleanText = wordMatches.joinToString("") { it.groupValues[4] }.trim()
            
            words = wordMatches.mapIndexed { index, match ->
                val wMin = match.groupValues[1].toLong()
                val wSec = match.groupValues[2].toLong()
                val wMilStr = match.groupValues[3]
                val wMil = fractionToMillis(wMilStr)
                val startTime = (wMin * DateUtils.MINUTE_IN_MILLIS + wSec * DateUtils.SECOND_IN_MILLIS + wMil).toDouble()
                
                val wText = match.groupValues[4]
                
            
                val endTime = if (index < wordMatches.lastIndex) {
                    val nextMatch = wordMatches[index + 1]
                    val nMin = nextMatch.groupValues[1].toLong()
                    val nSec = nextMatch.groupValues[2].toLong()
                    val nMilStr = nextMatch.groupValues[3]
                    val nMil = fractionToMillis(nMilStr)
                    (nMin * DateUtils.MINUTE_IN_MILLIS + nSec * DateUtils.SECOND_IN_MILLIS + nMil).toDouble()
                } else {
                    startTime + 2000.0 // Last word duration fallback
                }
                
                WordTimestamp(
                    text = wText,
                    startTime = startTime / 1000.0,
                    endTime = endTime / 1000.0,
                    isBackground = isBackground
                )
            }.filter { it.text.isNotEmpty() }
        }

        val timeMatchResults = TIME_REGEX.findAll(times)

        return timeMatchResults
            .map { timeMatchResult ->
                val min = timeMatchResult.groupValues[1].toLong()
                val sec = timeMatchResult.groupValues[2].toLong()
                val milString = timeMatchResult.groupValues[3]
                val mil = fractionToMillis(milString)
                val time = min * DateUtils.MINUTE_IN_MILLIS + sec * DateUtils.SECOND_IN_MILLIS + mil
                
                LyricsEntry(
                    time = time, 
                    text = cleanText,
                    words = words,
                    agent = parsedAgent // <--- Naya Agent pass kar diya yahan
                )
            }.toList()
    }

    fun findCurrentLineIndex(
        lines: List<LyricsEntry>,
        position: Long,
        leadMs: Long = 300L,
    ): Int {
        if (lines.isEmpty()) return -1

        val target = position + leadMs
        var low = 0
        var high = lines.lastIndex

        while (low <= high) {
            val mid = (low + high).ushr(1)
            val midTime = lines[mid].time

            if (midTime <= target) {
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        val activeIndex = high.coerceIn(0, lines.lastIndex)
        val activeLine = lines[activeIndex]

        // Word-synced lines should stop being active as soon as their final word ends.
        // WordTimestamp times are seconds; playback position and LyricsEntry.time are ms.
        val wordEndMs = activeLine.words
            ?.asSequence()
            ?.map { it.endTime }
            ?.filter { it.isFinite() && it > 0.0 }
            ?.maxOrNull()
            ?.let { (it * 1000.0).toLong() }

        if (wordEndMs != null && target >= wordEndMs) {
            return -1
        }

        return activeIndex
    }

    /**
     * Converts a Katakana string to Romaji.
     * This optimized version uses a pre-defined map and StringBuilder for better performance
     * compared to chained regex replacements.
     * Expected impact: Significant reduction in object creation (Regex, String) and faster execution.
     */
    fun katakanaToRomaji(katakana: String?): String {
        if (katakana.isNullOrEmpty()) return ""

        val romajiBuilder = StringBuilder(katakana.length) // Initial capacity
        var i = 0
        val n = katakana.length
        while (i < n) {
            var consumed = false
            // Prioritize 2-character sequences from the map (e.g., "キャ" before "キ")
            if (i + 1 < n) {
                val twoCharCandidate = katakana.substring(i, i + 2)
                val mappedTwoChar = KANA_ROMAJI_MAP[twoCharCandidate]
                if (mappedTwoChar != null) {
                    romajiBuilder.append(mappedTwoChar)
                    i += 2
                    consumed = true
                }
            }

            if (!consumed) {
                // If no 2-character sequence matched, try 1-character
                val oneCharCandidate = katakana[i].toString()
                val mappedOneChar = KANA_ROMAJI_MAP[oneCharCandidate]
                if (mappedOneChar != null) {
                    romajiBuilder.append(mappedOneChar)
                } else {
                    // If the character is not in Katakana map, append it as is.
                    romajiBuilder.append(oneCharCandidate)
                }
                i += 1
            }
        }
        return romajiBuilder.toString().lowercase()
    }

    /**
     * Romanizes Japanese text using Kuromoji Tokenizer and the optimized katakanaToRomaji function.
     * Runs on Dispatchers.Default for CPU-intensive work.
     * Expected impact: Faster tokenization due to reused Tokenizer instance and faster
     * per-token romanization.
     */
    suspend fun romanizeJapanese(text: String): String = withContext(Dispatchers.Default) {
        // Use the lazily initialized tokenizer
        val tokens = kuromojiTokenizer.tokenize(text)

        val romanizedTokens = tokens.mapIndexed { index, token ->
            val currentReading = if (token.reading.isNullOrEmpty() || token.reading == "*") {
                token.surface
            } else {
                token.reading
            }

            // Pass the next token's reading for sokuon handling if applicable
            val nextTokenReading = if (index + 1 < tokens.size) {
                tokens[index + 1].reading?.takeIf { it.isNotEmpty() && it != "*" } ?: tokens[index + 1].surface
            } else {
                null
            }
            katakanaToRomaji(currentReading, nextTokenReading)
        }
        romanizedTokens.joinToString(" ")
    }

    /**
     * Converts a Katakana string to Romaji.
     * This optimized version uses a pre-defined map and StringBuilder for better performance
     * compared to chained regex replacements.
     * Expected impact: Significant reduction in object creation (Regex, String) and faster execution.
     * @param katakana The Katakana string to convert.
     * @param nextKatakana Optional: The next Katakana string (from the next token) to help with sokuon (ッ) gemination.
     */
    fun katakanaToRomaji(katakana: String?, nextKatakana: String? = null): String {
        if (katakana.isNullOrEmpty()) return ""

        val romajiBuilder = StringBuilder(katakana.length) // Initial capacity
        var i = 0
        val n = katakana.length
        while (i < n) {
            var consumed = false
            // Prioritize 2-character sequences from the map (e.g., "キャ" before "キ")
            if (i + 1 < n) {
                val twoCharCandidate = katakana.substring(i, i + 2)
                val mappedTwoChar = KANA_ROMAJI_MAP[twoCharCandidate]
                if (mappedTwoChar != null) {
                    romajiBuilder.append(mappedTwoChar)
                    i += 2
                    consumed = true
                }
            }

            // Handle sokuon (ッ) - gemination
            if (!consumed && katakana[i] == 'ッ') {
                val nextCharToDouble = nextKatakana?.getOrNull(0)
                if (nextCharToDouble != null) {
                    val nextCharRomaji = KANA_ROMAJI_MAP[nextCharToDouble.toString()]?.getOrNull(0)?.toString()
                        ?: nextCharToDouble.toString()
                    romajiBuilder.append(nextCharRomaji.lowercase().trim())
                }
                // Sokuon itself doesn't have a direct romaji representation other than geminating the next consonant.
                // We just consume 'ッ' and let the next character (if any within the current token) be processed normally.
                i += 1 // Consume the 'ッ'
                consumed = true
            }

            if (!consumed) {
                // If no 2-character sequence matched, try 1-character
                val oneCharCandidate = katakana[i].toString()
                val mappedOneChar = KANA_ROMAJI_MAP[oneCharCandidate]
                if (mappedOneChar != null) {
                    romajiBuilder.append(mappedOneChar)
                } else {
                    // If the character is not in Katakana map, append it as is.
                    romajiBuilder.append(oneCharCandidate)
                }
                i += 1
            }
        }
        return romajiBuilder.toString().lowercase()
    }

    suspend fun romanizeKorean(text: String): String = withContext(Dispatchers.Default) {
        val romajaBuilder = StringBuilder()
        var prevFinal: String? = null

        for (i in text.indices) {
            val char = text[i]

            if (char in '\uAC00'..'\uD7A3') {
                val syllableIndex = char.code - 0xAC00
                
                val choIndex = syllableIndex / (21 * 28)
                val jungIndex = (syllableIndex % (21 * 28)) / 28
                val jongIndex = syllableIndex % 28

                val choChar = (0x1100 + choIndex).toChar().toString()
                val jungChar = (0x1161 + jungIndex).toChar().toString()
                val jongChar = if (jongIndex == 0) null else (0x11A7 + jongIndex).toChar().toString()

                if (prevFinal != null) {
                    val contextKey = prevFinal + choChar
                    val jong = HANGUL_ROMAJA_MAP["jong"]?.get(contextKey)
                        ?: HANGUL_ROMAJA_MAP["jong"]?.get(prevFinal)
                        ?: prevFinal
                    romajaBuilder.append(jong)
                }

                val cho = HANGUL_ROMAJA_MAP["cho"]?.get(choChar) ?: choChar
                val jung = HANGUL_ROMAJA_MAP["jung"]?.get(jungChar) ?: jungChar
                romajaBuilder.append(cho).append(jung)

                prevFinal = jongChar
            } else {
                if (prevFinal != null) {
                    val jong = HANGUL_ROMAJA_MAP["jong"]?.get(prevFinal) ?: prevFinal
                    romajaBuilder.append(jong)
                    prevFinal = null
                }
                romajaBuilder.append(char)
            }
        }

        if (prevFinal != null) {
            val jong = HANGUL_ROMAJA_MAP["jong"]?.get(prevFinal) ?: prevFinal
            romajaBuilder.append(jong)
        }

        romajaBuilder.toString()
    }

    /**
     * Checks if the given text contains any Japanese characters (Hiragana, Katakana, or common Kanji).
     * This function is generally efficient due to '.any' and early exit.
     * No major performance bottlenecks expected here for typical inputs.
     */
    fun isJapanese(text: String): Boolean {
        return text.any { char ->
            (char in '\u3040'..'\u309F') || // Hiragana
            (char in '\u30A0'..'\u30FF') || // Katakana
            // CJK Unified Ideographs (covers most common Kanji)
            // Note: This range also includes many Chinese Hanzi.
            // Differentiating Japanese Kanji from Chinese Hanzi solely based on Unicode
            // ranges is challenging as they share many characters.
            // For more accurate Japanese detection, one might need to analyze
            // the presence of Hiragana/Katakana alongside Kanji.
            (char in '\u4E00'..'\u9FFF')
        }
    }

    /**
     * Checks if the given text contains any Korean characters (Hangul Syllables, Jamo, etc.).
     */
    fun isKorean(text: String): Boolean {
        return text.any { char ->
            (char in '\uAC00'..'\uD7A3') // Hangul Syllables
        }
    }
        
    /**
     * Checks if the given text contains any Chinese characters (common Hanzi).
     * This function is generally efficient due to '.any' and early exit.
     * To improve accuracy in distinguishing between Chinese and Japanese (which shares Kanji),
     * this function now checks if the text *predominantly* consists of CJK Unified Ideographs
     * and *lacks* significant amounts of Hiragana or Katakana.
     *
     * A simple threshold is used here. More sophisticated methods (e.g., frequency analysis,
     * dictionaries, or machine learning models) would be needed for higher accuracy.
     */
    fun isChinese(text: String): Boolean {
        if (text.isEmpty()) return false

        val cjkCharCount = text.count { char -> char in '\u4E00'..'\u9FFF' }
        val hiraganaKatakanaCount = text.count { char -> (char in '\u3040'..'\u309F') || (char in '\u30A0'..'\u30FF') }

        // Heuristic: If CJK characters are present and there are very few or no Hiragana/Katakana,
        // it's more likely to be Chinese.
        // The threshold (e.g., 0.1) can be adjusted based on desired sensitivity.
        return cjkCharCount > 0 && (hiraganaKatakanaCount.toDouble() / text.length.toDouble()) < 0.1
    }

    private val devanagariIcuTransliterator by lazy {
        android.icu.text.Transliterator.getInstance("Devanagari-Latin; Latin-ASCII")
    }

    suspend fun romanizeHindi(text: String): String = withContext(Dispatchers.Default) {
        synchronized(devanagariIcuTransliterator) {
            devanagariIcuTransliterator.transliterate(text).lowercase(java.util.Locale.ROOT)
        }
    }

    fun isHindi(text: String): Boolean {
        return text.any { char -> char in '\u0900'..'\u097F' }
    }

    private val gurmukhiIcuTransliterator by lazy {
        runCatching {
            android.icu.text.Transliterator.getInstance("Gurmukhi-Latin; Latin-ASCII")
        }.getOrNull()
    }

    private val GURMUKHI_ROMAJI_MAP: Map<String, String> = mapOf(
        "ੳ" to "o", "ਅ" to "a", "ੲ" to "e", "ਸ" to "s", "ਹ" to "h",
        "ਕ" to "k", "ਖ" to "kh", "ਗ" to "g", "ਘ" to "gh", "ਙ" to "ng",
        "ਚ" to "ch", "ਛ" to "chh", "ਜ" to "j", "ਝ" to "jh", "ਞ" to "ny",
        "ਟ" to "t", "ਠ" to "th", "ਡ" to "d", "ਢ" to "dh", "ਣ" to "n",
        "ਤ" to "t", "ਥ" to "th", "ਦ" to "d", "ਧ" to "dh", "ਨ" to "n",
        "ਪ" to "p", "ਫ" to "ph", "ਬ" to "b", "ਭ" to "bh", "ਮ" to "m",
        "ਯ" to "y", "ਰ" to "r", "ਲ" to "l", "ਵ" to "v", "ੜ" to "r",
        "ਸ਼" to "sh", "ਖ਼" to "kh", "ਗ਼" to "g", "ਜ਼" to "z", "ਫ਼" to "f", "ਲ਼" to "l",
        "ਾ" to "aa", "ਿ" to "i", "ੀ" to "ee", "ੁ" to "u", "ੂ" to "oo",
        "ੇ" to "e", "ੈ" to "ai", "ੋ" to "o", "ੌ" to "au",
        "ੰ" to "n", "ਂ" to "n", "ੱ" to "", "੍" to "", "਼" to "",
        "ੴ" to "ek onkar",
        "੦" to "0", "੧" to "1", "੨" to "2", "੩" to "3", "੪" to "4",
        "੫" to "5", "੬" to "6", "੭" to "7", "੮" to "8", "੯" to "9"
    )

    suspend fun romanizePunjabi(text: String): String = withContext(Dispatchers.Default) {
        val icu = gurmukhiIcuTransliterator
        if (icu != null) {
            synchronized(icu) {
                icu.transliterate(text).lowercase(java.util.Locale.ROOT)
            }
        } else {
            val sb = StringBuilder(text.length)
            for (ch in text) {
                val s = ch.toString()
                sb.append(GURMUKHI_ROMAJI_MAP[s] ?: s)
            }
            sb.toString().lowercase(java.util.Locale.ROOT)
        }
    }

    fun isPunjabi(text: String): Boolean {
        return text.any { char -> char in '\u0A00'..'\u0A7F' }
    }

    private val GENERAL_CYRILLIC_ROMAJI_MAP: Map<String, String> = mapOf(
        "А" to "A", "Б" to "B", "В" to "V", "Г" to "G", "Ґ" to "G", "Д" to "D",
        "Ѓ" to "Gj", "Ђ" to "Dj", "Е" to "E", "Ё" to "Yo", "Є" to "Ye", "Ж" to "Zh",
        "З" to "Z", "Ѕ" to "Dz", "И" to "I", "І" to "I", "Ї" to "Yi", "Й" to "Y",
        "Ј" to "J", "К" to "K", "Л" to "L", "Љ" to "Lj", "М" to "M", "Н" to "N",
        "Њ" to "Nj", "О" to "O", "П" to "P", "Р" to "R", "С" to "S", "Т" to "T",
        "Ћ" to "Cj", "У" to "U", "Ў" to "U", "Ф" to "F", "Х" to "Kh", "Ц" to "Ts",
        "Ч" to "Ch", "Џ" to "Dzh", "Ш" to "Sh", "Щ" to "Shch", "Ъ" to "", "Ы" to "Y",
        "Ь" to "", "Э" to "E", "Ю" to "Yu", "Я" to "Ya", "Ќ" to "Kj",
        "Ң" to "Ng", "Ү" to "U", "Ө" to "O",
        "а" to "a", "б" to "b", "в" to "v", "г" to "g", "ґ" to "g", "д" to "d",
        "ѓ" to "gj", "ђ" to "dj", "е" to "e", "ё" to "yo", "є" to "ye", "ж" to "zh",
        "з" to "z", "ѕ" to "dz", "и" to "i", "і" to "i", "ї" to "yi", "й" to "y",
        "ј" to "j", "к" to "k", "л" to "l", "љ" to "lj", "м" to "m", "н" to "n",
        "њ" to "nj", "о" to "o", "п" to "p", "р" to "r", "с" to "s", "т" to "t",
        "ћ" to "cj", "у" to "u", "ў" to "u", "ф" to "f", "х" to "kh", "ц" to "ts",
        "ч" to "ch", "џ" to "dzh", "ш" to "sh", "щ" to "shch", "ъ" to "", "ы" to "y",
        "ь" to "", "э" to "e", "ю" to "yu", "я" to "ya", "ќ" to "kj",
        "ң" to "ng", "ү" to "u", "ө" to "o"
    )

    private val UKRAINIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Г" to "H", "г" to "h",
        "Ґ" to "G", "ґ" to "g",
        "Е" to "E", "е" to "e",
        "Є" to "Ye", "є" to "ye",
        "И" to "Y", "и" to "y",
        "І" to "I", "і" to "i",
        "Ї" to "Yi", "ї" to "yi",
        "Й" to "Y", "й" to "y",
        "Х" to "Kh", "х" to "kh",
        "Щ" to "Shch", "щ" to "shch",
        "Ю" to "Yu", "ю" to "yu",
        "Я" to "Ya", "я" to "ya"
    )

    private val SERBIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ђ" to "Dj", "ђ" to "dj",
        "Ж" to "Zh", "ж" to "zh",
        "Ј" to "J", "ј" to "j",
        "Љ" to "Lj", "љ" to "lj",
        "Њ" to "Nj", "њ" to "nj",
        "Ћ" to "C", "ћ" to "c",
        "Х" to "H", "х" to "h",
        "Ц" to "C", "ц" to "c",
        "Ч" to "Ch", "ч" to "ch",
        "Џ" to "Dz", "џ" to "dz",
        "Ш" to "Sh", "ш" to "sh"
    )

    private val BULGARIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ж" to "Zh", "ж" to "zh",
        "Й" to "Y", "й" to "y",
        "Х" to "H", "х" to "h",
        "Ц" to "Ts", "ц" to "ts",
        "Ч" to "Ch", "ч" to "ch",
        "Ш" to "Sh", "ш" to "sh",
        "Щ" to "Sht", "щ" to "sht",
        "Ъ" to "A", "ъ" to "a",
        "Ю" to "Yu", "ю" to "yu",
        "Я" to "Ya", "я" to "ya"
    )

    private val BELARUSIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Г" to "H", "г" to "h",
        "Ё" to "Yo", "ё" to "yo",
        "І" to "I", "і" to "i",
        "Й" to "Y", "й" to "y",
        "Ў" to "U", "ў" to "u",
        "Х" to "Kh", "х" to "kh",
        "Ц" to "Ts", "ц" to "ts",
        "Ч" to "Ch", "ч" to "ch",
        "Ш" to "Sh", "ш" to "sh",
        "Ы" to "Y", "ы" to "y",
        "Э" to "E", "э" to "e",
        "Ю" to "Yu", "ю" to "yu",
        "Я" to "Ya", "я" to "ya"
    )

    private val KYRGYZ_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ң" to "Ng", "ң" to "ng",
        "Ү" to "U", "ү" to "u",
        "Ө" to "O", "ө" to "o",
        "Ж" to "J", "ж" to "j",
        "Й" to "Y", "й" to "y",
        "Х" to "Kh", "х" to "kh",
        "Ц" to "Ts", "ц" to "ts",
        "Ч" to "Ch", "ч" to "ch",
        "Ш" to "Sh", "ш" to "sh",
        "Щ" to "Shch", "щ" to "shch",
        "Ы" to "Y", "ы" to "y",
        "Э" to "E", "э" to "e",
        "Ю" to "Yu", "ю" to "yu",
        "Я" to "Ya", "я" to "ya"
    )

    private val MACEDONIAN_ROMAJI_MAP: Map<String, String> = mapOf(
        "Ѓ" to "Gj", "ѓ" to "gj",
        "Ж" to "Zh", "ж" to "zh",
        "Ѕ" to "Dz", "ѕ" to "dz",
        "Ј" to "J", "ј" to "j",
        "Љ" to "Lj", "љ" to "lj",
        "Њ" to "Nj", "њ" to "nj",
        "Ќ" to "Kj", "ќ" to "kj",
        "Х" to "H", "х" to "h",
        "Ц" to "C", "ц" to "c",
        "Ч" to "Ch", "ч" to "ch",
        "Џ" to "Dz", "џ" to "dz",
        "Ш" to "Sh", "ш" to "sh"
    )

    fun isCyrillic(text: String): Boolean = text.any { it in '\u0400'..'\u04FF' }

    fun isUkrainian(text: String): Boolean =
        isCyrillic(text) && text.any { it in "єіїґЄІЇҐ" }

    fun isBelarusian(text: String): Boolean =
        isCyrillic(text) && text.any { it in "ўЎ" } && text.none { it in "єїґЄЇҐ" }

    fun isSerbian(text: String): Boolean =
        isCyrillic(text) && text.any { it in "ђћЂЋ" }

    fun isMacedonian(text: String): Boolean =
        isCyrillic(text) && text.any { it in "ѓѕќЃЅЌ" }

    fun isKyrgyz(text: String): Boolean =
        isCyrillic(text) && text.any { it in "ңүөҢҮӨ" }

    fun isBulgarian(text: String): Boolean =
        isCyrillic(text) &&
            text.none { it in "єіїґўђћѓѕќңүөыэёЄІЇҐЎЂЋЃЅЌҢҮӨЫЭЁ" } &&
            text.any { it in "ъЪ" }

    fun isRussian(text: String): Boolean =
        isCyrillic(text) &&
            !isUkrainian(text) &&
            !isBelarusian(text) &&
            !isSerbian(text) &&
            !isMacedonian(text) &&
            !isKyrgyz(text)

    fun detectCyrillicLanguage(text: String): String? = when {
        !isCyrillic(text) -> null
        isUkrainian(text) -> "Ukrainian"
        isBelarusian(text) -> "Belarusian"
        isSerbian(text) -> "Serbian"
        isMacedonian(text) -> "Macedonian"
        isKyrgyz(text) -> "Kyrgyz"
        isBulgarian(text) -> "Bulgarian"
        else -> "Russian"
    }

    fun romanizeCyrillicSync(text: String, language: String? = null): String {
        val resolved = language ?: detectCyrillicLanguage(text) ?: "Russian"
        val langMap = when (resolved) {
            "Ukrainian" -> UKRAINIAN_ROMAJI_MAP
            "Serbian" -> SERBIAN_ROMAJI_MAP
            "Bulgarian" -> BULGARIAN_ROMAJI_MAP
            "Belarusian" -> BELARUSIAN_ROMAJI_MAP
            "Kyrgyz" -> KYRGYZ_ROMAJI_MAP
            "Macedonian" -> MACEDONIAN_ROMAJI_MAP
            else -> emptyMap()
        }
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val s = ch.toString()
            sb.append(langMap[s] ?: GENERAL_CYRILLIC_ROMAJI_MAP[s] ?: s)
        }
        return sb.toString()
    }

    fun romanizeCyrillicLineSync(
        text: String,
        enabledLanguages: Set<String>,
        preferredLanguage: String? = null,
    ): String? {
        if (!isCyrillic(text) || enabledLanguages.isEmpty()) return null
        val detected = preferredLanguage ?: detectCyrillicLanguage(text)
        val chosen = when {
            detected != null && detected in enabledLanguages -> detected
            "Russian" in enabledLanguages && isRussian(text) -> "Russian"
            "Ukrainian" in enabledLanguages && isUkrainian(text) -> "Ukrainian"
            "Serbian" in enabledLanguages && isSerbian(text) -> "Serbian"
            "Bulgarian" in enabledLanguages && isBulgarian(text) -> "Bulgarian"
            "Belarusian" in enabledLanguages && isBelarusian(text) -> "Belarusian"
            "Kyrgyz" in enabledLanguages && isKyrgyz(text) -> "Kyrgyz"
            "Macedonian" in enabledLanguages && isMacedonian(text) -> "Macedonian"
            else -> enabledLanguages.firstOrNull()
        } ?: return null
        return romanizeCyrillicSync(text, chosen)
    }

    suspend fun romanizeCyrillic(text: String, language: String? = null): String =
        withContext(Dispatchers.Default) {
            romanizeCyrillicSync(text, language)
        }
}
