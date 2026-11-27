package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.renderer

import android.util.Log
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermMetaEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.DictionaryPronunciations
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.TermTag
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.TermTags
import io.github.dokuendev.dokuenreader.dictionary.DictionaryEntry
import io.github.dokuendev.dokuenreader.dictionary.StyledText

/**
 * Fixed template renderer for term dictionary entries.
 *
 * This is a direct port of display-generator.js::createTermEntry and relevant templates
 * from the Yomitan browser extension. It renders term entries following the fixed template
 * structure:
 *
 * 1. Headwords section
 *    - Expression and reading pairs with furigana (RubySpan)
 *    - The headword's tag list: the term tags, on a row of their own
 * 2. Frequencies section
 * 3. Pronunciations section
 * 4. Definitions section, where each definition has
 *    - its tag list: the definition tags, then the dictionary name badge
 *    - its glossary items, parsed as structured content with dictionary-specific CSS
 *
 * TermEntryRenderer is responsible for:
 * - Rendering headwords with furigana (RubySpan)
 * - Rendering tags with category-based styling (partOfSpeech, frequency, popular, archaism, etc.)
 * - Rendering frequencies with dictionary labels
 * - Rendering definitions using StructuredContentRenderer
 * - Applying Yomitan's internal term entry styling
 *
 * This is not a generic renderer - it implements the specific template logic from
 * display-generator.js and templates-display.html for term entries.
 *
 * Reference: yomitan/ext/js/display/display-generator.js::createTermEntry
 * Reference: yomitan/ext/data/templates/default/templates-display.html
 */
