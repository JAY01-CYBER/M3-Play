/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Accompanist phonetics are vendored in this project; no Accompanist Maven
 * artifact is required. Dictionary packs live in app/src/main/assets.
 */
package com.j.m3play.lyrics

import android.content.Context
import android.icu.text.Transliterator
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.PhoneticLevel
import com.mocharealm.accompanist.lyrics.core.utils.PhoneticLanguageHint
import com.mocharealm.accompanist.lyrics.core.utils.PhoneticProjection
import com.mocharealm.accompanist.lyrics.core.utils.PhoneticProvider
import com.mocharealm.accompanist.lyrics.core.utils.PhoneticRequest
import com.mocharealm.accompanist.lyrics.core.utils.PhoneticResponse
import com.mocharealm.accompanist.lyrics.core.utils.PhoneticTextRange
import com.mocharealm.accompanist.lyrics.core.utils.withPhonetics
import com.mocharealm.accompanist.lyrics.phonetics.AndroidPackLoader
import com.mocharealm.accompanist.lyrics.phonetics.AsciiFormatter
import com.mocharealm.accompanist.lyrics.phonetics.CjkPhoneticProfile
import com.mocharealm.accompanist.lyrics.phonetics.FormatOptions
import com.mocharealm.accompanist.lyrics.phonetics.LanguageHint
import com.mocharealm.accompanist.lyrics.phonetics.LanguageResult
import com.mocharealm.accompanist.lyrics.phonetics.ParseOptions
import com.mocharealm.accompanist.lyrics.phonetics.ParseWorkspace
import com.mocharealm.accompanist.lyrics.phonetics.PassthroughStyle
import com.mocharealm.accompanist.lyrics.phonetics.PhoneticEngine
import com.mocharealm.accompanist.lyrics.phonetics.PhoneticProfile
import com.mocharealm.accompanist.lyrics.phonetics.PhoneticSpan
import com.mocharealm.accompanist.lyrics.phonetics.Pronunciation
import com.mocharealm.accompanist.lyrics.phonetics.PronunciationFormatter
import com.mocharealm.accompanist.lyrics.phonetics.ReadingCandidate
import com.mocharealm.accompanist.lyrics.phonetics.ReadingLocale
import com.mocharealm.accompanist.lyrics.phonetics.ReadingUnit
import com.mocharealm.accompanist.lyrics.phonetics.Resolution
import com.mocharealm.accompanist.lyrics.phonetics.SharedPackLoader
import com.mocharealm.accompanist.lyrics.phonetics.TextRange
import com.mocharealm.accompanist.lyrics.phonetics.data.CantoneseData
import com.mocharealm.accompanist.lyrics.phonetics.data.JapaneseData
import com.mocharealm.accompanist.lyrics.phonetics.data.MandarinData
import java.util.Locale

/** Thread-safe shared dictionary packs; each parse uses its own workspace. */
object M3PlayPhoneticProvider : PhoneticProvider {
    val ALL_CYRILLIC_LANGUAGES: Set<String> = setOf(
        "Russian",
        "Ukrainian",
        "Serbian",
        "Bulgarian",
        "Belarusian",
        "Kyrgyz",
        "Macedonian",
    )

    @Volatile private var loader: SharedPackLoader? = null
    @Volatile var enableJapanese: Boolean = true
    @Volatile var enableHangul: Boolean = true
    @Volatile var enableDevanagari: Boolean = true
    @Volatile var enableGurmukhi: Boolean = true
    @Volatile var enabledCyrillicLanguages: Set<String> = ALL_CYRILLIC_LANGUAGES
    @Volatile var songCyrillicLanguage: String? = null

    fun initialize(context: Context) {
        if (loader != null) return
        synchronized(this) {
            if (loader == null) {
                loader = SharedPackLoader(AndroidPackLoader(context.applicationContext))
            }
        }
    }

    fun invalidatePackCache(packName: String? = null) {
        if (packName == null) {
            loader?.evictAll()
        } else {
            loader?.evict(packName)
        }
    }

    private val koreanTransliterator by lazy {
        Transliterator.getInstance("Hangul-Latin; Latin-ASCII")
    }

    private val devanagariTransliterator by lazy {
        Transliterator.getInstance("Devanagari-Latin; Latin-ASCII")
    }

