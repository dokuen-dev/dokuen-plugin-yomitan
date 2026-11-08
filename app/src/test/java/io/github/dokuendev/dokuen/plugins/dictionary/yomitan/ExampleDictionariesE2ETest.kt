package io.github.dokuendev.dokuen.plugins.dictionary.yomitan

import android.app.Application
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.AppDatabase
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.importer.AndroidMediaLoader
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.importer.DictionaryImporter
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.importer.ImportDetails
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.importer.ImportResult
import io.github.dokuendev.dokuenreader.dictionary.DictionaryEntry
import io.github.dokuendev.dokuenreader.dictionary.DictionaryResult
import io.github.dokuendev.dokuenreader.plugin.core.PluginHostConfigKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileInputStream
import java.net.URLEncoder
import kotlin.system.measureTimeMillis

/**
 * Imports the real Wiktionary dictionary wty-ja-en (hundreds of thousands of form-of rows),
 * the pitch accent dictionary アクセント辞典v2, and the IPA dictionary wty-ja-en-ipa. It checks
 * that lookups follow form-of items to their lemma and show the lemma's pronunciations, and
 * how long they take. The dictionaries are never committed. The directory holding them is read
 * from the environment variable YOMITAN_EXAMPLE_DICTIONARIES, and the test is skipped without
 * it or when any of the three is missing.
 */
@RunWith(RobolectricTestRunner::class)
class ExampleDictionariesE2ETest {

    private fun exampleFile(name: String): File {
        val directory = System.getenv("YOMITAN_EXAMPLE_DICTIONARIES")
        assumeTrue("YOMITAN_EXAMPLE_DICTIONARIES is not set", !directory.isNullOrBlank())
        val file = File(directory, name)
        assumeTrue("$file does not exist", file.isFile)
        return file
    }

    private fun DictionaryResult.assertNoBlankBodies() {
        entries.forEach {
            assertTrue("Entry ${it.headword} has a blank body", it.body.text.isNotBlank())
        }
    }

    private fun DictionaryResult.entryFor(headword: String): DictionaryEntry =
        entries.first { it.headword == headword }

    @Test
    fun `form-of entries and pronunciations in the example dictionaries`() = runBlocking {
        val zips = listOf("wty-ja-en.zip", "[Pitch] アクセント辞典v2.zip", "wty-ja-en-ipa.zip").map { exampleFile(it) }
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = AppDatabase.getDatabase(app)
        withContext(Dispatchers.IO) { db.clearAllTables() }

        val importer = DictionaryImporter(app, db, AndroidMediaLoader())
        val titles = zips.map { zip ->
            val result = FileInputStream(zip).use { input ->
                var imported: ImportResult? = null
                val millis = measureTimeMillis { imported = importer.importDictionary(input, ImportDetails()) }
                println("=== ${zip.name} import: $millis ms ===")
                imported!!
            }
            assertNotNull("Import of ${zip.name} should succeed", result.summary)
            assertTrue("Import of ${zip.name} should report success: ${result.errors}", result.summary!!.importSuccess)
            result.summary.title
        }

        val joined = titles.joinToString(",")
        app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE).edit()
            .putString("installed_dictionaries", joined)
            .putString("active_dictionaries", joined)
            .commit()

        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
        service.onInitialize(Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") })

        val algorithm = service.getString(R.string.inflection_source_icon_algorithm)
        val dictionary = service.getString(R.string.inflection_source_icon_dictionary)

        suspend fun timedLookup(word: String): DictionaryResult {
            lateinit var lookup: DictionaryResult
            val millis = measureTimeMillis { lookup = service.onLookup(word, 0, word.length) }
            println("=== lookup $word: $millis ms, headwords ${lookup.entries.map { it.headword }} ===")
            return lookup
        }

        val itaiPast = timedLookup("痛かった")
        val itaiPastEntry = itaiPast.entryFor("痛い")
        val itaiPastBody = itaiPastEntry.body.text
        assertTrue(itaiPastBody, itaiPastBody.contains("いたい [2]"))
        assertTrue(itaiPastBody, itaiPastBody.contains("[ita̠i]"))
        assertTrue(itaiPastBody, itaiPastBody.contains("$algorithm -た"))
        assertTrue(itaiPastBody, itaiPastBody.contains("$dictionary informal past"))
        val itaiSpan = itaiPastEntry.body.pitchAccentSpans!!.single()
        assertEquals("LHLL", itaiSpan.pitchPattern)
        assertEquals("いたい", itaiPastBody.substring(itaiSpan.startIndex, itaiSpan.endIndex))
        itaiPast.assertNoBlankBodies()

        val itaku = timedLookup("いたく")
        val itakuBody = itaku.entryFor("痛い").body.text
        assertTrue(itakuBody, itakuBody.contains("$dictionary adverbial"))
        assertTrue(itakuBody, itakuBody.contains("$dictionary continuative stem"))
        itaku.assertNoBlankBodies()

        val wildcard = timedLookup("?query=${URLEncoder.encode("い*", "UTF-8")}")
        assertEquals(32, wildcard.entries.size)
        wildcard.assertNoBlankBodies()

        val tabeta = timedLookup("食べた")
        assertTrue(tabeta.entries.any { it.headword == "食べる" })
        tabeta.assertNoBlankBodies()

        val taberu = timedLookup("食べる")
        val taberuBody = taberu.entryFor("食べる").body.text
        assertTrue(taberuBody, taberuBody.contains("たべる [2]"))
        assertTrue(taberuBody, taberuBody.contains("[ta̠be̞ɾɯ̟]"))
        taberu.assertNoBlankBodies()
    }
}
