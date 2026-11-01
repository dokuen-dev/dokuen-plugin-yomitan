package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A glossary item of the form `["lemma", ["rule", ...]]`, which says the term is an inflected form of [lemma]. */
data class FormOfItem(val lemma: String, val rules: List<String>)

/**
 * A glossary read once, so that a lookup can answer two questions from it. The first is which
 * form-of items it holds, and the second is whether it holds anything else, which would be a
 * definition to show.
 */
data class ParsedGlossary(val formOf: List<FormOfItem>, val hasDefinitions: Boolean)

object FormOf {

    /**
     * Parses [glossaryJson], the JSON array of a row's glossary items. An item is a form-of item when it
     * is an array whose first element is a non-empty string. Its rules are the strings of its second
     * element when that is an array, and none otherwise. Text that is not a JSON array has no form-of
     * items and counts as having definitions, so that its row is still shown.
     */
    fun parse(glossaryJson: String): ParsedGlossary {
        val items = try {
            Json.parseToJsonElement(glossaryJson) as? JsonArray
        } catch (_: Exception) {
            null
        } ?: return ParsedGlossary(emptyList(), true)
        val formOf = items.mapNotNull { item ->
            val array = item as? JsonArray ?: return@mapNotNull null
            val lemma = (array.getOrNull(0) as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (lemma.isNullOrEmpty()) return@mapNotNull null
            val rules = (array.getOrNull(1) as? JsonArray).orEmpty()
                .mapNotNull { rule -> (rule as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull }
            FormOfItem(lemma, rules)
        }
        return ParsedGlossary(formOf, items.any { it !is JsonArray })
    }
}
