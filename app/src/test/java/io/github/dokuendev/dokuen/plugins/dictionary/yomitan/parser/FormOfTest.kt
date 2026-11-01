package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormOfTest {

    private fun formOf(json: String) = FormOf.parse(json).formOf

    @Test
    fun parsesEachFormOfItemWithItsRules() {
        assertEquals(
            listOf(FormOfItem("痛い", listOf("adverbial")), FormOfItem("痛い", listOf("continuative stem"))),
            formOf("""[["痛い", ["adverbial"]], ["痛い", ["continuative stem"]]]""")
        )
    }

    @Test
    fun definitionsAreNotFormOfItems() {
        assertTrue(formOf("""["a definition", {"type": "text", "text": "b"}]""").isEmpty())
    }

    @Test
    fun malformedItemsAreSkipped() {
        assertTrue(formOf("[[]]").isEmpty())
        assertTrue(formOf("[[1, []]]").isEmpty())
        assertTrue(formOf("""[[""]]""").isEmpty())
        assertTrue(formOf("""[[null, ["r"]]]""").isEmpty())
    }

    @Test
    fun missingOrMalformedRulesGiveNoRules() {
        assertEquals(listOf(FormOfItem("x", emptyList())), formOf("""[["x"]]"""))
        assertEquals(listOf(FormOfItem("x", emptyList())), formOf("""[["x", "y"]]"""))
    }

    @Test
    fun unparsableTextHasNoFormOfItems() {
        assertTrue(formOf("not json").isEmpty())
    }

    @Test
    fun hasDefinitionsIsFalseWhenEveryItemIsFormOf() {
        assertFalse(FormOf.parse("""[["痛い", ["past"]]]""").hasDefinitions)
        assertTrue(FormOf.parse("""["def", ["痛い", ["past"]]]""").hasDefinitions)
        assertFalse(FormOf.parse("[]").hasDefinitions)
    }

    @Test
    fun unreadableGlossaryKeepsItsRowShown() {
        assertTrue(FormOf.parse("not json").hasDefinitions)
    }
}
