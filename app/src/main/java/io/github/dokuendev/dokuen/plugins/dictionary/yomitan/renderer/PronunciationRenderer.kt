package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.renderer

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.DictionaryPronunciations
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.JapanesePitch
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PhoneticTranscription
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PitchAccent
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PitchPosition
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.Pronunciation
import io.github.dokuendev.dokuenreader.dictionary.InlineStyle

/**
 * Writes the pronunciation section of a term entry.
 *
 * Each dictionary has a badge, and each pronunciation is its tags followed by its text. One
 * dictionary with one pronunciation is a single line. A dictionary with several pronunciations
 * lists them as circle items under its badge. Several dictionaries are numbered items, with any
 * circle items nested one level.
 *
 * Reference: yomitan/ext/templates-display.html (pronunciation group markup),
 * yomitan/ext/css/display.css (list styles), and
 * yomitan/ext/js/display/pronunciation-generator.js (pitch text and nasal marks).
 */
class PronunciationRenderer(private val spanGenerator: SpanGenerator) {

    /**
     * Appends the section for [groups], which belong to an entry read as [reading]. Appends
     * nothing when there are no pronunciations.
     */
    fun append(groups: List<DictionaryPronunciations>, reading: String) {
        val nonEmptyGroups = groups.filter { it.pronunciations.isNotEmpty() }
        val numbered = nonEmptyGroups.size > 1
        for ((index, group) in nonEmptyGroups.withIndex()) {
            val groupStart = spanGenerator.getCurrentIndex()
            TagRenderer.appendTagBadge(
                group.dictionary,
                TagRenderer.getCategoryColor("pronunciation-dictionary", spanGenerator.darkTheme),
                group.dictionary,
                spanGenerator
            )
            if (group.pronunciations.size == 1) {
                spanGenerator.appendText(" ")
                appendPronunciation(group.pronunciations[0], reading)
                spanGenerator.newline()
            } else {
                spanGenerator.newline()
                for (pronunciation in group.pronunciations) {
                    val itemStart = spanGenerator.getCurrentIndex()
                    appendPronunciation(pronunciation, reading)
                    spanGenerator.newline()
                    spanGenerator.addBlockSpan(
                        startIndex = itemStart,
                        endIndex = spanGenerator.getCurrentIndex(),
                        blockType = 1,
                        backgroundColor = 0,
                        listMarker = "◦",
                        indentLevel = if (numbered) 1 else 0
                    )
                }
            }
            if (numbered) {
                spanGenerator.addBlockSpan(
                    startIndex = groupStart,
                    endIndex = spanGenerator.getCurrentIndex(),
                    blockType = 1,
                    backgroundColor = 0,
                    listMarker = "${index + 1}.",
                    indentLevel = 0
                )
            }
        }
    }

    private fun appendPronunciation(pronunciation: Pronunciation, reading: String) {
        for (tag in pronunciation.tags) {
            TagRenderer.appendTagBadge(
                tag.name,
                TagRenderer.getCategoryColor(tag.category, spanGenerator.darkTheme),
                tag.notes.takeIf { it.isNotBlank() },
                spanGenerator
            )
            spanGenerator.appendText(" ")
        }
        // Draw tag-adjacent pronunciation text at its parent tag's font size (see docs/pronunciations.md).
        val textStart = spanGenerator.getCurrentIndex()
        when (pronunciation) {
            is PitchAccent -> appendPitchAccent(pronunciation, reading)
            is PhoneticTranscription -> spanGenerator.appendText(pronunciation.ipa)
        }
        val textEnd = spanGenerator.getCurrentIndex()
        if (textStart < textEnd) {
            spanGenerator.addStyledSpan(
                textStart,
                textEnd,
                InlineStyle(fontSize = TagRenderer.TAG_FONT_SIZE)
            )
        }
    }

    private fun appendPitchAccent(pitch: PitchAccent, reading: String) {
        val morae = JapanesePitch.morae(reading)
        val nasalMorae = zeroBasedMoraIndices(pitch.nasalPositions, morae.size)
        val moraTexts = morae.mapIndexed { index, mora ->
            if (nasalMorae?.contains(index) == true) withNasalMark(mora) else mora
        }

        val start = spanGenerator.getCurrentIndex()
        moraTexts.forEach { spanGenerator.appendText(it) }
        val end = spanGenerator.getCurrentIndex()
        if (moraTexts.isNotEmpty()) {
            spanGenerator.addPitchAccentSpan(
                startIndex = start,
                endIndex = end,
                moraLengths = IntArray(moraTexts.size) { moraTexts[it].length },
                pitchPattern = JapanesePitch.pitchPattern(morae.size, pitch.position),
                nasalMorae = nasalMorae,
                devoicedMorae = zeroBasedMoraIndices(pitch.devoicePositions, morae.size)
            )
        }
        spanGenerator.appendText(" [${JapanesePitch.downstepNotation(pitch.position)}]")
    }

    /**
     * The mora with its first character replaced by its base kana, if any, and a combining
     * handakuten right after that character.
     */
    private fun withNasalMark(mora: String): String {
        val firstLength = Character.charCount(mora.codePointAt(0))
        val first = mora.substring(0, firstLength)
        return (JapanesePitch.kanaDiacriticBase(first) ?: first) + JapanesePitch.NASAL_MARK + mora.substring(firstLength)
    }

    /**
     * Returns the 0-based indices of the dictionary's 1-based positions that are within the word,
     * or null if there are none.
     */
    private fun zeroBasedMoraIndices(positions: List<Int>, moraCount: Int): IntArray? {
        val indices = positions.filter { it in 1..moraCount }.map { it - 1 }
        return if (indices.isEmpty()) null else indices.toIntArray()
    }

}
