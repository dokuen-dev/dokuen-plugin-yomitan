package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.renderer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TagRendererTest {
    private val GREEN = 0xFF5CB85C.toInt()
    private val GRAY = 0xFF565656.toInt()

    @Test
    fun `a native tag has no padding and a filled tag span`() {
        val generator = SpanGenerator(nativeTags = true)
        TagRenderer.appendTagBadge("noun", GRAY, "a noun", generator)
        val text = generator.build()

        assertEquals("noun", text.text)
        val tag = text.tagSpans!!.single()
        assertEquals(listOf(0, 4, GRAY, false), listOf(tag.startIndex, tag.endIndex, tag.color, tag.outlined))
        val span = text.styledSpans!!.single()
        assertEquals(0 to 4, span.startIndex to span.endIndex)
        val style = span.style
        assertEquals(0, style.textBackgroundColor)
        assertEquals(0xFFFFFFFF.toInt(), style.foregroundColor)
        assertTrue(style.bold)
        assertEquals(11f / 14f, style.fontSize)
        assertEquals("a noun", style.hoverText)
    }

    @Test
    fun `a native frequency pair is a filled label joined to an outlined value`() {
        val generator = SpanGenerator(nativeTags = true)
        TagRenderer.appendFrequencyBadge("JPDB", generator)
        TagRenderer.appendFrequencyValueBadge("1234", generator)
        val text = generator.build()

        assertEquals("JPDB1234", text.text)
        val tags = text.tagSpans!!.map { listOf(it.startIndex, it.endIndex, it.color, it.outlined) }
        assertEquals(listOf(listOf(0, 4, GREEN, false), listOf(4, 8, GREEN, true)), tags)
        // The label is in the bold tag font, and the value is in the tag size at normal weight
        // (the original's split-tags-grouped mode draws the value at the entry's text size).
        val label = text.styledSpans!!.single { it.startIndex == 0 }
        assertTrue(label.style.bold)
        assertEquals(11f / 14f, label.style.fontSize)
        val value = text.styledSpans!!.single { it.startIndex == 4 }
        assertEquals(8, value.endIndex)
        assertEquals(0, value.style.foregroundColor)
        assertEquals(0, value.style.textBackgroundColor)
        assertFalse(value.style.bold)
        assertEquals(11f / 14f, value.style.fontSize)
    }

    @Test
    fun `a dark theme tag has the original's dark theme colors`() {
        // display.css's :root[data-theme=dark] block: --tag-popular-background-color is #025caa,
        // and --tag-text-color is #f1f1f1.
        val generator = SpanGenerator(nativeTags = true, darkTheme = true)
        TagRenderer.appendTagBadge("ichi", TagRenderer.getCategoryColor("popular", darkTheme = true), null, generator)
        val text = generator.build()

        assertEquals(0xFF025CAA.toInt(), text.tagSpans!!.single().color)
        assertEquals(0xFFF1F1F1.toInt(), text.styledSpans!!.single().style.foregroundColor)
    }

    @Test
    fun `a dark theme frequency pair is in the original's dark frequency color`() {
        val generator = SpanGenerator(nativeTags = true, darkTheme = true)
        TagRenderer.appendFrequencyBadge("JPDB", generator)
        TagRenderer.appendFrequencyValueBadge("1234", generator)
        val text = generator.build()

        assertEquals(listOf(0xFF489148.toInt(), 0xFF489148.toInt()), text.tagSpans!!.map { it.color })
    }

    @Test
    fun `every category has the original's colors in each theme`() {
        // display.css's --tag-*-background-color variables, in :root and :root[data-theme=dark].
        val expected = mapOf(
            "name" to (0xFFB6327A to 0xFF992A67),
            "expression" to (0xFFF0AD4E to 0xFFB07F39),
            "popular" to (0xFF0275D8 to 0xFF025CAA),
            "frequent" to (0xFF5BC0DE to 0xFF4490A7),
            "archaism" to (0xFFD9534F to 0xFFB04340),
            "dictionary" to (0xFFAA66CC to 0xFF9057AD),
            "frequency" to (0xFF5CB85C to 0xFF489148),
            "partOfSpeech" to (0xFF565656 to 0xFF565656),
            "search" to (0xFF8A8A91 to 0xFF69696E),
            "pronunciation-dictionary" to (0xFF6640BE to 0xFF6640BE),
            "" to (0xFF8A8A91 to 0xFF69696E)
        )
        for ((category, colors) in expected) {
            assertEquals(category, colors.first.toInt(), TagRenderer.getCategoryColor(category, darkTheme = false))
            assertEquals(category, colors.second.toInt(), TagRenderer.getCategoryColor(category, darkTheme = true))
        }
    }

    @Test
    fun `native tag badges are separated by spaces`() {
        val generator = SpanGenerator(nativeTags = true)
        TagRenderer.appendTagBadges(listOf("n", "vt"), emptyMap(), generator)
        val text = generator.build()

        assertEquals("n vt", text.text)
        assertEquals(listOf(0 to 1, 2 to 4), text.tagSpans!!.map { it.startIndex to it.endIndex })
    }

    @Test
    fun `without native tags a tag is padded and highlighted`() {
        val generator = SpanGenerator()
        TagRenderer.appendTagBadge("noun", GRAY, "a noun", generator)
        val text = generator.build()

        assertEquals(" noun ", text.text)
        assertNull(text.tagSpans)
        val span = text.styledSpans!!.single()
        assertEquals(0 to 6, span.startIndex to span.endIndex)
        assertEquals(GRAY, span.style.textBackgroundColor)
    }

    @Test
    fun `without native tags the frequency pair is unchanged`() {
        val generator = SpanGenerator()
        TagRenderer.appendFrequencyBadge("JPDB", generator)
        TagRenderer.appendFrequencyValueBadge("1234", generator)
        val text = generator.build()

        assertEquals(" JPDB  1234 ", text.text)
        assertNull(text.tagSpans)
        val label = text.styledSpans!!.single { it.startIndex == 0 }
        assertTrue(label.style.bold)
        assertEquals(11f / 14f, label.style.fontSize)
        val value = text.styledSpans!!.single { it.startIndex == 6 }
        assertEquals(0x325CB85C, value.style.textBackgroundColor)
        assertEquals(11f / 14f, value.style.fontSize)
    }
}
