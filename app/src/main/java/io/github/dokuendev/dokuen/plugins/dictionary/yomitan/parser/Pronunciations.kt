package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermMetaEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

sealed interface Pronunciation {
    val tags: List<TermTag>
}

data class PitchAccent(
    val position: PitchPosition,
    val nasalPositions: List<Int>,
    val devoicePositions: List<Int>,
    override val tags: List<TermTag>
) : Pronunciation

data class PhoneticTranscription(
    val ipa: String,
    override val tags: List<TermTag>
) : Pronunciation

/** The pronunciations of one `pitch` or `ipa` row. */
data class TermPronunciation(val dictionary: String, val pronunciations: List<Pronunciation>)

data class DictionaryPronunciations(val dictionary: String, val pronunciations: List<Pronunciation>)

/**
 * Reads `pitch` and `ipa` term_meta rows and groups them as the original's translator
 * (`_addTermMeta`) and `getGroupedPronunciations` do. Malformed rows are skipped silently.
 */
object Pronunciations {

    private val json = Json { ignoreUnknownKeys = true }
    private val patternRegex = Regex("^[HL]+$")

    /**
     * The pronunciations of the headword [term] with [reading], ordered by dictionary
     * (following [dictionaryOrder], with unlisted dictionaries last) and then by row id,
     * which follows the order of the dictionary's banks.
     */
    fun forHeadword(
        termMeta: List<TermMetaEntity>,
        term: String,
        reading: String,
        dictionaryOrder: List<String>,
        tagMeta: List<TagMetaEntity>
    ): List<TermPronunciation> {
        val tagIndex = tagMeta.associateBy { it.dictionary to it.name }
        return termMeta
            .filter { it.expression == term && (it.mode == "pitch" || it.mode == "ipa") }
            .sortedWith(
                compareBy<TermMetaEntity> {
                    dictionaryOrder.indexOf(it.dictionary).takeIf { index -> index >= 0 } ?: Int.MAX_VALUE
                }.thenBy { it.id }
            )
            .mapNotNull { row ->
                val pronunciations = runCatching { parseRow(row, reading, tagIndex) }.getOrNull()
                    ?: return@mapNotNull null
                TermPronunciation(row.dictionary, pronunciations)
            }
    }

    /**
     * Groups rows by dictionary, in order of first appearance, and drops a pronunciation that
     * equals an earlier one from the same dictionary. Dictionaries left with no pronunciations
     * are omitted.
     */
    fun group(rows: List<TermPronunciation>): List<DictionaryPronunciations> {
        val byDictionary = LinkedHashMap<String, MutableList<Pronunciation>>()
        for (row in rows) {
            val list = byDictionary.getOrPut(row.dictionary) { mutableListOf() }
            for (pronunciation in row.pronunciations) {
                if (pronunciation !in list) list.add(pronunciation)
            }
        }
        return byDictionary
            .filterValues { it.isNotEmpty() }
            .map { (dictionary, list) -> DictionaryPronunciations(dictionary, list) }
    }

    /** The distinct dictionaries, in order of first appearance, that have `pitch` or `ipa` rows. */
    fun dictionariesWithRows(termMeta: List<TermMetaEntity>): List<String> =
        termMeta.filter { it.mode == "pitch" || it.mode == "ipa" }.map { it.dictionary }.distinct()

    private fun parseRow(
        row: TermMetaEntity,
        reading: String,
        tagIndex: Map<Pair<String, String>, TagMetaEntity>
    ): List<Pronunciation>? {
        val data = json.parseToJsonElement(row.data) as? JsonObject ?: return null
        if (stringOf(data["reading"]) != reading) return null
        val isPitch = row.mode == "pitch"
        val entries = data[if (isPitch) "pitches" else "transcriptions"] as? JsonArray ?: return null
        return entries.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val tags = readTags(obj["tags"], row.dictionary, tagIndex)
            if (isPitch) {
                val position = readPosition(obj["position"]) ?: return@mapNotNull null
                PitchAccent(position, readNumbers(obj["nasal"]), readNumbers(obj["devoice"]), tags)
            } else {
                val ipa = stringOf(obj["ipa"]) ?: return@mapNotNull null
                PhoneticTranscription(ipa, tags)
            }
        }
    }

    private fun stringOf(element: JsonElement?): String? =
        (element as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun readTags(
        element: JsonElement?,
        dictionary: String,
        tagIndex: Map<Pair<String, String>, TagMetaEntity>
    ): List<TermTag> {
        val names = (element as? JsonArray)?.mapNotNull { stringOf(it) } ?: return emptyList()
        return TermTags.sortAndMerge(names.map { TermTags.create(it, dictionary, tagIndex) })
    }

    private fun readPosition(element: JsonElement?): PitchPosition? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive.isString) {
            return primitive.content.takeIf { patternRegex.matches(it) }?.let { PitchPosition.Pattern(it) }
        }
        val number = primitive.doubleOrNull ?: return null
        if (number < 0.0 || number != Math.floor(number) || number > Int.MAX_VALUE) return null
        return PitchPosition.Downstep(number.toInt())
    }

    private fun readNumbers(element: JsonElement?): List<Int> = when (element) {
        is JsonArray -> element.mapNotNull { wholeNumber(it) }
        else -> listOfNotNull(wholeNumber(element))
    }

    private fun wholeNumber(element: JsonElement?): Int? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive.isString) return null
        val number = primitive.doubleOrNull ?: return null
        return number.takeIf { it == Math.floor(it) && it >= Int.MIN_VALUE && it <= Int.MAX_VALUE }?.toInt()
    }
}
