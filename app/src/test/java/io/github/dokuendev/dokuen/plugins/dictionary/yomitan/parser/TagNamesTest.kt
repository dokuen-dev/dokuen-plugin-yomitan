package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class TagNamesTest {

    @Test
    fun baseIsThePartBeforeTheFirstColon() {
        assertEquals("P1", TagNames.base("P1:x"))
        assertEquals("a", TagNames.base("a:b:c"))
        assertEquals("", TagNames.base(":x"))
    }

    @Test
    fun baseOfANameWithoutAColonIsTheWholeName() {
        assertEquals("P1", TagNames.base("P1"))
        assertEquals("", TagNames.base(""))
    }
}
