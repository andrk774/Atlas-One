"""Verify one real run_blind499 replay against unchanged B32 fixtures and new regressions."""
import argparse
import csv
from pathlib import Path

DOCS = Path(__file__).resolve().parents[2] / 'docs'
BASE = DOCS / '0.49.18-b32'
NEW = DOCS / '0.49.18-context'


def read(path, column):
    data = {}
    with path.open(encoding='utf-8', newline='') as stream:
        for row in csv.DictReader(stream, delimiter='\t', quoting=csv.QUOTE_NONE):
            sample = row['id']
            if not sample or sample in data or not row[column] or None in row:
                raise ValueError(f'{path}: invalid or duplicate row {sample!r}')
            if 'status' in row and row['status'] != 'ok':
                raise ValueError(f"{path}: {sample} returned {row['status']}")
            data[sample] = row[column]
    return data


def check(replay):
    known = read(BASE / 'expected.tsv', 'output')
    graded = read(BASE / 'assessment.tsv', 'grade')
    retained = {k for k, grade in graded.items() if grade != 'OK'}
    fresh = read(NEW / 'examples.tsv', 'input')
    expected = read(NEW / 'regressions.tsv', 'expected')
    if len(known) != 88 or len(retained) != 11 or len(fresh) != 24 or set(expected) != retained | set(fresh):
        raise ValueError('Fixture coverage changed')
    actual = read(replay, 'output')
    if list(actual) != list(known) + list(fresh):
        raise ValueError('Missing, extra or reordered samples')
    errors = [k for k, value in actual.items() if value != expected.get(k, known.get(k))]
    if errors:
        raise ValueError('Review changed translations for ' + ', '.join(errors))
    print('Matched 112 regression outputs (77 unchanged, 11 corrected, 24 additional).')


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('replay', type=Path)
    check(cli.parse_args().replay)
