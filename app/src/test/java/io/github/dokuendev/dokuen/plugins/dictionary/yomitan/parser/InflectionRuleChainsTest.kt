package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class InflectionRuleChainsTest {

    private fun chain(vararg ids: String, source: InflectionSource = InflectionSource.ALGORITHM) =
        InflectionRuleChain(ids.toList(), ids.map { InflectionRule(it, null) }, source)

    @Test
    fun sameIdsInAnyOrderAndSameSourceAddNothing() {
        val chains = listOf(chain("b", "a"))
        assertEquals(chains, chains.mergeChain(chain("a", "b")))
    }

    @Test
    fun sameIdsFromADifferentSourceBecomeBoth() {
        val chains = listOf(chain("b", "a"))
        assertEquals(
            listOf(chain("b", "a", source = InflectionSource.BOTH)),
            chains.mergeChain(chain("a", "b", source = InflectionSource.DICTIONARY))
        )
    }

    @Test
    fun newIdsAreAppendedInOrder() {
        val chains = listOf(chain("a"), chain("b"))
        assertEquals(listOf(chain("a"), chain("b"), chain("c")), chains.mergeChain(chain("c")))
    }

    @Test
    fun idsAreComparedAsMultisets() {
        val chains = listOf(chain("a", "a", "b"))
        assertEquals(chains + chain("a", "b", "b"), chains.mergeChain(chain("a", "b", "b")))
    }

    @Test
    fun differentIdsWithTheSameDisplayNameAreBothKept() {
        fun named(id: String) = InflectionRuleChain(listOf(id), listOf(InflectionRule("関西弁", null)), InflectionSource.ALGORITHM)
        val chains = listOf(named("kansai-1"))
        assertEquals(listOf(named("kansai-1"), named("kansai-2")), chains.mergeChain(named("kansai-2")))
    }

    @Test
    fun shortestLength() {
        assertEquals(0, emptyList<InflectionRuleChain>().shortestLength())
        assertEquals(0, listOf(chain("a", "b"), chain()).shortestLength())
        assertEquals(1, listOf(chain("a", "b"), chain("c")).shortestLength())
    }
}
