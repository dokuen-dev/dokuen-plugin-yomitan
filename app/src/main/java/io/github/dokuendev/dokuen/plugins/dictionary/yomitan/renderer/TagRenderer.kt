package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.renderer

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.TagNames
import io.github.dokuendev.dokuenreader.dictionary.InlineStyle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Shared helpers for rendering tag badges in both term and kanji entries.
 *
 * Both TermEntryRenderer and KanjiEntryRenderer need to:
 * - Map tag categories to ARGB background colors
 * - Render a badge in a SpanGenerator
 * - Build hover text for a DictionaryEntity tooltip
 *
 * When the host draws tags ([SpanGenerator.nativeTags]), a badge is its text with a TagSpan, which
 * the host draws as a rounded box. Otherwise it is the text padded with spaces (" text ") and
 * highlighted with a textBackgroundColor.
 *
 * This object centralizes those three pieces so neither renderer duplicates them.
 *
 * Reference: yomitan/ext/css/display.css (tag category colors, lines 142-152)
 * Reference: yomitan/ext/js/display/display-generator.js::_createTag
 */
object TagRenderer {

    /**
     * The size of a tag's text relative to the entry's text. It is the original's
     * `--tag-font-size`, which is 11px at its default 14px font size (display.css's
     * `--tag-font-size-no-units` over `--font-size-no-units`).
     */
    const val TAG_FONT_SIZE = 11f / 14f

    /**
     * Map a Yomitan tag category name to its ARGB background color.
     *
     * Colors are taken from the default light theme in display.css.
     * All values include a full 0xFF alpha byte so they are opaque.
     *
     * @param category The tag category string (e.g. "partOfSpeech", "frequency")
     * @return ARGB color integer for use as textBackgroundColor
     */
    // @formatter:off
    fun getCategoryColor(category: String): Int = when (category) {
        "partOfSpeech"             -> 0xFF565656.toInt() // Gray
        "archaism"                 -> 0xFFD9534F.toInt() // Brown/red
        "popular"                  -> 0xFF0275D8.toInt() // Blue
        "frequency"                -> 0xFF5CB85C.toInt() // Green
        "name"                     -> 0xFFB6327A.toInt() // Magenta
        "expression"               -> 0xFFF0AD4E.toInt() // Orange
        "dictionary"               -> 0xFFAA66CC.toInt() // Purple
        "search"                   -> 0xFF8A8A91.toInt() // Gray
        "frequent"                 -> 0xFF5BC0DE.toInt() // Cyan
        "pronunciation-dictionary" -> 0xFF6640BE.toInt() // Purple
        else                       -> 0xFF8A8A91.toInt() // Default gray
    }
    // @formatter:on

    /**
     * Append a badge to [spanGenerator] and register the corresponding [InlineStyle] span.
     *
     * The badge always uses white text (0xFFFFFFFF), bold, at [TAG_FONT_SIZE]. With native
     * tags, the text is appended as it is, with a filled tag span in [backgroundColor].
     * Otherwise it is padded with spaces (" text "), with [backgroundColor] as its
     * [InlineStyle.textBackgroundColor].
     *
     * @param text            The label to display inside the badge (unpadded)
     * @param backgroundColor ARGB background color, typically from [getCategoryColor]
     * @param hoverText       Optional tooltip text; null produces no tooltip
     * @param spanGenerator   The accumulator to write into
     */
    fun appendTagBadge(
        text: String,
        backgroundColor: Int,
        hoverText: String?,
        spanGenerator: SpanGenerator
    ) {
        val native = spanGenerator.nativeTags
        val start = spanGenerator.getCurrentIndex()
        spanGenerator.appendText(if (native) text else " $text ")
        val end = spanGenerator.getCurrentIndex()

        spanGenerator.addStyledSpan(
            start, end,
            InlineStyle(
                bold = true,
                italic = false,
                fontSize = TAG_FONT_SIZE,
                foregroundColor = 0xFFFFFFFF.toInt(),
                textBackgroundColor = if (native) 0 else backgroundColor,
                hoverText = hoverText,
                linkUrl = null
            )
        )
        if (native && start < end) {
            spanGenerator.addTagSpan(start, end, backgroundColor, outlined = false)
        }
    }

