package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

object TagNames {
    /**
     * The name under which a tag's metadata is found in its dictionary's tag bank, which is the
     * part of [name] before its first `:`, or all of it when there is none. A tag such as `P1:x`
     * therefore takes its category, order, and notes from `P1` and keeps its full name for display.
     * This is the original's `_getNameBase` (translator.js), which it uses for term, definition,
     * and kanji tags and for kanji stats.
     */
    fun base(name: String): String = name.substringBefore(':')
}
