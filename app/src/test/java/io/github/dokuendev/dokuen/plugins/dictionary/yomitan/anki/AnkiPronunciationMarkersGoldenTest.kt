package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermMetaEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Compares the six pronunciation markers with the original's own expected Anki output for its test
 * dictionary. The cases and the dictionary's pitch and ipa rows are extracted from a Yomitan
 * checkout by scripts/extract_anki_pronunciation_cases.py, which also names the checkout's commit.
 */
class AnkiPronunciationMarkersGoldenTest {

    private companion object {
        const val DICTIONARY = "Test Dictionary 2"
        const val RESOURCE_DIR = "/testcases/anki_pronunciations"
        val MARKERS = listOf(
            "pitch-accents",
            "pitch-accent-graphs",
            "pitch-accent-graphs-jj",
            "pitch-accent-positions",
            "pitch-accent-categories",
            "phonetic-transcriptions"
        )
    }

    private fun readResource(name: String): String {
        val stream = javaClass.getResourceAsStream("$RESOURCE_DIR/$name")
            ?: throw AssertionError("Resource $RESOURCE_DIR/$name not found")
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun termMetaRows(): List<TermMetaEntity> =
        Json.parseToJsonElement(readResource("term_meta_bank_1.json")).jsonArray.mapIndexed { index, row ->
            val fields = row.jsonArray
            TermMetaEntity(
                id = index + 1L,
                dictionary = DICTIONARY,
                expression = fields[0].jsonPrimitive.content,
                mode = fields[1].jsonPrimitive.content,
                data = fields[2].toString()
            )
        }

    private fun cases(): JsonArray =
        Json.parseToJsonElement(readResource("cases.json")).jsonObject.getValue("cases").jsonArray

    @Test
    fun theFixtureHoldsTheTwelveCases() {
        val names = cases().map {
            val case = it.jsonObject
            case.getValue("expression").jsonPrimitive.content + "/" + case.getValue("reading").jsonPrimitive.content
        }
        assertEquals(
            listOf(
                "打ち込む/うちこむ", "打ち込む/ぶちこむ", "打つ/うつ", "打つ/ぶつ", "打/だ", "打/ダース",
                "お手前/おてまえ", "番号/ばんごう", "中腰/ちゅうごし", "所業/しょぎょう", "土木工事/どぼくこうじ",
                "好き/すき"
            ),
            names
        )
    }

    @Test
    fun everyMarkerMatchesTheOriginal() {
        val termMeta = termMetaRows()
        for (element in cases()) {
            val case = element.jsonObject
            val expression = case.getValue("expression").jsonPrimitive.content
            val reading = case.getValue("reading").jsonPrimitive.content
            val wordClasses = case.getValue("wordClasses").jsonArray.map { it.jsonPrimitive.content }
            val expected = case.getValue("markers") as JsonObject

            val data = AnkiNoteDataBuilder.buildTermNoteData(
                terms = listOf(
                    TermEntity(
                        dictionary = DICTIONARY,
                        expression = expression,
                        reading = reading,
                        definitionTags = "",
                        rules = wordClasses.joinToString(" "),
                        score = 0.0,
                        glossary = "[]",
                        sequence = 1,
                        termTags = ""
                    )
                ),
                tagMetaList = emptyList(),
                termMetaList = termMeta,
                cloze = null,
                dictionaryOrder = listOf(DICTIONARY)
            )

            for (marker in MARKERS) {
                assertEquals(
                    "{$marker} of $expression ($reading)",
                    expected.getValue(marker).jsonPrimitive.content,
                    AnkiTemplateEngine.renderField("{$marker}", data).text
                )
            }
        }
    }
}
