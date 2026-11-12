package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PitchPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnkiPronunciationHtmlTest {

    private val none = emptyList<Int>()

    @Test
    fun downstepPositionForNumber() {
        assertEquals(
            "<span style=\"display:inline;\"><span>[</span><span>0</span><span>]</span></span>",
            AnkiPronunciationHtml.downstepPosition(PitchPosition.Downstep(0)),
        )
    }

    @Test
    fun downstepPositionForPattern() {
        assertTrue(AnkiPronunciationHtml.downstepPosition(PitchPosition.Pattern("HLHL")).contains("<span>1,3</span>"))
        assertTrue(AnkiPronunciationHtml.downstepPosition(PitchPosition.Pattern("HHHH")).contains("<span>-1</span>"))
    }

    @Test
    fun textMatchesOriginalWithNasalMora() {
        val expected = "<span style=\"display:inline;\"><span style=\"display:inline-block;position:relative;padding-right:0.1em;margin-right:0.1em;\"><span style=\"display:inline;\">う</span><span style=\"border-color:currentColor;display:block;user-select:none;pointer-events:none;position:absolute;top:0.1em;left:0;right:0;height:0;border-top-width:0.1em;border-top-style:solid;right:-0.1em;height:0.4em;border-right-width:0.1em;border-right-style:solid;\"></span></span><span style=\"display:inline-block;position:relative;\"><span style=\"display:inline;\">ち</span><span style=\"border-color:currentColor;\"></span></span><span style=\"display:inline-block;position:relative;\"><span style=\"display:inline-block;position:relative;\"><span style=\"display:inline;\">こ</span><span style=\"position:absolute;width:0;height:0;opacity:0;\">゚</span><span style=\"display:block;position:absolute;right:-0.125em;top:0.125em;width:0.375em;height:0.375em;border-radius:50%;box-sizing:border-box;z-index:1;border:1.5px solid #c83c28;\"></span></span><span style=\"border-color:currentColor;\"></span></span><span style=\"display:inline-block;position:relative;\"><span style=\"display:inline;\">む</span><span style=\"border-color:currentColor;\"></span></span></span>"
        assertEquals(expected, AnkiPronunciationHtml.text("うちこむ", PitchPosition.Pattern("HLLL"), listOf(3), none))
    }

    @Test
    fun devoiceIndicatorComesBeforeMoraLine() {
        val html = AnkiPronunciationHtml.text("き", PitchPosition.Downstep(0), none, listOf(1))
        assertEquals(
            "<span style=\"display:inline;\"><span style=\"display:inline-block;position:relative;\">" +
                "<span style=\"display:inline;\">き</span>" +
                "<span style=\"display:block;position:absolute;left:50%;top:50%;width:1.125em;height:1.125em;border-radius:50%;box-sizing:border-box;z-index:1;transform:translate(-50%, -50%);border:1.5px dotted #c83c28;\"></span>" +
                "<span style=\"border-color:currentColor;\"></span></span></span>",
            html,
        )
    }

    @Test
    fun nasalDiacriticCharacterUsesItsBase() {
        val html = AnkiPronunciationHtml.text("が", PitchPosition.Downstep(1), listOf(1), none)
        assertTrue(html.contains("<span style=\"display:inline;\">か</span><span style=\"position:absolute;width:0;height:0;opacity:0;\">゚</span>"))
    }

    @Test
    fun textEscapesLikeInnerHtml() {
        val html = AnkiPronunciationHtml.text("a&b<c>d\"e", PitchPosition.Downstep(0), none, none)
        for (s in listOf("a", "&amp;", "b", "&lt;", "c", "&gt;", "d", "\"", "e")) {
            assertTrue(s, html.contains(">$s</span>"))
        }
    }

    @Test
    fun nbspAndNewlineAreSerialized() {
        val html = AnkiPronunciationHtml.text("a \nb", PitchPosition.Downstep(0), none, none)
        assertTrue(html.contains(">&nbsp;</span>"))
        assertTrue(html.contains("><br></span>"))
    }

    @Test
    fun emptyReadingGivesEmptyString() {
        assertEquals("", AnkiPronunciationHtml.text("", PitchPosition.Downstep(0), none, none))
    }

    @Test
    fun graphMatchesOriginal() {
        val expected = "<svg xmlns=\"http://www.w3.org/2000/svg\" focusable=\"false\" viewBox=\"0 0 250 100\" style=\"display:inline-block;vertical-align:middle;height:1.5em;\"><path d=\"M25 75 L75 25 L125 25 L175 25\" style=\"fill:none;stroke-width:5;stroke:currentColor;\"></path><path d=\"M175 25 L225 25\" style=\"fill:none;stroke-width:5;stroke:currentColor;stroke-dasharray:5 5;\"></path><circle cx=\"25\" cy=\"75\" r=\"15\" style=\"stroke-width:5;fill:currentColor;stroke:currentColor;\"></circle><circle cx=\"75\" cy=\"25\" r=\"15\" style=\"stroke-width:5;fill:currentColor;stroke:currentColor;\"></circle><circle cx=\"125\" cy=\"25\" r=\"15\" style=\"stroke-width:5;fill:currentColor;stroke:currentColor;\"></circle><circle cx=\"175\" cy=\"25\" r=\"15\" style=\"stroke-width:5;fill:currentColor;stroke:currentColor;\"></circle><path d=\"M0 13 L15 -13 L-15 -13 Z\" transform=\"translate(225,25)\" style=\"fill:none;stroke-width:5;stroke:currentColor;\"></path></svg>"
        assertEquals(expected, AnkiPronunciationHtml.graph("うちこむ", PitchPosition.Downstep(0)))
    }

    @Test
    fun graphJjMatchesOriginal() {
        val expected = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"103.2px\" height=\"45px\" viewBox=\"0 0 172 75\"><text x=\"5\" y=\"67.5\" style=\"font-size:20px;font-family:sans-serif;fill:currentColor;\">う</text><text x=\"40\" y=\"67.5\" style=\"font-size:20px;font-family:sans-serif;fill:currentColor;\">ち</text><text x=\"75\" y=\"67.5\" style=\"font-size:20px;font-family:sans-serif;fill:currentColor;\">こ</text><text x=\"110\" y=\"67.5\" style=\"font-size:20px;font-family:sans-serif;fill:currentColor;\">む</text><path d=\"m 16,30 35,-25\" style=\"fill:none;stroke:currentColor;stroke-width:1.5;\"></path><path d=\"m 51,5 35,0\" style=\"fill:none;stroke:currentColor;stroke-width:1.5;\"></path><path d=\"m 86,5 35,0\" style=\"fill:none;stroke:currentColor;stroke-width:1.5;\"></path><path d=\"m 121,5 35,0\" style=\"fill:none;stroke:currentColor;stroke-width:1.5;\"></path><circle r=\"5\" cx=\"16\" cy=\"30\" style=\"opacity:1;fill:currentColor;\"></circle><circle r=\"5\" cx=\"51\" cy=\"5\" style=\"opacity:1;fill:currentColor;\"></circle><circle r=\"5\" cx=\"86\" cy=\"5\" style=\"opacity:1;fill:currentColor;\"></circle><circle r=\"5\" cx=\"121\" cy=\"5\" style=\"opacity:1;fill:currentColor;\"></circle><circle r=\"4\" cx=\"160\" cy=\"5\" stroke=\"currentColor\" stroke-width=\"2\" fill=\"none\"></circle></svg>"
        assertEquals(expected, AnkiPronunciationHtml.graphJj("うちこむ", PitchPosition.Downstep(0)))
    }

    @Test
    fun graphDownstepMoraHasTwoCircles() {
        val html = AnkiPronunciationHtml.graph("うちこむ", PitchPosition.Downstep(2))
        assertTrue(html.contains("<circle cx=\"75\" cy=\"25\" r=\"15\" style=\"fill:none;stroke-width:5;stroke:currentColor;\"></circle><circle cx=\"75\" cy=\"25\" r=\"5\" style=\"fill:currentColor;\"></circle>"))
    }

    @Test
    fun emptyReadingGivesEmptyGraphs() {
        assertEquals("", AnkiPronunciationHtml.graph("", PitchPosition.Downstep(0)))
        assertEquals("", AnkiPronunciationHtml.graphJj("", PitchPosition.Downstep(0)))
    }

    @Test
    fun graphJjWidthIsNotRoundedToInteger() {
        val html = AnkiPronunciationHtml.graphJj("はし", PitchPosition.Downstep(0))
        assertTrue(html.contains("viewBox=\"0 0 102 75\""))
        assertTrue(html.contains("width=\"61.199999999999996px\""))
    }

    @Test
    fun graphJjTwoCharacterMoraSplitsText() {
        val html = AnkiPronunciationHtml.graphJj("きょ", PitchPosition.Downstep(0))
        assertTrue(html.contains("<text x=\"0\" y=\"67.5\" style=\"font-size:20px;font-family:sans-serif;fill:currentColor;\">き</text>"))
        assertTrue(html.contains("<text x=\"17\" y=\"67.5\" style=\"font-size:14px;font-family:sans-serif;fill:currentColor;\">ょ</text>"))
    }

    @Test
    fun graphJjThreeCharacterMoraDropsThird() {
        val html = AnkiPronunciationHtml.graphJj("きゃゃ", PitchPosition.Downstep(0))
        assertTrue(html.contains(">き</text>"))
        assertTrue(html.contains(">ゃ</text>"))
        assertTrue(html.count { it == 'ゃ' } == 1)
    }

    @Test
    fun graphJjDownstepBeyondMoraCountDoesNotThrow() {
        val html = AnkiPronunciationHtml.graphJj("パックス", PitchPosition.Downstep(8))
        assertTrue(html.contains("viewBox=\"0 0 277 75\""))
    }

    @Test(timeout = 5000)
    fun graphJjBoundsAHugeDownstep() {
        val html = AnkiPronunciationHtml.graphJj("はし", PitchPosition.Downstep(2_000_000_000))
        // The pattern stops at 100 levels: 99 steps of 35 plus two margins of 16 give a width of 3497.
        assertTrue(html.contains("viewBox=\"0 0 3497 75\""))
        assertEquals(100, Regex("<circle ").findAll(html).count())
    }

    @Test
    fun graphJjKeepsTheFullPatternForALongReading() {
        val reading = "あ".repeat(150)
        val html = AnkiPronunciationHtml.graphJj(reading, PitchPosition.Downstep(120))
        // 150 morae and a downstep of 120 give 119 highs after the first low, then 31 lows, for 151
        // levels with none cut. The width is 150 steps of 35 plus two margins of 16.
        assertTrue(html.contains("viewBox=\"0 0 5282 75\""))
        assertEquals(151, Regex("<circle ").findAll(html).count())
    }

    @Test
    fun graphJjEscapesText() {
        assertTrue(AnkiPronunciationHtml.graphJj("a<", PitchPosition.Downstep(0)).contains(">&lt;</text>"))
    }

    @Test
    fun graphJjPatternExtendsLastLevel() {
        val html = AnkiPronunciationHtml.graphJj("あい", PitchPosition.Pattern("LHL"))
        assertTrue(html.contains("viewBox=\"0 0 102 75\""))
        assertTrue(html.contains("<circle r=\"4\" cx=\"90\" cy=\"30\""))
    }

    @Test
    fun graphJjWidthMatchesJavaScript() {
        val widths = listOf(
            "40.199999999999996",
            "61.199999999999996",
            "82.2",
            "103.2",
            "124.19999999999999",
            "145.2",
            "166.2",
            "187.2",
            "208.2",
            "229.2",
            "250.2",
            "271.2",
            "292.2",
            "313.2",
            "334.2",
            "355.2",
            "376.2",
            "397.2",
            "418.2",
            "439.2",
            "460.2",
            "481.2",
            "502.2",
            "523.1999999999999",
            "544.1999999999999",
            "565.1999999999999",
            "586.1999999999999",
            "607.1999999999999",
            "628.1999999999999",
            "649.1999999999999",
            "670.1999999999999",
            "691.1999999999999",
            "712.1999999999999",
            "733.1999999999999",
            "754.1999999999999",
            "775.1999999999999",
            "796.1999999999999",
            "817.1999999999999",
            "838.1999999999999",
            "859.1999999999999",
        )
        for ((i, expected) in widths.withIndex()) {
            val html = AnkiPronunciationHtml.graphJj("あ".repeat(i + 1), PitchPosition.Downstep(0))
            assertTrue("${i + 1}: $html", html.contains("width=\"${expected}px\""))
        }
    }
}
