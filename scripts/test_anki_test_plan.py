import argparse
import contextlib
import io
import json
import os
import re
import sys
import tempfile
import types
import unittest
import unittest.mock
import zipfile

sys.path.insert(0, os.path.dirname(__file__))
import anki_test_plan as plan
import anki_test_plan_android as android


class AuditPronunciationTest(unittest.TestCase):
    def test_zip_has_the_same_bytes_every_time(self):
        self.assertEqual(plan.audit_pronunciation_zip(), plan.audit_pronunciation_zip())

    def test_zip_holds_the_index_and_banks(self):
        with zipfile.ZipFile(io.BytesIO(plan.audit_pronunciation_zip())) as z:
            self.assertEqual(sorted(z.namelist()), ['index.json', 'tag_bank_1.json', 'term_meta_bank_1.json'])
            index = json.loads(z.read('index.json'))
            rows = json.loads(z.read('term_meta_bank_1.json'))
        self.assertEqual((index['title'], index['revision']), ('AuditPronunciation', '1'))
        pitches = [row for row in rows if row[1] == 'pitch'][0][2]['pitches']
        self.assertEqual(pitches[0]['nasal'], 3)
        self.assertEqual(pitches[1]['position'], 'LHHHH')

    def test_revision_matches_the_phase_dictionaries(self):
        self.assertIn((plan.AUDIT_PRONUNCIATION, '1'), plan.PHASE_DICTIONARIES)


def state(installed_order, active, extra=()):
    titles = installed_order + list(extra)
    revisions = dict(plan.R3_DICTIONARIES)
    return {'dictionaries': [{'title': t, 'revision': revisions.get(t, 'x')} for t in titles],
            'installedOrder': titles, 'activeDictionaries': active, 'sortFrequencyDictionary': ''}


FIVE = [t for t, _ in plan.DICTIONARIES]
NINE = [t for t, _ in plan.R3_DICTIONARIES]


class PluginDictionariesTest(unittest.TestCase):
    def test_nine_installed_five_enabled_passes(self):
        self.assertEqual(plan.check_plugin_dictionaries(state(NINE, FIVE)), [])

    def test_another_disabled_dictionary_is_allowed(self):
        self.assertEqual(plan.check_plugin_dictionaries(state(NINE, FIVE, extra=['Other'])), [])

    def test_a_missing_phase_dictionary_is_reported(self):
        problems = plan.check_plugin_dictionaries(state([t for t in NINE if t != 'wty-ja-en'], FIVE))
        self.assertTrue(any('wty-ja-en is not installed' in p for p in problems))

    def test_phase_dictionaries_out_of_order_are_reported(self):
        order = FIVE + ['Wadoku Pitch Accent', 'wty-ja-en', 'AuditPronunciation', 'wty-ja-en-ipa']
        self.assertTrue(plan.check_plugin_dictionaries(state(order, FIVE)))

    def test_an_enabled_phase_dictionary_is_reported(self):
        self.assertTrue(plan.check_plugin_dictionaries(state(NINE, FIVE + ['wty-ja-en'])))


def export(titles):
    """A minimal desktop settings export holding the dictionaries titles, all enabled."""
    path = os.path.join(tempfile.mkdtemp(), 'export.json')
    with open(path, 'w', encoding='utf-8') as out:
        json.dump({'options': {'profileCurrent': 0, 'profiles': [{'options': {
            'dictionaries': [{'name': t, 'enabled': True} for t in titles],
            'general': {}, 'anki': {}, 'audio': {}}}]}}, out, ensure_ascii=False)
    return path


class YomitanSettingsTest(unittest.TestCase):
    def test_five_enabled_then_four_disabled_then_others(self):
        settings = plan.yomitan_settings(export(['Other'] + list(reversed(NINE))))
        entries = settings['options']['profiles'][0]['options']['dictionaries']
        self.assertEqual([e['name'] for e in entries], NINE + ['Other'])
        self.assertEqual([e['enabled'] for e in entries], [True] * 5 + [False] * 5)

    def test_a_missing_phase_dictionary_names_it(self):
        with self.assertRaisesRegex(RuntimeError, 'AuditPronunciation'):
            plan.yomitan_settings(export([t for t in NINE if t != 'AuditPronunciation']))


