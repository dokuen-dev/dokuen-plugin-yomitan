package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.anki

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.JapanesePitch
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.PitchPosition

/**
 * The pitch accent text, downstep position, and graph HTML that the original's pronunciation
 * generator builds, as the original's Anki renderer (`_getPronunciationHtml`) leaves it. The
 * renderer removes class names and data attributes, and it sets each element's `style` to the
 * concatenation of the stylesheet rules that matched it.
 */
internal object AnkiPronunciationHtml {
    private const val DOWNSTEP_NOTATION = "display:inline;"
    private const val TEXT = "display:inline;"
    private const val MORA = "display:inline-block;position:relative;"
    private const val MORA_LINE = "border-color:currentColor;"
    private const val MORA_LINE_HIGH =
        "display:block;user-select:none;pointer-events:none;position:absolute;top:0.1em;left:0;right:0;" +
            "height:0;border-top-width:0.1em;border-top-style:solid;"
    private const val MORA_LINE_HIGH_NEXT_LOW =
        "right:-0.1em;height:0.4em;border-right-width:0.1em;border-right-style:solid;"
    private const val MORA_HIGH_NEXT_LOW = "padding-right:0.1em;margin-right:0.1em;"
    private const val DEVOICE_INDICATOR =
        "display:block;position:absolute;left:50%;top:50%;width:1.125em;height:1.125em;border-radius:50%;" +
            "box-sizing:border-box;z-index:1;transform:translate(-50%, -50%);border:1.5px dotted #c83c28;"
    private const val NASAL_INDICATOR =
        "display:block;position:absolute;right:-0.125em;top:0.125em;width:0.375em;height:0.375em;" +
            "border-radius:50%;box-sizing:border-box;z-index:1;border:1.5px solid #c83c28;"
    private const val NASAL_DIACRITIC = "position:absolute;width:0;height:0;opacity:0;"
    private const val CHARACTER = "display:inline;"
    private const val CHARACTER_GROUP = "display:inline-block;position:relative;"
    private const val GRAPH = "display:inline-block;vertical-align:middle;height:1.5em;"
    private const val GRAPH_LINE = "fill:none;stroke-width:5;stroke:currentColor;"
    private const val GRAPH_LINE_TAIL = GRAPH_LINE + "stroke-dasharray:5 5;"
    private const val GRAPH_DOT = "stroke-width:5;fill:currentColor;stroke:currentColor;"
    private const val GRAPH_DOT_DOWNSTEP1 = "fill:none;stroke-width:5;stroke:currentColor;"
    private const val GRAPH_DOT_DOWNSTEP2 = "fill:currentColor;"
    private const val GRAPH_TRIANGLE = "fill:none;stroke-width:5;stroke:currentColor;"
    private const val SVG_NAMESPACE = "http://www.w3.org/2000/svg"
    private const val JJ_STEP_WIDTH = 35
    private const val JJ_MARGIN = 16

    /**
     * The fewest levels the Jidoujisho graph's pattern is allowed to be cut at. The pattern keeps
     * the original's full run of high levels for any downstep up to one past the reading's mora
     * count, and for any downstep up to this value. Past both, the run is cut, which guards against
     * a malformed row with a huge downstep, whose pattern would otherwise hold billions of levels.
     */
    private const val JJ_MAX_DOWNSTEP_LEVELS = 100

    fun text(
        reading: String,
        position: PitchPosition,
        nasalPositions: List<Int>,
        devoicePositions: List<Int>,
    ): String {
        val morae = JapanesePitch.morae(reading)
        if (morae.isEmpty()) return ""
        val out = StringBuilder()
        out.append("<span style=\"").append(TEXT).append("\">")
        for ((i, mora) in morae.withIndex()) {
            val high = JapanesePitch.isMoraPitchHigh(i, position)
            val highNext = JapanesePitch.isMoraPitchHigh(i + 1, position)
            val nasal = nasalPositions.contains(i + 1)
            val devoice = devoicePositions.contains(i + 1)
            val highThenLow = high && !highNext

            val moraStyle = MORA + if (highThenLow) MORA_HIGH_NEXT_LOW else ""
            out.append("<span style=\"").append(moraStyle).append("\">")

            for ((j, character) in JapanesePitch.codePoints(mora).withIndex()) {
                if (j == 0 && nasal) {
                    val shown = JapanesePitch.kanaDiacriticBase(character) ?: character
                    out.append("<span style=\"").append(CHARACTER_GROUP).append("\">")
                    appendCharacter(out, shown)
                    out.append("<span style=\"").append(NASAL_DIACRITIC).append("\">")
                        .append(JapanesePitch.NASAL_MARK).append("</span>")
                    out.append("<span style=\"").append(NASAL_INDICATOR).append("\"></span>")
                    out.append("</span>")
                } else {
                    appendCharacter(out, character)
                }
            }
            if (devoice) out.append("<span style=\"").append(DEVOICE_INDICATOR).append("\"></span>")

            val lineStyle = MORA_LINE +
                (if (high) MORA_LINE_HIGH else "") +
                (if (highThenLow) MORA_LINE_HIGH_NEXT_LOW else "")
            out.append("<span style=\"").append(lineStyle).append("\"></span>")
            out.append("</span>")
        }
        out.append("</span>")
        return out.toString()
    }

