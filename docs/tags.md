# Tags and Frequencies

An entry shows its tags (such as a part of speech or the dictionary's name) and its frequencies as
badges, laid out as the original Yomitan lays out its term and kanji entries (`term-entry-template`
and `kanji-entry-template` in `templates-display.html`, styled by `display.css`).

## Where it lives

| File | Responsibility |
|---|---|
| `renderer/TagRenderer.kt` | Draws a badge, a list of badges, and a frequency pair, and maps a tag category to its color (`.tag[data-category=...]` in `display.css`). |
| `renderer/TermEntryRenderer.kt` | Lays out a term entry's tag rows and its frequency row. |
| `renderer/KanjiEntryRenderer.kt` | Lays out a kanji entry's tag row and its frequency row. |
| `renderer/StructuredContentRenderer.kt` | Turns dictionary-authored tag and badge elements into `TagSpan`s when `nativeTags` is true, avoiding nested overlaps and separating adjacent badges. |
| `renderer/SpanGenerator.kt` | Collects the `TagSpan`s with the entry's other spans. `nativeTags` and `darkTheme` carry the host's tag support and theme. |

## Layout

A term entry's body starts with these rows, in this order:

1. The term tags (the row's `termTags`), on a row of their own. An entry with none has no row.
2. For a deinflected entry, its inflection rule chains, one per line (see `deinflection.md`).
3. The frequencies, one badge pair per frequency dictionary, separated by spaces.
4. The pronunciations (see `pronunciations.md`).
5. Each definition, which starts with a row of its definition tags followed by the dictionary's
   name, and then its glossary.

An entry grouped from several rows of one dictionary shows the dictionary's name on every
definition, as the original does with its `compactTags` setting off, which is its default.

An entry merged from several blocks (rows of one headword from different dictionaries, or from
different sequence numbers of one dictionary) shows rows 1 to 4 once, above its first block, as the
original shows them once for its headword. Its term tags are those of every block, each looked up in
its own dictionary's tag bank. Two tags with the same name and category (such as a tag that two
dictionaries share) become one badge.

Every tag list (the term tags, each definition's tags, and a kanji entry's tags) is sorted as the
original's translator sorts it (`_groupTags`): by the tag bank's `order`, then by name, compared as
`Intl.Collator('en-US')` compares them (`TermTags.sortAndMerge`, which uses ICU's collator, as
Chromium and Firefox do). A tag with no tag-bank entry is still shown, with order 0 and the
`default` category. The Anki export sorts its tag lists the same way.

A kanji entry's body starts with a row of its tags followed by the dictionary's name, and then a
row of its frequencies. Its stats (in the Statistics column and in the Classifications, Codepoints,
and Dictionary Indices tables) are sorted as the translator's `_sortKanjiStats` sorts them: by their
tag's `order`, then by its notes, compared the same way. A stat without notes is labeled with its
name but sorts by its empty notes, so such stats keep the dictionary's order.

## How a badge is drawn

A tag's colors are the original's for the host's theme (`SpanGenerator.darkTheme`): its category's
`--tag-*-background-color` from `display.css`'s `:root` or `:root[data-theme=dark]` block, and the
`--tag-text-color` of the same block (#ffffff, or #f1f1f1 in the dark theme).

A tag's text is bold, at 11/14 of the entry's text size (`TagRenderer.TAG_FONT_SIZE`).
That is the original's `--tag-font-size`, which is 11px at its default 14px font size. Because the
original divides by a fixed 14 (`--font-size-no-units`) rather than by the user's font size, the
ratio holds at any font size.

On a host at plugin SDK 0.11.0 or later, a badge is its text with a filled `TagSpan` in its
category's color, which the host draws as a rounded box. A frequency is a pair: the frequency
dictionary's name in a filled box, joined to its values in a box outlined in the frequency color.
The values are in the default text color, at normal weight.

On an older host, a badge is its text padded with spaces (`" text "`) and highlighted in its
category's color, and a frequency's values are padded and highlighted in a faint (20%) tint of the
frequency color.

Badges on one row are separated by single spaces.

On a host that draws tags, every tag-like box in an entry is a `TagSpan`, including the boxes of a
dictionary's own tags. None is text highlighted with a background color.

Tags that a dictionary writes into its own glossary (such as Jitendex's part-of-speech tags) are
structured content, sized and colored by the dictionary's stylesheet, not by `TagRenderer`.

## Deliberate differences from the original

- **Tag-adjacent text uses its parent tag's font size.** Both frequency values and pronunciation
  text (pitch accent kana, downstep notation, and IPA transcriptions; see `pronunciations.md`) are
  drawn at `TagRenderer.TAG_FONT_SIZE` (11/14) to match the tag badges they belong to, while
  keeping normal weight and the default text color. In the original, pronunciations and
  `split-tags-grouped` frequency values inherit the entry's body text size (14px by default),
  leaving them larger than their bold 11px tag labels (while the original's `tags` and
  `tags-grouped` frequency modes shrink values to `--tag-font-size` in `display.css`).
- **The term tags are on a row of their own.** The original puts them on the headword's line,
  after the headword (`.headword-list`, `.headword-list-details`, and `.headword-list-tag-list`
  are inline). Dokuen draws the headword outside the entry's body, so the body cannot continue the
  headword's line, and the term tags are the body's first row instead.
- **An older host shows tags as highlighted text.** A host before plugin SDK 0.11.0 cannot draw
  boxes, so a badge is padded, highlighted text, and a frequency pair's values are highlighted in a
  faint tint instead of outlined.
- **Frequency display is fixed to `split-tags-grouped`.** The original has a `frequencyDisplayMode`
  setting (`tags`, `tags-grouped`, `split-tags`, `split-tags-grouped`, plus an optional average).
  This port has no such setting and always uses the original's default `split-tags-grouped` layout
  (one pair per frequency dictionary, no average).
- **Compact tags is always off.** The original has a `compactTags` setting (off by default) that
  hides repeated dictionary names across definitions; this port has no such setting and always
  shows the dictionary name on every definition.
- **Dictionary-authored tags are drawn as native `TagSpan` boxes.** In the original, a dictionary's
  own `tag`/`badge` elements in structured content are styled directly by its CSS. Here, on a host
  at plugin SDK 0.11.0 or later, any inline `tag` or `badge` element with a background color
  becomes a filled `TagSpan` in that color. Nested badges emit only the outer `TagSpan` (since
  `TagSpan`s cannot overlap), and adjacent native badges without `margin-right` get a separating
  space so the host does not join them into one box.