class PhaseDictionariesDisabledTest(unittest.TestCase):
    def status(self, active):
        report = plan.Report()
        plan.check_phase_dictionaries_disabled(report, state(NINE, active))
        return [(r['step'], r['status']) for r in report.results]

    def test_an_enabled_phase_dictionary_fails(self):
        self.assertEqual(self.status(FIVE + ['wty-ja-en']), [('C1.8', 'FAIL')])

    def test_only_the_five_enabled_passes(self):
        self.assertEqual(self.status(FIVE), [('C1.8', 'PASS')])


def note(note_id, first, reading, model='AuditTerm'):
    fields = {name: '' for name in plan.TERM_FIELDS}
    fields.update({'Expression': first, 'Reading': reading})
    return plan.Note(note_id, model, fields, [])


NEW = [note(1, '沢山', 'たくさん'), note(2, 'ありがとう', 'ありがとう'), note(3, '行く', 'いく'), note(4, '書く', 'かく')]
GOLDEN = {'captured': '2026-10-21', 'yomitan_version': '26.9.8.0', 'anki_connect_version': 6,
          'dictionaries': [{'title': t, 'revision': r} for t, r in plan.DICTIONARIES],
          'notes': [note(10, '食べる', 'たべる').to_json()]}


class AppendReferenceTest(unittest.TestCase):
    def test_appends_the_four_notes(self):
        merged = plan.append_reference(GOLDEN, NEW, '26.9.8.0', '2026-11-20')
        self.assertEqual([n['id'] for n in merged['notes']], [10, 1, 2, 3, 4])
        self.assertEqual(merged['captured'], '2026-10-21')
        self.assertEqual(merged['appended'], {'captured': '2026-11-20', 'labels': ['P1', 'P2', 'F1', 'F2']})
        self.assertEqual([d['title'] for d in merged['dictionaries']], [t for t, _ in plan.R3_DICTIONARIES])

    def test_leaves_the_golden_file_it_was_given_unchanged(self):
        before = json.dumps(GOLDEN, ensure_ascii=False)
        plan.append_reference(GOLDEN, NEW, '26.9.8.0', '2026-11-20')
        self.assertEqual(json.dumps(GOLDEN, ensure_ascii=False), before)

    def test_refuses_another_version(self):
        with self.assertRaisesRegex(ValueError, '26.11.2.0'):
            plan.append_reference(GOLDEN, NEW, '26.11.2.0', '2026-11-20')

    def test_refuses_when_the_deck_holds_other_notes(self):
        with self.assertRaisesRegex(ValueError, '5 notes'):
            plan.append_reference(GOLDEN, NEW + [note(5, '食べる', 'たべる')], '26.9.8.0', '2026-11-20')

    def test_refuses_a_second_append(self):
        merged = plan.append_reference(GOLDEN, NEW, '26.9.8.0', '2026-11-20')
        with self.assertRaisesRegex(ValueError, 'already'):
            plan.append_reference(merged, NEW, '26.9.8.0', '2026-11-21')

    def test_refuses_a_golden_file_whose_full_capture_holds_them(self):
        full = dict(GOLDEN, notes=GOLDEN['notes'] + [note(11, '行く', 'いく').to_json()])
        with self.assertRaisesRegex(ValueError, 'already holds F1'):
            plan.append_reference(full, NEW, '26.9.8.0', '2026-11-20')

    def test_refuses_a_wrong_reading(self):
        with self.assertRaises(ValueError):
            plan.append_reference(GOLDEN, NEW[:3] + [note(4, '書く', 'しょ')], '26.9.8.0', '2026-11-20')


