package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermMetaEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PitchPosition.Downstep
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PitchPosition.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Robolectric supplies android.icu, whose collator sorts tag names.
@RunWith(RobolectricTestRunner::class)
class PronunciationsTest {

    private fun pitchRow(
        data: String,
        dictionary: String = "A",
        term: String = "お手前",
        id: Long = 0,
        mode: String = "pitch"
    ) = TermMetaEntity(id = id, dictionary = dictionary, expression = term, mode = mode, data = data)

    private fun tag(
        name: String,
        dictionary: String = "A",
        order: Int = 0,
        notes: String = ""
    ) = TagMetaEntity(
        dictionary = dictionary,
        name = name,
        category = "pronunciation-dictionary",
        order = order,
        notes = notes,
        score = 0
    )

    private fun forHeadword(
        rows: List<TermMetaEntity>,
        order: List<String> = listOf("A", "B"),
        tags: List<TagMetaEntity> = emptyList()
    ) = Pronunciations.forHeadword(rows, "お手前", "おてまえ", order, tags)

    private fun pitches(rows: List<TermPronunciation>) =
        rows.flatMap { it.pronunciations }.filterIsInstance<PitchAccent>()

    @Test
    fun leavesOutOtherReadingsTermsAndFrequencies() {
        val rows = listOf(
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": 2}]}"""),
            pitchRow("""{"reading": "ほか", "pitches": [{"position": 1}]}"""),
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": 1}]}""", term = "別"),
            pitchRow("""{"reading": "おてまえ", "frequency": 5}""", mode = "freq")
        )
        assertEquals(listOf<PitchPosition>(Downstep(2)), pitches(forHeadword(rows)).map { it.position })
    }

    @Test
    fun readsPitchesWithTagsFromThatDictionary() {
        val rows = listOf(
            pitchRow(
                """{"reading": "おてまえ", "pitches": [
                    {"position": 2, "tags": ["P1"]},
                    {"position": 2, "tags": ["P2"]},
                    {"position": 0, "tags": ["P2"]}]}"""
            )
        )
        val tags = listOf(tag("P1", notes = "one"), tag("P2", notes = "two"), tag("P1", dictionary = "B", notes = "other"))
        val result = pitches(forHeadword(rows, tags = tags))
        assertEquals(3, result.size)
        assertEquals(listOf(TermTag("P1", "pronunciation-dictionary", 0, "one")), result[0].tags)
        assertEquals(listOf(TermTag("P2", "pronunciation-dictionary", 0, "two")), result[1].tags)
        assertEquals(Downstep(0), result[2].position)
    }

    @Test
    fun readsPatternPositions() {
        val rows = listOf(pitchRow("""{"reading": "おてまえ", "pitches": [{"position": "HHLL"}]}"""))
        assertEquals(Pattern("HHLL"), pitches(forHeadword(rows)).single().position)
    }

    @Test
    fun readsNasalAndDevoiceAsNumberOrList() {
        val rows = listOf(
            pitchRow(
                """{"reading": "おてまえ", "pitches": [
                    {"position": 1, "nasal": 3, "devoice": [1, 3]},
                    {"position": 1, "nasal": [1, 3], "devoice": 2},
                    {"position": 1}]}"""
            )
        )
        val result = pitches(forHeadword(rows))
        assertEquals(listOf(3), result[0].nasalPositions)
        assertEquals(listOf(1, 3), result[0].devoicePositions)
        assertEquals(listOf(1, 3), result[1].nasalPositions)
        assertEquals(listOf(2), result[1].devoicePositions)
        assertEquals(emptyList<Int>(), result[2].nasalPositions)
        assertEquals(emptyList<Int>(), result[2].devoicePositions)
    }

    @Test
    fun readsIpaTranscriptions() {
        val rows = listOf(
            pitchRow(
                """{"reading": "おてまえ", "transcriptions": [{"ipa": "[sɨᵝkʲi]", "tags": ["T"]}]}""",
                mode = "ipa"
            )
        )
        val result = forHeadword(rows, tags = listOf(tag("T"))).single().pronunciations.single()
        assertEquals(
            PhoneticTranscription("[sɨᵝkʲi]", listOf(TermTag("T", "pronunciation-dictionary", 0, ""))),
            result
        )
    }

    @Test
    fun ordersByDictionaryThenId() {
        val rows = listOf(
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": 3}]}""", dictionary = "B", id = 1),
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": 2}]}""", dictionary = "A", id = 9),
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": 1}]}""", dictionary = "A", id = 4)
        )
        val result = forHeadword(rows)
        assertEquals(listOf("A", "A", "B"), result.map { it.dictionary })
        assertEquals(listOf<PitchPosition>(Downstep(1), Downstep(2), Downstep(3)), pitches(result).map { it.position })
    }

    @Test
    fun dictionariesNotInTheOrderSortLast() {
        val rows = listOf(
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": 3}]}""", dictionary = "Z", id = 1),
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": 2}]}""", dictionary = "B", id = 2)
        )
        assertEquals(listOf("B", "Z"), forHeadword(rows).map { it.dictionary })
    }

    @Test
    fun acceptsWholeNumberDoublePositions() {
        val rows = listOf(pitchRow("""{"reading": "おてまえ", "pitches": [{"position": 2.0}]}"""))
        assertEquals(Downstep(2), pitches(forHeadword(rows)).single().position)
    }

    @Test
    fun skipsMalformedData() {
        val rows = listOf(
            pitchRow("{}"),
            pitchRow("not json"),
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": 1.5}]}"""),
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": null}]}"""),
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": -1}]}"""),
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": "HLX"}]}"""),
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": ""}]}"""),
            pitchRow("""{"reading": "おてまえ", "transcriptions": [{"ipa": 5}]}""", mode = "ipa")
        )
        assertEquals(emptyList<Pronunciation>(), forHeadword(rows).flatMap { it.pronunciations })
    }

    @Test
    fun emptyPitchesGiveNoDictionaryWhenGrouped() {
        val rows = listOf(pitchRow("""{"reading": "おてまえ", "pitches": []}"""))
        assertEquals(emptyList<DictionaryPronunciations>(), Pronunciations.group(forHeadword(rows)))
    }

    private fun accent(position: PitchPosition, vararg tags: String) =
        PitchAccent(position, emptyList(), emptyList(), tags.map { TermTag(it, "default", 0, "") })

    @Test
    fun groupDropsLaterIdenticalPronunciations() {
        val rows = listOf(
            TermPronunciation("A", listOf(accent(Downstep(2)), accent(Downstep(0)))),
            TermPronunciation("A", listOf(accent(Downstep(2)))),
            TermPronunciation("B", listOf(accent(Downstep(2))))
        )
        val result = Pronunciations.group(rows)
        assertEquals(listOf("A", "B"), result.map { it.dictionary })
        assertEquals(listOf(accent(Downstep(2)), accent(Downstep(0))), result[0].pronunciations)
        assertEquals(listOf(accent(Downstep(2))), result[1].pronunciations)
    }

    @Test
    fun groupKeepsPronunciationsThatDiffer() {
        val ipa = PhoneticTranscription("x", emptyList())
        val rows = listOf(
            TermPronunciation(
                "A",
                listOf(
                    accent(Downstep(2), "P1"),
                    accent(Downstep(2), "P2"),
                    accent(Downstep(2)),
                    accent(Pattern("LHL")),
                    ipa,
                    ipa
                )
            )
        )
        assertEquals(5, Pronunciations.group(rows).single().pronunciations.size)
    }

    @Test
    fun tagsAreSortedAndMerged() {
        val rows = listOf(
            pitchRow("""{"reading": "おてまえ", "pitches": [{"position": 1, "tags": ["b", "a", "b"]}]}""")
        )
        val tags = listOf(tag("a", order = 2), tag("b", order = 1))
        val result = pitches(forHeadword(rows, tags = tags)).single()
        assertEquals(listOf("b", "a"), result.tags.map { it.name })
    }

    @Test
    fun dictionariesWithRowsListsOnlyPitchAndIpaDictionaries() {
        val rows = listOf(
            pitchRow("5", dictionary = "F", mode = "freq"),
            pitchRow("{}", dictionary = "P"),
            pitchRow("{}", dictionary = "P"),
            pitchRow("{}", dictionary = "I", mode = "ipa")
        )
        assertEquals(listOf("P", "I"), Pronunciations.dictionariesWithRows(rows))
        assertTrue(Pronunciations.dictionariesWithRows(emptyList()).isEmpty())
    }
}
