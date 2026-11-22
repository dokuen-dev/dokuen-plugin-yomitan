# Pronunciations

A term entry shows the pitch accents and IPA transcriptions that pronunciation dictionaries have
for its headword, as the original Yomitan does. A pitch accent dictionary such as アクセント辞典
gives いたい [2] for 痛い, and an IPA dictionary such as wty-ja-en-ipa gives [ita̠i]. Dokuen draws
each pitch accent's diagram over its kana. The section comes after the frequencies and before the
definitions.

## Where it lives

| File | Responsibility |
|---|---|
| `parser/JapanesePitch.kt` | Ports `getKanaMorae`, `getKanaMoraCount`, `isMoraPitchHigh`, `getDownstepPositions`, `getPitchCategory`, and `getKanaDiacriticInfo` (as `kanaDiacriticBase`, which returns only the base kana) from the original's `ext/js/language/ja/japanese.js`, and `isNonNounVerbOrAdjective` from its `ext/js/dictionary/dictionary-data-util.js`. Lookups use neither `pitchCategory` nor `isNonNounVerbOrAdjective`. Only the `{pitch-accent-categories}` Anki marker does. |
| `parser/Pronunciations.kt` | Reads `pitch` and `ipa` rows for a headword, as the `pitch` and `ipa` cases of `_addTermMeta` in `translator.js` do, and groups them by dictionary, as `getGroupedPronunciations` in `dictionary-data-util.js` does. |
| `parser/TermTags.kt` | Builds a pronunciation's tags from its dictionary's tag bank and merges and sorts them as the translator's `_expandTagGroupsAndGroup` does. |
| `renderer/PronunciationRenderer.kt` | Writes the section, following the pronunciation templates in `templates-display.html`, the list styles in `display.css`, `_createGroupedPronunciation` and `_createPronunciationPitchAccent` in `display-generator.js`, and `createPronunciationText` and `createPronunciationDownstepPosition` in `pronunciation-generator.js`. |
| `renderer/SpanGenerator.kt` | Collects the `PitchAccentSpan`s with the entry's other spans and checks them when the entry is built. |
| `renderer/YomitanRenderer.kt` | Loads a headword's rows and the tags of every dictionary they come from and hands the groups to `TermEntryRenderer`, which places the section. |
| `YomitanDictionaryPluginService.kt` | Shows the section once per entry and keeps the spans in place when it merges entries, adds the "Deinflected" chains above an entry, or adds or relabels its Anki links. |

## Where the data comes from

Pronunciations are `pitch` and `ipa` rows in a dictionary's term_meta banks. A pronunciation
dictionary usually has no terms of its own, so, as with frequency dictionaries, its rows are shown
with the entries of the other active dictionaries. Only active dictionaries are searched, so a
pronunciation dictionary must be active for its rows to appear.

A row applies to an entry when its expression is the entry's term and its `reading` is the entry's
reading, as in the original. Rows are taken in the order of the active dictionaries, and within a
dictionary in the order of its banks. A `pitch` row's `pitches` and an `ipa` row's
`transcriptions` each hold a list of pronunciations:

- A pitch accent has a `position`, which is either the mora after which the pitch drops (`0` for
  none) or a string of `H` and `L` levels, one per mora, with an optional one for what follows. It
  may also have `nasal` and `devoice` positions, each a 1-based mora number or a list of them.
- An IPA transcription has its `ipa` text.
- Either may have `tags`, which are looked up in the tag bank of the pronunciation's own
  dictionary rather than that of the entry.

