#!/usr/bin/env python3
"""Extracts the golden cases for the pronunciation Anki markers from a Yomitan checkout.

Usage: python -I scripts/extract_anki_pronunciation_cases.py <path to a Yomitan checkout>

Reads the original's expected Anki note output (test/data/anki-note-builder-test-results.json) and
its test dictionary (test/data/dictionaries/valid-dictionary1), and writes two resources under
app/src/test/resources/testcases/anki_pronunciations:

  term_meta_bank_1.json  the test dictionary's pitch and ipa rows, unchanged.
  cases.json             the checkout's commit, and one case for each distinct expression and
                         reading among the results of the tests named below. Each case holds the
                         headword's word classes and the six pronunciation markers' values.

AnkiPronunciationMarkersGoldenTest builds each case's note from these rows and compares its
markers with the original's values. The script stops with an error if two tests give different
values for the same case. Files are read and written as UTF-8 explicitly, since Windows' default
file and console encodings cannot hold these strings.
"""

import json
import pathlib
import subprocess
import sys

TEST_NAMES = [
    "Test pronunciations 1",
    "Test pronunciations 2",
    "Test pronunciations 3",
    "Test pronunciations 4",
    "Test pronunciations 5",
    "Test pronunciations 6 - phonetic transcriptions",
    "Search using different modes - group",
]

MARKERS = [
    "pitch-accents",
    "pitch-accent-graphs",
    "pitch-accent-graphs-jj",
    "pitch-accent-positions",
    "pitch-accent-categories",
    "phonetic-transcriptions",
]

TERM_BANKS = ["term_bank_1.json", "term_bank_2.json"]
PRONUNCIATION_MODES = ("pitch", "ipa")

OUTPUT_DIR = (
    pathlib.Path(__file__).resolve().parent.parent
    / "app" / "src" / "test" / "resources" / "testcases" / "anki_pronunciations"
)


def read_json(path):
    with open(path, "r", encoding="utf-8") as file:
        return json.load(file)


def write_text(path, text):
    with open(path, "w", encoding="utf-8", newline="\n") as file:
        file.write(text)


def checkout_commit(checkout):
    result = subprocess.run(
        ["git", "-C", str(checkout), "rev-parse", "HEAD"],
        capture_output=True,
        check=True,
    )
    return result.stdout.decode("utf-8").strip()


def word_classes(term_rows, expression, reading):
    """The union of the rules of the term rows with this expression and reading, in order."""
    classes = []
    for row in term_rows:
        if row[0] != expression or row[1] != reading:
            continue
        for word_class in row[3].split(" "):
            if word_class and word_class not in classes:
                classes.append(word_class)
    return classes


def main(argv):
    if len(argv) != 2:
        sys.exit("Usage: python -I scripts/extract_anki_pronunciation_cases.py <path to a Yomitan checkout>")
    checkout = pathlib.Path(argv[1]).expanduser().resolve()
    data_dir = checkout / "test" / "data"
    dictionary_dir = data_dir / "dictionaries" / "valid-dictionary1"

    results = read_json(data_dir / "anki-note-builder-test-results.json")
    tests = {test["name"]: test for test in results}
    missing = [name for name in TEST_NAMES if name not in tests]
    if missing:
        sys.exit("Tests not found in anki-note-builder-test-results.json: " + ", ".join(missing))

    term_rows = []
    for bank in TERM_BANKS:
        term_rows.extend(read_json(dictionary_dir / bank))

    meta_rows = [row for row in read_json(dictionary_dir / "term_meta_bank_1.json") if row[1] in PRONUNCIATION_MODES]

    cases = {}
    sources = {}
    # The tests are read in the order they appear in the results file, so the cases are too.
    for test in results:
        name = test["name"]
        if name not in TEST_NAMES:
            continue
        for note in test["results"]:
            key = (note["expression"], note["reading"])
            markers = {marker: note[marker] for marker in MARKERS}
            if key in cases:
                if cases[key]["markers"] != markers:
                    sys.exit(
                        "Tests '%s' and '%s' give different marker values for %s (%s)"
                        % (sources[key], name, key[0], key[1])
                    )
                continue
            if not any(row[0] == key[0] and row[1] == key[1] for row in term_rows):
                sys.exit("No term rows found for %s (%s)" % key)
            cases[key] = {
                "expression": key[0],
                "reading": key[1],
                "wordClasses": word_classes(term_rows, key[0], key[1]),
                "markers": markers,
            }
            sources[key] = name

    output = {
        "source": "Extracted by scripts/extract_anki_pronunciation_cases.py from Yomitan's "
        "test/data/anki-note-builder-test-results.json",
        "yomitanCommit": checkout_commit(checkout),
        "cases": list(cases.values()),
    }

    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    write_text(OUTPUT_DIR / "cases.json", json.dumps(output, ensure_ascii=False, indent=2) + "\n")
    meta_lines = ",\n".join("  " + json.dumps(row, ensure_ascii=False) for row in meta_rows)
    write_text(OUTPUT_DIR / "term_meta_bank_1.json", "[\n" + meta_lines + "\n]\n")

    print("Wrote %d cases and %d term meta rows to %s" % (len(cases), len(meta_rows), OUTPUT_DIR))
    for case in cases.values():
        has_values = any(case["markers"].values())
        print("  %s (%s): %s" % (case["expression"], case["reading"], "values" if has_values else "all empty"))


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    main(sys.argv)
