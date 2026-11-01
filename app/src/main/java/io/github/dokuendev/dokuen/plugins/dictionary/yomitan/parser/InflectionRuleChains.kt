package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.parser

/** Where an inflection rule chain came from. */
enum class InflectionSource { ALGORITHM, DICTIONARY, BOTH }

/**
 * One way a term is an inflected form of its lemma. [ruleIds] are the original's raw rule names (a
 * conjugation path's transform ids, or a dictionary's rule strings as written), and [rules] are the
 * same steps as shown to the user, in the same order.
 */
data class InflectionRuleChain(
    val ruleIds: List<String>,
    val rules: List<InflectionRule>,
    val source: InflectionSource
)

/**
 * Returns this list with [chain] added, as the original's _mergeInflectionRuleChains does. A chain
 * whose [InflectionRuleChain.ruleIds] match an existing one's, in any order, is not added again. If the
 * existing one came from a different source, it becomes [InflectionSource.BOTH].
 */
fun List<InflectionRuleChain>.mergeChain(chain: InflectionRuleChain): List<InflectionRuleChain> {
    val index = indexOfFirst { it.ruleIds.sorted() == chain.ruleIds.sorted() }
    if (index < 0) return this + chain
    val existing = this[index]
    if (existing.source == chain.source) return this
    return toMutableList().also { it[index] = existing.copy(source = InflectionSource.BOTH) }
}

/** The number of rules in the shortest chain, or 0 for no chains. */
fun List<InflectionRuleChain>.shortestLength(): Int = minOfOrNull { it.rules.size } ?: 0