    fun downstepPosition(position: PitchPosition): String {
        val number = JapanesePitch.downstepNotation(position)
        return "<span style=\"$DOWNSTEP_NOTATION\"><span>[</span><span>$number</span><span>]</span></span>"
    }

    /** The line graph of the pitch, with a dashed tail and a triangle for the mora after the last. */
    fun graph(reading: String, position: PitchPosition): String {
        val count = JapanesePitch.morae(reading).size
        if (count <= 0) return ""

        val points = ArrayList<String>()
        val dots = StringBuilder()
        for (i in 0 until count) {
            val high = JapanesePitch.isMoraPitchHigh(i, position)
            val highNext = JapanesePitch.isMoraPitchHigh(i + 1, position)
            val x = i * 50 + 25
            val y = if (high) 25 else 75
            if (high && !highNext) {
                appendGraphCircle(dots, x, y, 15, GRAPH_DOT_DOWNSTEP1)
                appendGraphCircle(dots, x, y, 5, GRAPH_DOT_DOWNSTEP2)
            } else {
                appendGraphCircle(dots, x, y, 15, GRAPH_DOT)
            }
            points.add("$x $y")
        }

        val tailX = count * 50 + 25
        val tailY = if (JapanesePitch.isMoraPitchHigh(count, position)) 25 else 75

        val out = StringBuilder()
        out.append("<svg xmlns=\"").append(SVG_NAMESPACE).append("\" focusable=\"false\" viewBox=\"0 0 ")
            .append(50 * (count + 1)).append(" 100\" style=\"").append(GRAPH).append("\">")
        out.append("<path d=\"M").append(points.joinToString(" L")).append("\" style=\"")
            .append(GRAPH_LINE).append("\"></path>")
        out.append("<path d=\"M").append(points.last()).append(" L").append(tailX).append(' ').append(tailY)
            .append("\" style=\"").append(GRAPH_LINE_TAIL).append("\"></path>")
        out.append(dots)
        out.append("<path d=\"M0 13 L15 -13 L-15 -13 Z\" transform=\"translate(").append(tailX).append(',')
            .append(tailY).append(")\" style=\"").append(GRAPH_TRIANGLE).append("\"></path>")
        out.append("</svg>")
        return out.toString()
    }

