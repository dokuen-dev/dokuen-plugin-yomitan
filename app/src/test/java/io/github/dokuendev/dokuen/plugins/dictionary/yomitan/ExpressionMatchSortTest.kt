package io.github.dokuendev.dokuen.plugins.dictionary.yomitan

import android.app.Application
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.AppDatabase
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermMetaEntity
import io.github.dokuendev.dokuenreader.dictionary.DictionaryResult
import io.github.dokuendev.dokuenreader.plugin.core.PluginHostConfigKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.net.URLEncoder

/**
 * A headword whose written form matched the looked-up text sorts before one that matched only by its
 * reading, as the original's sourceTermExactMatchCount key does (translator.js,
 * _sortTermDictionaryEntries and _getHeadwordMatchCounts). The key comes right after the shortest
 * conjugation chain, so it outranks frequency and dictionary order.
 */
@RunWith(RobolectricTestRunner::class)
class ExpressionMatchSortTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private val firstTitle = "First Dict"
    private val secondTitle = "Second Dict"
    private val freqTitle = "Freq Dict"
    private var nextSequence = 1L

    @Before
    fun setUp() {
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            db = AppDatabase.getDatabase(app)
            withContext(Dispatchers.IO) {
                db.clearAllTables()
                for (title in listOf(firstTitle, secondTitle, freqTitle)) {
                    db.dictionaryDao().insertDictionary(dictionary(title))
                }
            }
            setDictionaries(active = listOf(firstTitle, secondTitle))
        }
    }

    private fun dictionary(title: String) = DictionaryEntity(
        title = title, revision = "1.0", sequenced = true, version = 3,
        importDate = System.currentTimeMillis(), prefixWildcardsSupported = true,
        styles = "", counts = null, importSuccess = true
    )

    private fun setDictionaries(active: List<String>, sortFrequencyDictionary: String = "") {
        app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE).edit()
            .putString("installed_dictionaries", listOf(firstTitle, secondTitle, freqTitle).joinToString(","))
            .putString("active_dictionaries", active.joinToString(","))
            .putString("sort_frequency_dictionary", sortFrequencyDictionary)
            .putString("sort_frequency_dictionary_order", "ascending")
            .commit()
    }

    private fun row(expression: String, reading: String, glossary: String, dictionary: String = firstTitle) =
        TermEntity(
            dictionary = dictionary, expression = expression, reading = reading,
            definitionTags = "", rules = "", score = 0.0, sequence = nextSequence++,
            termTags = "", glossary = glossary,
            expressionReverse = expression.reversed(), readingReverse = reading.reversed()
        )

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

    private fun DictionaryResult.headwords() = entries.map { it.headword }

    @Test
    fun expressionMatchOutranksDictionaryOrder() = runBlocking {
        insert(listOf(row("缶", "かん", "[\"can\"]"), row("かん", "かん", "[\"intuition\"]", dictionary = secondTitle)))
        val service = newService()

        assertEquals(listOf("かん", "缶"), lookup(service, "かん").headwords())
        assertEquals(listOf("かん", "缶"), linkLookup(service, "かん").headwords())
    }

    @Test
    fun expressionMatchOutranksFrequency() = runBlocking {
        insert(listOf(row("缶", "かん", "[\"can\"]"), row("かん", "かん", "[\"intuition\"]")))
        withContext(Dispatchers.IO) {
            db.termMetaDao().bulkAdd(
                listOf(
                    TermMetaEntity(dictionary = freqTitle, expression = "缶", mode = "freq", data = "1"),
                    TermMetaEntity(dictionary = freqTitle, expression = "かん", mode = "freq", data = "500")
                )
            )
        }
        setDictionaries(active = listOf(firstTitle, freqTitle), sortFrequencyDictionary = freqTitle)
        val service = newService()

        assertEquals(listOf("かん", "缶"), lookup(service, "かん").headwords())
        assertEquals(listOf("かん", "缶"), linkLookup(service, "かん").headwords())
    }

    @Test
    fun readingMatchesKeepTheirOtherKeys() = runBlocking {
        insert(listOf(row("缶", "かん", "[\"can\"]", dictionary = secondTitle), row("巻", "かん", "[\"volume\"]")))
        val service = newService()

        // Neither headword is written as the text, so dictionary order decides.
        assertEquals(listOf("巻", "缶"), lookup(service, "かん").headwords())
        assertEquals(listOf("巻", "缶"), linkLookup(service, "かん").headwords())
    }

    @Test
    fun formOfLemmaFoundByItsWrittenFormCounts() = runBlocking {
        // The lemma's reading differs from the text, so it is only reached through the form-of row,
        // and the lemma lookup finds it by its written form.
        insert(
            listOf(
                row("缶", "かん", "[\"can\"]"),
                row("かん", "かん", "[[\"語幹\", []]]", dictionary = secondTitle),
                row("語幹", "ごかん", "[\"stem\"]", dictionary = secondTitle)
            )
        )
        val service = newService()

        assertEquals(listOf("語幹", "缶"), lookup(service, "かん").headwords())
        assertEquals(listOf("語幹", "缶"), linkLookup(service, "かん").headwords())
    }
}