    private val gurmukhiTransliterator by lazy {
        runCatching { Transliterator.getInstance("Gurmukhi-Latin; Latin-ASCII") }.getOrNull()
    }

    private val delegate: PhoneticProvider by lazy {
        val packs = checkNotNull(loader) {
            "Call M3PlayPhoneticProvider.initialize(applicationContext) before using phonetics."
        }
        val cjk = CjkPhoneticProfile(
            listOf(
                MandarinData.mainland(packs),
                MandarinData.taiwan(packs),
                CantoneseData.hongKong(packs),
                JapaneseData.japanese(packs),
            ),
            defaultLocale = ReadingLocale.MANDARIN_CN,
        )
        val engine = PhoneticEngine(
            profiles = listOf(
                cjk,
                HangulProfile,
                DevanagariProfile,
                GurmukhiProfile,
                CyrillicProfile,
            )
        )
        val formatter = AsciiFormatter(
            FormatOptions(passthrough = PassthroughStyle.OMIT),
            formatters = listOf(
                object : PronunciationFormatter {
                    override val notation: String = "m3play-hangul"
                    override fun format(pronunciation: Pronunciation, options: FormatOptions): String =
                        synchronized(koreanTransliterator) {
                            koreanTransliterator
                                .transliterate(pronunciation.units.joinToString("") { it.value })
                                .lowercase(Locale.ROOT)
                        }
                },
                object : PronunciationFormatter {
                    override val notation: String = "m3play-devanagari"
                    override fun format(pronunciation: Pronunciation, options: FormatOptions): String =
                        synchronized(devanagariTransliterator) {
                            devanagariTransliterator
                                .transliterate(pronunciation.units.joinToString("") { it.value })
                                .lowercase(Locale.ROOT)
                        }
                },
                object : PronunciationFormatter {
                    override val notation: String = "m3play-gurmukhi"
                    override fun format(pronunciation: Pronunciation, options: FormatOptions): String {
                        val raw = pronunciation.units.joinToString("") { it.value }
                        val icu = gurmukhiTransliterator ?: return raw
                        return synchronized(icu) {
                            icu.transliterate(raw).lowercase(Locale.ROOT)
                        }
                    }
                },
                object : PronunciationFormatter {
                    override val notation: String = "m3play-cyrillic"
                    override fun format(pronunciation: Pronunciation, options: FormatOptions): String =
                        LyricsUtils.romanizeCyrillicLineSync(
                            text = pronunciation.units.joinToString("") { it.value },
                            enabledLanguages = enabledCyrillicLanguages,
                            preferredLanguage = songCyrillicLanguage,
                        )?.lowercase(Locale.ROOT).orEmpty()
                },
            ),
        )

        object : PhoneticProvider {
            override val phoneticLevel = PhoneticLevel.LINE
            override fun getPhonetic(string: String): String = getPhonetic(string, null)

            override fun getPhonetic(string: String, languageTag: String?): String {
                val hints = languageTag?.takeIf { string.isNotEmpty() }?.let {
                    listOf(PhoneticLanguageHint(PhoneticTextRange(0, string.length), it))
                }.orEmpty()
                return resolve(PhoneticRequest(string, hints)).phonetic.orEmpty()
            }

            override fun resolve(request: PhoneticRequest): PhoneticResponse {
                if (!enableJapanese && LyricsUtils.isJapanese(request.text) && !LyricsUtils.isChinese(request.text)) {
                    return PhoneticResponse(null, emptyList())
                }
                val parsed = engine.parse(
                    request.text,
                    ParseOptions(
                        hints = request.hints.map {
                            LanguageHint(TextRange(it.range.start, it.range.end), it.languageTag)
                        },
                    ),
                    ParseWorkspace(),
                )
                val ranges = request.projectionRanges
                val completePartition = ranges.firstOrNull()?.start == 0 &&
                    ranges.lastOrNull()?.end == request.text.length &&
                    ranges.zipWithNext().all { (a, b) -> a.end == b.start }
                val projections = when {
                    ranges.isEmpty() -> emptyList()
                    !completePartition -> ranges.map {
                        val latin = formatter.formatRange(parsed, TextRange(it.start, it.end))
                        PhoneticProjection(latin?.ifBlank { null }, aligned = latin != null)
                    }
                    else -> formatter.formatRanges(
                        parsed,
                        ranges.map { TextRange(it.start, it.end) },
                    )?.map {
                        PhoneticProjection(it.latin.ifBlank { null }, separatorBefore = it.separatorBefore)
                    } ?: ranges.map { PhoneticProjection(null, aligned = false) }
                }
                return PhoneticResponse(formatter.format(parsed).latin.ifBlank { null }, projections)
            }
        }
    }