    /** The pitch graph in the style of Jidoujisho. */
    fun graphJj(reading: String, position: PitchPosition): String {
        val morae = JapanesePitch.morae(reading)
        if (morae.isEmpty()) return ""
        val patt = pitchValueToPatt(morae.size, position)

        val positions = maxOf(morae.size, patt.length)
        val svgWidth = maxOf(0, (positions - 1) * JJ_STEP_WIDTH + JJ_MARGIN * 2)

        val out = StringBuilder()
        out.append("<svg xmlns=\"").append(SVG_NAMESPACE).append("\" width=\"")
            .append(jsNumber(svgWidth * (3.0 / 5.0))).append("px\" height=\"45px\" viewBox=\"0 0 ")
            .append(svgWidth).append(" 75\">")

        for ((i, mora) in morae.withIndex()) {
            val x = JJ_MARGIN + i * JJ_STEP_WIDTH - 11
            if (mora.length == 1) {
                appendJjText(out, x, 20, mora)
            } else {
                // The original writes only `mora[0]` and `mora[1]`, which index UTF-16 code units, so a
                // third character is dropped.
                appendJjText(out, x - 5, 20, mora.substring(0, 1))
                appendJjText(out, x + 12, 14, mora.substring(1, 2))
            }
        }

        val circles = StringBuilder()
        val paths = StringBuilder()
        var prevX = -1
        var prevY = -1
        for (i in patt.indices) {
            val x = JJ_MARGIN + i * JJ_STEP_WIDTH
            val y = when (patt[i]) {
                'H' -> 5
                'L' -> 30
                else -> 0
            }
            if (i >= morae.size) {
                circles.append("<circle r=\"4\" cx=\"").append(x + 4).append("\" cy=\"").append(y)
                    .append("\" stroke=\"currentColor\" stroke-width=\"2\" fill=\"none\"></circle>")
            } else {
                circles.append("<circle r=\"5\" cx=\"").append(x).append("\" cy=\"").append(y)
                    .append("\" style=\"opacity:1;fill:currentColor;\"></circle>")
            }
            if (i > 0) {
                val delta = when {
                    prevY == y -> "$JJ_STEP_WIDTH,0"
                    prevY < y -> "$JJ_STEP_WIDTH,25"
                    else -> "$JJ_STEP_WIDTH,-25"
                }
                paths.append("<path d=\"m ").append(prevX).append(',').append(prevY).append(' ').append(delta)
                    .append("\" style=\"fill:none;stroke:currentColor;stroke-width:1.5;\"></path>")
            }
            prevX = x
            prevY = y
        }
        out.append(paths).append(circles).append("</svg>")
        return out.toString()
    }

    private fun appendGraphCircle(out: StringBuilder, x: Int, y: Int, radius: Int, style: String) {
        out.append("<circle cx=\"").append(x).append("\" cy=\"").append(y).append("\" r=\"").append(radius)
            .append("\" style=\"").append(style).append("\"></circle>")
    }

    private fun appendJjText(out: StringBuilder, x: Int, fontSize: Int, text: String) {
        out.append("<text x=\"").append(x).append("\" y=\"67.5\" style=\"font-size:").append(fontSize)
            .append("px;font-family:sans-serif;fill:currentColor;\">").append(serializeText(text)).append("</text>")
    }

    /** The H and L pattern that the Jidoujisho graph draws for a pitch position. */
    private fun pitchValueToPatt(moraCount: Int, position: PitchPosition): String {
        if (position is PitchPosition.Pattern) {
            // The suffix may be set in the dictionary explicitly by appending an extra value.
            val levels = position.levels
            val extended = levels + (if (levels.isEmpty()) "undefined" else levels.last().toString())
            return extended.take(moraCount + 1)
        }
        val value = (position as PitchPosition.Downstep).mora
        if (moraCount >= 1) {
            if (value == 0) return "L" + "H".repeat(moraCount)
            if (value == 1) return "H" + "L".repeat(moraCount)
            if (value >= 2) {
                // The original's repeat count can go negative here, which throws. Treat it as zero.
                val lows = (moraCount - value + 1).coerceAtLeast(0)
                val highs = minOf(value, maxOf(moraCount + 1, JJ_MAX_DOWNSTEP_LEVELS)) - 2
                return "LH" + "H".repeat(highs) + "L".repeat(lows)
            }
        }
        return ""
    }

    /**
     * Formats a graph width as JavaScript does, with no trailing ".0" on whole values. It does not
     * reproduce JavaScript's exponent notation, which these widths never reach.
     */
    private fun jsNumber(value: Double): String =
        if (value == Math.floor(value) && Math.abs(value) < 1e15) value.toLong().toString() else value.toString()

    private fun appendCharacter(out: StringBuilder, character: String) {
        out.append("<span style=\"").append(CHARACTER).append("\">")
            .append(serializeText(character)).append("</span>")
    }

    /** Escapes text as `innerHTML` does, then turns newlines into `<br>` as the original's cleanup does. */
    private fun serializeText(text: String): String {
        val out = StringBuilder()
        for (c in text) {
            when (c) {
                '&' -> out.append("&amp;")
                '<' -> out.append("&lt;")
                '>' -> out.append("&gt;")
                ' ' -> out.append("&nbsp;") // U+00A0, a no-break space
                '\n' -> out.append("<br>")
                else -> out.append(c)
            }
        }
        return out.toString()
    }
}
