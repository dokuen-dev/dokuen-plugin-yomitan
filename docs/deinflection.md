# Deinflection

Looking up a conjugated word (食べさせられた) finds its dictionary form (食べる) by undoing
conjugations, as the original Yomitan does. The rules and the algorithm are the original's, ported
as directly as possible, so a lookup finds the same entries through the same conjugations. A row
that a dictionary marks as a form of another word leads to that word's entry in the same way (see
"Dictionary deinflections").

## Where it lives

| File | Responsibility |
|---|---|
| `parser/JapaneseTransforms.kt` | The original's Japanese rules (`ext/js/language/ja/japanese-transforms.js`): its word classes ("conditions") and, for each conjugation ("transform"), its key, English and Japanese names, English description, and rules. **Generated; do not edit.** The header names the original's commit it was generated from. |
| `parser/JapaneseDeinflector.kt` | The data types the generated file uses, and a port of the original's `LanguageTransformer` (`ext/js/language/language-transformer.js`). |
| `parser/FormOf.kt` | Reads a row's glossary once for its form-of items and for whether it holds anything else, which is a definition to show. |
| `parser/InflectionRuleChains.kt` | The chain type that conjugation paths and form-of items share, its source, and the original's merging of an entry's chains (`_mergeInflectionRuleChains` in `translator.js`). |
| `scripts/generate_japanese_transforms.mjs` | Writes `JapaneseTransforms.kt`. |
| `YomitanDictionaryPluginService.kt` | Looks up what the deinflector produces, follows form-of items to their lemmas, and builds the entry's inflection rule chains for the renderer. |
| `renderer/TermEntryRenderer.kt` | Places the entry's inflection rule chains after its term tags. |

To update the rules to a newer original, run the following with Node from this repository's root:

```
node scripts/generate_japanese_transforms.mjs <path to a Yomitan checkout>
```

The original builds most of its rules with helper functions, so the script loads its file and reads
the resulting data rather than parsing the source. It stops with an error on anything the generated
format cannot hold, such as a rule type other than the suffix and whole-word rules Japanese uses.

## How it works

Every rule undoes one ending (a suffix or a whole word) and carries two sets of word classes: the
classes the text must have for the rule to apply (`conditionsIn`), and the class the result has
(`conditionsOut`). The passive rule that turns 取られる into 取る, for example, applies to an ichidan
verb and produces a godan verb. A class can stand for several others (`v` is every kind of verb), and
each class becomes a bit, so a set of classes is a bit mask.

`JapaneseDeinflector.deinflect` works breadth-first from the text as given, which has no class (0) and
so matches every rule. It applies every rule whose `conditionsIn` shares a class with the current
text's, skipping a rule that would repeat itself on the same text, as the original does. It returns
every path, not one per text: the same text can be reached through different conjugations, and so
with different classes. Each result carries its classes, the original's keys of the conjugations
undone (innermost first, as in the original's traces), and their names and descriptions.

The lookup groups the results by text and looks each text up once. An entry is only a match through a
path whose classes it allows: its parts of speech (the dictionary's rule identifiers, such as `v1` or
`adj-i`) are turned into the same bits, and the two must share one, unless the path has no class
(the text as given, which matches any entry). So a noun, which has no such part of speech, is never
reached through a verb ending, and 食べさせられた reaches the ichidan verb 食べる through
causative, then "potential or passive", then -た, never through the godan passive. This is the
original's `_matchEntriesToDeinflections` with its default `partsOfSpeechFilter`.

## Dictionary deinflections

Some dictionaries, the Wiktionary ones among them, have rows for inflected forms whose glossary holds
a form-of item, `["lemma", ["rule", ...]]`, instead of a definition. The row いたく in wty-ja-en, for
example, has `[["痛い", ["adverbial"]], ["痛い", ["continuative stem"]]]`. As the original's
`_getDictionaryDeinflections` (`translator.js`) does, a lookup follows each such item to its lemma
and shows the item's rules as a chain, so looking up いたく shows 痛い with the chains `adverbial`
and `continuative stem`.

The lookup makes two passes for each length of text it scans, and for a link's query. The first
matches the conjugation paths as described above. The second looks up the lemma of every form-of
item in the rows the first matched, so, as in the original, the lemmas' chains come after the
paths' chains. Every path that matches a form-of row gives the lemma a chain of its own, made of the
path's rules followed by the item's.

The lemma is looked up by its expression and by its reading, whatever its part of speech, because
the original's dictionary deinflections carry no word class. A form-of row reached as a verb can
lead to a noun. Only a lemma row with a definition of its own is a match, so only one level is
followed. A form-of row that points at another form-of row leads nowhere, and rows that point at
each other cannot loop. A row with nothing but form-of items is not shown itself, since the original
removes such rows (`_getDeinflections`). A row with both a definition and form-of items is shown,
and so are its lemmas.

A link query with a wildcard (`?query=いた*` or `?query=*たく`) is not deinflected, as in the
original (`_getFindDetails` in `display.js`), so nothing it reaches has a chain, including a lemma
reached through a form-of row. The lemma is looked up with the query's own match type, as the
original's dictionary deinflections are, so `?query=いたく*` also finds 痛いもの through the lemma
痛い.

Each chain has one of the original's three sources. A conjugation path's chain has the source
"algorithm". A form-of item's chain has the source "dictionary" when the path to its row undid
nothing, and "both" when the path undid a conjugation, as when 食べさせた reaches the row 食べさせる
through -た.

An entry reached in several ways shows each distinct chain once. As in the original's
`_mergeInflectionRuleChains`, chains are compared by their rules' ids (a conjugation's key, such as
`causative`, or a rule as the dictionary wrote it), in any order. A chain with the same rules as one
already found is not added, and when it has another source, the one already found becomes "both"
and keeps its own order. So 食べさせた, which reaches 食べる through causative then -た, and through
the form-of row 食べさせる (`[["食べる", ["causative"]]]`) with -た then causative, shows the single
chain `-せる・させる « -た` with the "both" icon.