A malformed row is skipped, as is a malformed pronunciation within a row (see "Differences from
the original").

## Grouping

As in `getGroupedPronunciations`, the pronunciations are grouped by dictionary, in the order the
rows were taken. Within a dictionary, a pronunciation identical to an earlier one is dropped. Two
pitch accents are identical when they have the same tags, position, nasal positions, and devoice
positions, and two transcriptions when they have the same tags and IPA. Positions are compared
strictly, so `2` and `"LHL"` are different even though they describe the same pitch.

## Layout

The section is laid out as the original's default display settings lay it out, with
`showPitchAccentDownstepNotation` and `showPitchAccentPositionNotation` on and
`showPitchAccentGraph` off:

- Each dictionary has a badge in the `pronunciation-dictionary` tag category, with the
  dictionary's title as its hover text.
- A dictionary with one pronunciation shows it after the badge, on the same line.
- A dictionary with several pronunciations lists them under the badge, each marked `◦` (the
  original's `circle`).
- When several dictionaries have pronunciations, each dictionary is an item marked `1.`, `2.`, and
  so on (the original's `decimal`), and its `◦` items are nested one level below it.
- A pronunciation is its tags, as badges, followed by its text. Like other tag-adjacent text
  (see `tags.md`), pronunciation text (pitch accent kana, downstep notation, and IPA
  transcriptions) is drawn at `TagRenderer.TAG_FONT_SIZE` (11/14) to match its parent tag badge.

An IPA transcription's text is the transcription as the dictionary wrote it. A pitch accent's text
is the reading's morae, then a space, then the downstep notation in brackets, as in `いたい [2]`:

- The reading is split into morae as `getKanaMorae` splits it. A small kana joins the mora before
  it, so きょう is the two morae きょ and う.
- The number is the position itself when the position is a number. For a string of levels, it is
  the number of every high mora that is followed by a low one, joined with `,`, so `HLHL` gives
  `1,3`. When there is no such mora, it is `0` if the string starts with `L` and `-1` otherwise, as
  in `getDownstepPositions`.
- A nasal mora is written as `createPronunciationText` writes it. Its first kana is replaced by the
  kana without its dakuten or handakuten, when it has one, and a combining handakuten (U+309A)
  follows it, so が becomes か゚ and ぎょ becomes き゚ょ.

The section appears once per entry. An entry whose definitions come from several rendered blocks,
as when its rows have different sequence numbers, has the section only in its first block.

## The pitch accent span

Dokuen draws each pitch accent's diagram from a `PitchAccentSpan` (Dokuen dictionary SDK 0.10.0),
which the plugin sends along with the text of each pitch accent. The span says what the pitch is,
and nothing about how to draw it. Its fields are as follows:

- `startIndex` and `endIndex` cover the kana only, not the `[n]` after them.
- `moraLengths` holds the UTF-16 length of each mora. The lengths add up to the span's length. A
  nasal mora with its added U+309A is still one mora, one character longer.
- `pitchPattern` has one `H` or `L` per mora, followed by one more for whatever follows the word.
  It is built by applying `isMoraPitchHigh` to each mora index from 0 to the mora count, so it has
  this length whatever form the position took. A string of levels that is too short is low past
  its end, and the levels of one that is too long are cut off.
- `nasalMorae` and `devoicedMorae` are the dictionary's 1-based positions turned into 0-based mora
  indices, or null when there are none. A position outside the word is left out.

For いたい [2], the span covers いたい, with `moraLengths` of `[1, 1, 1]` and a `pitchPattern` of
`LHLL`. A reading with no morae has no span.

A host older than SDK 0.10.0 ignores the field and shows the text, which is complete without it.
The span is therefore always sent, with no version check. Dokuen ignores a span that breaks the
SDK's rules, so `SpanGenerator.build` checks every span against those rules and fails the entry's
rendering when one breaks them, since such a span is a bug in the plugin.

Every place in the service that rebuilds an entry's `StyledText` passes the spans along. Since the
mora lengths are relative to the span, moving a span only changes its two indices
(`PitchAccentSpan.shiftedBy`).

## Anki markers

The `{pitch-accents}`, `{pitch-accent-graphs}`, `{pitch-accent-graphs-jj}`,
`{pitch-accent-positions}`, `{pitch-accent-categories}`, and `{phonetic-transcriptions}` Anki
markers print the same rows, read by `Pronunciations` as described above, the way the original's
default Anki templates print them. "Pronunciation markers" in
[`anki-export/architecture.md`](anki-export/architecture.md#pronunciation-markers) describes them.

## Differences from the original

- **Dokuen draws the pitch accent.** The original draws a line over the high morae, with a
  downward tick where the pitch falls. Here Dokuen draws the diagram from the span, in its own
  style. A host older than SDK 0.10.0 shows only the kana and the `[n]`.
- **There is no pitch graph in lookups.** The original can show a graph of each pitch accent
  (`showPitchAccentGraph`). This port has no such setting, and the original's default of off
  applies. The `{pitch-accent-graphs}` and `{pitch-accent-graphs-jj}` Anki markers do give graphs.
- **There are no disambiguations.** When an entry has several terms, the original lists, before a
  pronunciation that belongs to only some of them, the terms it belongs to
  (`exclusiveTerms` at `dictionary-data-util.js:224`, shown by `_createPronunciationDisambiguations`
  in `display-generator.js`). It also adds the reading when the entry has several readings
  (`dictionary-data-util.js:225-228`), but its stylesheet hides the reading under the default
  settings (`display.css:2094-2095`). Each entry here has one term and one reading, so neither is
  ever needed.
- **Nasal and devoiced morae are marked by Dokuen.** The original hides the U+309A
  (`display-pronunciation.css:87-92`) and draws a small red circle by the mora instead
  (`.pronunciation-nasal-indicator`), and it draws a dotted circle over a devoiced mora
  (`.pronunciation-devoice-indicator`). Here the text keeps the visible handakuten, and how
  either kind of mora is marked is up to Dokuen, which finds them in the span's `nasalMorae`
  and `devoicedMorae`.
- **A dictionary with no pronunciations is left out.** The original creates a dictionary's group
  before it looks at the row's pronunciations (`dictionary-data-util.js:193-199`), so a row with
  `pitches: []` still gives its dictionary a group. When other dictionaries have pronunciations,
  that dictionary shows a badge with nothing after it, which takes one of the list's numbers. This
  port shows no badge for it, and it numbers the other dictionaries as if that one were not there.
  When it is the only one, neither shows a section, since the original's stylesheet hides a section
  with no pronunciations (`display.css:904`).
- **A malformed row is skipped at lookup.** The original's importer checks every term_meta row
  against its schema and refuses the whole dictionary when one is malformed
  (`dictionary-importer.js:146`). This port imports such a dictionary and skips, at lookup, a row
  without a `reading` or without a list of `pitches` or `transcriptions`. It also skips a
  pronunciation whose position is neither a whole number of at least 0 nor a string of `H` and
  `L`, or whose `ipa` is not a string, and it ignores a nasal or devoice position that is not a
  whole number. The original's translator itself checks little of this. Like this port, it skips a
  row whose `reading` is missing or does not match (`translator.js:1297`, `:1330`), and it ignores
  a nasal or devoice value that is neither a number nor a list (`_toNumberArray`,
  `translator.js:1547`). Otherwise, it keeps any position and any list of positions as they are,
  and it throws on a row without `pitches` or `transcriptions` (`translator.js:1300`, `:1333`).
- **The headword has no pitch categories.** The original records each headword's pitch categories
  (`heiban`, `kifuku`, and so on) on the headword's element (`display-generator.js:487-489`) for
  custom stylesheets to use, and its own stylesheets do not use them. This port has no setting for
  a custom stylesheet, so it does not record them.
- **Pronunciation text uses its parent tag's font size.** The original renders pitch accents and
  IPA transcriptions at the entry's body text size (14px by default) while sizing the dictionary
  and pronunciation tags to `--tag-font-size` (11px). Here all tag-adjacent text (pitch accent
  kana, downstep notation, IPA transcriptions, and frequency values; see `tags.md`) uses
  `TagRenderer.TAG_FONT_SIZE` (11/14) to match its parent tag badge. This is an aesthetic choice,
  not a platform limitation.

## Tests

`JapanesePitchTest` checks the ported functions, `PronunciationsTest` the reading and grouping of
rows, and `PronunciationRendererTest` the layout, text, and spans. `PronunciationLookupTest` looks
up entries through the service and checks that the spans stay on the kana when an entry's blocks are
merged and when its "Deinflected" chains are added. `AnkiExecutionTest` checks the same when Anki
links are added and relabeled, and that the Anki markers take a pronunciation's tags from its own
dictionary. `ExampleDictionariesE2ETest` imports real pitch accent and IPA dictionaries when they
are available, as described in its header.
