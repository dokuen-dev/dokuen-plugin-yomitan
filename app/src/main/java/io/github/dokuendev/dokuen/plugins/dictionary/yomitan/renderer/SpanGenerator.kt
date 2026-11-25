package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.renderer

import io.github.dokuendev.dokuenreader.dictionary.BlockSpan
import io.github.dokuendev.dokuenreader.dictionary.InlineStyle
import io.github.dokuendev.dokuenreader.dictionary.PitchAccentSpan
import io.github.dokuendev.dokuenreader.dictionary.RubySpan
import io.github.dokuendev.dokuenreader.dictionary.StyledSpan
import io.github.dokuendev.dokuenreader.dictionary.StyledText
import io.github.dokuendev.dokuenreader.dictionary.TagSpan

/**
 * SpanGenerator tracks text accumulation and creates span annotations.
 *
 * This class is responsible for:
 * - Maintaining a StringBuilder for accumulated text
 * - Tracking the current character index
 * - Creating StyledSpan, BlockSpan, RubySpan, PitchAccentSpan, and TagSpan with correct ranges
 * - Validating span indices
 *
 * @property nativeTags True when the host draws tag spans (SDK 0.11.0 or newer). The renderers
 *   then mark tags with [addTagSpan], and otherwise they draw tags as highlighted text padded
 *   with spaces.
 * @property darkTheme True when the host uses its dark theme, so tags take the original's dark
 *   theme colors (see [TagRenderer.getCategoryColor]).
 */
class SpanGenerator(val nativeTags: Boolean = false, val darkTheme: Boolean = false) {
    /**
     * StringBuilder for accumulating text content.
     */
    private val textBuilder = StringBuilder()

    /**
     * Mutable list for block-level formatting spans.
     */
    private val blockSpans = mutableListOf<BlockSpan>()

    /**
     * Mutable list for inline styling spans.
     */
    private val styledSpans = mutableListOf<StyledSpan>()

    /**
     * Mutable list for ruby text annotations.
     */
    private val rubySpans = mutableListOf<RubySpan>()

    /**
     * Mutable list for pitch accent annotations.
     */
    private val pitchAccentSpans = mutableListOf<PitchAccentSpan>()

    /**
     * Mutable list for tag boxes.
     */
    private val tagSpans = mutableListOf<TagSpan>()

    /**
     * Appends text to the accumulated content.
     *
     * This method adds text to the internal StringBuilder and updates the
     * current index accordingly. It preserves all characters including
     * whitespace.
     *
     * @param text The text content to append
     */
    fun appendText(text: String) {
        textBuilder.append(text)
    }

    /**
     * Returns the current character index in the accumulated text.
     *
     * This is the length of the accumulated text so far, which represents
     * the position where the next character will be inserted. Indices are
     * 0-based.
     *
     * @return The current character index (equals text length so far)
     */
    fun getCurrentIndex(): Int {
        return textBuilder.length
    }

    /**
     * Shortens the accumulated text to [length] characters, unless a span ends past [length].
     *
     * @param length The new text length, at most [getCurrentIndex]
     * @return True if the text was shortened, or false if it was left as it was because a span
     *   ends past [length]
     */
    fun truncate(length: Int): Boolean {
        require(length in 0..textBuilder.length) { "length $length is outside 0..${textBuilder.length}" }
        val spanEnds = blockSpans.map { it.endIndex } + styledSpans.map { it.endIndex } +
            rubySpans.map { it.endIndex } + pitchAccentSpans.map { it.endIndex } + tagSpans.map { it.endIndex }
        if (spanEnds.any { it > length }) return false
        textBuilder.setLength(length)
        return true
    }

    /**
     * Appends a newline character to the accumulated text.
     *
     * This method adds a '\n' character to create paragraph boundaries.
     * It's typically called when closing block-level elements like div, p,
     * or when encountering br tags.
     */
    fun newline() {
        textBuilder.append('\n')
    }

    /**
     * Checks if the accumulated text ends with a newline character.
     */
    fun endsWithNewline(): Boolean {
        if (textBuilder.isEmpty()) return false
        return textBuilder[textBuilder.length - 1] == '\n'
    }

    /**
     * Checks if the accumulated text ends with a whitespace character.
     */
    fun endsWithWhitespace(): Boolean {
        if (textBuilder.isEmpty()) return false
        return textBuilder[textBuilder.length - 1].isWhitespace()
    }

