package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.renderer

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.KanjiEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests for KanjiEntryRenderer class.
 */
// Robolectric supplies android.icu, whose collator sorts tag names.
@RunWith(RobolectricTestRunner::class)
class KanjiEntryRendererTest {

    private fun createTestKanjiEntity(
        character: String = "日",
        onyomi: String = "ニチ ジツ",
        kunyomi: String = "ひ -び -か",
        tags: String = "",
        meanings: String = """["sun", "day"]""",
        stats: String? = """{"grade": "1", "freq": "1", "strokes": "4", "jlpt": "4"}"""
    ): KanjiEntity {
        return KanjiEntity(
            id = 1,
            dictionary = "test-dictionary",
            character = character,
            onyomi = onyomi,
            kunyomi = kunyomi,
            tags = tags,
            meanings = meanings,
            stats = stats
        )
    }

    @Test
    fun `render creates DictionaryEntry with correct headword`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(character = "日")
        val result = renderer.render(kanjiEntity, emptyList())

        assertNotNull(result)
        assertEquals("日", result.headword)
        assertNull(result.pronunciation)
    }

    @Test
    fun `render displays meanings in main table`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            character = "日",
            meanings = """["day", "sun", "Japan"]"""
        )

        val result = renderer.render(kanjiEntity, emptyList())
        val body = result.body

        assertTrue(body.text.contains("| Meaning |"))
        assertTrue(body.text.contains("1. day<br>2. sun<br>3. Japan"))

        val tableSpans = body.blockSpans?.filter { it.blockType == 3 } ?: emptyList()
        assertTrue("Should have a main table block span", tableSpans.isNotEmpty())
    }

    @Test
    fun `render handles empty meanings array`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            meanings = """[]"""
        )
        val result = renderer.render(kanjiEntity, emptyList())

        assertFalse(result.body.text.contains("| Meaning |"))
    }

    @Test
    fun `render handles single meaning`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            meanings = """["day"]"""
        )
        val result = renderer.render(kanjiEntity, emptyList())

        assertTrue(result.body.text.contains("| Meaning |"))
        assertTrue(result.body.text.contains("1. day"))
    }

    @Test
    fun `render applies bold styling to main table headers`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity()
        val result = renderer.render(kanjiEntity, emptyList())

        val body = result.body
        val meaningIndex = body.text.indexOf("Meaning")
        assertTrue(meaningIndex >= 0)

        val headerSpan = body.styledSpans!!.find {
            it.startIndex == meaningIndex && it.endIndex == meaningIndex + "Meaning".length
        }

        assertNotNull(headerSpan)
        assertTrue(headerSpan!!.style.bold)
    }

    @Test
    fun `render displays readings in main table`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            onyomi = "ニチ ジツ",
            kunyomi = "ひ -び -か"
        )
        val result = renderer.render(kanjiEntity, emptyList())
        val body = result.body

        assertTrue(body.text.contains("| Readings |"))
        assertTrue(body.text.contains("ニチ<br>ジツ<br><br>ひ<br>-び<br>-か"))
    }

    @Test
    fun `render omits kun-readings when empty`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            onyomi = "ニチ ジツ",
            kunyomi = ""
        )
        val result = renderer.render(kanjiEntity, emptyList())
        val body = result.body

        assertTrue(body.text.contains("| Readings |"))
        assertTrue(body.text.contains("ニチ<br>ジツ"))
        assertFalse(body.text.contains("<br><br>"))
    }

    @Test
    fun `render omits on-readings when empty`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            onyomi = "",
            kunyomi = "ひ -び"
        )
        val result = renderer.render(kanjiEntity, emptyList())
        val body = result.body

        assertTrue(body.text.contains("| Readings |"))
        assertTrue(body.text.contains("ひ<br>-び"))
        assertFalse(body.text.contains("<br><br>"))
    }

    @Test
    fun `render handles readings with whitespace`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            onyomi = "  ニチ   ジツ  ",
            kunyomi = " ひ  -び "
        )
        val result = renderer.render(kanjiEntity, emptyList())
        val body = result.body

        assertTrue(body.text.contains("ニチ<br>ジツ<br><br>ひ<br>-び"))
    }

    @Test
    fun `render displays statistics table with frequency, grade, jlpt, and strokes`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            stats = """{"freq": "1", "grade": "1", "jlpt": "4", "strokes": "4"}"""
        )

        // @formatter:off
        val tagMetaList = listOf(
            TagMetaEntity(id = 1, dictionary = "test", name = "freq", category = "misc", notes = "Frequency", order = 0, score = 0),
            TagMetaEntity(id = 2, dictionary = "test", name = "grade", category = "misc", notes = "Grade level", order = 1, score = 0),
            TagMetaEntity(id = 3, dictionary = "test", name = "jlpt", category = "misc", notes = "JLPT level", order = 2, score = 0),
            TagMetaEntity(id = 4, dictionary = "test", name = "strokes", category = "misc", notes = "Stroke count", order = 3, score = 0)
        )
        // @formatter:on

        val result = renderer.render(kanjiEntity, tagMetaList)
        val body = result.body

        assertTrue(body.text.contains("| Statistics |"))
        assertTrue(body.text.contains("Frequency: 1<br>Grade level: 1<br>JLPT level: 4<br>Stroke count: 4"))
    }

    @Test
    fun `render displays classifications section when data is present`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            stats = """{"deroo": "3878"}"""
        )

        val tagMetaList = listOf(
            TagMetaEntity(
                id = 1,
                dictionary = "test",
                name = "deroo",
                category = "class",
                notes = "2001 Kanji",
                order = 0,
                score = 0
            )
        )

        val result = renderer.render(kanjiEntity, tagMetaList)
        val body = result.body

        assertTrue(body.text.contains("| Classifications |  |"))
        assertTrue(body.text.contains("| 2001 Kanji | 3878 |"))

        val classSpans = body.blockSpans?.filter { it.blockType == 3 } ?: emptyList()
        assertTrue("Should have multiple table block spans", classSpans.size >= 2)
    }

    @Test
    fun `render displays codepoints section when data is present`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            stats = """{"jis208": "1-38-92"}"""
        )

        val tagMetaList = listOf(
            TagMetaEntity(
                id = 1,
                dictionary = "test",
                name = "jis208",
                category = "code",
                notes = "JIS X",
                order = 0,
                score = 0
            )
        )

        val result = renderer.render(kanjiEntity, tagMetaList)
        val body = result.body

        assertTrue(body.text.contains("| Codepoints |  |"))
        assertTrue(body.text.contains("| JIS X | 1-38-92 |"))
    }

    @Test
    fun `render displays dictionary indices section when data is present`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            stats = """{"heisig": "12"}"""
        )

        val tagMetaList = listOf(
            TagMetaEntity(
                id = 1,
                dictionary = "test",
                name = "heisig",
                category = "index",
                notes = "Heisig",
                order = 0,
                score = 0
            )
        )

        val result = renderer.render(kanjiEntity, tagMetaList)
        val body = result.body

        assertTrue(body.text.contains("| Dictionary Indices |  |"))
        assertTrue(body.text.contains("| Heisig | 12 |"))
    }

    @Test
    fun `render sorts stats within each optional section by tag meta order`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            stats = """{"skip": "4-4-1", "deroo": "3878"}"""
        )

        val tagMetaList = listOf(
            TagMetaEntity(
                id = 1,
                dictionary = "test",
                name = "deroo",
                category = "class",
                notes = "2001 Kanji",
                order = 0,
                score = 0
            ),
            TagMetaEntity(
                id = 2,
                dictionary = "test",
                name = "skip",
                category = "class",
                notes = "SKIP code",
                order = 2,
                score = 0
            )
        )

        val result = renderer.render(kanjiEntity, tagMetaList)
        val body = result.body

        val derooIndex = body.text.indexOf("2001 Kanji | 3878")
        val skipIndex = body.text.indexOf("SKIP code | 4-4-1")

        assertTrue(derooIndex >= 0)
        assertTrue(skipIndex >= 0)
        assertTrue(derooIndex < skipIndex)
    }

    @Test
    fun `render sorts statistics by their notes when order matches`() {
        val spanGenerator = SpanGenerator()
        val renderer = KanjiEntryRenderer(spanGenerator)

        val kanjiEntity = createTestKanjiEntity(
            stats = """{"freq": "1", "grade": "1"}"""
        )

        val tagMetaList = listOf(
            TagMetaEntity(
                id = 1,
                dictionary = "test",
                name = "grade",
                category = "misc",
                notes = "Grade level",
                order = 0,
                score = 0
            ),
            TagMetaEntity(
                id = 2,
                dictionary = "test",
                name = "freq",
                category = "misc",
                notes = "Frequency",
                order = 0,
                score = 0
            )
        )

        val result = renderer.render(kanjiEntity, tagMetaList)
        val body = result.body

        val freqIndex = body.text.indexOf("Frequency: 1")
        val gradeIndex = body.text.indexOf("Grade level: 1")

        assertTrue(freqIndex >= 0)
        assertTrue(gradeIndex >= 0)
        assertTrue(freqIndex < gradeIndex)
    }

    @Test
    fun `render displays frequency badges when kanjiMetaList is provided`() {
        val kanjiEntity = KanjiEntity(
            dictionary = "Kanji Dict",
            character = "木",
            onyomi = "モク",
            kunyomi = "き",
            tags = "",
            meanings = "[\"tree\"]",
            stats = null
        )
        val kanjiMetaList = listOf(
            io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.KanjiMetaEntity(
                dictionary = "JPDB Kanji Freq",
                character = "木",
                mode = "freq",
                data = "150"
            )
        )

        val renderer = KanjiEntryRenderer(SpanGenerator())
        val result = renderer.render(kanjiEntity, emptyList(), kanjiMetaList)
        val bodyText = result.body.text

        assertTrue("Body text should contain frequency badge dict title", bodyText.contains("JPDB Kanji Freq"))
        assertTrue("Body text should contain frequency value", bodyText.contains("150"))
    }

    @Test
    fun `render finds a tag's metadata by the part of its name before a colon`() {
        val kanjiEntity = createTestKanjiEntity(tags = "jouyou:2010", stats = """{"deroo:old": "3878"}""")
        val tagMetaList = listOf(
            TagMetaEntity(
                dictionary = "test-dictionary", name = "jouyou", category = "frequent",
                notes = "Joyo kanji", order = 0, score = 0
            ),
            TagMetaEntity(
                dictionary = "test-dictionary", name = "deroo", category = "class",
                notes = "2001 Kanji", order = 0, score = 0
            )
        )

        val body = KanjiEntryRenderer(SpanGenerator()).render(kanjiEntity, tagMetaList).body

        assertTrue(body.text.contains(" jouyou:2010 "))
        val badge = body.styledSpans.single { body.text.substring(it.startIndex, it.endIndex) == " jouyou:2010 " }
        assertEquals(TagRenderer.getCategoryColor("frequent", darkTheme = false), badge.style.textBackgroundColor)
        assertEquals("Joyo kanji", badge.style.hoverText)
        assertTrue(body.text.contains("| 2001 Kanji | 3878 |"))
    }

    @Test
    fun `the tag row comes before the frequency row, as in the original`() {
        // The original's kanji-entry-template has the kanji tag list (the tags and the dictionary
        // name) in the header, and the frequencies below it in the body.
        val kanjiEntity = createTestKanjiEntity(tags = "jouyou", stats = null)
        val tagMetaList = listOf(
            TagMetaEntity(
                dictionary = "test-dictionary", name = "jouyou", category = "frequent",
                notes = "Joyo kanji", order = 0, score = 0
            )
        )
        val kanjiMetaList = listOf("JPDB" to "150", "Aozora" to "7").map { (dictionary, value) ->
            io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.KanjiMetaEntity(
                dictionary = dictionary, character = "日", mode = "freq", data = value
            )
        }
        val dictionaryEntity = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity(
            title = "test-dictionary", revision = "1", sequenced = false, version = 3,
            importDate = 0, prefixWildcardsSupported = false, styles = "", counts = null,
            importSuccess = true
        )

        val body = KanjiEntryRenderer(SpanGenerator(nativeTags = true))
            .render(kanjiEntity, tagMetaList, kanjiMetaList, dictionaryEntity).body

        assertTrue(body.text, body.text.startsWith("jouyou test-dictionary\nJPDB150 Aozora7\n\n"))
    }

    private fun meta(name: String, category: String, order: Int = 0, notes: String = "") =
        TagMetaEntity(dictionary = "test-dictionary", name = name, category = category, order = order, notes = notes, score = 0)

    private fun nativeTagRow(kanjiEntity: KanjiEntity, tagMetaList: List<TagMetaEntity>): String {
        val dictionaryEntity = io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity(
            title = "test-dictionary", revision = "1", sequenced = false, version = 3,
            importDate = 0, prefixWildcardsSupported = false, styles = "", counts = null,
            importSuccess = true
        )
        val body = KanjiEntryRenderer(SpanGenerator(nativeTags = true))
            .render(kanjiEntity, tagMetaList, emptyList(), dictionaryEntity).body
        return body.text.substringBefore('\n')
    }

    @Test
    fun `the tags are sorted by order and then by name`() {
        // The original's _groupTags sorts a kanji entry's tags as it sorts a term entry's.
        val kanjiEntity = createTestKanjiEntity(tags = "kyouiku news1 jouyou", stats = null)
        val tagMetaList = listOf(
            meta("news1", "frequent", order = -1),
            meta("jouyou", "frequent"),
            meta("kyouiku", "frequent")
        )

        assertEquals("news1 jouyou kyouiku test-dictionary", nativeTagRow(kanjiEntity, tagMetaList))
    }

    @Test
    fun `a tag without tag bank metadata is shown in the default category`() {
        // The original keeps such a tag, with order 0 and the "default" category.
        val kanjiEntity = createTestKanjiEntity(tags = "jouyou extra", stats = null)

        assertEquals("extra jouyou test-dictionary", nativeTagRow(kanjiEntity, listOf(meta("jouyou", "frequent"))))
    }

    @Test
    fun `stats of the same order without notes keep the dictionary's order`() {
        // The original sorts stats by order and then by notes, so stats without notes stay in
        // the order of the dictionary's stats object.
        val kanjiEntity = createTestKanjiEntity(stats = """{"zeta": "1", "alpha": "2"}""")

        val text = KanjiEntryRenderer(SpanGenerator())
            .render(kanjiEntity, listOf(meta("zeta", "misc"), meta("alpha", "misc"))).body.text

        assertTrue(text, text.indexOf("zeta: 1") in 0 until text.indexOf("alpha: 2"))
    }

    @Test
    fun `stats of the same order are sorted by notes as Intl Collator en-US sorts them`() {
        // The collator puts a symbol before letters, where code point order would put it after.
        val kanjiEntity = createTestKanjiEntity(stats = """{"grade": "1", "rank": "2"}""")
        val tagMetaList = listOf(meta("grade", "misc", notes = "Grade"), meta("rank", "misc", notes = "★ Rank"))

        val text = KanjiEntryRenderer(SpanGenerator()).render(kanjiEntity, tagMetaList).body.text

        assertTrue(text, text.indexOf("★ Rank: 2") in 0 until text.indexOf("Grade: 1"))
    }
}
