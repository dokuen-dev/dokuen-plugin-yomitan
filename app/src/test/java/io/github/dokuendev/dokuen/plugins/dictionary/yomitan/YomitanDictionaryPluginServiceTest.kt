package io.github.dokuendev.dokuen.plugins.dictionary.yomitan

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.AppDatabase
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.KanjiEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermMetaEntity
import io.github.dokuendev.dokuenreader.dictionary.DictionaryEntry
import io.github.dokuendev.dokuenreader.dictionary.DictionaryException
import io.github.dokuendev.dokuenreader.plugin.core.PluginHostConfigKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class YomitanDictionaryPluginServiceTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private val dictTitle = "Test Dict"

    @Before
    fun setUp() {
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            db = AppDatabase.getDatabase(app)

            withContext(Dispatchers.IO) {
                db.clearAllTables()

                // Insert mock dictionary summary with all required fields
                db.dictionaryDao().insertDictionary(
                    DictionaryEntity(
                        title = dictTitle,
                        revision = "1.0",
                        sequenced = true,
                        version = 3,
                        importDate = System.currentTimeMillis(),
                        prefixWildcardsSupported = true,
                        styles = "",
                        counts = null,
                        importSuccess = true,
                        author = "Test Author",
                        description = "Test Description",
                        attribution = "Test Attribution"
                    )
                )

                // Insert mock terms (homophones for 湯: ゆ and とう)
                db.termDao().bulkAdd(
                    listOf(
                        TermEntity(
                            dictionary = dictTitle,
                            expression = "湯",
                            reading = "ゆ",
                            definitionTags = "",
                            rules = "",
                            score = 100.0,
                            sequence = 1,
                            termTags = "",
                            glossary = "[\"hot water\"]"
                        ),
                        TermEntity(
                            dictionary = dictTitle,
                            expression = "湯",
                            reading = "とう",
                            definitionTags = "",
                            rules = "",
                            score = 50.0,
                            sequence = 2,
                            termTags = "",
                            glossary = "[\"hot spring / bath\"]"
                        ),
                        TermEntity(
                            dictionary = dictTitle,
                            expression = "水入り",
                            reading = "みずいり",
                            definitionTags = "",
                            rules = "",
                            score = 200.0,
                            sequence = 3,
                            termTags = "",
                            glossary = "[\"water entry\"]"
                        )
                    )
                )
            }

            // Set shared preference for active dictionaries
            val prefs = app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE)
            prefs.edit()
                .putString("installed_dictionaries", dictTitle)
                .putString("active_dictionaries", dictTitle)
                .commit()
        }
    }

    @Test
    fun testInternalLinkLookupWithExactReading() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }

            val initResult = service.onInitialize(config)
            assertNotNull(initResult)

            // 1. Look up with primary_reading = ゆ (URL-encoded to %E3%82%86)
            val queryUrl = "?query=%E6%B9%AF&wildcards=off&primary_reading=%E3%82%86"
            val result = service.onLookup(queryUrl, 0, queryUrl.length)

            assertNotNull(result)
            assertEquals(1, result.entries.size)
            assertEquals("湯", result.entries[0].headword)
            assertTrue(result.entries[0].body.text.contains("hot water"))

            // 2. Look up with primary_reading = とう (URL-encoded to %E3%81%A8%E3%81%86)
            val queryUrl2 = "?query=%E6%B9%AF&wildcards=off&primary_reading=%E3%81%A8%E3%81%86"
            val result2 = service.onLookup(queryUrl2, 0, queryUrl2.length)

            assertNotNull(result2)
            assertEquals(1, result2.entries.size)
            assertEquals("湯", result2.entries[0].headword)
            assertTrue(result2.entries[0].body.text.contains("hot spring / bath"))
        }
    }

    @Test
    fun testInternalLinkLookupWithWildcardPrefix() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }

            service.onInitialize(config)

            // Prefix wildcard search for "水*" (URL-encoded to %E6%B0%B4*)
            val queryUrl = "?query=%E6%B0%B4*&wildcards=on"
            val result = service.onLookup(queryUrl, 0, queryUrl.length)

            assertNotNull(result)
            assertEquals(1, result.entries.size)
            assertEquals("水入り", result.entries[0].headword)
            assertTrue(result.entries[0].body.text.contains("water entry"))
        }
    }

    @Test
    fun testLookupNoActiveDictionary() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            // Clear active dictionaries
            val prefs = app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE)
            prefs.edit().remove("active_dictionaries").commit()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
            }
            service.onInitialize(config)

            try {
                service.onLookup("湯", 0, 1)
                fail("Expected DictionaryException to be thrown")
            } catch (e: DictionaryException) {
                assertTrue(e.message!!.contains("No dictionaries have been installed or enabled yet."))
            }
        }
    }

    @Test
    fun testLookupNoResults() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }
            service.onInitialize(config)

            try {
                // "猫" is not in our mock database
                service.onLookup("猫", 0, 1)
                fail("Expected DictionaryException to be thrown")
            } catch (e: DictionaryException) {
                assertTrue(e.message!!.contains("No definitions found"))
            }
        }
    }

    @Test
    fun testDarkModeInitialization() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "dark")
                putString("active_dictionary", dictTitle)
            }
            val initResult = service.onInitialize(config)
            assertNotNull(initResult)
            for (field in initResult::class.java.declaredFields) {
                println("INITRESULT FIELD: " + field.name + " of type " + field.type.name)
            }
            for (method in initResult::class.java.declaredMethods) {
                println("INITRESULT METHOD: " + method.name + " returning " + method.returnType.name)
            }
        }
    }

    @Test
    fun testLookupKanjiEntries() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }
            service.onInitialize(config)

            // Insert a mock KanjiEntity
            withContext(Dispatchers.IO) {
                db.kanjiDao().bulkAdd(
                    listOf(
                        KanjiEntity(
                            dictionary = dictTitle,
                            character = "湯",
                            onyomi = "トウ",
                            kunyomi = "ゆ",
                            tags = "grade3",
                            meanings = "[\"hot water\"]",
                            stats = "{\"stroke_count\":\"12\"}"
                        )
                    )
                )
            }

            // Add a kanji entry for "木", which, unlike "湯" (see setUp()), has no term entry
            withContext(Dispatchers.IO) {
                db.kanjiDao().bulkAdd(
                    listOf(
                        KanjiEntity(
                            dictionary = dictTitle,
                            character = "木",
                            onyomi = "モク",
                            kunyomi = "き",
                            tags = "",
                            meanings = "[\"tree\"]",
                            stats = null
                        )
                    )
                )
            }

            // Look up "木", which only exists in the kanji table, not the terms table
            val result = service.onLookup("木", 0, 1)
            assertNotNull(result)
            assertEquals(1, result.entries.size)
            assertEquals("木", result.entries[0].headword)
            assertTrue(result.entries[0].body.text.contains("tree"))
        }
    }

    @Test
    fun testLookupScanAndDeinflect() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }
            service.onInitialize(config)

            // Look up "水入り" via scan (non-link query)
            val result = service.onLookup("水入りです", 0, 3)
            assertNotNull(result)
            assertTrue(result.entries.isNotEmpty())
            val matched = result.entries.find { it.headword == "水入り" }
            assertNotNull("Should find scan match for 水入り", matched)
            assertTrue(matched!!.body.text.contains("water entry"))
        }
    }

    @Test
    fun testLookupSortingAndPrioritization() = runBlocking {
        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

        val dict1 = "Priority Dict"
        val dict2 = "Secondary Dict"

        val prefs = app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE)
        prefs.edit()
            .putString("installed_dictionaries", "$dict1,$dict2")
            .putString("active_dictionaries", "$dict1,$dict2")
            .commit()

        withContext(Dispatchers.IO) {
            db.dictionaryDao().insertDictionary(
                DictionaryEntity(
                    title = dict1, revision = "1.0", sequenced = true, version = 3,
                    importDate = System.currentTimeMillis(), prefixWildcardsSupported = true,
                    styles = "", counts = null, importSuccess = true, author = "Auth",
                    description = "Desc", attribution = "Attr"
                )
            )
            db.dictionaryDao().insertDictionary(
                DictionaryEntity(
                    title = dict2, revision = "1.0", sequenced = true, version = 3,
                    importDate = System.currentTimeMillis(), prefixWildcardsSupported = true,
                    styles = "", counts = null, importSuccess = true, author = "Auth",
                    description = "Desc", attribution = "Attr"
                )
            )

            db.termDao().bulkAdd(
                listOf(
                    TermEntity(
                        dictionary = dict2, expression = "食べさせられた", reading = "たべさせられた",
                        definitionTags = "", rules = "", score = 10.0, sequence = 1, termTags = "",
                        glossary = "[\"to be made to eat (long match)\"]"
                    ),
                    // 食べる is reached by deinflecting 食べさせられた, which only finds entries whose parts of
                    // speech allow the result's word class: an ichidan verb ("v1").
                    TermEntity(
                        dictionary = dict1, expression = "食べる", reading = "たべる",
                        definitionTags = "", rules = "v1", score = 100.0, sequence = 2, termTags = "",
                        glossary = "[\"to eat (dict1 high score)\"]"
                    ),
                    TermEntity(
                        dictionary = dict1, expression = "食べる", reading = "たべる",
                        definitionTags = "", rules = "v1", score = 20.0, sequence = 3, termTags = "",
                        glossary = "[\"to eat (dict1 low score)\"]"
                    ),
                    TermEntity(
                        dictionary = dict2, expression = "食べる", reading = "たべる",
                        definitionTags = "", rules = "v1", score = 50.0, sequence = 4, termTags = "",
                        glossary = "[\"to eat (dict2 match)\"]"
                    )
                )
            )
        }

        val config = Bundle().apply {
            putString(PluginHostConfigKeys.UI_THEME, "light")
        }
        service.onInitialize(config)

        val result = service.onLookup("食べさせられたです", 0, 7)
        assertNotNull(result)
        assertEquals(2, result.entries.size)

        assertEquals("食べさせられた", result.entries[0].headword)
        assertTrue(result.entries[0].body.text.contains("long match"))

        assertEquals("食べる", result.entries[1].headword)
        assertTrue(result.entries[1].body.text.contains("dict1 high score"))
        assertTrue(result.entries[1].body.text.contains("dict1 low score"))
        assertTrue(result.entries[1].body.text.contains("dict2 match"))
    }

    @Test
    fun testLookupCursorEndIndexSelection() = runBlocking {
        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

        val prefs = app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE)
        prefs.edit()
            .putString("installed_dictionaries", dictTitle)
            .putString("active_dictionaries", dictTitle)
            .commit()

        withContext(Dispatchers.IO) {
            db.termDao().bulkAdd(
                listOf(
                    TermEntity(
                        dictionary = dictTitle, expression = "短い", reading = "みじかい",
                        definitionTags = "", rules = "", score = 100.0, sequence = 10, termTags = "",
                        glossary = "[\"short\"]"
                    ),
                    TermEntity(
                        dictionary = dictTitle, expression = "短い言葉", reading = "みじかいことば",
                        definitionTags = "", rules = "", score = 50.0, sequence = 11, termTags = "",
                        glossary = "[\"short word\"]"
                    )
                )
            )
        }

        val config = Bundle().apply {
            putString(PluginHostConfigKeys.UI_THEME, "light")
        }
        service.onInitialize(config)

        // Select the longer word "短い言葉" (length 4).
        // Since cursorEndIndex is 4, minLen should be 4.
        // It scans lengths down to 4.
        // The word "短い" (length 2) should NOT be in the results.
        val result1 = service.onLookup("短い言葉です", 0, 4)
        assertNotNull(result1)

        val foundShortWord = result1.entries.any { it.headword == "短い" }
        assertTrue("Shorter word '短い' should not be found when cursor selection length is 4", !foundShortWord)

        val foundLongWord = result1.entries.any { it.headword == "短い言葉" }
        assertTrue("Longer word '短い言葉' should be found", foundLongWord)
    }

    @Test
    fun testKanjiLinkLookupRoutesToKanjiDictionary() {
        // When the user taps a kanji character in a term headword, TermEntryRenderer
        // produces a linkUrl of "lookup:?kanji=<char>". The host strips the "lookup:"
        // prefix and calls onLookup("?kanji=木", 0, len). This must route through
        // lookupInternalLink -> lookupKanjiDirect - NOT through scanAndDeinflectLookup
        // or the term path - even if a term entry for that character also exists.
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }
            service.onInitialize(config)

            // Insert a kanji entry for 湯 (a term entry for 湯 already exists in setUp())
            withContext(Dispatchers.IO) {
                db.kanjiDao().bulkAdd(
                    listOf(
                        KanjiEntity(
                            dictionary = dictTitle,
                            character = "湯",
                            onyomi = "トウ",
                            kunyomi = "ゆ",
                            tags = "",
                            meanings = "[\"hot water (kanji entry)\"]",
                            stats = null
                        )
                    )
                )
            }

            // The contextText arriving at onLookup is exactly what was after "lookup:"
            // in the linkUrl produced by appendKanjiLinkHeadword.
            val contextText = "?kanji=湯"
            val result = service.onLookup(contextText, 0, contextText.length)

            assertNotNull(result)
            assertEquals(1, result.entries.size)
            assertEquals("湯", result.entries[0].headword)
            // Must come from the kanji entry, not any term entry
            assertTrue(
                "Result should be from the kanji entry",
                result.entries[0].body.text.contains("hot water (kanji entry)")
            )
        }
    }

    @Test
    fun testKanjiLinkLookupReturnsNotFoundWhenKanjiDictInstalledButCharacterMissing() {
        // A kanji dictionary IS installed (countKanji > 0) but has no entry for 湯.
        // This is the normal "character not in dictionary" case, which should produce
        // a WORD_NOT_FOUND exception, the same as any other failed lookup.
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }
            service.onInitialize(config)

            // Insert a kanji entry for a different character (日) so that countKanji > 0,
            // making the active dictionary recognisable as a kanji dictionary.
            // 湯 intentionally has no kanji entry.
            withContext(Dispatchers.IO) {
                db.kanjiDao().bulkAdd(
                    listOf(
                        KanjiEntity(
                            dictionary = dictTitle,
                            character = "日",
                            onyomi = "ニチ ジツ",
                            kunyomi = "ひ",
                            tags = "",
                            meanings = """[" sun ", " day "]""",
                            stats = null
                        )
                    )
                )
            }

            val contextText = "?kanji=湯"
            try {
                service.onLookup(contextText, 0, contextText.length)
                fail("Expected DictionaryException for character missing from kanji dictionary")
            } catch (e: DictionaryException) {
                assertTrue(e.message!!.contains("No definitions found"))
            }
        }
    }

    @Test
    fun testKanjiLinkLookupReturnsInformationalEntryWhenNoKanjiDictInstalled() {
        // No kanji dictionary is installed at all (countKanji == 0 for all active dicts).
        // The user tapped a ?kanji= link that we produced, so instead of a WORD_NOT_FOUND
        // error we return a success result with a message explaining what to do.
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }
            service.onInitialize(config)

            // setUp() inserts only term entries, no kanji entries, so countKanji == 0.
            val contextText = "?kanji=湯"
            val result = service.onLookup(contextText, 0, contextText.length)

            assertNotNull(result)
            assertEquals("Should return exactly one informational entry", 1, result.entries.size)

            val entry = result.entries[0]
            assertEquals("湯", entry.headword)
            assertTrue(
                "Body should explain that no kanji dictionary is installed",
                entry.body.text.contains("No kanji dictionary")
            )
            assertTrue(
                "Body should instruct user to install a kanji dictionary",
                entry.body.text.contains("install")
            )
        }
    }

    @Test
    fun testInternalLinkPreservesAllQueryParameters() {
        // Regression test: before the fix, convertHrefToLinkUrl stripped all parameters
        // except "query", so primary_reading and wildcards were silently discarded.
        // Now the full ?-href is passed verbatim to lookupInternalLink, which parses
        // all parameters via parseQueryParams.
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }
            service.onInitialize(config)

            // The href "?query=%E6%B9%AF&wildcards=off&primary_reading=%E3%82%86"
            // decodes to: query=湯, wildcards=off, primary_reading=ゆ
            // primary_reading=ゆ should select only the "hot water" sense, not "hot spring"
            val contextText = "?query=%E6%B9%AF&wildcards=off&primary_reading=%E3%82%86"
            val result = service.onLookup(contextText, 0, contextText.length)

            assertNotNull(result)
            assertEquals(1, result.entries.size)
            assertEquals("湯", result.entries[0].headword)
            assertTrue(
                "primary_reading=ゆ should select the 'hot water' sense",
                result.entries[0].body.text.contains("hot water")
            )
        }
    }

    @Test
    fun `a deinflected entry shows its term tags before its inflection rule chain`() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
            service.onInitialize(Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString(PluginHostConfigKeys.HOST_SDK_VERSION, "0.11.0")
                putString("active_dictionary", dictTitle)
            })
            withContext(Dispatchers.IO) {
                db.termDao().bulkAdd(
                    listOf(
                        TermEntity(
                            dictionary = dictTitle,
                            expression = "食べる",
                            reading = "たべる",
                            definitionTags = "v1",
                            rules = "v1",
                            score = 100.0,
                            sequence = 12,
                            termTags = "⭐ ichi1",
                            glossary = "[\"to eat\"]"
                        )
                    )
                )
            }

            val entry = service.onLookup("食べた", 0, 3).entries.single { it.headword == "食べる" }

            val icon = service.getString(R.string.inflection_source_icon_algorithm)
            val body = entry.body.text
            assertTrue(body, body.startsWith("⭐ ichi1\n$icon -た\nv1 $dictTitle\n"))
        }
    }

    @Test
    fun `a deinflected entry merged from two dictionaries shows its inflection rule chain once`() {
        runBlocking {
            val secondDict = "Second Dict"
            withContext(Dispatchers.IO) {
                db.dictionaryDao().insertDictionary(
                    DictionaryEntity(
                        title = secondDict,
                        revision = "1.0",
                        sequenced = true,
                        version = 3,
                        importDate = System.currentTimeMillis(),
                        prefixWildcardsSupported = true,
                        styles = "",
                        counts = null,
                        importSuccess = true
                    )
                )
                db.termDao().bulkAdd(
                    listOf(
                        TermEntity(
                            dictionary = dictTitle,
                            expression = "食べる",
                            reading = "たべる",
                            definitionTags = "v1",
                            rules = "v1",
                            score = 100.0,
                            sequence = 12,
                            termTags = "⭐",
                            glossary = "[\"to eat\"]"
                        ),
                        TermEntity(
                            dictionary = secondDict,
                            expression = "食べる",
                            reading = "たべる",
                            definitionTags = "v1",
                            rules = "v1",
                            score = 100.0,
                            sequence = 20,
                            termTags = "",
                            glossary = "[\"to consume\"]"
                        )
                    )
                )
            }
            app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE).edit()
                .putString("installed_dictionaries", "$dictTitle,$secondDict")
                .putString("active_dictionaries", "$dictTitle,$secondDict")
                .commit()

            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
            service.onInitialize(Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString(PluginHostConfigKeys.HOST_SDK_VERSION, "0.11.0")
            })

            val entry = service.onLookup("食べた", 0, 3).entries.single { it.headword == "食べる" }

            val icon = service.getString(R.string.inflection_source_icon_algorithm)
            val chainLine = "$icon -た"
            val body = entry.body.text
            assertTrue(body, body.contains("to eat") && body.contains("to consume"))
            assertEquals(body, 1, body.windowed(chainLine.length).count { it == chainLine })
            assertTrue(body, body.startsWith("⭐\n$chainLine\n"))
        }
    }

    @Test
    fun `a merged entry shows its term tags and frequencies once`() {
        runBlocking {
            val secondDict = "Second Dict"
            val freqDict = "Freq Dict"
            withContext(Dispatchers.IO) {
                for (title in listOf(secondDict, freqDict)) {
                    db.dictionaryDao().insertDictionary(
                        DictionaryEntity(
                            title = title,
                            revision = "1.0",
                            sequenced = true,
                            version = 3,
                            importDate = System.currentTimeMillis(),
                            prefixWildcardsSupported = true,
                            styles = "",
                            counts = null,
                            importSuccess = true
                        )
                    )
                }
                db.termDao().bulkAdd(
                    listOf(
                        TermEntity(
                            dictionary = dictTitle,
                            expression = "食べる",
                            reading = "たべる",
                            definitionTags = "vt v1",
                            rules = "v1",
                            score = 100.0,
                            sequence = 12,
                            termTags = "ichi1 ⭐",
                            glossary = "[\"to eat\"]"
                        ),
                        TermEntity(
                            dictionary = secondDict,
                            expression = "食べる",
                            reading = "たべる",
                            definitionTags = "",
                            rules = "v1",
                            score = 100.0,
                            sequence = 20,
                            termTags = "news1 ichi1",
                            glossary = "[\"to consume\"]"
                        )
                    )
                )
                db.tagMetaDao().bulkAdd(
                    listOf(
                        TagMetaEntity(dictionary = dictTitle, name = "⭐", category = "popular", order = -10, notes = "", score = 0),
                        TagMetaEntity(dictionary = dictTitle, name = "ichi1", category = "popular", order = 0, notes = "", score = 0),
                        TagMetaEntity(dictionary = dictTitle, name = "v1", category = "partOfSpeech", order = 0, notes = "", score = 0),
                        TagMetaEntity(dictionary = dictTitle, name = "vt", category = "partOfSpeech", order = 0, notes = "", score = 0),
                        TagMetaEntity(dictionary = secondDict, name = "ichi1", category = "popular", order = 0, notes = "", score = 0),
                        TagMetaEntity(dictionary = secondDict, name = "news1", category = "frequent", order = 5, notes = "", score = 0)
                    )
                )
                db.termMetaDao().bulkAdd(
                    listOf(TermMetaEntity(dictionary = freqDict, expression = "食べる", mode = "freq", data = "500"))
                )
            }
            app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE).edit()
                .putString("installed_dictionaries", "$dictTitle,$secondDict,$freqDict")
                .putString("active_dictionaries", "$dictTitle,$secondDict,$freqDict")
                .commit()

            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
            service.onInitialize(Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString(PluginHostConfigKeys.HOST_SDK_VERSION, "0.11.0")
            })

            val entry = service.onLookup("食べる", 0, 3).entries.single { it.headword == "食べる" }

            // As in the original, the headword's tag list is the union of every block's term tags,
            // with a tag that two dictionaries share shown once, sorted by order and then by name.
            // It and the frequencies come once, above the first block. Definition tags are sorted
            // the same way.
            assertEquals(
                "⭐ ichi1 news1\n${freqDict}500\nv1 vt $dictTitle\nto eat\n\n$secondDict\nto consume\n",
                entry.body.text
            )
        }
    }

    @Test
    fun testDeinflectionMultiRules() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }
            service.onInitialize(config)

            withContext(Dispatchers.IO) {
                db.termDao().bulkAdd(
                    listOf(
                        TermEntity(
                            dictionary = dictTitle,
                            expression = "言う",
                            reading = "いう",
                            definitionTags = "",
                            // A godan verb, as dictionaries mark it ("v5"); only such word classes can be
                            // reached through a conjugation.
                            rules = "v5",
                            score = 100.0,
                            sequence = 11,
                            termTags = "",
                            glossary = "[\"to say\"]"
                        )
                    )
                )
            }

            // Look up "言われました"
            val result = service.onLookup("言われました", 0, 5)
            assertNotNull(result)
            assertTrue(result.entries.isNotEmpty())
            val matched = result.entries.find { it.headword == "言う" }
            assertNotNull("Should find deinflected match for 言う", matched)

            val bodyText = matched!!.body.text
            println("--- Multi-rule Styled Spans Info ---")
            println("Body Text: '$bodyText'")
            matched.body.styledSpans?.forEachIndexed { idx, span ->
                val substring = if (span.startIndex in 0..bodyText.length && span.endIndex in 0..bodyText.length) {
                    bodyText.substring(span.startIndex, span.endIndex)
                } else {
                    "OUT OF BOUNDS (${span.startIndex} to ${span.endIndex})"
                }
                println("Span #$idx: range=[${span.startIndex}, ${span.endIndex}), text='$substring', hoverText='${span.style.hoverText}'")
            }
            println("-------------------------")

            // Innermost rule first, joined with "«", as in the original's inflection rule chain.
            val algorithmIcon = service.getString(R.string.inflection_source_icon_algorithm)
            assertTrue(bodyText, bodyText.startsWith("$algorithmIcon -れる « -ます « -た\n"))

            val styledSpans = matched.body.styledSpans
            assertNotNull("styledSpans should not be null", styledSpans)

            // Each rule's span also covers the separator around it; find it by the rule it holds.
            fun ruleSpan(rule: String) = styledSpans!!.find {
                it.style.hoverText != null && bodyText.substring(it.startIndex, it.endIndex).trim(' ', '«') == rule
            }

            val taSpan = ruleSpan("-た")
            assertNotNull("Should find a styled span for '-た'", taSpan)
            assertEquals(
                "1. Indicates a reality that has happened in the past.\n" +
                        "2. Indicates the completion of an action.\n" +
                        "3. Indicates the confirmation of a matter.\n" +
                        "4. Indicates the speaker's confidence that the action will definitely be fulfilled.\n" +
                        "5. Indicates the events that occur before the main clause are represented as relative past.\n" +
                        "6. Indicates a mild imperative/command.\n" +
                        "Usage: Attach た to the continuative form (連用形) of verbs after euphonic change form, かった to the stem of i-adjectives.",
                taSpan!!.style.hoverText
            )

            val masuSpan = ruleSpan("-ます")
            assertNotNull("Should find a styled span for '-ます'", masuSpan)
            assertEquals(
                "Polite conjugation of verbs and adjectives.\n" +
                        "Usage: Attach ます to the continuative form (連用形) of verbs.",
                masuSpan!!.style.hoverText
            )

            val reruSpan = ruleSpan("-れる")
            assertNotNull("Should find a styled span for '-れる'", reruSpan)
            assertEquals(
                "1. Indicates an action received from an action performer.\n" +
                        "2. Expresses respect for the subject of action performer.\n" +
                        "Usage: Attach れる to the irrealis form (未然形) of godan verbs.",
                reruSpan!!.style.hoverText
            )
        }
    }

    @Test
    fun testDeinflectionPreservesAndShiftsBlockSpans() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

            val config = Bundle().apply {
                putString(PluginHostConfigKeys.UI_THEME, "light")
                putString("active_dictionary", dictTitle)
            }
            service.onInitialize(config)

            withContext(Dispatchers.IO) {
                db.termDao().bulkAdd(
                    listOf(
                        TermEntity(
                            dictionary = dictTitle,
                            expression = "食べる",
                            reading = "たべる",
                            definitionTags = "",
                            rules = "v1",
                            score = 100.0,
                            sequence = 10,
                            termTags = "",
                            glossary = "[\"to eat\"]"
                        )
                    )
                )
            }

            // Look up "食べた" (past tense of "食べる")
            val result = service.onLookup("食べたです", 0, 3)
            assertNotNull(result)
            assertTrue(result.entries.isNotEmpty())
            val matched = result.entries.find { it.headword == "食べる" }
            assertNotNull("Should find deinflected match for 食べる", matched)

            val bodyText = matched!!.body.text
            assertTrue(bodyText.contains("to eat"))

            val algorithmIcon = service.getString(R.string.inflection_source_icon_algorithm)
            val expectedChain = "$algorithmIcon -た\n"
            val shift = expectedChain.length
            assertTrue(bodyText.startsWith(expectedChain))

            val blockSpans = matched.body.blockSpans
            assertNotNull("blockSpans should not be null", blockSpans)
            assertTrue("blockSpans should not be empty", blockSpans!!.isNotEmpty())

            val origGlossaryIndex = bodyText.indexOf("to eat")
            val matchingSpan = blockSpans.find { span ->
                span.startIndex >= shift
            }
            assertNotNull("Should find a shifted block span", matchingSpan)
            assertEquals(
                "Shifted block span startIndex should be correct",
                origGlossaryIndex,
                matchingSpan!!.startIndex
            )

            // Verify styled spans contain the deinflection rule parts and their hover text
            val styledSpans = matched.body.styledSpans
            assertNotNull("styledSpans should not be null", styledSpans)
            assertTrue("styledSpans should not be empty", styledSpans!!.isNotEmpty())

            println("--- Styled Spans Info ---")
            println("Body Text: '$bodyText'")
            styledSpans.forEachIndexed { idx, span ->
                val substring = if (span.startIndex in 0..bodyText.length && span.endIndex in 0..bodyText.length) {
                    bodyText.substring(span.startIndex, span.endIndex)
                } else {
                    "OUT OF BOUNDS (${span.startIndex} to ${span.endIndex})"
                }
                println("Span #$idx: range=[${span.startIndex}, ${span.endIndex}), text='$substring', hoverText='${span.style.hoverText}'")
            }
            println("-------------------------")

            val ruleStart = algorithmIcon.length
            val ruleEnd = ruleStart + 1 + "-た".length
            val ruleSpan = styledSpans.find { span ->
                span.startIndex == ruleStart && span.endIndex == ruleEnd
            }
            assertNotNull("Should find a styled span for the deinflection rule part", ruleSpan)

            val expectedHoverText = "1. Indicates a reality that has happened in the past.\n" +
                    "2. Indicates the completion of an action.\n" +
                    "3. Indicates the confirmation of a matter.\n" +
                    "4. Indicates the speaker's confidence that the action will definitely be fulfilled.\n" +
                    "5. Indicates the events that occur before the main clause are represented as relative past.\n" +
                    "6. Indicates a mild imperative/command.\n" +
                    "Usage: Attach た to the continuative form (連用形) of verbs after euphonic change form, かった to the stem of i-adjectives."

            assertEquals("Hover text should match rule description", expectedHoverText, ruleSpan!!.style.hoverText)
        }
    }

    /**
     * Two headwords sharing a reading, looked up via the internal-link `?query=` path so
     * both are found by a single exact reading match - no substring scanning or
     * deinflection involved, so which candidates are found is unambiguous.
     *
     * Their expressions are chosen so plain lexicographic order (the tie-break the
     * comparator falls back to when frequencyOrder is 0) picks the *opposite* winner from
     * the frequency data: "犬" < "猫" in Unicode code point order, but "猫" is given the
     * better (lower/rank-based) frequency. If populateSortFrequencyOrder were a no-op -
     * e.g. the "Frequency sorting dictionary" preference were ignored, as it effectively
     * was in the bug this test used to (accidentally) pass around - "犬" would win by
     * tie-break instead, and this test would fail instead of passing for the wrong reason.
     */
    @Test
    fun testOnLookupSortsByChosenFrequencyDictionary() = runBlocking {
        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()

        val mainDict = "Main Word Dict"
        val freqDict = "JPDB Freq Dict"

        withContext(Dispatchers.IO) {
            db.clearAllTables()

            // Insert dictionaries
            db.dictionaryDao().insertDictionary(
                DictionaryEntity(
                    title = mainDict, revision = "1.0", sequenced = false, version = 3,
                    importDate = 0L, prefixWildcardsSupported = true, styles = "", counts = null, importSuccess = true
                )
            )
            db.dictionaryDao().insertDictionary(
                DictionaryEntity(
                    title = freqDict, revision = "1.0", sequenced = false, version = 3,
                    importDate = 0L, prefixWildcardsSupported = true, styles = "", counts = null, importSuccess = true
                )
            )

            // Same reading, different expressions, identical score/dictionary - so without
            // frequency sorting, only the expression tie-break decides the order.
            db.termDao().bulkAdd(
                listOf(
                    TermEntity(
                        dictionary = mainDict, expression = "猫", reading = "どうぶつ",
                        definitionTags = null, rules = "", score = 100.0, glossary = "[\"cat\"]",
                        sequence = 1L, termTags = null
                    ),
                    TermEntity(
                        dictionary = mainDict, expression = "犬", reading = "どうぶつ",
                        definitionTags = null, rules = "", score = 100.0, glossary = "[\"dog\"]",
                        sequence = 2L, termTags = null
                    )
                )
            )

            // "猫" is the frequent one (rank 10); "犬" is rare (rank 500).
            db.termMetaDao().bulkAdd(
                listOf(
                    TermMetaEntity(dictionary = freqDict, expression = "猫", mode = "freq", data = "10"),
                    TermMetaEntity(dictionary = freqDict, expression = "犬", mode = "freq", data = "500")
                )
            )
        }

        val prefs = app.getSharedPreferences("yomitan_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("active_dictionaries", "$mainDict,$freqDict")
            .putString("sort_frequency_dictionary", freqDict)
            .putString("sort_frequency_dictionary_order", "ascending")
            .commit()

        val config = Bundle().apply {
            putString(PluginHostConfigKeys.UI_THEME, "light")
        }
        service.onInitialize(config)

        val queryUrl = "?query=" + java.net.URLEncoder.encode("どうぶつ", "UTF-8") + "&wildcards=off"
        val result = service.onLookup(queryUrl, 0, queryUrl.length)

        assertNotNull(result)
        assertEquals("Both headwords sharing the reading should be found", 2, result.entries.size)

        val firstEntryHeadword = result.entries[0].headword
        assertEquals(
            "猫 (rank 10) should sort before 犬 (rank 500) once JPDB Freq Dict is chosen as " +
                    "the sort-frequency dictionary, even though 犬 < 猫 lexicographically",
            "猫",
            firstEntryHeadword
        )
    }

    /**
     * Installs two kanji dictionaries that both have 水, and activates them with "Kanji Dict B"
     * ahead of "Kanji Dict A", the reverse of their insertion order, so a test can tell
     * priority order from database order.
     */
    private suspend fun setUpTwoKanjiDictionaries(): YomitanDictionaryPluginService {
        withContext(Dispatchers.IO) {
            for (title in listOf("Kanji Dict A", "Kanji Dict B")) {
                db.dictionaryDao().insertDictionary(
                    DictionaryEntity(
                        title = title, revision = "1.0", sequenced = false, version = 3,
                        importDate = System.currentTimeMillis(), prefixWildcardsSupported = false,
                        styles = "", counts = null, importSuccess = true
                    )
                )
            }
            db.kanjiDao().bulkAdd(
                listOf(
                    KanjiEntity(
                        dictionary = "Kanji Dict A", character = "水", onyomi = "スイ", kunyomi = "みず",
                        tags = "", meanings = "[\"meaning from A\"]", stats = null
                    ),
                    KanjiEntity(
                        dictionary = "Kanji Dict B", character = "水", onyomi = "スイ", kunyomi = "みず",
                        tags = "", meanings = "[\"meaning from B\"]", stats = null
                    )
                )
            )
        }

        val prefs = app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE)
        prefs.edit()
            .putString("installed_dictionaries", "$dictTitle,Kanji Dict A,Kanji Dict B")
            .putString("active_dictionaries", "$dictTitle,Kanji Dict B,Kanji Dict A")
            .commit()

        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
        service.onInitialize(Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") })
        return service
    }

    /**
     * Each kanji dictionary gets its own entry, in dictionary priority order, like the original's
     * Translator.findKanji (one KanjiDictionaryEntry per database row, sorted by dictionary
     * index). Each entry keeps its own headword and the stroke-order display flag.
     */
    private fun assertOneKanjiEntryPerDictionaryInPriorityOrder(entries: Array<DictionaryEntry>) {
        assertEquals(2, entries.size)
        assertTrue(entries[0].body.text.contains("meaning from B"))
        assertFalse(entries[0].body.text.contains("meaning from A"))
        assertTrue(entries[1].body.text.contains("meaning from A"))
        assertFalse(entries[1].body.text.contains("meaning from B"))
        for (entry in entries) {
            assertEquals("水", entry.headword)
            assertEquals(
                io.github.dokuendev.dokuenreader.dictionary.FLAG_HEADWORD_STROKE_ORDER,
                entry.displayFlags
            )
        }
    }

    @Test
    fun testKanjiLinkGivesOneEntryPerDictionaryInPriorityOrder() {
        runBlocking {
            val service = setUpTwoKanjiDictionaries()

            val queryUrl = "?kanji=%E6%B0%B4"
            val result = service.onLookup(queryUrl, 0, queryUrl.length)

            assertOneKanjiEntryPerDictionaryInPriorityOrder(result.entries)
        }
    }

    @Test
    fun testTappedKanjiGivesOneEntryPerDictionaryInPriorityOrder() {
        runBlocking {
            val service = setUpTwoKanjiDictionaries()

            // No term is exactly 水, so a one-character tap falls back to the kanji lookup.
            val result = service.onLookup("水", 0, 1)

            assertOneKanjiEntryPerDictionaryInPriorityOrder(result.entries)
        }
    }

    @Test
    fun testTermEntryGetsAnkiActionLinkWhenCardFormatConfigured() {
        runBlocking {
            val settings = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiSettings(
                enabled = true,
                cardFormats = listOf(
                    io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiCardFormat(
                        name = "Vocab",
                        type = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiEntryType.TERM,
                        deckId = 1L,
                        deckName = "Default",
                        modelId = 2L,
                        modelName = "Basic",
                        fields = emptyMap()
                    )
                )
            )
            io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiSettingsStore.save(app, settings)

            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
            val config = Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") }
            service.onInitialize(config)

            val queryUrl = "?query=%E6%B9%AF&wildcards=off&primary_reading=%E3%82%86"
            val result = service.onLookup(queryUrl, 0, queryUrl.length)

            assertEquals(1, result.entries.size)
            val entry = result.entries[0]
            assertTrue(entry.body.text.contains("Add: Vocab"))
            val linkSpan =
                entry.body.styledSpans?.firstOrNull { it.style.linkUrl?.startsWith("action:anki_add?") == true }
            assertNotNull(linkSpan)
        }
    }

    /**
     * The {frequencies} marker must include frequency data from every active dictionary, not
     * only the term's own. Frequency dictionaries in this port are standalone (no term_bank of
     * their own), so their term_meta rows live under a different dictionary title than the
     * term: this is the usual "term dictionary + separate frequency dictionary" setup.
     *
     * The note data is obtained with ankiNoteDataForLink, which builds it from the lookup the
     * action link was rendered in, exactly as onExecuteCustomAction does, without needing an
     * AnkiDroid client.
     */
    @Test
    fun testFrequencyMarkerAcrossActiveDictionaries() {
        runBlocking {
            val freqDictTitle = "Freq Dict"

            withContext(Dispatchers.IO) {
                db.dictionaryDao().insertDictionary(
                    DictionaryEntity(
                        title = freqDictTitle, revision = "1.0", sequenced = false, version = 3,
                        importDate = System.currentTimeMillis(), prefixWildcardsSupported = false,
                        styles = "", counts = null, importSuccess = true
                    )
                )
                // The frequency dictionary has no term_bank entries of its own - only
                // term_meta rows for terms that live in other (term) dictionaries.
                db.termMetaDao().bulkAdd(
                    listOf(
                        TermMetaEntity(dictionary = freqDictTitle, expression = "湯", mode = "freq", data = "42")
                    )
                )
            }

            val prefs = app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE)
            prefs.edit()
                .putString("installed_dictionaries", "$dictTitle,$freqDictTitle")
                .putString("active_dictionaries", "$dictTitle,$freqDictTitle")
                .commit()

            val settings = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiSettings(
                enabled = true,
                cardFormats = listOf(
                    io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiCardFormat(
                        name = "Vocab",
                        type = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiEntryType.TERM,
                        deckId = 1L,
                        deckName = "Default",
                        modelId = 2L,
                        modelName = "Basic",
                        fields = mapOf(
                            "Front" to io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiField(
                                value = "{frequencies}"
                            )
                        )
                    )
                )
            )
            io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiSettingsStore.save(app, settings)

            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
            val config = Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") }
            service.onInitialize(config)

            val queryUrl = "?query=%E6%B9%AF&wildcards=off&primary_reading=%E3%82%86"
            val result = service.onLookup(queryUrl, 0, queryUrl.length)

            assertEquals(1, result.entries.size)
            val entry = result.entries[0]
            assertTrue(
                "Entry should still render normally with the Add action link",
                entry.body.text.contains("Add: Vocab")
            )
            val linkSpan =
                entry.body.styledSpans?.firstOrNull { it.style.linkUrl?.startsWith("action:anki_add?") == true }
            assertNotNull(linkSpan)
            val payload = linkSpan!!.style.linkUrl!!.removePrefix("action:")
            assertTrue("Action link should carry a cache token", payload.contains("token="))

            // Recover the exact AnkiNoteData that onExecuteCustomAction would render fields
            // from, via the lookup cached when the link was rendered.
            val noteData = service.ankiNoteDataForLink(payload)
            assertNotNull("Cached note data should exist for the action link's token", noteData)

            assertTrue(
                "AnkiNoteData.frequencies should contain the standalone frequency " +
                        "dictionary's entry even though it is not primaryTerm.dictionary",
                noteData!!.frequencies.any { it.dictionaryAlias == freqDictTitle }
            )

            val rendered = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiTemplateEngine
                .renderField("{frequencies}", noteData)
            assertTrue(
                "Rendering the {frequencies} marker should no longer be empty now that the " +
                        "lookup spans active dictionaries instead of only the term's own dictionary",
                rendered.text.isNotBlank()
            )
        }
    }

    @Test
    fun testKanjiEntryGetsAnkiActionLinkWhenCardFormatConfigured() {
        runBlocking {
            withContext(Dispatchers.IO) {
                db.dictionaryDao().insertDictionary(
                    DictionaryEntity(
                        title = "Kanji Dict", revision = "1.0", sequenced = false, version = 3,
                        importDate = System.currentTimeMillis(), prefixWildcardsSupported = false,
                        styles = "", counts = null, importSuccess = true
                    )
                )
                db.kanjiDao().bulkAdd(
                    listOf(
                        KanjiEntity(
                            dictionary = "Kanji Dict", character = "水", onyomi = "スイ", kunyomi = "みず",
                            tags = "", meanings = "[\"water\"]", stats = null
                        )
                    )
                )
            }
            val prefs = app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE)
            prefs.edit()
                .putString("installed_dictionaries", "$dictTitle,Kanji Dict")
                .putString("active_dictionaries", "$dictTitle,Kanji Dict")
                .commit()

            val settings = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiSettings(
                enabled = true,
                cardFormats = listOf(
                    io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiCardFormat(
                        name = "Kanji",
                        type = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiEntryType.KANJI,
                        deckId = 1L, deckName = "Default", modelId = 2L, modelName = "Basic", fields = emptyMap()
                    )
                )
            )
            io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiSettingsStore.save(app, settings)

            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
            val config = Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") }
            service.onInitialize(config)

            val queryUrl = "?kanji=%E6%B0%B4"
            val result = service.onLookup(queryUrl, 0, queryUrl.length)

            assertEquals(1, result.entries.size)
            assertTrue(result.entries[0].body.text.contains("Add: Kanji"))
        }
    }

    @Test
    fun testExecuteCustomActionThrowsWhenAnkiDroidNotInstalled() {
        runBlocking {
            val settings = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiSettings(
                enabled = true,
                cardFormats = listOf(
                    io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiCardFormat(
                        name = "Vocab",
                        type = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiEntryType.TERM,
                        deckId = 1L, deckName = "Default", modelId = 2L, modelName = "Basic", fields = emptyMap()
                    )
                )
            )
            io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki.AnkiSettingsStore.save(app, settings)

            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
            val config = Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") }
            service.onInitialize(config)

            val queryUrl = "?query=%E6%B9%AF&wildcards=off&primary_reading=%E3%82%86"
            val result = service.onLookup(queryUrl, 0, queryUrl.length)
            val linkSpan =
                result.entries[0].body.styledSpans!!.first { it.style.linkUrl?.startsWith("action:anki_add?") == true }
            val payload = linkSpan.style.linkUrl!!.removePrefix("action:")

            try {
                service.executeAction(payload)
                fail("Expected DictionaryException")
            } catch (e: DictionaryException) {
                assertTrue(e.message?.contains("AnkiDroid") == true)
            }
        }
    }

    @Test
    fun testExecuteCustomActionThrowsOnStaleToken() {
        runBlocking {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
            val config = Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") }
            service.onInitialize(config)

            try {
                service.executeAction("anki_add?token=nonexistent&format=0")
                fail("Expected DictionaryException")
            } catch (e: DictionaryException) {
                assertTrue(e.message?.contains("expired") == true)
            }
        }
    }

    @Test
    fun tagColorsAreUnchangedAcrossDictionaries() {
        runBlocking {
            val otherTitle = "Other Dict"
            withContext(Dispatchers.IO) {
                db.dictionaryDao().insertDictionary(
                    DictionaryEntity(
                        title = otherTitle,
                        revision = "1.0",
                        sequenced = true,
                        version = 3,
                        importDate = System.currentTimeMillis(),
                        prefixWildcardsSupported = true,
                        styles = "",
                        counts = null,
                        importSuccess = true
                    )
                )
                // Both dictionaries define the tag "zz" with different categories.
                db.tagMetaDao().bulkAdd(
                    listOf(
                        TagMetaEntity(dictionary = dictTitle, name = "zz", category = "partOfSpeech", notes = "pos note", order = 0, score = 0),
                        TagMetaEntity(dictionary = otherTitle, name = "zz", category = "frequency", notes = "freq note", order = 0, score = 0)
                    )
                )
                db.termDao().bulkAdd(
                    listOf(
                        TermEntity(
                            dictionary = dictTitle, expression = "猫", reading = "ねこ", definitionTags = "zz",
                            rules = "", score = 100.0, sequence = 10, termTags = "", glossary = "[\"cat one\"]"
                        ),
                        TermEntity(
                            dictionary = otherTitle, expression = "猫", reading = "ねこ", definitionTags = "zz",
                            rules = "", score = 100.0, sequence = 11, termTags = "", glossary = "[\"cat two\"]"
                        )
                    )
                )
            }
            app.getSharedPreferences("yomitan_prefs", Application.MODE_PRIVATE).edit()
                .putString("installed_dictionaries", "$dictTitle,$otherTitle")
                .putString("active_dictionaries", "$dictTitle,$otherTitle")
                .commit()

            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
            service.onInitialize(Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") })

            val queryUrl = "?query=%E7%8C%AB&wildcards=off"
            val result = service.onLookup(queryUrl, 0, queryUrl.length)

            val spans = result.entries.flatMap { it.body.styledSpans.toList() }
            val partOfSpeechColor = 0xFF565656.toInt()
            val frequencyColor = 0xFF5CB85C.toInt()
            val posHover = spans.filter { it.style.textBackgroundColor == partOfSpeechColor }.map { it.style.hoverText }
            val freqHover = spans.filter { it.style.textBackgroundColor == frequencyColor }.map { it.style.hoverText }
            assertTrue("pos: $posHover", posHover.contains("pos note"))
            assertTrue("freq: $freqHover", freqHover.contains("freq note"))
            assertFalse(posHover.contains("freq note"))
            assertFalse(freqHover.contains("pos note"))
        }
    }

    @Test
    fun `onInitialize saves the host SDK version the host sends`() = runBlocking {
        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
        service.onInitialize(Bundle().apply { putString(PluginHostConfigKeys.HOST_SDK_VERSION, "0.8.0") })
        val prefs = app.getSharedPreferences("yomitan_prefs", Context.MODE_PRIVATE)
        assertEquals("0.8.0", prefs.getString(YomitanDictionaryPluginService.HOST_SDK_VERSION_PREF, null))
    }

    @Test
    fun `onInitialize saves an empty host SDK version when the host sends none`() = runBlocking {
        val prefs = app.getSharedPreferences("yomitan_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString(YomitanDictionaryPluginService.HOST_SDK_VERSION_PREF, "0.8.0").commit()
        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
        service.onInitialize(Bundle())
        assertEquals("", prefs.getString(YomitanDictionaryPluginService.HOST_SDK_VERSION_PREF, null))
    }

    @Test
    fun `merging entries shifts the tag spans of later entries`() {
        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
        val first = DictionaryEntry(
            headword = "a",
            body = io.github.dokuendev.dokuenreader.dictionary.StyledText(
                "noun",
                tagSpans = arrayOf(io.github.dokuendev.dokuenreader.dictionary.TagSpan(0, 4, 0xFF565656.toInt()))
            )
        )
        val second = DictionaryEntry(
            headword = "a",
            body = io.github.dokuendev.dokuenreader.dictionary.StyledText(
                "verb",
                tagSpans = arrayOf(
                    io.github.dokuendev.dokuenreader.dictionary.TagSpan(0, 4, 0xFF5CB85C.toInt(), outlined = true)
                )
            )
        )

        val merged = service.mergeDictionaryEntries("a", null, null, listOf(first, second))

        val text = merged.body.text
        val tags = merged.body.tagSpans!!
        assertEquals(2, tags.size)
        assertEquals("noun", text.substring(tags[0].startIndex, tags[0].endIndex))
        assertEquals("verb", text.substring(tags[1].startIndex, tags[1].endIndex))
        assertEquals(text.indexOf("verb"), tags[1].startIndex)
        assertEquals(0xFF5CB85C.toInt(), tags[1].color)
        assertTrue(tags[1].outlined)
    }

    @Test
    fun `hostDrawsTags is true only for hosts with SDK 0_11_0 or newer`() {
        for (version in listOf(null, "", "garbage", "0.10.0", "0.10.9")) {
            assertFalse("$version", YomitanDictionaryPluginService.hostDrawsTags(version))
        }
        for (version in listOf("0.11.0", "0.11.1", "0.12.0", "1.0.0")) {
            assertTrue(version, YomitanDictionaryPluginService.hostDrawsTags(version))
        }
    }

    @Test
    fun `inflection rule chains have no badge`() {
        // The original shows only the chains, each led by its source's icon, and no tag of its own.
        val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
        runBlocking { service.onInitialize(Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, "light") }) }
        val chain = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.InflectionRuleChain(
            listOf("-ta"),
            listOf(io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.InflectionRule("-た", null)),
            io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.InflectionSource.ALGORITHM
        )

        val lines = service.inflectionRuleChainText(listOf(chain))!!

        val icon = service.getString(R.string.inflection_source_icon_algorithm)
        assertEquals("$icon -た\n", lines.text)
        assertTrue(lines.styledSpans!!.all { it.style.textBackgroundColor == 0 })
    }

    @Test
    fun `an inflection rule chain is in the entry's text size and the original's reason color`() {
        // The original's .inflection-rule-chain sets only `color: var(--reason-text-color)`, which
        // is material.css's --text-color-light3: #777777, or #888888 in the dark theme.
        for ((theme, color) in listOf("light" to 0xFF777777.toInt(), "dark" to 0xFF888888.toInt())) {
            val service = Robolectric.buildService(YomitanDictionaryPluginService::class.java).create().get()
            runBlocking { service.onInitialize(Bundle().apply { putString(PluginHostConfigKeys.UI_THEME, theme) }) }
            val chain = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.InflectionRuleChain(
                listOf("-ta"),
                listOf(
                    io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.InflectionRule("-させる", "causative"),
                    io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.InflectionRule("-た", "past")
                ),
                io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.InflectionSource.ALGORITHM
            )

            val lines = service.inflectionRuleChainText(listOf(chain))!!

            val chainSpans = lines.styledSpans!!.toList()
            assertEquals(lines.text, 3, chainSpans.size)
            for (span in chainSpans) {
                val text = lines.text.substring(span.startIndex, span.endIndex)
                assertEquals("$theme '$text'", 1.0f, span.style.fontSize)
                assertFalse("$theme '$text'", span.style.italic)
                assertEquals("$theme '$text'", color, span.style.foregroundColor)
            }
        }
    }
}
