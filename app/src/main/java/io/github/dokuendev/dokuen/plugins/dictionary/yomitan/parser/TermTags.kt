package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity

data class TermTag(val name: String, val category: String, val order: Int, val notes: String)

object TermTags {
    fun create(name: String, dictionary: String, tagIndex: Map<Pair<String, String>, TagMetaEntity>): TermTag {
        val meta = tagIndex[dictionary to TagNames.base(name)]
        return TermTag(
            name = name,
            category = meta?.category?.takeIf { it.isNotEmpty() } ?: "default",
            order = meta?.order ?: 0,
            notes = meta?.notes ?: ""
        )
    }

    /** The translator's _mergeSimilarTags (same name and category) followed by its order/name sort. */
    fun sortAndMerge(tags: List<TermTag>): List<TermTag> {
        val merged = mutableListOf<TermTag>()
        for (tag in tags) {
            val index = merged.indexOfFirst { it.name == tag.name && it.category == tag.category }
            if (index < 0) {
                merged.add(tag)
            } else {
                val existing = merged[index]
                merged[index] = existing.copy(
                    order = minOf(existing.order, tag.order),
                    notes = existing.notes.ifEmpty { tag.notes }
                )
            }
        }
        if (merged.size <= 1) return merged
        return merged.sortedWith(
            compareBy<TermTag> { it.order }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
                .thenBy { it.name }
        )
    }
}
