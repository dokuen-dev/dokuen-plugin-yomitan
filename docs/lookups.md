# Lookups

## Result limit

A lookup shows at most 32 entries. The limit is counted after the matches are grouped by headword
and sorted, so an entry that combines rows from several dictionaries counts once, and the entries
cut are the last ones in the sort order. It applies to term lookups (scanned text and links) and to
kanji lookups alike, as the original's `maxResults` option does (`backend.js`, where the results are
cut after sorting).

The popup query that Anki exports use is worked out before the cut, from the longest match among
all results. Because the sort puts the longest matches first, the cut never removes it.

## Differences from the original

- The original lets the user change `maxResults`. This port fixes it at the original's default of
  32 (`options-util.js`), because it has no general options.
