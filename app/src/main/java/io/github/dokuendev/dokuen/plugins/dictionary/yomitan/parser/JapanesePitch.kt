package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

/** A pitch accent, given either as a downstep mora number or as a string of H and L levels. */
sealed interface PitchPosition {
    data class Downstep(val mora: Int) : PitchPosition
    data class Pattern(val levels: String) : PitchPosition
}

/** Pitch accent helpers ported from Yomitan's Japanese language utilities. */
object JapanesePitch {
    /** The combining handakuten, which marks a nasal mora. */
    const val NASAL_MARK = "゚"

    private const val SMALL_KANA = "ぁぃぅぇぉゃゅょゎァィゥェォャュョヮ"

    // Each group of three is a base kana, its dakuten form, and its handakuten form, or "-" when
    // there is none.
    private const val DIACRITIC_KANA =
        "うゔ-かが-きぎ-くぐ-けげ-こご-さざ-しじ-すず-せぜ-そぞ-ただ-ちぢ-つづ-てで-とど-はばぱひびぴふぶぷへべぺほぼぽワヷ-ヰヸ-ウヴ-ヱヹ-ヲヺ-カガ-キギ-クグ-ケゲ-コゴ-サザ-シジ-スズ-セゼ-ソゾ-タダ-チヂ-ツヅ-テデ-トド-ハバパヒビピフブプヘベペホボポ"

    private val diacriticBases: Map<String, String> = buildMap {
        for (i in DIACRITIC_KANA.indices step 3) {
            val base = DIACRITIC_KANA[i].toString()
            put(DIACRITIC_KANA[i + 1].toString(), base)
            val handakuten = DIACRITIC_KANA[i + 2]
            if (handakuten != '-') put(handakuten.toString(), base)
        }
    }

    /** Splits [text] into its code points, each as a string. */
    internal fun codePoints(text: String): List<String> {
        val result = ArrayList<String>()
        var i = 0
        while (i < text.length) {
            val count = Character.charCount(text.codePointAt(i))
            result.add(text.substring(i, i + count))
            i += count
        }
        return result
    }

    fun isMoraPitchHigh(moraIndex: Int, position: PitchPosition): Boolean = when (position) {
        is PitchPosition.Pattern -> position.levels.getOrNull(moraIndex) == 'H'
        is PitchPosition.Downstep -> when (position.mora) {
            0 -> moraIndex > 0
            1 -> moraIndex < 1
            else -> moraIndex > 0 && moraIndex < position.mora
        }
    }

    /**
     * The downstep notation shown after a pitch. A downstep is shown as its mora number, and a
     * pattern as its downstep positions joined with ",".
     */
    fun downstepNotation(position: PitchPosition): String = when (position) {
        is PitchPosition.Downstep -> position.mora.toString()
        is PitchPosition.Pattern -> downstepPositions(position.levels).joinToString(",")
    }

    fun downstepPositions(pattern: String): List<Int> {
        val downsteps = ArrayList<Int>()
        for (i in 1 until pattern.length) {
            if (pattern[i - 1] == 'H' && pattern[i] == 'L') downsteps.add(i)
        }
        if (downsteps.isEmpty()) downsteps.add(if (pattern.startsWith('L')) 0 else -1)
        return downsteps
    }

    fun morae(text: String): List<String> {
        val morae = ArrayList<String>()
        for (c in codePoints(text)) {
            if (c in SMALL_KANA && morae.isNotEmpty()) {
                morae[morae.lastIndex] += c
            } else {
                morae.add(c)
            }
        }
        return morae
    }

    fun moraCount(text: String): Int {
        var count = 0
        for (c in codePoints(text)) {
            if (!(c in SMALL_KANA && count > 0)) count++
        }
        return count
    }

    fun pitchCategory(text: String, position: PitchPosition, isVerbOrAdjective: Boolean): String? {
        val downstep = when (position) {
            is PitchPosition.Pattern -> downstepPositions(position.levels)[0]
            is PitchPosition.Downstep -> position.mora
        }
        if (downstep == 0) return "heiban"
        if (isVerbOrAdjective) return if (downstep > 0) "kifuku" else null
        if (downstep == 1) return "atamadaka"
        if (downstep > 1) return if (downstep >= moraCount(text)) "odaka" else "nakadaka"
        return null
    }

    fun isNonNounVerbOrAdjective(wordClasses: Collection<String>): Boolean {
        var isVerbOrAdjective = false
        var isSuruVerb = false
        var isNoun = false
        for (wordClass in wordClasses) {
            when (wordClass) {
                "v1", "v5", "vk", "vz", "adj-i" -> isVerbOrAdjective = true
                "vs" -> {
                    isVerbOrAdjective = true
                    isSuruVerb = true
                }
                "n" -> isNoun = true
            }
        }
        return isVerbOrAdjective && !(isSuruVerb && isNoun)
    }

    /** Returns the kana without its dakuten or handakuten, or null if [character] has neither. */
    fun kanaDiacriticBase(character: String): String? = diacriticBases[character]

    /** Builds the H and L string for [moraCount] morae plus the following particle. */
    fun pitchPattern(moraCount: Int, position: PitchPosition): String =
        buildString {
            for (i in 0..moraCount) append(if (isMoraPitchHigh(i, position)) 'H' else 'L')
        }
}
