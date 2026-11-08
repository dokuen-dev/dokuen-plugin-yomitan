package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PitchPosition.Downstep
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PitchPosition.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JapanesePitchTest {

    private fun highs(position: PitchPosition, count: Int) =
        (0 until count).map { JapanesePitch.isMoraPitchHigh(it, position) }

    @Test
    fun heibanIsLowThenHigh() {
        assertEquals(listOf(false, true, true), highs(Downstep(0), 3))
    }

    @Test
    fun atamadakaIsHighThenLow() {
        assertEquals(listOf(true, false), highs(Downstep(1), 2))
    }

    @Test
    fun otherDownstepsAreHighBeforeTheDownstep() {
        assertEquals(listOf(false, true, false), highs(Downstep(2), 3))
    }

    @Test
    fun patternIndexPastTheEndIsLow() {
        assertFalse(JapanesePitch.isMoraPitchHigh(4, Pattern("HHLL")))
        assertTrue(JapanesePitch.isMoraPitchHigh(1, Pattern("HHLL")))
    }

    @Test
    fun downstepPositionsOfPatterns() {
        assertEquals(listOf(2), JapanesePitch.downstepPositions("HHLL"))
        assertEquals(listOf(1, 3), JapanesePitch.downstepPositions("HLHL"))
        assertEquals(listOf(-1), JapanesePitch.downstepPositions("HHHH"))
        assertEquals(listOf(0), JapanesePitch.downstepPositions("LHHH"))
    }

    @Test
    fun moraeJoinSmallKanaToThePreviousMora() {
        assertEquals(listOf("きょ", "う"), JapanesePitch.morae("きょう"))
        assertEquals(listOf("ちゅ", "う", "ご", "し"), JapanesePitch.morae("ちゅうごし"))
        assertEquals(listOf("ジ", "ー", "ディ", "ー", "ピ", "ー"), JapanesePitch.morae("ジーディーピー"))
    }

    @Test
    fun leadingSmallKanaStandsAlone() {
        assertEquals(listOf("ゃ", "あ"), JapanesePitch.morae("ゃあ"))
    }

    @Test
    fun surrogatePairsStayWhole() {
        assertEquals(listOf("𠮟", "る"), JapanesePitch.morae("𠮟る"))
    }

    @Test
    fun moraCountIgnoresSmallKana() {
        assertEquals(3, JapanesePitch.moraCount("しょぎょう"))
        assertEquals(2, JapanesePitch.moraCount("𠮟る"))
    }

    @Test
    fun pitchCategories() {
        assertEquals("heiban", JapanesePitch.pitchCategory("はし", Downstep(0), false))
        assertEquals("atamadaka", JapanesePitch.pitchCategory("はし", Downstep(1), false))
        assertEquals("nakadaka", JapanesePitch.pitchCategory("おてまえ", Downstep(2), false))
        assertEquals("odaka", JapanesePitch.pitchCategory("はし", Downstep(2), false))
        assertEquals("kifuku", JapanesePitch.pitchCategory("たべる", Downstep(2), true))
    }

    @Test
    fun patternWithoutDownstepHasNoCategory() {
        assertNull(JapanesePitch.pitchCategory("はし", Pattern("HHH"), false))
    }

    @Test
    fun patternCategoryUsesTheFirstDownstep() {
        assertEquals("heiban", JapanesePitch.pitchCategory("はし", Pattern("LHH"), false))
        assertEquals("atamadaka", JapanesePitch.pitchCategory("はし", Pattern("HL"), false))
    }

    @Test
    fun nonNounVerbOrAdjective() {
        assertTrue(JapanesePitch.isNonNounVerbOrAdjective(listOf("v5")))
        assertFalse(JapanesePitch.isNonNounVerbOrAdjective(listOf("vs", "n")))
        assertTrue(JapanesePitch.isNonNounVerbOrAdjective(listOf("vs")))
        assertFalse(JapanesePitch.isNonNounVerbOrAdjective(listOf("n")))
        assertFalse(JapanesePitch.isNonNounVerbOrAdjective(emptyList()))
    }

    @Test
    fun diacriticBases() {
        assertEquals("か", JapanesePitch.kanaDiacriticBase("が"))
        assertEquals("は", JapanesePitch.kanaDiacriticBase("ぱ"))
        assertEquals("カ", JapanesePitch.kanaDiacriticBase("ガ"))
        assertNull(JapanesePitch.kanaDiacriticBase("あ"))
    }

    @Test
    fun pitchPatterns() {
        assertEquals("LHLL", JapanesePitch.pitchPattern(3, Downstep(2)))
        assertEquals("LHH", JapanesePitch.pitchPattern(2, Downstep(0)))
        assertEquals("HLL", JapanesePitch.pitchPattern(2, Downstep(1)))
        assertEquals("LHHHH", JapanesePitch.pitchPattern(4, Downstep(8)))
        assertEquals("HHLLL", JapanesePitch.pitchPattern(4, Pattern("HHL")))
    }

    @Test
    fun downstepNotationIsTheMoraOrThePatternsDownsteps() {
        assertEquals("0", JapanesePitch.downstepNotation(Downstep(0)))
        assertEquals("3", JapanesePitch.downstepNotation(Downstep(3)))
        assertEquals("1,3", JapanesePitch.downstepNotation(Pattern("HLHL")))
        assertEquals("0", JapanesePitch.downstepNotation(Pattern("LHH")))
        assertEquals("-1", JapanesePitch.downstepNotation(Pattern("HHH")))
    }
}