    /**
     * Returns the index of the last non-newline character (plus one).
     * This is useful for capturing an endIndex that excludes trailing newlines.
     */
    fun getCurrentIndexWithoutTrailingNewlines(): Int {
        var idx = textBuilder.length
        while (idx > 0 && (textBuilder[idx - 1] == '\n' || textBuilder[idx - 1] == '\r')) {
            idx--
        }
        return idx
    }

    /**
     * Creates a StyledSpan with the specified range and style.
     *
     * This method creates an inline style annotation for a text range.
     * The range is specified by startIndex (inclusive) and endIndex (exclusive).
     * Multiple StyledSpans can overlap the same text range to apply
     * multiple styles.
     *
     * @param startIndex The starting character index (inclusive), 0-based
     * @param endIndex The ending character index (exclusive), 0-based
     * @param style The InlineStyle to apply to this range
     */
    fun addStyledSpan(startIndex: Int, endIndex: Int, style: InlineStyle) {
        styledSpans.add(StyledSpan(startIndex, endIndex, style))
    }

    /**
     * Creates a BlockSpan for block-level formatting.
     *
     * This method creates a block-level annotation for a text range,
     * typically representing paragraphs, list items, or code blocks.
     * BlockSpans control paragraph-level formatting including background
     * colors, list markers, and indentation.
     *
     * @param startIndex The starting character index (inclusive), 0-based
     * @param endIndex The ending character index (exclusive), 0-based
     * @param blockType The block type: 0=normal, 1=list-item, 2=code-block
     * @param backgroundColor The background color as ARGB integer
     * @param listMarker The list marker string (e.g., "•", "①"), null for non-list blocks
     * @param indentLevel The indentation level from nesting depth
     */
    fun addBlockSpan(
        startIndex: Int,
        endIndex: Int,
        blockType: Int,
        backgroundColor: Int,
        listMarker: String?,
        indentLevel: Int
    ) {
        blockSpans.add(
            BlockSpan(
                startIndex,
                endIndex,
                blockType,
                indentLevel,
                listMarker,
                backgroundColor
            )
        )
    }

    /**
     * Creates a RubySpan for ruby text (furigana) annotations.
     *
     * This method creates a ruby text annotation that maps base text
     * characters to their pronunciation guide. Ruby text is typically
     * displayed above (horizontal text) or to the right (vertical text)
     * of the base characters.
     *
     * @param startIndex The starting character index (inclusive), 0-based
     * @param endIndex The ending character index (exclusive), 0-based
     * @param rubyText The pronunciation text (hiragana or katakana)
     */
    fun addRubySpan(startIndex: Int, endIndex: Int, rubyText: String) {
        rubySpans.add(RubySpan(startIndex, endIndex, rubyText))
    }

    /**
     * Creates a PitchAccentSpan describing the pitch of a run of kana.
     *
     * The span covers the kana only. [moraLengths] holds the UTF-16 length of each mora and
     * adds up to the span's length. [pitchPattern] has one H or L per mora plus one more for
     * what follows the word. [nasalMorae] and [devoicedMorae] are 0-based mora indices, or
     * null for none.
     *
     * @param startIndex The starting character index (inclusive), 0-based
     * @param endIndex The ending character index (exclusive), 0-based
     * @param moraLengths The length of each mora in UTF-16 code units
     * @param pitchPattern The H and L levels, one per mora plus one
     * @param nasalMorae The 0-based indices of the nasal morae, or null
     * @param devoicedMorae The 0-based indices of the devoiced morae, or null
     */
    fun addPitchAccentSpan(
        startIndex: Int,
        endIndex: Int,
        moraLengths: IntArray,
        pitchPattern: String,
        nasalMorae: IntArray?,
        devoicedMorae: IntArray?
    ) {
        pitchAccentSpans.add(
            PitchAccentSpan(startIndex, endIndex, moraLengths, pitchPattern, nasalMorae, devoicedMorae)
        )
    }

