#!/usr/bin/env python3
"""Compare Blind499 host runs using human judgements keyed to each exact answer.
Use --pending before scoring to emit an anonymized review sheet. No network or dependencies.
"""
import argparse
import csv
from collections import Counter
import hashlib
from pathlib import Path

CASES_SHA = '42e4a2dc7fb3affc9ff4679257c05aee308f10829bbad58f89cce638f89e9575'
FIELDS = ('id', 'answer_id', 'grade', 'note')
GRADES = ('OK', 'PARTIAL', 'ERROR', 'REFUSED')


def rows(path, fields):
    with path.open(encoding='utf-8', newline='') as file:
        reader = csv.DictReader(file, delimiter='\t', quoting=csv.QUOTE_NONE)
        if reader.fieldnames != fields.split():
            raise ValueError(f'{path}: unexpected columns')
        for row in reader:
            if None in row or None in row.values() or not row['id']:
                raise ValueError(f'{path}:{reader.line_num}: malformed row')
            yield row


def unique(items):
    by_id = {}
    for row in items:
        key = row['id']
        if key in by_id:
            raise ValueError(f'Duplicate id {key}')
        by_id[key] = row
    return by_id


def answer_id(row):
    key = '\0'.join((CASES_SHA, row['id'], row['output']))
    return hashlib.sha256(key.encode()).hexdigest()[:20]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('cases', type=Path)
    parser.add_argument('old', type=Path)
    parser.add_argument('new', type=Path, nargs='?')
    parser.add_argument('--review', type=Path, action='append', default=[])
    parser.add_argument('--pending', action='store_true')
    args = parser.parse_args()
    if hashlib.sha256(args.cases.read_bytes().replace(b'\r\n', b'\n')).hexdigest() != CASES_SHA:
        parser.error('Reference file changed')
    cases = unique(rows(args.cases, 'id from to input reference tags invariants'))
    runs = []
    for path in filter(None, (args.old, args.new)):
        run = unique(rows(path, 'id status engine output'))
        if run.keys() != cases.keys():
            parser.error(f'Incomplete or different case set: {path}')
        for row in run.values():
            if not row['status'] or (row['status'] == 'ok') != bool(row['output'].strip()):
                parser.error(f'Inconsistent status in {path}, {row["id"]}')
        runs.append(run)
    reviews = {}
    for path in args.review:
        for row in rows(path, ' '.join(FIELDS)):
            key = (row['id'], row['answer_id'])
            if (row['id'] not in cases or key in reviews or row['grade'] not in GRADES[:3]
                    or not row['note'].strip()):
                parser.error(f'Invalid or duplicate review: {key}')
            reviews[key] = row['grade']
    pending = {}
    for run in runs:
        for case, result in run.items():
            key = case, answer_id(result)
            if result['status'] != 'ok':
                result['grade'] = 'REFUSED'
            elif key in reviews:
                result['grade'] = reviews[key]
            else:
                pending[key] = result['output']
    if args.pending:
        print(*FIELDS, 'input', 'reference', 'invariants', 'output', sep='\t')
        for (case, key), answer in sorted(pending.items(), key=lambda x: x[0][1]):
            row = cases[case]
            print(case, key, '', '', row['input'], row['reference'], row['invariants'], answer, sep='\t')
        return
    if pending:
        parser.error(f'{len(pending)} unreviewed translations. Use --pending to export.')
    groups = {'all': list(cases)}
    for key, row in cases.items():
        groups.setdefault(row['from'] + '→' + row['to'], []).append(key)
        for tag in row['tags'].split(','):
            groups.setdefault(tag, []).append(key)
    print('group', 'run', 'n', *GRADES, sep='\t')
    for name, keys in groups.items():
        for i, run in enumerate(runs):
            counts = Counter(run[k]['grade'] for k in keys)
            print(name, ('old', 'new')[i], len(keys), *(counts[g] for g in GRADES), sep='\t')
    if len(runs) == 2:
        old, new = runs
        print('id', 'old', 'new', 'old_engine', 'new_engine', sep='\t')
        for case in cases:
            a, b = old[case], new[case]
            if a != b:
                print(case, a['grade'], b['grade'], a['engine'], b['engine'], sep='\t')
        for grade in GRADES:
            gained = [k for k in cases if old[k]['grade'] != grade and new[k]['grade'] == grade]
            lost = [k for k in cases if old[k]['grade'] == grade and new[k]['grade'] != grade]
            print(grade, 'gained', ','.join(gained) or '-', 'lost', ','.join(lost) or '-', sep='\t')


if __name__ == '__main__':
    main()
