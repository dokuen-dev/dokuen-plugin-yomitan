package io.github.dokuendev.dokuen.plugins.dictionary.yomitan

import android.app.Application
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.AppDatabase
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermMetaEntity
import io.github.dokuendev.dokuenreader.dictionary.DictionaryEntry
import io.github.dokuendev.dokuenreader.dictionary.DictionaryErrorCode
import io.github.dokuendev.dokuenreader.dictionary.DictionaryException
import io.github.dokuendev.dokuenreader.dictionary.DictionaryResult
import io.github.dokuendev.dokuenreader.plugin.core.PluginHostConfigKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/**
 * Lookups of terms that have `pitch` and `ipa` term_meta rows, which are shown between the
 * frequencies and the definitions.
 */
@RunWith(RobolectricTestRunner::class)
class PronunciationLookupTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private var nextSequence = 1L

    private val allDictionaries = listOf("Terms", "Terms2", "Acc", "IPA", "Freq")

    @Before
    fun setUp() {
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            db = AppDatabase.getDatabase(app)
            withContext(Dispatchers.IO) {
                db.clearAllTables()
                allDictionaries.forEach { db.dictionaryDao().insertDictionary(dictionary(it)) }
            }
            setActive(listOf("Terms", "Terms2", "Acc", "IPA", "Freq"))
        }
    }

    private fun dictionary(title: String) = DictionaryEntity(
        title = title, revision = "1.0", sequenced = true, version = 3,
        importDate = System.currentTimeMillis(), prefixWildcardsSupported = true,
        styles = "", counts = null, importSuccess = true
    )

    private fun setActive(active: List<String>) {
        app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE).edit()
            .putString("installed_dictionaries", allDictionaries.joinToString(","))
            .putString("active_dictionaries", active.joinToString(","))
            .commit()
    }

    private fun term(
        expression: String,
        reading: String,
        glossary: String,
        dictionary: String = "Terms"
    ) = TermEntity(
        dictionary = dictionary, expression = expression, reading = reading,
        definitionTags = "", rules = "", score = 0.0, sequence = nextSequence++,
        termTags = "", glossary = glossary,
        expressionReverse = expression.reversed(), readingReverse = reading.reversed()
    )

    private fun pitch(expression: String, reading: String, position: Int, dictionary: String = "Acc") =
        meta(expression, "pitch", """{"reading":"$reading","pitches":[{"position":$position}]}""", dictionary)

    private fun meta(expression: String, mode: String, data: String, dictionary: String) =
        TermMetaEntity(dictionary = dictionary, expression = expression, mode = mode, data = data)

    private suspend fun insert(terms: List<TermEntity> = emptyList(), metas: List<TermMetaEntity> = emptyList()) =
        withContext(Dispatchers.IO) {
            db.termDao().bulkAdd(terms)
            db.termMetaDao().bulkAdd(metas)
        }

    private suspend fun newService(): YomitanDictionaryPluginService {
        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
        service.onInitialize(Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") })
        return service
    }

    private suspend fun lookup(word: String): DictionaryResult =
        newService().onLookup(word, 0, word.length)

    private fun DictionaryResult.entry(headword: String): DictionaryEntry = entries.single { it.headword == headword }

    private fun String.occurrences(part: String): Int = windowed(part.length).count { it == part }

    private suspend fun standardRows() = insert(
        terms = listOf(term("痛い", "いたい", "[\"sore\"]")),
        metas = listOf(
            meta("痛い", "freq", "42", "Freq"),
            pitch("痛い", "いたい", 2),
            meta("痛い", "ipa", """{"reading":"いたい","transcriptions":[{"ipa":"[ita̠i]"}]}""", "IPA")
        )
    )

    @Test
    fun pronunciationsFollowFrequenciesAndPrecedeDefinitions() = runBlocking {
        standardRows()

        val body = lookup("痛い").entry("痛い").body.text

        val frequency = body.indexOf("42")
        val pitch = body.indexOf("いたい [2]")
        val definition = body.indexOf("sore")
        assertTrue(body, frequency >= 0)
        assertTrue(body, pitch > frequency)
        assertTrue(body, definition > pitch)
    }

    @Test
    fun pitchAndIpaAreNumberedByDictionaryOrder() = runBlocking {
        standardRows()
        setActive(listOf("Terms", "IPA", "Acc"))

        val entry = lookup("痛い").entry("痛い")

        val markers = entry.body.blockSpans.orEmpty()
            .filter { it.listMarker == "1." || it.listMarker == "2." }
            .associate { it.listMarker to entry.body.text.substring(it.startIndex, it.endIndex) }
        assertTrue(markers.toString(), markers["1."]!!.contains("[ita̠i]"))
        assertTrue(markers.toString(), markers["2."]!!.contains("いたい [2]"))
    }

    @Test
    fun sectionAppearsOncePerEntry() = runBlocking {
        insert(
            terms = listOf(
                term("痛い", "いたい", "[\"sore\"]", "Terms"),
                term("痛い", "いたい", "[\"painful\"]", "Terms2")
            ),
            metas = listOf(pitch("痛い", "いたい", 2))
        )

        val result = lookup("痛い")

        assertEquals(1, result.entries.size)
        val body = result.entries.single().body.text
        assertTrue(body, body.contains("sore"))
        assertTrue(body, body.contains("painful"))
        assertEquals(body, 1, body.occurrences("いたい [2]"))
    }

    @Test
    fun otherReadingIsNotShown() = runBlocking {
        insert(
            terms = listOf(term("打ち込む", "うちこむ", "[\"to drive in\"]")),
            metas = listOf(pitch("打ち込む", "うちこむ", 0), pitch("打ち込む", "ぶちこむ", 3))
        )

        val body = lookup("打ち込む").entry("打ち込む").body.text

        assertTrue(body, body.contains("うちこむ [0]"))
        assertTrue(body, !body.contains("ぶちこむ"))
    }

    @Test
    fun inactiveDictionaryIsNotShown() = runBlocking {
        standardRows()
        setActive(listOf("Terms", "IPA", "Freq"))

        val body = lookup("痛い").entry("痛い").body.text

        assertTrue(body, !body.contains("[2]"))
        assertTrue(body, body.contains("[ita̠i]"))
    }

    @Test
    fun pronunciationOnlyDictionaryAloneFindsNothing() = runBlocking {
        standardRows()
        setActive(listOf("Acc"))

        try {
            val result = lookup("痛い")
            fail("Expected WORD_NOT_FOUND, got ${result.entries.map { it.headword }}")
        } catch (e: DictionaryException) {
            assertEquals(DictionaryErrorCode.WORD_NOT_FOUND, e.errorCode)
        }
    }

    @Test
    fun tagsUseThePronunciationDictionarysTagBank() = runBlocking {
        insert(
            terms = listOf(term("痛い", "いたい", "[\"sore\"]")),
            metas = listOf(
                meta("痛い", "pitch", """{"reading":"いたい","pitches":[{"position":2,"tags":["kansai"]}]}""", "Acc")
            )
        )
        withContext(Dispatchers.IO) {
            db.tagMetaDao().bulkAdd(
                listOf(TagMetaEntity(dictionary = "Acc", name = "kansai", category = "frequent", order = 0, notes = "Kansai dialect", score = 0))
            )
        }

        val entry = lookup("痛い").entry("痛い")

        val span = entry.body.styledSpans!!.single {
            entry.body.text.substring(it.startIndex, it.endIndex) == " kansai "
        }
        assertEquals(0xFF5BC0DE.toInt(), span.style.textBackgroundColor)
        assertEquals("Kansai dialect", span.style.hoverText)
    }

    @Test
    fun kanaHeadwordMatches() = runBlocking {
        insert(
            terms = listOf(term("いたい", "いたい", "[\"ouch\"]")),
            metas = listOf(pitch("いたい", "いたい", 2))
        )

        val body = lookup("いたい").entry("いたい").body.text

        assertTrue(body, body.contains("いたい [2]"))
    }

    private fun pitchSpanTexts(entry: DictionaryEntry): List<String> {
        val spans = entry.body.pitchAccentSpans
        assertNotNull(spans)
        return spans!!.map { entry.body.text.substring(it.startIndex, it.endIndex) }
    }

    @Test
    fun spanSurvivesInflectionRuleChain() = runBlocking {
        insert(
            terms = listOf(term("痛い", "いたい", "[\"sore\"]").copy(rules = "adj-i")),
            metas = listOf(pitch("痛い", "いたい", 2))
        )

        val entry = lookup("痛かった").entry("痛い")

        assertEquals(listOf("いたい"), pitchSpanTexts(entry))
    }

    @Test
    fun spanSurvivesMergingBlocks() = runBlocking {
        insert(
            terms = listOf(
                term("痛い", "いたい", "[\"sore\"]", "Terms"),
                term("痛い", "いたい", "[\"painful\"]", "Terms2")
            ),
            metas = listOf(pitch("痛い", "いたい", 2))
        )

        val entry = lookup("痛い").entries.single()

        assertTrue(entry.body.text, entry.body.text.contains("painful"))
        assertEquals(listOf("いたい"), pitchSpanTexts(entry))
    }
}
