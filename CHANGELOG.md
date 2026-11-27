# Changelog

## [1.7.0]

### Changed

- Entry display parity improvements with desktop Yomitan:
    - Tags (such as the dictionary name and part of speech) are now drawn as rounded boxes, and
      frequencies are drawn as a label joined to an outlined value. Requires Dokuen plugin SDK
      0.11.0 or newer. Older versions keep showing tags as highlighted text.
    - Tags now use a smaller font size.
    - Tags now use desktop Yomitan's dark theme colors when the host is in dark mode.
    - Entry sections are arranged to match desktop Yomitan: term entries show term tags,
      conjugation chains, frequencies, pronunciations, and each definition with its tags and
      dictionary name, in that order. Kanji entries show tags and dictionary name above
      frequencies.
    - A deinflected entry's conjugation chains now appear in the entry's text size and gray
      instead of small italic text, and without the "Deinflected" badge.
- Tags and kanji stats are now sorted as in desktop Yomitan:
    - Term, definition, and kanji tags in lookups are sorted by the dictionary's tag order and
      then by name.
    - Tag names in lookups and Anki notes are compared as in desktop Yomitan, so a tag starting
      with a symbol, such as a star, comes before tags starting with a letter or digit, and
      `ichi1` comes before `Ichi1`.
    - Kanji entry stats are sorted by tag order and then by description.
- All tag-adjacent text (frequency values, pitch accents, and IPA transcriptions) uses the same
  font size as its parent tag.

### Fixed

- An entry that combines several definitions of one word, such as those from different
  dictionaries, no longer repeats its term tags and frequencies above each part. It now shows its
  frequencies and the combined term tags of all its definitions once, at the top.
- Kanji tags that the dictionary's tag bank does not describe are no longer left out of kanji
  entries.
- The first frequency badge in an entry is no longer indented.

## [1.6.0]

### Added

- Support for pitch accent and IPA dictionaries. IPA metadata entries show their pronunciations,
  and pitch accent metadata entries draw pitch accent diagrams. Requires Dokuen plugin SDK 0.10.0
  or newer; older versions show the reading downstep number only.
- The `{pitch-accents}`, `{pitch-accent-graphs}`, `{pitch-accent-graphs-jj}`,
  `{pitch-accent-positions}`, `{pitch-accent-categories}`, and `{phonetic-transcriptions}` Anki
  markers now work.
- A new "Wiktionary Dictionaries" section for installing non-English dictionaries. A direct port of
  the wiktionary-to-yomitan (wty) download page
  (https://yomidevs.github.io/wiktionary-to-yomitan/download/).
- Form-of entries, such as those in Wiktionary dictionaries, now lead to the entry for the base word
  and show the dictionary's explanation of the form.

### Changed

- Lookups show at most 32 results, as desktop Yomitan does by default, so very broad wildcard
  searches are much faster.
- Lookups are faster because each dictionary's tags and styles are now loaded once per lookup.
- Wildcard searches, such as `食*` and `*べる`, are faster because they no longer read every
  entry of each enabled dictionary.
- Headwords whose written form matches the searched text now sort before those that match only by
  their reading, as in desktop Yomitan.

### Fixed

- A dictionary that is turned off and on again keeps its place in the search order, as shown in the
  Dictionaries tab, instead of dropping to the lowest priority.
- `{audio}` now URL-encodes the values it puts into request URLs, such as `{term}` and `{reading}`,
  so special characters (`&`, `#`, `+`, `/`) do not break the request.
- Lingua Libre and Wiktionary lookups now regex-escape the term and uploader name when searching
  for files, so special characters (`.`, `+`, `()`) are matched literally.
- Entries with only form-of data no longer show as blank.
- A tag whose name contains a colon, such as `P1:x`, now takes its color, order, and description
  from the dictionary's tag for the part before the colon, as in desktop Yomitan. This applies to
  lookups and Anki notes, and to kanji tags and stats.
- When a lookup reaches the same word in two dictionaries in different ways, such as through a
  conjugation in one and through a form-of entry in the other, it now shows the two as separate
  entries, as in desktop Yomitan, instead of merging them into one.

## [1.5.0]

### Added

- While an Anki link's note is being added, the dictionary window now shows "Adding to deck"
  `<deck>`…" or "Downloading audio…", instead of the default progress text. Requires Dokuen plugin
  SDK 0.9.0 or newer; older versions keep showing the default text.
- New `plugin_inline_icon` icon, shows in the host UI when the plugin is selected. Requires Dokuen
  plugin SDK 0.9.0 or newer.

## [1.4.0]

### Added

- The `{audio}` Anki field marker now adds the term's pronunciation to the note, downloaded from
  JapanesePod101, LanguagePod101, Jisho.org, Lingua Libre, Wiktionary, or a custom URL, as in
  desktop Yomitan.
- A new "Audio" settings card for choosing the sources and their order, whether the default sources
  are also tried, and the download timeout.

### Changed

- When several things go wrong with an Anki export at once, the message after the save now
  describes only the most important one instead of running several messages together.

## [1.3.1]

### Changed

- The host is no longer asked for a sentence's readings when the Anki note will not use them, for
  example when an existing duplicate prevents the add.

### Fixed

- In the "Installed Dictionaries" list, frequency dictionaries now show the number of frequency
  entries imported, instead of "0 terms imported".
- With Dokuen versions older than 1.6.0, the warning after an Anki export (for example, about an
  unknown marker) is shown again.

## [1.3.0]

### Added

- More supported Anki field markers (requires Dokuen version 1.6.0 or newer):
    - Image and clipboard fields: `{screenshot}`, `{clipboard-image}`, and `{clipboard-text}`.
      Images require Dokuen Pro; without it, the note is still written but with the image fields
      empty.
    - `{sentence-furigana}` and `{sentence-furigana-plain}` now include the sentence's readings,
      as ruby HTML and Anki's bracket notation, respectively. (Previously both wrote the plain
      sentence without readings.)