    override val phoneticLevel: PhoneticLevel
        get() = PhoneticLevel.LINE
    override fun getPhonetic(string: String): String = delegate.getPhonetic(string)
    override fun getPhonetic(string: String, languageTag: String?): String =
        delegate.getPhonetic(string, languageTag)
    override fun resolve(request: PhoneticRequest): PhoneticResponse = delegate.resolve(request)

    fun enrich(lyrics: SyncedLyrics): SyncedLyrics = lyrics.withPhonetics(this)

    private object HangulProfile : PhoneticProfile {
        override fun matches(codePoint: Int): Boolean =
            enableHangul && com.mocharealm.accompanist.lyrics.phonetics.isHangulCodePoint(codePoint)

        override fun resolve(
            text: String,
            range: TextRange,
            options: ParseOptions,
            workspace: ParseWorkspace,
        ): LanguageResult {
            val reading = ReadingCandidate(
                Pronunciation(
                    locale = null,
                    units = listOf(ReadingUnit(range.textIn(text), sourceRange = range)),
                    notation = "m3play-hangul",
                    languageTag = "ko",
                ),
                sourceIds = listOf("m3play-android-icu"),
            )
            return LanguageResult(
                listOf(PhoneticSpan(range, null, Resolution.RESOLVED, reading, listOf(reading)))
            )
        }
    }

    private object DevanagariProfile : PhoneticProfile {
        override fun matches(codePoint: Int): Boolean =
            enableDevanagari && codePoint in 0x0900..0x097F

        override fun resolve(
            text: String,
            range: TextRange,
            options: ParseOptions,
            workspace: ParseWorkspace,
        ): LanguageResult {
            val reading = ReadingCandidate(
                Pronunciation(
                    locale = null,
                    units = listOf(ReadingUnit(range.textIn(text), sourceRange = range)),
                    notation = "m3play-devanagari",
                    languageTag = "hi",
                ),
                sourceIds = listOf("m3play-android-icu"),
            )
            return LanguageResult(
                listOf(PhoneticSpan(range, null, Resolution.RESOLVED, reading, listOf(reading)))
            )
        }
    }

    private object GurmukhiProfile : PhoneticProfile {
        override fun matches(codePoint: Int): Boolean =
            enableGurmukhi && codePoint in 0x0A00..0x0A7F

        override fun resolve(
            text: String,
            range: TextRange,
            options: ParseOptions,
            workspace: ParseWorkspace,
        ): LanguageResult {
            val reading = ReadingCandidate(
                Pronunciation(
                    locale = null,
                    units = listOf(ReadingUnit(range.textIn(text), sourceRange = range)),
                    notation = "m3play-gurmukhi",
                    languageTag = "pa",
                ),
                sourceIds = listOf("m3play-android-icu"),
            )
            return LanguageResult(
                listOf(PhoneticSpan(range, null, Resolution.RESOLVED, reading, listOf(reading)))
            )
        }
    }

    private object CyrillicProfile : PhoneticProfile {
        override fun matches(codePoint: Int): Boolean =
            enabledCyrillicLanguages.isNotEmpty() && codePoint in 0x0400..0x04FF

        override fun resolve(
            text: String,
            range: TextRange,
            options: ParseOptions,
            workspace: ParseWorkspace,
        ): LanguageResult {
            val reading = ReadingCandidate(
                Pronunciation(
                    locale = null,
                    units = listOf(ReadingUnit(range.textIn(text), sourceRange = range)),
                    notation = "m3play-cyrillic",
                    languageTag = "ru",
                ),
                sourceIds = listOf("m3play-cyrillic-map"),
            )
            return LanguageResult(
                listOf(PhoneticSpan(range, null, Resolution.RESOLVED, reading, listOf(reading)))
            )
        }
    }
}