class TermEntryRenderer(
    private val structuredContentRenderer: StructuredContentRenderer,
    private val spanGenerator: SpanGenerator
) {
    companion object {
        private const val TAG = "TermEntryRenderer"
    }

    /**
     * Render a term dictionary entry.
     *
     * This method creates a DictionaryEntry following the fixed template structure
     * from display-generator.js::createTermEntry. The output includes:
     * - Headword with furigana pronunciation
     * - Tags with category-based styling
     * - Frequencies with dictionary labels
     * - Definitions parsed as structured content
     *
     * The rendering process:
     * 1. Extract expression and reading from TermEntity
     * 2. Render headwords with furigana (RubySpan annotations)
     * 3. Render tags with category-based colors from Yomitan internal CSS
     * 4. Render frequencies with dictionary source labels
     * 5. Parse and render glossary array as structured content
     * 6. Build final DictionaryEntry with StyledText body
     *
     * Reference: yomitan/ext/js/display/display-generator.js::createTermEntry
     *
     * @param termEntity The term entry from the database
     * @param tagMetaList List of tag metadata for styling
     * @param termMetaList List of term metadata including frequency information
     * @return DictionaryEntry with headword, pronunciation, and styled body
     */
    fun render(
        termEntity: TermEntity,
        tagMetaList: List<TagMetaEntity>,
        termMetaList: List<TermMetaEntity> = emptyList(),
        dictionaryEntity: DictionaryEntity? = null,
        pronunciations: List<DictionaryPronunciations> = emptyList()
    ): DictionaryEntry {
        return render(listOf(termEntity), tagMetaList, termMetaList, dictionaryEntity, pronunciations)
    }

    /**
     * @param inflectionRuleChains the lines of the entry's inflection rule chains, or null when
     *   the entry was not reached by undoing an inflection. They follow the term tags, as the
     *   original's `inflection-rule-chains` list follows the headword's tag list.
     * @param termTags the headword's tag list, or null for the term tags of [termEntities]
     *   themselves (see [TermTags.forTerms]). An entry merged from several blocks shows the tags
     *   of all its blocks once, so the service passes them for its first block and an empty list
     *   for the others.
     */
    fun render(
        termEntities: List<TermEntity>,
        tagMetaList: List<TagMetaEntity>,
        termMetaList: List<TermMetaEntity> = emptyList(),
        dictionaryEntity: DictionaryEntity? = null,
        pronunciations: List<DictionaryPronunciations> = emptyList(),
        inflectionRuleChains: StyledText? = null,
        termTags: List<TermTag>? = null
    ): DictionaryEntry {
        if (termEntities.isEmpty()) {
            return DictionaryEntry("", null, null, StyledText("", null, null, null))
        }
        val tagIndex = tagMetaList.associateBy { it.dictionary to it.name }
        val headwordTags = termTags ?: TermTags.forTerms(termEntities, tagIndex)
        if (termEntities.size == 1) {
            return renderSingle(
                termEntities.first(), tagIndex, headwordTags, termMetaList, dictionaryEntity, pronunciations,
                inflectionRuleChains
            )
        }
        return renderGrouped(
            termEntities, tagIndex, headwordTags, termMetaList, dictionaryEntity, pronunciations, inflectionRuleChains
        )
    }

    private fun renderSingle(
        termEntity: TermEntity,
        tagIndex: Map<Pair<String, String>, TagMetaEntity>,
        termTags: List<TermTag>,
        termMetaList: List<TermMetaEntity>,
        dictionaryEntity: DictionaryEntity?,
        pronunciations: List<DictionaryPronunciations>,
        inflectionRuleChains: StyledText?
    ): DictionaryEntry {
        // Basic setup - extract headword and reading
        // This establishes the structure for the fixed template rendering

        val headword = termEntity.expression
        val reading = termEntity.reading

        // Render headwords with furigana
        // Extract expression and reading from TermEntity
        // Create ruby annotations mapping base characters to readings
        // Apply furigana as RubySpan objects in DictionaryEntry.pronunciation field
        //
        // Reference: yomitan/ext/js/display/display-generator.js::_createTermHeadword
        // Reference: yomitan/ext/js/display/display-generator.js::_appendFurigana
        // Reference: yomitan/ext/js/language/ja/japanese.js::distributeFurigana
        //
        // The original implementation uses distributeFurigana to intelligently segment
        // the expression into kanji and kana groups, then maps the reading to each group.
        // Each segment with a reading becomes a ruby element in the DOM.
        //
        // For our flat text model with RubySpan annotations:
        // - Distribute furigana across the headword using JapaneseUtil.distributeFurigana
        // - For each segment with a reading, create a RubySpan
        // - RubySpan startIndex/endIndex map to character positions in the headword
        val pronunciation = if (reading != headword) {
            // Use distributeFurigana to intelligently map reading to characters
            val segments = JapaneseUtil.distributeFurigana(headword, reading)

            // Build RubySpan array from segments
            val rubySpans = mutableListOf<io.github.dokuendev.dokuenreader.dictionary.RubySpan>()
            var currentIndex = 0

            for (segment in segments) {
                val segmentLength = segment.text.length
                val segmentEnd = currentIndex + segmentLength

                // Only create RubySpan if this segment has a reading
                if (segment.reading != null) {
                    rubySpans.add(
                        io.github.dokuendev.dokuenreader.dictionary.RubySpan(
                            startIndex = currentIndex,
                            endIndex = segmentEnd,
                            rubyText = segment.reading
                        )
                    )
                }

                currentIndex = segmentEnd
            }

            rubySpans.toTypedArray()
        } else {
            emptyArray()
        }

        // Initialize SpanGenerator for body content
        // This will accumulate text and spans following the template structure:
        // 1. The headword's tag list (term tags)
        // 2. Frequencies section
        // 3. Pronunciations section
        // 4. Definitions section, starting with the definition tags and the dictionary name

        // Tag rendering approach:
        // 1. Extract space-separated tag names from termTags and definitionTags
        // 2. Look up each tag in its dictionary's tag bank to find its category and order, then
        //    merge and sort each list as the translator's _groupTags does (TermTags.sortAndMerge)
        // 3. Use the category's background color for the current theme (TagRenderer.getCategoryColor)
        // 4. Use display.css's tag text color for the current theme (#ffffff, or #f1f1f1 in the dark
        //    theme)
        // 5. Use the smaller tag font size (TagRenderer.TAG_FONT_SIZE)
        // 6. Draw each badge with TagRenderer, as a TagSpan when the host draws tags and as padded,
        //    highlighted text otherwise
        //
        // Reference: yomitan/ext/js/language/translator.js::_groupTags
        // Reference: yomitan/ext/js/display/display-generator.js::_createTag
        // Reference: yomitan/ext/css/display.css (tag colors, in :root and :root[data-theme=dark])

        // Definition-level tags like "n" and "v1"
        val definitionTags = TermTags.expand(TermTags.split(termEntity.definitionTags), termEntity.dictionary, tagIndex)
        val dictHoverText = TagRenderer.buildDictionaryHoverText(dictionaryEntity)

        // The term tags are the headword's tag list, which comes before the frequencies.
        appendTermTagRow(termTags)
        inflectionRuleChains?.let { appendStyledText(it) }

        // Render frequencies with dictionary source labels
        // Extract frequency information from TermMetaEntity list
        // Group frequencies by dictionary
        // Apply badge styling for dictionary names
        // Reference frequency rendering in original templates
        //
        // Reference: yomitan/ext/js/display/display-generator.js::_createFrequencyGroup
        // Reference: yomitan/ext/js/display/display-generator.js::_createTermFrequency
        //
        // The original implementation:
        // 1. Groups frequencies by dictionary
        // 2. For each dictionary, creates a badge with the dictionary name
        // 3. Lists frequency values with optional reading disambiguation
        // 4. Displays frequency as either a numeric value or a displayValue string
        //
        // For our flat text model:
        // - Render dictionary name as a styled badge (similar to tags)
        // - For each frequency: render the value or displayValue
        // - If frequency has a reading, include it for disambiguation
        // - Use bracket notation for disambiguation: expression[reading]: frequency

        // Filter termMeta to only frequency entries
        val frequencyEntries = termMetaList.filter { it.mode == "freq" }
        appendFrequencySection(frequencyEntries, termEntity.expression, termEntity.reading)
        PronunciationRenderer(spanGenerator).append(pronunciations, termEntity.reading)

        // The definition starts with its tags and the dictionary name.
        appendDefinitionTagRow(definitionTags, termEntity.dictionary, dictHoverText)

        // Render definitions using StructuredContentRenderer
        // Parse glossary JSON array from TermEntity
        // For each glossary item, determine type (text string, object with type "text", type "image", type "structured-content")
        // Delegate structured content rendering to StructuredContentRenderer
        // Apply dictionary-specific CSS from styles.css
        // Separate definition entries with paragraph boundaries
        //
        // Reference: yomitan/ext/js/display/display-generator.js::_appendMultiple
        // Reference: yomitan/ext/js/display/display-generator.js::_createTermDefinitionItem
        //
        // The glossary field is a JSON array that can contain:
        // 1. Plain strings: "Sunday"
        // 2. Objects with type "text": {"type": "text", "text": "Sunday"}
        // 3. Objects with type "image": {"type": "image", "path": "image.jpg", ...}
        // 4. Objects with type "structured-content": {"type": "structured-content", "content": {...}}
        //
        // For structured-content objects, the content field contains the full structured content tree
        // that should be delegated to StructuredContentRenderer for processing.

        // Parse glossary JSON array
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val glossaryArray = try {
            withoutFormOfItems(json.parseToJsonElement(termEntity.glossary) as? kotlinx.serialization.json.JsonArray)
        } catch (e: Exception) {
            // If JSON parsing fails, log error and skip definitions
            Log.e(TAG, "Error parsing glossary JSON: ${e.message}", e)
            null
        }

        // Render each glossary item
        if (glossaryArray != null) {
            val flatStrings = isFlatStringArray(glossaryArray)
            for ((index, glossaryItem) in glossaryArray.withIndex()) {
                // Add separator between definitions (not before the first one if there's already content).
                // For flat string arrays the newline is emitted inside the item (as part of the BlockSpan),
                // so no inter-item newline is needed here.
                if (index > 0 && !flatStrings) {
                    spanGenerator.newline()
                }

                when (glossaryItem) {
                    // Case 1: Plain string
                    is kotlinx.serialization.json.JsonPrimitive -> {
                        if (glossaryItem.isString) {
                            if (flatStrings) {
                                // Render as a bullet list item (blockType=1, no listMarker)
                                val itemStart = spanGenerator.getCurrentIndex()
                                spanGenerator.appendText(glossaryItem.content)
                                spanGenerator.newline()
                                val itemEnd = spanGenerator.getCurrentIndex()
                                spanGenerator.addBlockSpan(
                                    startIndex = itemStart,
                                    endIndex = itemEnd,
                                    blockType = 1,
                                    backgroundColor = 0,
                                    listMarker = null,
                                    indentLevel = 0
                                )
                            } else {
                                spanGenerator.appendText(glossaryItem.content)
                            }
                        }
                    }

                    // Case 2: Object with type field
                    is kotlinx.serialization.json.JsonObject -> {
                        val typeField = glossaryItem["type"]?.let {
                            if (it is kotlinx.serialization.json.JsonPrimitive) it.content else null
                        }

                        when (typeField) {
                            "text" -> {
                                // Extract text field and append
                                val textField = glossaryItem["text"]?.let {
                                    if (it is kotlinx.serialization.json.JsonPrimitive) it.content else null
                                }
                                if (textField != null) {
                                    spanGenerator.appendText(textField)
                                }
                            }

                            "image" -> {
                                // Extract image path and create text placeholder
                                val pathField = glossaryItem["path"]?.let {
                                    if (it is kotlinx.serialization.json.JsonPrimitive) it.content else null
                                }
                                if (pathField != null) {
                                    // Render as text placeholder since SDK doesn't support inline images
                                    spanGenerator.appendText("[Image: $pathField]")
                                }
                            }

                            "structured-content" -> {
                                // Delegate to StructuredContentRenderer for processing
                                val contentField = glossaryItem["content"]
                                if (contentField != null) {
                                    // Render structured content using the renderer
                                    // The dictionary name is needed for media loading (though we're using text placeholders)
                                    structuredContentRenderer.render(
                                        content = contentField,
                                        dictionary = termEntity.dictionary,
                                        language = null // Auto-detect language from content
                                    )
                                }
                            }

                            else -> {
                                // Unknown type - log warning and skip
                                Log.w(TAG, "Unknown glossary type: $typeField")
                            }
                        }
                    }

                    // Other JSON types (JsonNull) - skip
                    else -> {
                        // Ignore unsupported types
                    }
                }
            }

            // Add final newline after all definitions
            if (!spanGenerator.endsWithNewline()) {
                spanGenerator.newline()
            }
        }

        val body = spanGenerator.build()

        return DictionaryEntry(
            headword = headword,
            pronunciation = pronunciation,
            headwordSpans = buildKanjiHeadwordSpans(headword),
            body = body
        )
    }

    private fun renderGrouped(
        termEntities: List<TermEntity>,
        tagIndex: Map<Pair<String, String>, TagMetaEntity>,
        termTags: List<TermTag>,
        termMetaList: List<TermMetaEntity>,
        dictionaryEntity: DictionaryEntity?,
        pronunciations: List<DictionaryPronunciations>,
        inflectionRuleChains: StyledText?
    ): DictionaryEntry {
        val primaryTerm = termEntities.first()
        val headword = primaryTerm.expression
        val reading = primaryTerm.reading

        // Furigana RubySpan distribution
        val pronunciation = if (reading != headword) {
            val segments = JapaneseUtil.distributeFurigana(headword, reading)
            val rubySpans = mutableListOf<io.github.dokuendev.dokuenreader.dictionary.RubySpan>()
            var currentIndex = 0
            for (segment in segments) {
                val segmentLength = segment.text.length
                val segmentEnd = currentIndex + segmentLength
                if (segment.reading != null) {
                    rubySpans.add(
                        io.github.dokuendev.dokuenreader.dictionary.RubySpan(
                            startIndex = currentIndex,
                            endIndex = segmentEnd,
                            rubyText = segment.reading
                        )
                    )
                }
                currentIndex = segmentEnd
            }
            rubySpans.toTypedArray()
        } else {
            emptyArray()
        }

        val dictHoverText = TagRenderer.buildDictionaryHoverText(dictionaryEntity)

        // The term tags are the headword's tag list, which comes before the frequencies.
        appendTermTagRow(termTags)
        inflectionRuleChains?.let { appendStyledText(it) }

        // Frequencies section
        val frequencyEntries = termMetaList.filter { it.mode == "freq" }
        appendFrequencySection(frequencyEntries, primaryTerm.expression, primaryTerm.reading)
        PronunciationRenderer(spanGenerator).append(pronunciations, primaryTerm.reading)

        // Definitions loop for each term entity in the group
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        for ((idx, termEntity) in termEntities.withIndex()) {
            if (idx > 0) {
                // Separator between group definitions
                if (!spanGenerator.endsWithNewline()) {
                    spanGenerator.newline()
                }
            }

            // Each definition starts with its tags and the dictionary name. The original shows
            // the dictionary name on every definition, even when it repeats the previous one's.
            val definitionTags =
                TermTags.expand(TermTags.split(termEntity.definitionTags), termEntity.dictionary, tagIndex)
            appendDefinitionTagRow(definitionTags, termEntity.dictionary, dictHoverText)

            // Render glossary of this term entity
            val glossaryArray = try {
                withoutFormOfItems(json.parseToJsonElement(termEntity.glossary) as? kotlinx.serialization.json.JsonArray)
            } catch (_: Exception) {
                null
            }

            if (glossaryArray != null) {
                val flatStrings = isFlatStringArray(glossaryArray)
                for ((gIdx, glossaryItem) in glossaryArray.withIndex()) {
                    // For flat string arrays the newline is emitted inside the item (as part of the
                    // BlockSpan), so no inter-item newline is needed here.
                    if (gIdx > 0 && !flatStrings) {
                        spanGenerator.newline()
                    }
                    when (glossaryItem) {
                        is kotlinx.serialization.json.JsonPrimitive -> {
                            if (glossaryItem.isString) {
                                if (flatStrings) {
                                    // Render as a bullet list item (blockType=1, no listMarker)
                                    val itemStart = spanGenerator.getCurrentIndex()
                                    spanGenerator.appendText(glossaryItem.content)
                                    spanGenerator.newline()
                                    val itemEnd = spanGenerator.getCurrentIndex()
                                    spanGenerator.addBlockSpan(
                                        startIndex = itemStart,
                                        endIndex = itemEnd,
                                        blockType = 1,
                                        backgroundColor = 0,
                                        listMarker = null,
                                        indentLevel = 0
                                    )
                                } else {
                                    spanGenerator.appendText(glossaryItem.content)
                                }
                            }
                        }

                        is kotlinx.serialization.json.JsonObject -> {
                            val typeField = glossaryItem["type"]?.let {
                                if (it is kotlinx.serialization.json.JsonPrimitive) it.content else null
                            }
                            when (typeField) {
                                "text" -> {
                                    val textField = glossaryItem["text"]?.let {
                                        if (it is kotlinx.serialization.json.JsonPrimitive) it.content else null
                                    }
                                    if (textField != null) spanGenerator.appendText(textField)
                                }

                                "image" -> {
                                    val pathField = glossaryItem["path"]?.let {
                                        if (it is kotlinx.serialization.json.JsonPrimitive) it.content else null
                                    }
                                    if (pathField != null) spanGenerator.appendText("[Image: $pathField]")
                                }

                                "structured-content" -> {
                                    val contentField = glossaryItem["content"]
                                    if (contentField != null) {
                                        structuredContentRenderer.render(
                                            content = contentField,
                                            dictionary = termEntity.dictionary,
                                            language = null
                                        )
                                    }
                                }
                            }
                        }

                        else -> {}
                    }
                }
            }
        }

        if (!spanGenerator.endsWithNewline()) {
            spanGenerator.newline()
        }

        val body = spanGenerator.build()
        return DictionaryEntry(
            headword = headword,
            pronunciation = pronunciation,
            headwordSpans = buildKanjiHeadwordSpans(headword),
            body = body
        )
    }

    /**
     * Port of display-generator.js::_appendFurigana + _appendKanjiLinks + _createKanjiLink.
     *
     * Builds an array of HeadwordSpan objects, one per kanji character in the headword,
     * to be set on DictionaryEntry.headwordSpans. Each span covers a single kanji character
     * and carries a "lookup:?kanji=<char>" link so the host app navigates to the kanji
     * dictionary entry when the user taps that character.
     * Non-kanji characters (kana, punctuation, Latin, etc.) are not spanned.
     *
     * The indices in each HeadwordSpan are positions in the headword string itself,
     * not in the body text. This is the correct field: DictionaryEntry.headwordSpans
     * is specifically designed for link annotations on the headword.
     * DictionaryEntry.pronunciation (RubySpan[]) handles furigana separately and is
     * already populated by the caller.
     *
     * Link format: "lookup:?kanji=<char>"
     *   - The "lookup:" prefix is stripped by the host, which passes the remainder
     *     verbatim to onLookup() as contextText.
     *   - "?kanji=<char>" is then routed by lookupInternalLink() -> lookupKanjiDirect(),
     *     bypassing the term path regardless of whether a term entry also exists.
     *
     * Returns null (not an empty array) when no kanji characters are present, so the
     * host app can cheaply skip headword-span rendering for kana-only entries.
     *
     * Reference: yomitan/ext/js/display/display-generator.js::_createTermHeadword
     * Reference: yomitan/ext/js/display/display-generator.js::_appendKanjiLinks
     * Reference: yomitan/ext/js/display/display-generator.js::_createKanjiLink
     * Reference: yomitan/ext/js/language/ja/japanese.js::isCodePointKanji
     *
     * @param headword The expression string (e.g. "日本語")
     * @return Array of HeadwordSpan (one per kanji character), or null if none.
     */
    private fun buildKanjiHeadwordSpans(headword: String): Array<io.github.dokuendev.dokuenreader.dictionary.HeadwordSpan>? {
        val spans = mutableListOf<io.github.dokuendev.dokuenreader.dictionary.HeadwordSpan>()
        var charIndex = 0
        for (char in headword) {
            if (JapaneseUtil.isCodePointKanji(char.code)) {
                spans.add(
                    io.github.dokuendev.dokuenreader.dictionary.HeadwordSpan(
                        startIndex = charIndex,
                        endIndex = charIndex + 1,
                        linkUrl = "lookup:?kanji=$char"
                    )
                )
            }
            charIndex++
        }
        return if (spans.isEmpty()) null else spans.toTypedArray()
    }

    /**
     * Appends the headword's tag list (term-entry-template's `headword-list-tag-list`): the
     * [tags]' badges on a row of their own, or nothing when there are none.
     */
    private fun appendTermTagRow(tags: List<TermTag>) {
        if (tags.isEmpty()) return
        TagRenderer.appendTermTagBadges(tags, spanGenerator)
        spanGenerator.newline()
    }

    /** Appends [text] with its styled spans, which are its only spans. */
    private fun appendStyledText(text: StyledText) {
        val start = spanGenerator.getCurrentIndex()
        spanGenerator.appendText(text.text)
        text.styledSpans?.forEach { span ->
            spanGenerator.addStyledSpan(start + span.startIndex, start + span.endIndex, span.style)
        }
    }

    /**
     * Appends a definition's tag list (definition-item-template's `definition-tag-list`): the
     * [tags]' badges, then the [dictionary] name badge, on one row.
     */
    private fun appendDefinitionTagRow(tags: List<TermTag>, dictionary: String, dictionaryHoverText: String?) {
        TagRenderer.appendTermTagBadges(tags, spanGenerator)
        if (tags.isNotEmpty()) {
            spanGenerator.appendText(" ")
        }
        TagRenderer.appendTagBadge(
            dictionary,
            TagRenderer.getCategoryColor("dictionary", spanGenerator.darkTheme),
            dictionaryHoverText,
            spanGenerator
        )
        spanGenerator.newline()
    }

    /**
     * Render the frequency section: one badge per dictionary that has frequency data for
     * this headword.
     *
     * yomitan also supports an "Average" pseudo-dictionary badge (harmonic mean across every
     * active frequency dictionary, dictionary-data-util.js's groupTermFrequencies), but it is
     * gated behind `options.general.averageFrequency`, which defaults to **false** - and when
     * on, it *replaces* the individual badges rather than joining them
     * (display.css: `[data-average-frequency=true] .frequency-group-item:not([data-details='Average'])
     * { display: none; }`). This app has no such setting, so only the default (off) behavior
     * - individual per-dictionary badges, no Average - is implemented.
     */
    private fun appendFrequencySection(frequencyEntries: List<TermMetaEntity>, expression: String, reading: String) {
        if (frequencyEntries.isEmpty()) return

        val rawFrequencies = frequencyEntries.map { meta ->
            io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.RawFrequency(
                dictionary = meta.dictionary,
                jsonData = meta.data,
                expression = expression,
                reading = reading
            )
        }
        val groupedBadges =
            io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser.FrequencyUtil.groupFrequencies(
                rawFrequencies,
                expression,
                reading
            )
        if (groupedBadges.isEmpty()) return

        for ((index, badge) in groupedBadges.withIndex()) {
            if (index > 0) {
                spanGenerator.appendText(" ")
            }

            TagRenderer.appendFrequencyBadge(badge.dictionary, spanGenerator)
            TagRenderer.appendFrequencyValueBadge(badge.values.joinToString(", "), spanGenerator)
        }

        spanGenerator.newline()
    }

    /**
     * Drops array items from a glossary. Array items are form-of entries, which the original
     * removes before rendering.
     */
    private fun withoutFormOfItems(
        glossary: kotlinx.serialization.json.JsonArray?
    ): kotlinx.serialization.json.JsonArray? {
        return glossary?.let { array ->
            kotlinx.serialization.json.JsonArray(
                array.filter { it !is kotlinx.serialization.json.JsonArray }
            )
        }
    }

    /**
     * Returns true if every element in [array] is a plain JSON string.
     *
     * A "flat string array" glossary (as used by name dictionaries like JMnedict)
     * contains only primitive string values and no structured-content objects.
     * These items are rendered as bullet-list entries (BlockSpan blockType=1) rather
     * than plain text blocks.
     */
    private fun isFlatStringArray(array: kotlinx.serialization.json.JsonArray): Boolean {
        return array.isNotEmpty() && array.all {
            it is kotlinx.serialization.json.JsonPrimitive && it.isString
        }
    }
}
