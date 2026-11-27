package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

import android.icu.text.Collator
import android.icu.util.ULocale
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TermEntity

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

    /** [names], all from [dictionary], as one merged and sorted tag list (see [sortAndMerge]). */
    fun expand(
        names: List<String>,
        dictionary: String,
        tagIndex: Map<Pair<String, String>, TagMetaEntity>
    ): List<TermTag> = sortAndMerge(names.map { create(it, dictionary, tagIndex) })

    /**
     * The headword's tag list of an entry made of [terms]: every term's term tags, each looked up
     * in its own dictionary, merged and sorted (see [sortAndMerge]), as the original's headword
     * gathers the term tags of all its definitions.
     */
    fun forTerms(terms: List<TermEntity>, tagIndex: Map<Pair<String, String>, TagMetaEntity>): List<TermTag> =
        sortAndMerge(terms.flatMap { term -> split(term.termTags).map { create(it, term.dictionary, tagIndex) } })

    /** The tag names in a space-separated tag field. */
    fun split(field: String?): List<String> = (field ?: "").split(' ').filter { it.isNotEmpty() }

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
        return merged.sortedWith(compareBy<TermTag> { it.order }.thenBy(stringComparer) { it.name })
    }

    /**
     * Compares strings as the translator's `_stringComparer`, an `Intl.Collator('en-US')`, does.
     * It sorts tag names and kanji stats' notes. Both are ICU collators, so they agree where a
     * simpler order would not, such as on symbols (which sort before digits and letters) and on
     * case (lowercase first). Frozen, so it is thread-safe.
     */
    val stringComparer: Comparator<String> by lazy {
        val collator = Collator.getInstance(ULocale.US).freeze()
        Comparator { a, b -> collator.compare(a, b) }
    }
}
