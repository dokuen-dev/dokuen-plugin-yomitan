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
