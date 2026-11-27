package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.renderer

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.TagNames
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.TermTag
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
 * Reference: yomitan/ext/css/display.css (tag colors, in :root and :root[data-theme=dark])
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
     * Colors are display.css's `--tag-*-background-color` variables, from `:root` for the light
     * theme and from `:root[data-theme=dark]` for the dark theme. All values include a full 0xFF
     * alpha byte so they are opaque.
     *
     * @param category  The tag category string (e.g. "partOfSpeech", "frequency")
     * @param darkTheme True for the dark theme's color (see [SpanGenerator.darkTheme])
     * @return ARGB color integer
     */
    // @formatter:off
    fun getCategoryColor(category: String, darkTheme: Boolean): Int = when (category) {
        "partOfSpeech"             -> if (darkTheme) 0xFF565656.toInt() else 0xFF565656.toInt()
        "archaism"                 -> if (darkTheme) 0xFFB04340.toInt() else 0xFFD9534F.toInt()
        "popular"                  -> if (darkTheme) 0xFF025CAA.toInt() else 0xFF0275D8.toInt()
        "frequency"                -> if (darkTheme) 0xFF489148.toInt() else 0xFF5CB85C.toInt()
        "name"                     -> if (darkTheme) 0xFF992A67.toInt() else 0xFFB6327A.toInt()
        "expression"               -> if (darkTheme) 0xFFB07F39.toInt() else 0xFFF0AD4E.toInt()
        "dictionary"               -> if (darkTheme) 0xFF9057AD.toInt() else 0xFFAA66CC.toInt()
        "search"                   -> if (darkTheme) 0xFF69696E.toInt() else 0xFF8A8A91.toInt()
        "frequent"                 -> if (darkTheme) 0xFF4490A7.toInt() else 0xFF5BC0DE.toInt()
        "pronunciation-dictionary" -> if (darkTheme) 0xFF6640BE.toInt() else 0xFF6640BE.toInt()
        else                       -> if (darkTheme) 0xFF69696E.toInt() else 0xFF8A8A91.toInt()
    }
    // @formatter:on

    /**
     * The tag text color, which is display.css's `--tag-text-color` (#ffffff, or #f1f1f1 in the
     * dark theme).
     */
    private fun tagTextColor(darkTheme: Boolean): Int =
        if (darkTheme) 0xFFF1F1F1.toInt() else 0xFFFFFFFF.toInt()

    /**
     * Append a badge to [spanGenerator] and register the corresponding [InlineStyle] span.
     *
     * The badge always uses the theme's tag text color, bold, at [TAG_FONT_SIZE]. With native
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
                foregroundColor = tagTextColor(spanGenerator.darkTheme),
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
            val color = getCategoryColor(meta?.category ?: "", spanGenerator.darkTheme)
            val hover = meta?.notes?.takeIf { it.isNotBlank() }
            appendTagBadge(tagName, color, hover, spanGenerator)
        }
    }

    /**
     * Render [tags] as badges in their own order, separated by single spaces, each colored by its
     * category and with its notes as hover text. As with [appendTagBadges], nothing follows the
     * last badge.
     */
    fun appendTermTagBadges(tags: List<TermTag>, spanGenerator: SpanGenerator) {
        for ((index, tag) in tags.withIndex()) {
            if (index > 0) {
                spanGenerator.appendText(" ")
            }
            val color = getCategoryColor(tag.category, spanGenerator.darkTheme)
            appendTagBadge(tag.name, color, tag.notes.takeIf { it.isNotBlank() }, spanGenerator)
        }
    }

    /**
     * Append a frequency dictionary-name badge. It is a normal tag badge in the "frequency"
     * category (solid green background and the theme's tag text color), matching every other
     * badge's convention. Yomitan's CSS uses a distinct green for frequency tags
     * (`--tag-frequency-background-color`), never the dictionary-badge purple.
     *
     * @param dictionaryName The frequency dictionary name to display
     * @param spanGenerator  The accumulator to write into
     */
    fun appendFrequencyBadge(dictionaryName: String, spanGenerator: SpanGenerator) {
        appendTagBadge(dictionaryName, getCategoryColor("frequency", spanGenerator.darkTheme), null, spanGenerator)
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

        val frequencyColor = getCategoryColor("frequency", spanGenerator.darkTheme)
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
