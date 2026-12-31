package com.mocharealm.accompanist.lyrics.phonetics

import java.util.concurrent.ConcurrentHashMap

/** Share immutable storage across engines, caching only successful loads so retries and deletions work cleanly. */
class SharedPackLoader(
    private val delegate: PackLoader,
    private val packNames: Set<String> = ReadingLocale.entries.map { it.packName }.toSet(),
) : PackLoader {
    private val sources = ConcurrentHashMap<String, ByteSource>()

    override fun load(packName: String): ByteSource {
        require(packName in packNames) { "Unregistered pack: $packName" }
        sources[packName]?.let { return it }
        val loaded = delegate.load(packName)
        return sources.putIfAbsent(packName, loaded) ?: loaded
    }

    fun evict(packName: String) {
        sources.remove(packName)
    }

    fun evictAll() {
        sources.clear()
    }
}

/** Defers opening/downloading a pack until this language is parsed, retrying if offline. */
class LazyPackResolver(
    override val locale: ReadingLocale,
    private val loader: PackLoader,
    private val decorate: (ReadingLexicon) -> ReadingLexicon = { it },
) : LanguageResolver {
    @Volatile private var cachedDelegate: LanguageResolver? = null

    private fun getOrCreateDelegate(): LanguageResolver {
        cachedDelegate?.let { return it }
        val dictionary = CompiledDictionary(loader.load(locale.packName))
        require(dictionary.locale == locale) { "Wrong language pack" }
        val created = LexiconResolver(decorate(dictionary))
        cachedDelegate = created
        return created
    }

    override fun resolve(text: String, range: TextRange, options: ParseOptions, workspace: ParseWorkspace): LanguageResult =
        runCatching { getOrCreateDelegate().resolve(text, range, options, workspace) }
            .getOrElse { LanguageResult(emptyList()) }
}