class ReferenceSaveAppendTest(unittest.TestCase):
    """reference-save --append against a golden file in a temporary folder."""

    def run_append(self, golden, deck):
        path = os.path.join(tempfile.mkdtemp(), 'reference.json')
        with open(path, 'w', encoding='utf-8') as out:
            json.dump(golden, out, ensure_ascii=False, indent=1)
            out.write('\n')
        with open(path, 'rb') as source:
            before = source.read()
        args = argparse.Namespace(anki_connect='http://127.0.0.1:1', yomitan_version='26.9.8.0', append=True)
        output = io.StringIO()
        with unittest.mock.patch.object(plan, 'REFERENCE_FILE', path), \
                unittest.mock.patch.object(plan, 'desktop_notes', return_value=deck), \
                contextlib.redirect_stdout(output):
            code = plan.command_reference_save(args, tempfile.mkdtemp())
        with open(path, 'rb') as source:
            after = source.read()
        return code, output.getvalue(), before, after

    def test_writes_the_merged_file_as_a_full_save_does(self):
        code, _, _, after = self.run_append(GOLDEN, NEW)
        self.assertEqual(code, 0)
        # Read as text, as the file is written, so that the platform's newlines do not matter.
        text = io.TextIOWrapper(io.BytesIO(after), encoding='utf-8').read()
        merged = json.loads(text)
        self.assertEqual([n['id'] for n in merged['notes']], [10, 1, 2, 3, 4])
        self.assertEqual(text, json.dumps(merged, ensure_ascii=False, indent=1) + '\n')

    def test_a_deck_still_holding_other_notes_writes_nothing(self):
        code, output, before, after = self.run_append(GOLDEN, NEW + [note(5, '食べる', 'たべる')])
        self.assertEqual(code, 1)
        self.assertIn('FAIL: ', output)
        self.assertIn('5 notes', output)
        self.assertIn('Nothing written; ', output)
        self.assertEqual(after, before)

    def test_a_second_append_writes_nothing(self):
        merged = plan.append_reference(GOLDEN, NEW, '26.9.8.0', '2026-11-20')
        code, output, before, after = self.run_append(merged, NEW)
        self.assertEqual(code, 1)
        self.assertIn('already', output)
        self.assertEqual(after, before)


class PronunciationNotesTest(unittest.TestCase):
    def test_reference_counts_the_four(self):
        self.assertEqual(plan.REFERENCE_NOTE_COUNT, 34)

    def test_page_lists_the_scans_after_gakkou(self):
        self.assertEqual(plan.PAGE_WORDS[-5:], ['學校', '沢山', 'ありがとう', '行か', '書かせた'])

    def test_fields_of_the_four_compare_under_c12(self):
        report = plan.Report()
        d = [note(1, '沢山', 'たくさん')]
        p = [note(2, '沢山', 'たくさん')]
        p[0].fields['pitch-accents'] = 'x'
        plan.check_pronunciation_notes(report, d, p)
        self.assertTrue(any(r['step'] == 'C12.1' and r['status'] == 'FAIL' and r['subject'] == 'P1'
                            for r in report.results))

    def test_f2_conjugation_is_desktop_chains_under_the_plugin_names(self):
        # Desktop shows causative then -た (a conjugation path), then past causative (wty-ja-en's
        # form-of row), and the plugin names causative and -た as its popup does.
        self.assertEqual(plan.F2_CONJUGATION, '<ul><li>-せる・させる « -た</li><li>past causative</li></ul>')

    def test_f2_conjugation_is_plugin_exact(self):
        d, p = [note(1, '書く', 'かく')], [note(2, '書く', 'かく')]
        d[0].fields['conjugation'] = '<ul><li>causative « -た</li><li>past causative</li></ul>'
        for value, status in ((plan.F2_CONJUGATION, 'PASS'), (d[0].fields['conjugation'], 'FAIL')):
            report = plan.Report()
            p[0].fields['conjugation'] = value
            plan.check_pronunciation_notes(report, d, p)
            self.assertEqual([r['status'] for r in report.results if r['step'] == 'C12.2'], [status])

    def golden_pronunciation_notes(self):
        _, notes = plan.load_reference(plan.REFERENCE_FILE)
        return notes

    def test_values_pass_on_the_golden_notes(self):
        report = plan.Report()
        plan.check_pronunciation_notes(report, self.golden_pronunciation_notes(), self.golden_pronunciation_notes())
        values = [r for r in report.results if r['step'] in ('C12.3', 'C12.4', 'C12.5')]
        self.assertEqual(sorted({r['step'] for r in values}), ['C12.3', 'C12.4', 'C12.5'])
        self.assertEqual([r for r in values if r['status'] != 'PASS'], [])

    def test_a_value_missing_one_part_fails(self):
        parts = [
            ('C12.3', '沢山', 'pitch-accent-positions',
             '<li><span style="display:inline;"><span>[</span><span>0</span><span>]</span></span></li>'),
            ('C12.3', '沢山', 'pitch-accents', 'border:1.5px dotted #c83c28;'),
            ('C12.4', 'ありがとう', 'pitch-accents', 'border:1.5px solid #c83c28;'),
            ('C12.4', 'ありがとう', 'phonetic-transcriptions',
             '<i>(<span class="tag" data-details="AuditTag">AuditTag</span>)</i> '),
            ('C12.5', '行く', 'conjugation', '<li>irrealis stem</li>'),
        ]
        for step, first, field, part in parts:
            with self.subTest(step=step, field=field):
                plugin = self.golden_pronunciation_notes()
                target = next(n for n in plugin if n.first == first)
                self.assertIn(part, target.fields[field])
                target.fields[field] = target.fields[field].replace(part, '', 1)
                report = plan.Report()
                plan.check_pronunciation_notes(report, self.golden_pronunciation_notes(), plugin)
                failed = [r for r in report.results if r['step'] == step and r['status'] == 'FAIL']
                self.assertEqual(len(failed), 1)
                self.assertIn('plugin %s' % field, failed[0]['message'])

    def test_a_golden_file_without_appended_loads(self):
        path = os.path.join(tempfile.mkdtemp(), 'reference.json')
        with open(path, 'w', encoding='utf-8') as out:
            json.dump(GOLDEN, out, ensure_ascii=False)
        reference, _ = plan.load_reference(path)
        self.assertEqual(plan.capture_dates(reference), {'captured': '2026-10-21', 'appended': None})

    def test_an_appended_golden_file_names_both_dates(self):
        merged = plan.append_reference(GOLDEN, NEW, '26.9.8.0', '2026-11-20')
        self.assertEqual(plan.capture_dates(merged), {'captured': '2026-10-21', 'appended': '2026-11-20'})


