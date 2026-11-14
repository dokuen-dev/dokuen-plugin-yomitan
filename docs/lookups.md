# Lookups

## Result limit

A lookup shows at most 32 entries. The limit is counted after the matches are grouped into entries
(by headword, and by the ways they were reached, as "Dictionary deinflections" in `deinflection.md`
describes) and sorted, so an entry that combines rows from several dictionaries counts once, and the
entries cut are the last ones in the sort order. It applies to term lookups (scanned text and links)
and to kanji lookups alike, as the original's `maxResults` option does (`backend.js`, where the
results are cut after sorting).

The popup query that Anki exports use is worked out before the cut, from the longest match among
all results. Because the sort puts the longest matches first, the cut never removes it.

## Headwords written as the text

A headword whose written form matched the looked-up text sorts before one that matched only by its
reading, as the original's `sourceTermExactMatchCount` key does (`translator.js`,
`_sortTermDictionaryEntries` and `_getHeadwordMatchCounts`). The key comes right after the shortest
conjugation chain and before frequency and dictionary order, so a kana word such as かん is not
sorted below its many kanji homophones and cut by the limit. A row counts as matched by its written
form when the search on the expression found it. This includes a dictionary form reached by undoing
a conjugation and the lemma of a form-of entry. A row whose expression and reading both match
counts as matched by its written form, because the original searches the expression first.

## Differences from the original

- The original lets the user change `maxResults`. This port fixes it at the original's default of
  32 (`options-util.js`), because it has no general options.
