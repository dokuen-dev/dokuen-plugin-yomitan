package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.renderer

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.DictionaryPronunciations
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PhoneticTranscription
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PitchAccent
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PitchPosition
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.Pronunciation
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.TermTag
import io.github.dokuendev.dokuenreader.dictionary.StyledText
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PronunciationRendererTest {

    private fun render(groups: List<DictionaryPronunciations>, reading: String): StyledText {
        val generator = SpanGenerator()
        PronunciationRenderer(generator).append(groups, reading)
        return generator.build()
    }

    private fun pitch(
        position: PitchPosition,
        nasal: List<Int> = emptyList(),
        devoice: List<Int> = emptyList(),
        tags: List<TermTag> = emptyList()
    ) = PitchAccent(position, nasal, devoice, tags)

    private fun tag(name: String) = TermTag(name, "pronunciation-dictionary", 0, "")

    private fun group(dictionary: String, vararg pronunciations: Pronunciation) =
        DictionaryPronunciations(dictionary, pronunciations.toList())

    @Test
    fun `a single pitch pronunciation is one line with no list`() {
        val result = render(listOf(group("Acc", pitch(PitchPosition.Downstep(2)))), "いたい")

        assertEquals(" Acc  いたい [2]\n", result.text)
        assertNull(result.blockSpans)
        val span = result.pitchAccentSpans!!.single()
        assertEquals("いたい", result.text.substring(span.startIndex, span.endIndex))
        assertArrayEquals(intArrayOf(1, 1, 1), span.moraLengths)
        assertEquals("LHLL", span.pitchPattern)
        assertNull(span.nasalMorae)
        assertNull(span.devoicedMorae)

        val badge = result.styledSpans!!.single { result.text.substring(it.startIndex, it.endIndex) == " Acc " }
        assertEquals(TagRenderer.getCategoryColor("pronunciation-dictionary", darkTheme = false), badge.style.textBackgroundColor)
        assertEquals("Acc", badge.style.hoverText)

        val textSpan = result.styledSpans!!.single { result.text.substring(it.startIndex, it.endIndex) == "いたい [2]" }
        assertEquals(TagRenderer.TAG_FONT_SIZE, textSpan.style.fontSize)
        assertFalse(textSpan.style.bold)
        assertFalse(textSpan.style.italic)
        assertEquals(0, textSpan.style.foregroundColor)
        assertEquals(0, textSpan.style.textBackgroundColor)
    }

    @Test
    fun `a tag badge uses its category color and its notes as hover text`() {
        val tag = TermTag("Tag", "frequency", 0, "Some notes")
        val result = render(listOf(group("Acc", pitch(PitchPosition.Downstep(2), tags = listOf(tag)))), "いたい")

        assertEquals(" Acc   Tag  いたい [2]\n", result.text)
        val badge = result.styledSpans!!.single { result.text.substring(it.startIndex, it.endIndex) == " Tag " }
        assertEquals(TagRenderer.getCategoryColor("frequency", darkTheme = false), badge.style.textBackgroundColor)
        assertEquals("Some notes", badge.style.hoverText)
    }

    @Test
    fun `the span does not cover the notation`() {
        val result = render(listOf(group("Acc", pitch(PitchPosition.Downstep(2)))), "いたい")

        val span = result.pitchAccentSpans!!.single()
        assertTrue(span.endIndex <= result.text.indexOf(" [2]"))
    }

    @Test
    fun `an IPA pronunciation is its transcription`() {
        val result = render(listOf(group("wty", PhoneticTranscription("[ita̠i]", emptyList()))), "いたい")

        assertEquals(" wty  [ita̠i]\n", result.text)
        assertNull(result.pitchAccentSpans)
        val textSpan = result.styledSpans!!.single { result.text.substring(it.startIndex, it.endIndex) == "[ita̠i]" }
        assertEquals(TagRenderer.TAG_FONT_SIZE, textSpan.style.fontSize)
    }

    @Test
    fun `several pronunciations in one dictionary are circle items`() {
        val result = render(
            listOf(
                group(
                    "Acc",
                    pitch(PitchPosition.Downstep(2), tags = listOf(tag("P1"))),
                    pitch(PitchPosition.Downstep(2), tags = listOf(tag("P2"))),
                    pitch(PitchPosition.Downstep(0), tags = listOf(tag("P2")))
                )
            ),
            "おてまえ"
        )

        assertEquals(" Acc \n P1  おてまえ [2]\n P2  おてまえ [2]\n P2  おてまえ [0]\n", result.text)
        val blocks = result.blockSpans!!
        assertEquals(3, blocks.size)
        for (block in blocks) {
            assertEquals(1, block.blockType)
            assertEquals("◦", block.listMarker)
            assertEquals(0, block.indentLevel)
        }
        assertEquals(3, result.pitchAccentSpans!!.size)
        val textSpans = result.styledSpans!!.filter {
            val sub = result.text.substring(it.startIndex, it.endIndex)
            sub == "おてまえ [2]" || sub == "おてまえ [0]"
        }
        assertEquals(3, textSpans.size)
        assertTrue(textSpans.all { it.style.fontSize == TagRenderer.TAG_FONT_SIZE })
    }

    @Test
    fun `several dictionaries are numbered items`() {
        val result = render(
            listOf(
                group("Acc", pitch(PitchPosition.Downstep(2))),
                group("wty", PhoneticTranscription("[ita̠i]", emptyList()))
            ),
            "いたい"
        )

        assertEquals(" Acc  いたい [2]\n wty  [ita̠i]\n", result.text)
        val blocks = result.blockSpans!!
        assertEquals(listOf("1.", "2."), blocks.map { it.listMarker })
        assertEquals(listOf(1, 1), blocks.map { it.blockType })
        assertEquals(listOf(0, 0), blocks.map { it.indentLevel })
        assertEquals(0, blocks[0].startIndex)
        assertEquals(" Acc  いたい [2]\n".length, blocks[0].endIndex)
        assertEquals(blocks[0].endIndex, blocks[1].startIndex)
        assertEquals(result.text.length, blocks[1].endIndex)
    }

    @Test
    fun `circle items nest under a numbered dictionary`() {
        val result = render(
            listOf(
                group("Acc", pitch(PitchPosition.Downstep(2)), pitch(PitchPosition.Downstep(0))),
                group("wty", PhoneticTranscription("[ita̠i]", emptyList()))
            ),
            "いたい"
        )

        assertEquals(" Acc \nいたい [2]\nいたい [0]\n wty  [ita̠i]\n", result.text)
        val blocks = result.blockSpans!!
        val numbered = blocks.single { it.listMarker == "1." }
        val circles = blocks.filter { it.listMarker == "◦" }
        assertEquals(2, circles.size)
        assertEquals(listOf(1, 1), circles.map { it.indentLevel })
        assertEquals(0, numbered.indentLevel)
        assertEquals(0, numbered.startIndex)
        assertEquals(circles.last().endIndex, numbered.endIndex)
        for (circle in circles) {
            assertTrue(circle.startIndex >= numbered.startIndex && circle.endIndex <= numbered.endIndex)
        }
    }

    @Test
    fun `a nasal mora gets a handakuten after its base`() {
        val result = render(
            listOf(group("Acc", pitch(PitchPosition.Downstep(3), nasal = listOf(3)))),
            "ばんごう"
        )

        assertTrue(result.text, result.text.contains("ばんこ゚う [3]"))
        val span = result.pitchAccentSpans!!.single()
        assertArrayEquals(intArrayOf(1, 1, 2, 1), span.moraLengths)
        assertEquals("LHHLL", span.pitchPattern)
        assertArrayEquals(intArrayOf(2), span.nasalMorae)
        assertEquals(span.endIndex - span.startIndex, span.moraLengths.sum())
    }

    @Test
    fun `a nasal mora in a two character mora puts the handakuten after the first character`() {
        val result = render(
            listOf(group("Acc", pitch(PitchPosition.Downstep(0), nasal = listOf(2)))),
            "しょぎょう"
        )

        assertTrue(result.text, result.text.contains("しょき゚ょう [0]"))
        val span = result.pitchAccentSpans!!.single()
        assertArrayEquals(intArrayOf(2, 3, 1), span.moraLengths)
        assertEquals("LHHH", span.pitchPattern)
        assertArrayEquals(intArrayOf(1), span.nasalMorae)
    }

    @Test
    fun `a nasal mora without a base keeps its character`() {
        val result = render(
            listOf(group("Acc", pitch(PitchPosition.Downstep(0), nasal = listOf(2)))),
            "かんな"
        )

        assertTrue(result.text, result.text.contains("かん゚な [0]"))
        assertArrayEquals(intArrayOf(1, 2, 1), result.pitchAccentSpans!!.single().moraLengths)
    }

    @Test
    fun `devoiced positions become zero based indices`() {
        val result = render(
            listOf(group("Acc", pitch(PitchPosition.Downstep(4), devoice = listOf(3)))),
            "どぼくこうじ"
        )

        assertArrayEquals(intArrayOf(2), result.pitchAccentSpans!!.single().devoicedMorae)
    }

    @Test
    fun `positions outside the word are left out`() {
        val result = render(
            listOf(group("Acc", pitch(PitchPosition.Downstep(0), nasal = listOf(9, 0, 2)))),
            "かがみ"
        )

        assertArrayEquals(intArrayOf(1), result.pitchAccentSpans!!.single().nasalMorae)
    }

    @Test
    fun `positions that are all outside the word give null`() {
        val result = render(
            listOf(group("Acc", pitch(PitchPosition.Downstep(0), nasal = listOf(9), devoice = listOf(0)))),
            "かがみ"
        )

        val span = result.pitchAccentSpans!!.single()
        assertNull(span.nasalMorae)
        assertNull(span.devoicedMorae)
    }

    @Test
    fun `a string position shows its downsteps`() {
        val several = render(listOf(group("Acc", pitch(PitchPosition.Pattern("HLHL")))), "あいうえ")
        assertTrue(several.text, several.text.contains("あいうえ [1,3]"))
        assertEquals("HLHLL", several.pitchAccentSpans!!.single().pitchPattern)

        val none = render(listOf(group("Acc", pitch(PitchPosition.Pattern("HHHH")))), "あいうえ")
        assertTrue(none.text, none.text.contains("あいうえ [-1]"))
        assertEquals("HHHHL", none.pitchAccentSpans!!.single().pitchPattern)
    }

    @Test
    fun `a surrogate pair is one mora of two code units`() {
        val result = render(listOf(group("Acc", pitch(PitchPosition.Downstep(1)))), "𠮟る")

        val span = result.pitchAccentSpans!!.single()
        assertArrayEquals(intArrayOf(2, 1), span.moraLengths)
        assertEquals("𠮟る", result.text.substring(span.startIndex, span.endIndex))
    }

    @Test
    fun `no groups appends nothing`() {
        val result = render(emptyList(), "いたい")

        assertEquals("", result.text)
        assertNull(result.pitchAccentSpans)
        assertNull(result.blockSpans)
    }
}
