package io.github.dokuendev.dokuen.plugins.dictionary.yomitan

import android.app.Application
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiCardFormat
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiDroidClient
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiDuplicateScope
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiEntryType
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiField
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiSettings
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiSettingsStore
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.AppDatabase
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.KanjiEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermEntity
import io.github.dokuendev.dokuenreader.dictionary.DictionaryEntry
import io.github.dokuendev.dokuenreader.dictionary.DictionaryResult
import io.github.dokuendev.dokuenreader.plugin.core.PluginHostConfigKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.net.URLEncoder

/** Lookups show at most 32 entries, as the original's maxResults does by default. */
@RunWith(RobolectricTestRunner::class)
class LookupResultLimitTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private val dictTitle = "Limit Dict"
    private val secondTitle = "Second Limit Dict"
    private var nextSequence = 1L

    @Before
    fun setUp() {
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            db = AppDatabase.getDatabase(app)
            withContext(Dispatchers.IO) {
                db.clearAllTables()
                db.dictionaryDao().insertDictionary(dictionary(dictTitle))
                db.dictionaryDao().insertDictionary(dictionary(secondTitle))
            }
            setDictionaries(installed = listOf(dictTitle, secondTitle), active = listOf(dictTitle, secondTitle))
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

    /** A row with no separate reading has its expression as its reading, as both importers store it. */
    private fun row(expression: String, reading: String, glossary: String, dictionary: String = dictTitle) =
        TermEntity(
            dictionary = dictionary, expression = expression, reading = reading,
            definitionTags = "", rules = "", score = 0.0, sequence = nextSequence++,
            termTags = "", glossary = glossary,
            expressionReverse = expression.reversed(), readingReverse = reading.reversed()
        )

    /**
     * Rows for [count] headwords, named 語00, 語01, and so on, that all have the reading [reading].
     * They are made last first, so the database returns them in the reverse of their sort order and
     * a limit applied before the sort would keep the wrong ones.
     */
    private fun headwordRows(count: Int, reading: String) =
        (count - 1 downTo 0).map { row("語%02d".format(it), reading, "[\"meaning $it\"]") }

    private fun expectedHeadwords(count: Int) = (0 until count).map { "語%02d".format(it) }

    private suspend fun insert(rows: List<TermEntity>) = withContext(Dispatchers.IO) { db.termDao().bulkAdd(rows) }

    private suspend fun newService(): YomitanDictionaryPluginService {
        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
        service.onInitialize(Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") })
        return service
    }

    private suspend fun lookup(service: YomitanDictionaryPluginService, text: String): DictionaryResult =
        service.onLookup(text, 0, text.length)

    private suspend fun linkLookup(service: YomitanDictionaryPluginService, query: String): DictionaryResult {
        val link = "?query=${URLEncoder.encode(query, "UTF-8")}"
        return service.onLookup(link, 0, link.length)
    }

    private fun addPayload(entry: DictionaryEntry): String =
        entry.body.styledSpans!!
            .mapNotNull { it.style.linkUrl }
            .first { it.startsWith("action:anki_add?") }
            .removePrefix("action:")

    @Test
    fun scannedLookupShowsAtMost32Entries() = runBlocking {
        insert(headwordRows(40, "あ"))
        val service = newService()

        val result = lookup(service, "あ")

        // The headwords tie on every sort key before the expression, so they come in expression order.
        assertEquals(expectedHeadwords(32), result.entries.map { it.headword })
    }

    @Test
    fun limitCountsHeadwordsNotRows() = runBlocking {
        insert(headwordRows(40, "あ") + row("語05", "あ", "[\"second dictionary meaning\"]", dictionary = secondTitle))
        val service = newService()

        val result = lookup(service, "あ")

        assertEquals(expectedHeadwords(32), result.entries.map { it.headword })
        val body = result.entries.single { it.headword == "語05" }.body.text
        assertTrue(body, body.contains("meaning 5"))
        assertTrue(body, body.contains("second dictionary meaning"))
    }

    @Test
    fun scannedHeadwordWrittenAsTheTextIsNotCut() = runBlocking {
        insert(headwordRows(33, "かん") + row("かん", "かん", "[\"exact\"]", dictionary = secondTitle))
        val service = newService()

        val result = lookup(service, "かん")

        // The 33 headwords match only by their reading, so the one written as the text comes first,
        // although its dictionary is second.
        assertEquals(listOf("かん") + expectedHeadwords(31), result.entries.map { it.headword })
    }

    @Test
    fun linkHeadwordWrittenAsTheQueryIsNotCut() = runBlocking {
        insert(headwordRows(33, "かん") + row("かん", "かん", "[\"exact\"]", dictionary = secondTitle))
        val service = newService()

        val result = linkLookup(service, "かん")

        assertEquals(listOf("かん") + expectedHeadwords(31), result.entries.map { it.headword })
    }

    @Test
    fun popupQueryIsTheLongestMatch() = runBlocking {
        insert(headwordRows(40, "あい") + row("あ", "あ", "[\"short\"]"))
        val client = mock(AnkiDroidClient::class.java)
        whenever(client.isAnkiDroidInstalled()).thenReturn(true)
        whenever(client.hasPermission()).thenReturn(true)
        whenever(client.getFieldList(any())).thenReturn(listOf("Front"))
        whenever(client.getDeckList()).thenReturn(mapOf(1L to "Default"))
        whenever(client.findDuplicateNotes(any(), any(), any(), any<AnkiDuplicateScope>(), any()))
            .thenReturn(emptyList())
        AnkiSettingsStore.save(
            app,
            AnkiSettings(
                enabled = true,
                cardFormats = listOf(
                    AnkiCardFormat(
                        name = "Vocab", type = AnkiEntryType.TERM, deckId = 1L, deckName = "Default",
                        modelId = 2L, modelName = "Basic",
                        fields = mapOf("Front" to AnkiField(value = "{expression}"))
                    )
                )
            )
        )
        val service = newService()
        service.ankiDroidClient = client

        val entries = service.onLookup("あいう", 0, 1).entries

        // The sort's first key is the matched length, descending, so the group with the longest
        // match always comes first and the limit can never cut it off.
        assertEquals(expectedHeadwords(32), entries.map { it.headword })
        for (entry in entries) {
            assertEquals("あい", service.ankiNoteDataForLink(addPayload(entry))!!.searchQuery)
        }
    }

    @Test
    fun linkLookupShowsAtMost32Entries() = runBlocking {
        insert(headwordRows(40, "あ"))
        val service = newService()

        // An exact query on the reading gets the rows in database order. A wildcard query on the
        // expression would get them already sorted, since it walks the expression index.
        val result = linkLookup(service, "あ")

        assertEquals(expectedHeadwords(32), result.entries.map { it.headword })
    }

    @Test
    fun kanjiLookupShowsAtMost32Entries() = runBlocking {
        val titles = (0 until 33).map { "Kanji Dict %02d".format(it) }
        withContext(Dispatchers.IO) {
            titles.forEachIndexed { index, title ->
                db.dictionaryDao().insertDictionary(dictionary(title))
                db.kanjiDao().bulkAdd(
                    listOf(
                        KanjiEntity(
                            dictionary = title, character = "日", onyomi = "", kunyomi = "", tags = "",
                            meanings = "[\"sense-$index-end\"]", stats = null
                        )
                    )
                )
            }
        }
        // Activated in the reverse of the order the rows were added, so the database order is the
        // reverse of the dictionary order.
        setDictionaries(installed = titles, active = titles.reversed())
        val service = newService()

        val link = "?kanji=${URLEncoder.encode("日", "UTF-8")}"
        val result = service.onLookup(link, 0, link.length)

        assertEquals(32, result.entries.size)
        // The entries are in dictionary order, so the dictionary left out is the last active one,
        // which was added first.
        result.entries.forEachIndexed { index, entry ->
            assertTrue(entry.body.text, entry.body.text.contains("sense-${32 - index}-end"))
        }
    }

    @Test
    fun fewerResultsAreUntouched() = runBlocking {
        insert(headwordRows(3, "あ"))
        val service = newService()

        assertEquals(expectedHeadwords(3), lookup(service, "あ").entries.map { it.headword })
    }
}