Rows of one headword (expression and reading) are one entry only when they were reached in the same
ways, as in the original's `_groupDictionaryEntriesByHeadword`, whose grouping key holds the
headword and the row's chains. The chains are compared in order, each by its source and its rules'
ids. So 書かせた shows two 書く【かく】 entries when one dictionary tags its 書く as a godan verb and
another, like wty-ja-en, tags it only `v`. The conjugation path (causative, then -た) reaches only
the godan row, and the form-of row 書かせた reaches both, so the first entry has two chains and the
second has only `past causative`. Entries of one headword are sorted as any other entries are.

A form-of item's rules are shown the way the original's `getUserFacingInflectionRules` shows them.
A rule that is a conjugation's key (`causative`) is shown by that conjugation's compact name, with
its description as hover text, as in a conjugation path. Any other rule (`adverbial`) is shown as
the dictionary wrote it, with no hover text. `JapaneseDeinflector.userFacingRule` does this.

## How the chain is shown

A deinflected entry shows its chains after its term tags, or first when it has none, as the
original lists them after the headword's tags. They are one chain per line, in the entry's text
size and the original's `--reason-text-color`. Each line starts with the icon of the chain's
source, which is the original's (a puzzle piece for the algorithm, a book for a dictionary, and
both for both, from `.inflection-source-icon` in `display.css`), with the original's name for the
source as its hover text. A chain whose rules are empty, a match with nothing undone, is not
shown.

The conjugations undone are shown innermost first, joined with `«`, as in the original:
食べさせられた shows `-せる・させる « -られる « -た`. Each name has the original's English
description as its hover text.

The names are the original's Japanese ones, which it shows when its interface is in Japanese, with
`-` in place of their `～` (`～れる` becomes `-れる`), or its English name for a conjugation with no
Japanese one. They are more compact than the English names (`potential or passive`), which suits the
mobile layout. Several of the original's conjugations share a Japanese name, so they also share one
here: every Kansai-ben conjugation is `関西弁`.

## Differences from the original

- **One conjugation chain per entry.** When several conjugation paths reach the same entry, the
  original lists every chain; this port shows only the first, which is the shortest (the
  deinflector is breadth-first). Every form-of chain is shown, as in the original. Since rows are
  grouped by their chains, two rows of one headword that the original keeps apart because only one
  of them has a second conjugation chain are one entry here.
- **A lemma's form-of chains are listed in a different order.** When one scan length has several
  conjugation paths, this port lists the form-of chains on a lemma in candidate, then row, then
  path order. The original lists them in path, then row, then item order
  (`translator.js:431-454`). This changes only the order of a lemma's chains, on screen and in
  `{conjugation}`, never which chains appear.
- **The part-of-speech filter is always on.** The original lets it be turned off per dictionary
  (`partsOfSpeechFilter`, on by default); this port has no such setting.
- **Dictionary deinflections are always on.** The original lets them be turned off per dictionary
  (`useDeinflections`, on by default); this port has no such setting.
- **A malformed form-of item has no rules.** The original spreads a rule list given as a string into
  its characters, so `["x", "past"]` gives the rules `p`, `a`, `s`, and `t`. An item with no rule
  list makes a deinflected lookup throw (`translator.js:443-446`). A wildcard query has no
  conjugation chain to add the rules to (`translator.js:396`), so it does not throw. This port
  treats both as an empty list, so the lemma is still found, with only the path's rules as its
  chain.
- **A link lookup never deinflects its query.** The original deinflects the query of a `?query=`
  link whenever it has no wildcard, including one sent with wildcards on (`display.js:1359-1370`,
  `backend.js:2747`, where `deinflect` defaults to true). This port matches the query only as
  written, whether or not it has a wildcard, so `?query=いたく` gives 痛い with only its
  dictionary chains (`adverbial` and `continuative stem`), while the original also shows `-く`.
- **Conjugations use compact Japanese names.** The original shows English rule names by default
  (`potential or passive`, from `getUserFacingInflectionRules`) and switches to Japanese names
  (`～れる`) only when its interface is in Japanese. This port always uses the Japanese names with
  `-` in place of `～` (`-れる`), falling back to the English name when there is no Japanese one,
  to keep chains compact on a phone screen.
- **Inflection rule chains sit on their own lines below the term tags.** The original lays out
  `.headword-list-tag-list` and `.inflection-rule-chains` inline on the headword's line (inside
  `.headword-list-details`). Because Dokuen draws the headword outside the entry's body, the chains
  appear on their own lines (one chain per line) right after the term tag row.

## Tests

`JapaneseDeinflectorTest.testAllYomitanTransforms` runs the original's own test cases
(`test/language/japanese-transforms.test.js`, copied to `app/src/test/resources/testcases/`) the way
its harness does (`hasTermReasons` in `test/fixtures/language-transformer-test.js`): a valid case
passes only if some result has the expected text, a class matching the expected one, and exactly
the expected chain; an invalid case passes only if none does.