- A new "Images" settings card selects the screenshot behavior, the image format (PNG or JPEG), and
  the JPEG quality.

### Changed

- After an Anki export with a warning, the warning is now shown along with the relabeled action
  links, rather than in place of them.

## [1.2.0]

### Added

- Custom Anki Export: export term and kanji lookups to AnkiDroid using configurable card formats.
    - Free-text `{marker}` field templates recognizing the full standard marker set from the
      original Yomitan extension (expression/reading/furigana, glossary variants, tags,
      frequencies, sentence/cloze, kanji fields), with graceful empty-string degradation for
      markers that the Dokuen API doesn't have backing subsystems for yet (audio, screenshot,
      pitch accents, etc.).
    - Context-aware sentence and cloze extraction (`{sentence}`, `{cloze-prefix}`, `{cloze-body}`,
      `{cloze-body-kana}`, `{cloze-suffix}`) from OCR context blocks, with kanji headword links
      carrying sentence context and search query forward into kanji lookups.
    - Per-run furigana distribution matching the original's backtracking segmentation algorithm.
    - Structured-content-to-HTML glossary conversion (lists, tables, links, ruby, collapsible
      spoiler blocks) with dictionary-scoped `styles.css` embedded in `<style>` elements.
    - Deck-scoped duplicate detection (Collection, Deck, Deck root, check across all models)
      matching Anki's first-field checksum (`csum`).
    - Configurable duplicate behaviors (Prevent adding, Allow overwriting, Allow adding) with
      per-field overwrite modes (Fill if empty, Overwrite if available, Overwrite, Append, Prepend,
      Skip).
    - In-lookup action links with card format shape glyphs (●, ◉, ■, ◆), updating to "Added" /
      "Overwritten" after an export and supporting follow-up taps per duplicate settings.
    - Duplicate checking that dynamically recolors an entry's action links by duplicate state
      (add, add duplicate, overwrite, prevented) using the original extension's icon colors.
    - A tab-strip, live-editing card-format settings UI (up to 5 formats) with install/permission
      flow for enabling AnkiDroid access.
    - See `docs/anki-export/architecture.md` for the full architecture and known gaps versus the
      original extension.

## [1.1.1]

### Fixed

- Deinflection now follows the original Yomitan extension's rules, including their word-class
  conditions:
    - Conjugated forms are labelled correctly (e.g. 食べさせられた is now "potential or passive"
      (-られる) rather than the godan passive (-れる)).
    - Impossible conjugation chains are no longer accepted.
    - A conjugated form only matches entries whose parts of speech allow it, so conjugated lookups
      no longer match nouns or other unrelated words.
    - Added rules that were previously missing (the のたまう-type -て/-た forms, -ふ, and -やがる).
- Deinflection chains are shown innermost first, joined with "«", as in the original extension, and
  hover descriptions come from the original's rule data.

## [1.1.0]

### Added

- Support for frequency dictionaries:
    - Import standalone Yomitan frequency archives (e.g. BCCWJ, JPDBv2, Jiten) to display
      per-dictionary frequency badges inline with definitions.
    - Optionally choose an installed frequency dictionary to sort lookup results by, with automatic
      detection of rank-based vs. occurrence-based frequency data.
    - Streaming bank parser in `DictionaryImporter` for importing frequency-only dictionaries.
    - Frequency badge rendering in `TermEntryRenderer` and `KanjiEntryRenderer`.
    - Download presets for BCCWJ, JPDBv2, and Jiten.

## [1.0.0]

### Added

- Initial release of the Yomitan dictionary plugin for Dokuen.
- Full import of Yomitan term, kanji, and tag banks from ZIP archives.
- Rich HTML-to-StyledText rendering of structured glossary content including definitions, lists,
  bullet points, tags, and CSS styles.
- Interactive kanji links: tapping a character in a headword opens the kanji entry with stroke order
  diagram and kanji stats.
- Compose-based management UI with dark-mode theme for installing presets, importing local ZIPs,
  downloading via custom URLs, and reordering or deleting dictionaries.