class RunnerProgressTest(unittest.TestCase):
    """The Android runner waits while the dictionary window shows the plugin's progress messages."""

    @staticmethod
    def plugin_string(name):
        path = os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'res', 'values', 'strings.xml')
        with open(path, encoding='utf-8') as file:
            text = file.read()
        return re.search(r'<string name="%s">(.*?)</string>' % name, text).group(1)

    def test_matches_the_plugins_progress_messages(self):
        adding = self.plugin_string('anki_progress_adding').replace('%1$s', 'AuditTest::Sub')
        downloading = self.plugin_string('anki_progress_downloading_audio')
        for status in (adding, downloading, 'to put on top of ' + downloading):
            self.assertTrue(android.PROGRESS_PATTERN.search(status), status)

    def test_does_not_match_a_final_message(self):
        for name in ('anki_note_added_audio_unreachable', 'anki_note_added_images_denied', 'anki_note_already_exists'):
            self.assertIsNone(android.PROGRESS_PATTERN.search(self.plugin_string(name)), name)


class ClearOfButtonTest(unittest.TestCase):
    """Taps on the plugin's dashboard avoid Dokuen's floating button."""

    def dashboard(self, button, field):
        nodes = [button, field]
        stub = types.SimpleNamespace(
            device=types.SimpleNamespace(nodes=lambda: nodes, density=2.625),
            run=types.SimpleNamespace(dokuen=types.SimpleNamespace(floating_button=lambda nodes: button)),
            mine=lambda nodes: [field])
        return stub

    @staticmethod
    def node(bounds, **flags):
        attributes = {'bounds': '[%d,%d][%d,%d]' % bounds}
        attributes.update({flag: 'true' for flag, on in flags.items() if on})
        return android.Node(attributes)

    def test_moves_a_field_tap_off_the_button_along_its_row(self):
        # The Card tags field and the floating button where a run on a Pixel 6 found them.
        field = self.node((107, 1049, 973, 1193), clickable=True)
        button = self.node((222, 965, 378, 1121))
        x, y = android.Dashboard.clear_of_button(self.dashboard(button, field), field, (257, 1121))
        self.assertEqual(y, 1121)
        self.assertTrue(field.left < x < field.right)
        margin = int(8 * 2.625)
        self.assertFalse(button.left - margin <= x <= button.right + margin)

    def test_moves_a_menu_item_tap_off_the_button_within_its_row(self):
        # The Source 1 menu, opened upward, with its (Commons) Lingua Libre item under the button,
        # as on a Pixel 6.
        row = self.node((106, 970, 596, 1096), clickable=True)
        item = self.node((138, 1007, 540, 1060))
        button = self.node((196, 938, 406, 1148))
        x, y = android.Dashboard.clear_of_button(self.dashboard(button, row), item)
        self.assertEqual(y, item.center[1])
        self.assertTrue(row.left < x < row.right)
        margin = int(8 * 2.625)
        self.assertFalse(button.left - margin <= x <= button.right + margin)

    def test_keeps_a_point_the_button_does_not_cover(self):
        field = self.node((107, 1049, 973, 1193), clickable=True)
        button = self.node((222, 300, 378, 456))
        self.assertEqual(android.Dashboard.clear_of_button(self.dashboard(button, field), field, (257, 1121)),
                         (257, 1121))


if __name__ == '__main__':
    unittest.main()