    /**
     * Build the multi-line hover text for a dictionary badge tooltip.
     *
     * Returns null when [dictionaryEntity] is null (no badge tooltip needed).
     *
     * Lines included:
     * - Title
     * - Revision ("rev.X")
     * - Author (if non-blank)
     * - Description (if non-blank)
     * - URL (if non-blank)
     * - Term count from the counts JSON (if present and > 0)
     *
     * @param dictionaryEntity The dictionary metadata, or null
     * @return Newline-joined tooltip string, or null
     */
    fun buildDictionaryHoverText(dictionaryEntity: DictionaryEntity?): String? {
        dictionaryEntity ?: return null

        val lines = mutableListOf<String>()
        lines.add(dictionaryEntity.title)
        lines.add("rev.${dictionaryEntity.revision}")
        if (!dictionaryEntity.author.isNullOrBlank()) {
            lines.add("Author: ${dictionaryEntity.author}")
        }
        if (!dictionaryEntity.description.isNullOrBlank()) {
            lines.add("Description: ${dictionaryEntity.description}")
        }
        if (!dictionaryEntity.url.isNullOrBlank()) {
            lines.add("URL: ${dictionaryEntity.url}")
        }
        val countsJson = dictionaryEntity.counts
        if (!countsJson.isNullOrBlank()) {
            try {
                val json = Json.parseToJsonElement(countsJson).jsonObject
                val termsTotal = json["terms"]?.jsonObject?.get("total")?.jsonPrimitive?.intOrNull
                if (termsTotal != null && termsTotal > 0) {
                    lines.add("Term Count: $termsTotal")
                }
            } catch (_: Exception) {
                // counts field is optional; ignore parse failures
            }
        }
        return lines.joinToString("\n")
    }

    /**
     * Render a list of [TagMetaEntity]-backed tag badges, separated by single spaces.
     *
     * For each tag name, looks up the corresponding [TagMetaEntity] in [tagMetaMap]
     * to obtain its category and hover text, then delegates to [appendTagBadge].
     * Nothing follows the last badge, so a caller that appends another badge on the same row
     * adds the separating space itself.
     *
     * @param tagNames   Ordered list of tag name strings to render
     * @param tagMetaMap Map from tag name to [TagMetaEntity] for quick lookup
     * @param spanGenerator The accumulator to write into
     */
    fun appendTagBadges(
        tagNames: List<String>,
        tagMetaMap: Map<String, TagMetaEntity>,
        spanGenerator: SpanGenerator
    ) {
        for ((index, tagName) in tagNames.withIndex()) {
            if (index > 0) {
                spanGenerator.appendText(" ")
            }
            val meta = tagMetaMap[TagNames.base(tagName)]
            val color = getCategoryColor(meta?.category ?: "")
            val hover = meta?.notes?.takeIf { it.isNotBlank() }
            appendTagBadge(tagName, color, hover, spanGenerator)
        }
    }

    /**
     * Append a frequency dictionary-name badge - a normal tag badge in the "frequency"
     * category (solid green background, white text), matching every other badge's
     * convention. Yomitan's CSS uses a distinct green for frequency tags
     * (`--tag-frequency-background-color`), never the dictionary-badge purple.
     *
     * @param dictionaryName The frequency dictionary name to display
     * @param spanGenerator  The accumulator to write into
     */
    fun appendFrequencyBadge(dictionaryName: String, spanGenerator: SpanGenerator) {
        appendTagBadge(dictionaryName, getCategoryColor("frequency"), null, spanGenerator)
    }

    /**
     * Append a frequency value badge paired with a preceding [appendFrequencyBadge] label.
     *
     * Yomitan renders this as an outlined box (transparent background, colored border,
     * normal text color) directly attached to the solid label box. With native tags, the
     * values are appended right after the label, with no padding, as an outlined tag span in
     * the frequency color, so the host joins it to the label's box. Otherwise, the host cannot
     * draw outlined or attached boxes, so this approximates it with " values " in a faint tint
     * of the frequency color (20% opacity). In both modes, the text has the default theme text
     * color and normal weight, at [TAG_FONT_SIZE] like its label. The original draws the value
     * at the entry's text size (see "Deliberate differences" in docs/tags.md).
     *
     * @param values        The frequency value(s) to display (already comma-joined if multiple)
     * @param spanGenerator The accumulator to write into
     */
    fun appendFrequencyValueBadge(values: String, spanGenerator: SpanGenerator) {
        val native = spanGenerator.nativeTags
        val start = spanGenerator.getCurrentIndex()
        spanGenerator.appendText(if (native) values else " $values ")
        val end = spanGenerator.getCurrentIndex()

        val frequencyColor = getCategoryColor("frequency")
        val faintBackground = (0x32 shl 24) or (frequencyColor and 0x00FFFFFF) // ~20% opacity

        spanGenerator.addStyledSpan(
            start, end,
            InlineStyle(
                bold = false,
                italic = false,
                fontSize = TAG_FONT_SIZE,
                foregroundColor = 0, // default theme text color
                textBackgroundColor = if (native) 0 else faintBackground,
                hoverText = null,
                linkUrl = null
            )
        )
        if (native && start < end) {
            spanGenerator.addTagSpan(start, end, frequencyColor, outlined = true)
        }
    }
}