    /**
     * Creates a TagSpan, which the host draws as a rounded box behind the text.
     *
     * Two tag spans where one's [endIndex] equals the other's [startIndex] are drawn as one
     * joined box. Tag spans must not overlap.
     *
     * @param startIndex The starting character index (inclusive), 0-based
     * @param endIndex The ending character index (exclusive), 0-based
     * @param color The ARGB fill of a filled tag, or border of an outlined one (0 for the host's default)
     * @param outlined True for a border with no fill, false for a filled box
     */
    fun addTagSpan(startIndex: Int, endIndex: Int, color: Int, outlined: Boolean) {
        tagSpans.add(TagSpan(startIndex, endIndex, color, outlined))
    }

    /**
     * Builds the final StyledText with validation.
     *
     * This method constructs the final StyledText object containing the
     * accumulated text and all span annotations. It validates that all
     * span indices are within the text length bounds and that each pitch
     * accent span is well formed.
     *
     * Validation Rules:
     * - All span startIndex >= 0
     * - All span endIndex <= text.length
     * - All span startIndex <= endIndex (pitch accent and tag spans need startIndex < endIndex)
     * - Tag spans do not overlap (touching spans where one's endIndex equals the next's startIndex are allowed)
     * - Pitch accent spans have at least one mora, every mora length is positive, and the
     *   mora lengths add up to the span length
     * - Pitch accent patterns contain only H and L, and have a length of the mora count plus one
     * - Pitch accent nasal and devoiced mora indices are within the mora count
     *
     * @return StyledText containing the accumulated text and spans
     * @throws IllegalStateException if any span has invalid indices or, for a pitch accent
     *   span, invalid mora data
     */
    fun build(): StyledText {
        val text = textBuilder.toString()
        val textLength = text.length

        // Validate all spans
        val errors = mutableListOf<String>()

        // Validate BlockSpans
        blockSpans.forEachIndexed { index, span ->
            if (span.startIndex < 0) {
                errors.add("BlockSpan[$index] has negative startIndex: ${span.startIndex}")
            }
            if (span.endIndex > textLength) {
                errors.add("BlockSpan[$index] endIndex ${span.endIndex} exceeds text length $textLength")
            }
            if (span.startIndex > span.endIndex) {
                errors.add("BlockSpan[$index] has startIndex ${span.startIndex} > endIndex ${span.endIndex}")
            }
        }

        // Validate StyledSpans
        styledSpans.forEachIndexed { index, span ->
            if (span.startIndex < 0) {
                errors.add("StyledSpan[$index] has negative startIndex: ${span.startIndex}")
            }
            if (span.endIndex > textLength) {
                errors.add("StyledSpan[$index] endIndex ${span.endIndex} exceeds text length $textLength")
            }
            if (span.startIndex > span.endIndex) {
                errors.add("StyledSpan[$index] has startIndex ${span.startIndex} > endIndex ${span.endIndex}")
            }
        }

        // Validate RubySpans
        rubySpans.forEachIndexed { index, span ->
            if (span.startIndex < 0) {
                errors.add("RubySpan[$index] has negative startIndex: ${span.startIndex}")
            }
            if (span.endIndex > textLength) {
                errors.add("RubySpan[$index] endIndex ${span.endIndex} exceeds text length $textLength")
            }
            if (span.startIndex > span.endIndex) {
                errors.add("RubySpan[$index] has startIndex ${span.startIndex} > endIndex ${span.endIndex}")
            }
        }

        // Validate PitchAccentSpans. The host drops any pitch accent span that fails these checks,
        // so a span that fails them here is a bug in the plugin.
        pitchAccentSpans.forEachIndexed { index, span ->
            val name = "PitchAccentSpan[$index]"
            val moraLengths = span.moraLengths
            if (span.startIndex < 0) {
                errors.add("$name has negative startIndex: ${span.startIndex}")
            }
            if (span.endIndex > textLength) {
                errors.add("$name endIndex ${span.endIndex} exceeds text length $textLength")
            }
            if (span.startIndex >= span.endIndex) {
                errors.add("$name has startIndex ${span.startIndex} >= endIndex ${span.endIndex}")
            }
            if (moraLengths.isEmpty()) {
                errors.add("$name has no mora lengths")
            }
            if (moraLengths.any { it <= 0 }) {
                errors.add("$name has a non-positive mora length")
            }
            // Summed as a Long so that huge values cannot wrap around to the expected total.
            if (moraLengths.sumOf { it.toLong() } != span.endIndex.toLong() - span.startIndex.toLong()) {
                errors.add("$name mora lengths do not add up to its range")
            }
            if (span.pitchPattern.length != moraLengths.size + 1) {
                errors.add("$name pitchPattern length ${span.pitchPattern.length} is not the mora count plus one")
            }
            if (span.pitchPattern.any { it != 'H' && it != 'L' }) {
                errors.add("$name pitchPattern has a character other than H and L")
            }
            if (span.nasalMorae?.any { it < 0 || it >= moraLengths.size } == true) {
                errors.add("$name has a nasal mora index out of range")
            }
            if (span.devoicedMorae?.any { it < 0 || it >= moraLengths.size } == true) {
                errors.add("$name has a devoiced mora index out of range")
            }
        }

        // Validate TagSpans. The host drops any tag span that fails these checks.
        tagSpans.forEachIndexed { index, span ->
            if (span.startIndex < 0) {
                errors.add("TagSpan[$index] has negative startIndex: ${span.startIndex}")
            }
            if (span.endIndex > textLength) {
                errors.add("TagSpan[$index] endIndex ${span.endIndex} exceeds text length $textLength")
            }
            if (span.startIndex >= span.endIndex) {
                errors.add("TagSpan[$index] has startIndex ${span.startIndex} >= endIndex ${span.endIndex}")
            }
        }
        val sortedTagSpans = tagSpans.sortedBy { it.startIndex }
        for (i in 1 until sortedTagSpans.size) {
            val prev = sortedTagSpans[i - 1]
            val curr = sortedTagSpans[i]
            if (prev.endIndex > curr.startIndex) {
                errors.add(
                    "TagSpan [${prev.startIndex}, ${prev.endIndex}) overlaps TagSpan [${curr.startIndex}, ${curr.endIndex})"
                )
            }
        }

        // If there are validation errors, throw exception with diagnostic information
        if (errors.isNotEmpty()) {
            val errorMessage = buildString {
                appendLine("Invalid span indices detected:")
                appendLine("Text length: $textLength")
                appendLine("Errors:")
                errors.forEach { error ->
                    appendLine("  - $error")
                }
                appendLine("Total spans: ${blockSpans.size} block, ${styledSpans.size} styled, ${rubySpans.size} ruby, ${pitchAccentSpans.size} pitch accent, ${tagSpans.size} tag")
            }
            throw IllegalStateException(errorMessage)
        }

        // Convert lists to arrays (null for empty arrays as per SDK requirements)
        // Sort spans by startIndex so they appear in document order.
        val sortedBlockSpans = blockSpans.sortedBy { it.startIndex }
        val sortedStyledSpans = styledSpans.sortedBy { it.startIndex }
        val sortedRubySpans = rubySpans.sortedBy { it.startIndex }
        val sortedPitchAccentSpans = pitchAccentSpans.sortedBy { it.startIndex }

        val blockSpanArray = if (sortedBlockSpans.isEmpty()) null else sortedBlockSpans.toTypedArray()
        val styledSpanArray = if (sortedStyledSpans.isEmpty()) null else sortedStyledSpans.toTypedArray()
        val rubySpanArray = if (sortedRubySpans.isEmpty()) null else sortedRubySpans.toTypedArray()

        val pitchAccentSpanArray =
            if (sortedPitchAccentSpans.isEmpty()) null else sortedPitchAccentSpans.toTypedArray()
        val tagSpanArray = if (sortedTagSpans.isEmpty()) null else sortedTagSpans.toTypedArray()

        return StyledText(
            text = text,
            blockSpans = blockSpanArray,
            styledSpans = styledSpanArray,
            rubySpans = rubySpanArray,
            pitchAccentSpans = pitchAccentSpanArray,
            tagSpans = tagSpanArray
        )
    }
}

/**
 * Returns a copy of this span moved by [offset] characters. Only the two indices change, because
 * [PitchAccentSpan.moraLengths] is relative to the span.
 */
fun PitchAccentSpan.shiftedBy(offset: Int): PitchAccentSpan =
    PitchAccentSpan(startIndex + offset, endIndex + offset, moraLengths, pitchPattern, nasalMorae, devoicedMorae)

/** Returns a copy of this span moved by [offset] characters, with the same color and style. */
fun TagSpan.shiftedBy(offset: Int): TagSpan = TagSpan(startIndex + offset, endIndex + offset, color, outlined)
