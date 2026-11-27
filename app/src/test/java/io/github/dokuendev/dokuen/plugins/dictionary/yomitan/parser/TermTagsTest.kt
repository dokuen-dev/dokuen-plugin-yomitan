package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Robolectric supplies android.icu, whose collator sorts tag names.
@RunWith(RobolectricTestRunner::class)
class TermTagsTest {

    private fun tag(name: String, order: Int = 0) = TermTag(name, "default", order, "")

    @Test
    fun `tags of the same order sort by name as Intl Collator en-US does`() {
        // Symbols come before digits and letters, and lowercase comes before uppercase. A
        // case-insensitive code point order would put the star last and "Ichi1" first.
        val sorted = TermTags.sortAndMerge(listOf(tag("ichi1"), tag("Ichi1"), tag("1"), tag("⭐")))

        assertEquals(listOf("⭐", "1", "ichi1", "Ichi1"), sorted.map { it.name })
    }

    @Test
    fun `a lower order comes first whatever the name`() {
        val sorted = TermTags.sortAndMerge(listOf(tag("⭐", order = 2), tag("news1", order = 1)))

        assertEquals(listOf("news1", "⭐"), sorted.map { it.name })
    }
}
