package io.github.dokuendev.dokuen.plugins.dictionary.yomitan

import android.app.Application
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.AppDatabase
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.KanjiEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.JapaneseDeinflector
import io.github.dokuendev.dokuenreader.dictionary.DictionaryEntry
import io.github.dokuendev.dokuenreader.dictionary.DictionaryErrorCode
import io.github.dokuendev.dokuenreader.dictionary.DictionaryException
import io.github.dokuendev.dokuenreader.dictionary.DictionaryResult
import io.github.dokuendev.dokuenreader.dictionary.StyledSpan
import io.github.dokuendev.dokuenreader.plugin.core.PluginHostConfigKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.net.URLEncoder

/**
 * Scanned and link lookups of terms whose glossaries hold form-of items (`["lemma", ["rule", ...]]`),
 * which the original follows to the lemma (translator.js, _getDictionaryDeinflections).
 */
@RunWith(RobolectricTestRunner::class)
class FormOfLookupTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private val dictTitle = "Form Of Dict"
    private var nextSequence = 1L

    @Before
    fun setUp() {
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            db = AppDatabase.getDatabase(app)
            withContext(Dispatchers.IO) {
                db.clearAllTables()
                db.dictionaryDao().insertDictionary(dictionary(dictTitle))
            }
            setDictionaries(installed = listOf(dictTitle), active = listOf(dictTitle))
        }
    }

    private fun dictionary(title: String) = DictionaryEntity(
        title = title, revision = "1.0", sequenced = true, version = 3,
        importDate = System.currentTimeMillis(), prefixWildcardsSupported = true,
        styles = "", counts = null, importSuccess = true
    )

    private fun setDictionaries(installed: List<String>, active: List<String>) {
        app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE).edit()
            .putString("installed_dictionaries", installed.joinToString(","))
            .putString("active_dictionaries", active.joinToString(","))
            .commit()
    }

    /**
     * A row with no separate reading has its expression as its reading, as both importers store it.
     * The reversed columns that suffix lookups search are filled in, as the importers do for a
     * dictionary that supports prefix wildcards.
     */
    private fun row(
        expression: String,
        reading: String,
        rules: String,
        glossary: String,
        score: Double = 0.0,
        dictionary: String = dictTitle
    ) = TermEntity(
        dictionary = dictionary, expression = expression, reading = reading,
        definitionTags = "", rules = rules, score = score, sequence = nextSequence++,
        termTags = "", glossary = glossary,
        expressionReverse = expression.reversed(), readingReverse = reading.reversed()
    )

    /** Rows copied from the Wiktionary dictionary wty-ja-en. */
    private fun wiktionaryRows() = listOf(
        row("痛い", "いたい", "adj-i", "[\"sore\"]", score = 10.0),
        row("いたく", "いたく", "adj-i", "[[\"痛い\", [\"adverbial\"]], [\"痛い\", [\"continuative stem\"]]]"),
        row("痛かった", "痛かった", "adj-i", "[[\"痛い\", [\"informal past\"]]]"),
        row("食べる", "たべる", "v1", "[\"to eat\"]"),
        row("食べた", "食べた", "v", "[[\"食べる\", [\"past\"]], [\"食べる\", [\"perfective\"]]]"),
        row("ゼット", "ゼット", "n", "[[\"痛い\", [\"adverbial\"]], [\"痛い\", [\"continuative stem\"]]]")
    )

    private suspend fun insert(rows: List<TermEntity>) = withContext(Dispatchers.IO) { db.termDao().bulkAdd(rows) }

    private suspend fun newService(): YomitanDictionaryPluginService {
        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
        service.onInitialize(Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") })
        return service
    }

    /** Scans [word] with the cursor over all of it, so only the whole word is looked up. */
    private suspend fun lookup(service: YomitanDictionaryPluginService, word: String): DictionaryResult =
        service.onLookup(word, 0, word.length)

    /** Looks up the link `?query=[query]` followed by [params], with [query] URL-encoded. */
    private suspend fun linkLookup(
        service: YomitanDictionaryPluginService,
        query: String,
        params: String = ""
    ): DictionaryResult {
        val link = "?query=${URLEncoder.encode(query, "UTF-8")}$params"
        return service.onLookup(link, 0, link.length)
    }

    private suspend fun assertNotFound(service: YomitanDictionaryPluginService, word: String) {
        try {
            val result = lookup(service, word)
            fail("Expected WORD_NOT_FOUND, got ${result.entries.map { it.headword }}")
        } catch (e: DictionaryException) {
            assertEquals(DictionaryErrorCode.WORD_NOT_FOUND, e.errorCode)
        }
    }

    private fun YomitanDictionaryPluginService.dictionaryIcon() = getString(R.string.inflection_source_icon_dictionary)
    private fun YomitanDictionaryPluginService.algorithmIcon() = getString(R.string.inflection_source_icon_algorithm)
    private fun YomitanDictionaryPluginService.bothIcon() = getString(R.string.inflection_source_icon_both)
    private fun YomitanDictionaryPluginService.badge() = getString(R.string.deinflected_badge)

    private fun DictionaryResult.entry(headword: String): DictionaryEntry = entries.single { it.headword == headword }

    /** The span that covers exactly [length] characters from [start]. */
    private fun DictionaryEntry.spanAt(start: Int, length: Int): StyledSpan {
        val spans = body.styledSpans!!.filter { it.startIndex == start && it.endIndex == start + length }
        assertEquals(body.text, 1, spans.size)
        return spans.single()
    }

    /** The span of [rule], which also covers the separators around it. */
    private fun DictionaryEntry.ruleSpan(rule: String): StyledSpan = body.styledSpans!!.single {
        body.text.substring(it.startIndex, it.endIndex).trim(' ', '«') == rule
    }

    @Test
    fun sourceIconsMatchTheOriginal() = runBlocking {
        // The glyphs the original's display.css gives .inflection-source-icon for each source.
        val service = newService()
        assertEquals("📖", service.dictionaryIcon())
        assertEquals("🧩", service.algorithmIcon())
        assertEquals("🧩📖", service.bothIcon())
    }

    @Test
    fun formOfRowFollowsToLemma() = runBlocking {
        insert(wiktionaryRows())
        val service = newService()
        val d = service.dictionaryIcon()

        val result = lookup(service, "いたく")

        assertEquals(listOf("痛い"), result.entries.map { it.headword })
        val body = result.entry("痛い").body.text
        assertTrue(body, body.contains("sore"))
        assertTrue(body, body.contains("$d adverbial"))
        assertTrue(body, body.contains("$d continuative stem"))
    }

    @Test
    fun everyFormOfChainIsShownOnItsOwnLine() = runBlocking {
        insert(wiktionaryRows())
        val service = newService()
        val d = service.dictionaryIcon()

        val body = lookup(service, "ゼット").entry("痛い").body.text

        assertTrue(body, body.startsWith("${service.badge()} $d adverbial\n$d continuative stem\n"))
    }

    @Test
    fun algorithmAndDictionaryChainsAreBothShown() = runBlocking {
        insert(wiktionaryRows())
        val service = newService()
        val a = service.algorithmIcon()
        val d = service.dictionaryIcon()

        val body = lookup(service, "痛かった").entry("痛い").body.text

        assertTrue(body, body.startsWith("${service.badge()} $a -た\n$d informal past\n"))
    }

    @Test
    fun chainThroughAConjugatedFormOfRowHasSourceBoth() = runBlocking {
        insert(wiktionaryRows() + row("食べさせる", "食べさせる", "v1", "[[\"食べる\", [\"causative\"]]]"))
        val service = newService()
        val b = service.bothIcon()

        val body = lookup(service, "食べさせた").entry("食べる").body.text

        // The form-of row's chain is -た then causative. The conjugation path straight to 食べる has
        // the same rules (causative, then -た), so, as the original's _mergeInflectionRuleChains does,
        // the two are one chain, which keeps the conjugation path's order and has source "both".
        assertTrue(body, body.startsWith("${service.badge()} $b -せる・させる « -た\n"))
        assertTrue(body, !body.contains(service.algorithmIcon() + " "))
    }

    @Test
    fun sourceIconHasHoverText() = runBlocking {
        insert(wiktionaryRows() + row("食べさせる", "食べさせる", "v1", "[[\"食べる\", [\"causative\"]]]"))
        val service = newService()
        val a = service.algorithmIcon()
        val d = service.dictionaryIcon()
        val b = service.bothIcon()
        val badge = service.badge()

        val itai = lookup(service, "痛かった").entry("痛い")
        assertEquals(
            service.getString(R.string.inflection_source_algorithm),
            itai.spanAt(badge.length + 1, a.length).style.hoverText
        )
        assertEquals(
            service.getString(R.string.inflection_source_dictionary),
            itai.spanAt(itai.body.text.indexOf("\n$d ") + 1, d.length).style.hoverText
        )

        val taberu = lookup(service, "食べさせた").entry("食べる")
        assertEquals(
            service.getString(R.string.inflection_source_both),
            taberu.spanAt(badge.length + 1, b.length).style.hoverText
        )
    }

    @Test
    fun knownRuleHasDescriptionAndUnknownHasNone() = runBlocking {
        insert(wiktionaryRows() + row("食べさせる", "食べさせる", "v1", "[[\"食べる\", [\"causative\"]]]"))
        val service = newService()

        val taberu = lookup(service, "食べさせた").entry("食べる")
        assertNotNull(taberu.ruleSpan("-せる・させる").style.hoverText)

        val itai = lookup(service, "痛かった").entry("痛い")
        assertNull(itai.ruleSpan("informal past").style.hoverText)
    }

    @Test
    fun directMatchSortsBeforeFormOf() = runBlocking {
        insert(wiktionaryRows() + row("異託", "ゼット", "n", "[\"x\"]", score = 1.0))
        val service = newService()

        val result = lookup(service, "ゼット")

        // 異託 matches with no rules and 痛い through a one-rule chain, which sorts before score.
        assertEquals(listOf("異託", "痛い"), result.entries.map { it.headword })
    }

    @Test
    fun directMatchSortsBeforeFormOfInALinkLookup() = runBlocking {
        insert(wiktionaryRows() + row("異託", "ゼット", "n", "[\"x\"]", score = 1.0))
        val service = newService()

        val result = linkLookup(service, "ゼット", "&wildcards=off")

        // 異託 matches with no rules and 痛い through a one-rule chain, which sorts before score.
        assertEquals(listOf("異託", "痛い"), result.entries.map { it.headword })
    }

    @Test
    fun formOfChainIsShownBesideADirectMatch() = runBlocking {
        insert(wiktionaryRows() + row("いたい", "いたい", "adj-i", "[[\"痛い\", [\"attributive stem\"]]]"))
        val service = newService()
        val d = service.dictionaryIcon()

        val result = lookup(service, "いたい")

        // 痛い also matches by its reading with no rules, and that empty chain is not shown.
        val body = result.entry("痛い").body.text
        assertTrue(body, body.startsWith("${service.badge()} $d attributive stem\n"))
    }

    @Test
    fun everyMatchingPathGivesFormOfChains() = runBlocking {
        insert(
            listOf(
                row("来る", "くる", "vk", "[[\"来訪\", [\"visit\"]]]"),
                row("来訪", "らいほう", "n", "[\"a visit\"]")
            )
        )
        val service = newService()
        val b = service.bothIcon()
        val passive = JapaneseDeinflector.userFacingRule("passive").name
        val potentialOrPassive = JapaneseDeinflector.userFacingRule("potential or passive").name

        val body = lookup(service, "来られる").entry("来訪").body.text

        // 来られる deinflects to 来る (a kuru verb) through two paths, "passive" and
        // "potential or passive", and each gives the form-of row's chain.
        assertTrue(
            body,
            body.startsWith("${service.badge()} $b $passive « visit\n$b $potentialOrPassive « visit\n")
        )
    }

    /**
     * A second dictionary, listed first, whose 書く is a godan verb, as Jitendex's is. This
     * dictionary's own rows are tagged only `v`, as wty-ja-en's are, which gives a conjugation path
     * no verb class to match.
     */
    private suspend fun insertKakuInTwoDictionaries(otherRules: String = "v5") {
        val other = "Godan Dict"
        withContext(Dispatchers.IO) { db.dictionaryDao().insertDictionary(dictionary(other)) }
        setDictionaries(installed = listOf(other, dictTitle), active = listOf(other, dictTitle))
        insert(
            listOf(
                row("書く", "かく", otherRules, "[\"to write\"]", dictionary = other),
                row("書く", "かく", "v", "[\"write (Wiktionary)\"]"),
                row("書かせた", "書かせた", "v", "[[\"書く\", [\"past causative\"]]]"),
                row("書かせる", "書かせる", "v", "[[\"書く\", [\"causative\"]]]")
            )
        )
    }

    @Test
    fun rowsOfOneHeadwordReachedThroughDifferentChainsAreSeparateEntries() = runBlocking {
        insertKakuInTwoDictionaries()
        val service = newService()
        val a = service.algorithmIcon()
        val d = service.dictionaryIcon()
        val causative = JapaneseDeinflector.userFacingRule("causative").name

        val result = lookup(service, "書かせた")

        // The conjugation path (causative, then -た) reaches only the godan row. The form-of row
        // 書かせた reaches both rows. The path through -た to the form-of row 書かせる needs a verb
        // class, which that row's `v` does not give, so it adds no chain. The original groups
        // entries by headword and chains together (translator.js, _groupDictionaryEntriesByHeadword),
        // so the two rows are two entries, in dictionary order.
        assertEquals(listOf("書く", "書く"), result.entries.map { it.headword })
        val (godan, wiktionary) = result.entries.map { it.body.text }
        assertTrue(godan, godan.startsWith("${service.badge()} $a $causative « -た\n$d past causative\n"))
        assertTrue(godan, godan.contains("to write") && !godan.contains("Wiktionary"))
        assertTrue(wiktionary, wiktionary.startsWith("${service.badge()} $d past causative\n"))
        assertTrue(wiktionary, wiktionary.contains("write (Wiktionary)") && !wiktionary.contains("to write"))
    }

    @Test
    fun rowsOfOneHeadwordReachedThroughTheSameChainsAreOneEntry() = runBlocking {
        // Here no row has a verb class, so the form-of row 書かせた alone reaches both.
        insertKakuInTwoDictionaries(otherRules = "v")
        val service = newService()

        val result = lookup(service, "書かせた")

        assertEquals(listOf("書く"), result.entries.map { it.headword })
        val body = result.entries.single().body.text
        assertTrue(body, body.contains("to write") && body.contains("write (Wiktionary)"))
    }

    @Test
    fun chainsInAnotherOrderMakeAnotherEntry() = runBlocking {
        // The form-of row 書かせる, tagged v1, now matches the path through -た, so both rows get its
        // chain, -た then causative, with the source "both". On the godan row it merges into the
        // conjugation path's chain, which keeps its own order (causative, then -た). The original's
        // key compares chains in order, so the rows are still two entries.
        insertKakuInTwoDictionaries()
        insert(listOf(row("書かせる", "書かせる", "v1", "[[\"書く\", [\"causative\"]]]")))
        val service = newService()
        val b = service.bothIcon()
        val causative = JapaneseDeinflector.userFacingRule("causative").name

        val result = lookup(service, "書かせた")

        assertEquals(listOf("書く", "書く"), result.entries.map { it.headword })
        val (godan, wiktionary) = result.entries.map { it.body.text }
        assertTrue(godan, godan.startsWith("${service.badge()} $b $causative « -た\n"))
        assertTrue(wiktionary, wiktionary.contains("$b -た « $causative\n"))
    }

    @Test
    fun missingLemmaGivesNotFound() = runBlocking {
        insert(listOf(row("いたく", "いたく", "adj-i", "[[\"痛い\", [\"adverbial\"]]]")))
        assertNotFound(newService(), "いたく")
    }

    @Test
    fun inactiveLemmaGivesNotFound() = runBlocking {
        val other = "Inactive Dict"
        withContext(Dispatchers.IO) { db.dictionaryDao().insertDictionary(dictionary(other)) }
        setDictionaries(installed = listOf(dictTitle, other), active = listOf(dictTitle))
        insert(
            listOf(
                row("いたく", "いたく", "adj-i", "[[\"痛い\", [\"adverbial\"]]]"),
                row("痛い", "いたい", "adj-i", "[\"sore\"]", dictionary = other)
            )
        )
        assertNotFound(newService(), "いたく")
    }

    @Test
    fun oneCharacterFormOfRowWithMissingLemmaFallsBackToKanji() = runBlocking {
        insert(listOf(row("痛", "痛", "n", "[[\"痛み\", [\"stem\"]]]")))
        withContext(Dispatchers.IO) {
            db.kanjiDao().bulkAdd(
                listOf(
                    KanjiEntity(
                        dictionary = dictTitle, character = "痛", onyomi = "ツウ", kunyomi = "いた.い",
                        tags = "", meanings = "[\"pain\"]", stats = null
                    )
                )
            )
        }
        val service = newService()

        val result = lookup(service, "痛")

        assertEquals(listOf("痛"), result.entries.map { it.headword })
        assertTrue(result.entries.single().body.text.contains("pain"))
    }

    @Test
    fun onlyOneLevelIsFollowed() = runBlocking {
        insert(
            listOf(
                row("アルファ", "アルファ", "n", "[[\"ベータ\", [\"first\"]]]"),
                row("ベータ", "ベータ", "n", "[[\"ガンマ\", [\"second\"]]]"),
                row("ガンマ", "ガンマ", "n", "[\"gamma\"]")
            )
        )
        assertNotFound(newService(), "アルファ")
    }

    @Test
    fun rowsPointingAtEachOtherDoNotLoop() = runBlocking {
        insert(
            listOf(
                row("アルファ", "アルファ", "n", "[[\"ベータ\", [\"first\"]]]"),
                row("ベータ", "ベータ", "n", "[[\"アルファ\", [\"second\"]]]")
            )
        )
        assertNotFound(newService(), "アルファ")
    }

    @Test
    fun lemmaOfAnyPartOfSpeechMatches() = runBlocking {
        insert(
            listOf(
                row("食べさせる", "食べさせる", "v1", "[[\"名詞\", [\"causative\"]]]"),
                row("名詞", "めいし", "n", "[\"noun\"]")
            )
        )
        val service = newService()

        val result = lookup(service, "食べさせた")

        // The path to 食べさせる leaves it a v1 verb, but the lemma is looked up with no
        // condition, as the original's dictionary deinflections are (translator.js:450).
        assertEquals(listOf("名詞"), result.entries.map { it.headword })
    }

    @Test
    fun rowWithDefinitionsAndFormOfShowsBoth() = runBlocking {
        insert(wiktionaryRows() + row("エックス", "エックス", "n", "[\"own definition\", [\"痛い\", [\"past\"]]]"))
        val service = newService()

        val result = lookup(service, "エックス")

        assertEquals(setOf("エックス", "痛い"), result.entries.map { it.headword }.toSet())
        assertTrue(result.entry("エックス").body.text.contains("own definition"))
    }

    @Test
    fun linkLookupFollowsFormOf() = runBlocking {
        insert(wiktionaryRows())
        val service = newService()
        val d = service.dictionaryIcon()

        val result = linkLookup(service, "いたく", "&wildcards=off")

        assertEquals(listOf("痛い"), result.entries.map { it.headword })
        val body = result.entry("痛い").body.text
        assertTrue(body, body.contains("$d adverbial"))
    }

    @Test
    fun wildcardLinkLookupDoesNotShowBlankEntries() = runBlocking {
        insert(wiktionaryRows())
        val service = newService()

        val headwords = linkLookup(service, "いた*").entries.map { it.headword }

        assertTrue(headwords.toString(), "いたく" !in headwords)
        assertTrue(headwords.toString(), "痛い" in headwords)
    }

    @Test
    fun wildcardLemmaHasNoChain() = runBlocking {
        insert(wiktionaryRows())
        val service = newService()

        val body = linkLookup(service, "いた*").entry("痛い").body.text

        // The original does not deinflect wildcard queries (display.js, _getFindDetails), so the
        // lemma reached through いたく has no chain to show. Only the dictionary's name comes
        // before the definition.
        assertTrue(body, !body.contains(service.badge()))
        assertTrue(body, !body.contains(service.dictionaryIcon()))
        assertEquals(body, dictTitle, body.substringBefore("sore").trim())
    }

    @Test
    fun wildcardFindsLemmasWithTheSameMatchType() = runBlocking {
        insert(wiktionaryRows() + row("痛いもの", "いたいもの", "n", "[\"x\"]"))
        val service = newService()

        val headwords = linkLookup(service, "いたく*").entries.map { it.headword }

        // Neither matches いたく directly, so 痛いもの is only found by a prefix lookup of the lemma 痛い.
        assertTrue(headwords.toString(), headwords.containsAll(listOf("痛い", "痛いもの")))
    }

    @Test
    fun suffixWildcardFindsLemmasBySuffix() = runBlocking {
        insert(wiktionaryRows() + row("腰が痛い", "こしがいたい", "adj-i", "[\"x\"]"))
        val service = newService()

        val headwords = linkLookup(service, "*たく").entries.map { it.headword }

        assertTrue(headwords.toString(), "腰が痛い" in headwords)
    }

    @Test
    fun primaryReadingLookupFollowsFormOf() = runBlocking {
        insert(wiktionaryRows())
        val service = newService()

        val result = linkLookup(service, "いたく", "&primary_reading=${URLEncoder.encode("いたく", "UTF-8")}")

        assertEquals(listOf("痛い"), result.entries.map { it.headword })
    }
}
