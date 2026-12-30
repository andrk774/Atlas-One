#!/usr/bin/env python3
"""Compare two Quality491.tsv runs against one bilingual reference per id."""
import argparse
import csv
from pathlib import Path
from statistics import mean
from mul_chrf2 import chrf2


def rows(path):
    with path.open(encoding='utf-8-sig', newline='') as source:
        yield from csv.reader(source, delimiter='\t', quoting=csv.QUOTE_NONE)


def read_scores(path, expected):
    found = {}
    for record in rows(path):
        if record[0] == 'id':
            continue
        idx, code, direction, status, ms, text = record
        key = (idx, code, direction)
        if key not in expected or key in found:
            raise ValueError(f'Unexpected or duplicate row {key} in {path}')
        found[key] = (status, text, chrf2(text, expected[key][1]) if status == 'OK' else 0.0)
    if found.keys() != expected.keys():
        raise ValueError(f'Missing {expected.keys()-found.keys()} in {path}')
    return found


def compare(refs, old, new, output):
    expected = {}
    ids = set()
    for row in rows(refs):
        idx, code, en, local, *credit = row
        if idx == 'id':
            continue
        if not (idx and code and en and local) or idx in ids:
            raise ValueError(f'Duplicate id or incomplete reference {idx}')
        ids.add(idx)
        for direction, src, target in (('from-en', en, local), ('to-en', local, en)):
            expected[idx, code, direction] = (src, target, ' '.join(credit))
    before, after = [read_scores(path, expected) for path in (old, new)]
    with output.open('x', encoding='utf-8-sig', newline='') as out:
        data = csv.writer(out, delimiter='\t', lineterminator='\n', quoting=csv.QUOTE_NONE, quotechar=None)
        data.writerow(['id','code','direction','source','reference','credit','status_before','before',
                       'chrF2_before','status_after','after','chrF2_after','delta'])
        for key, ref in expected.items():
            a, b = before[key], after[key]
            data.writerow([*key,*ref,*a[:2],round(a[2],4),*b[:2],round(b[2],4),round(b[2]-a[2],4)])
    for group in ('all','from-en','to-en'):
        keys = [k for k in expected if group=='all' or k[2]==group]
        scores = [round(mean(x[k][2] for k in keys),2) for x in (before,after)]
        answers = [sum(x[k][0]=='OK' for k in keys) for x in (before,after)]
        diffs = [after[k][2]-before[k][2] for k in keys]
        print(group, len(keys), 'chrF2', *scores, 'OK', *answers, 'higher', sum(d>0 for d in diffs),
              'same', diffs.count(0), 'lower', sum(d<0 for d in diffs))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ('refs','old','new','output'):
        parser.add_argument(key,type=Path)
    args=parser.parse_args()
    compare(**vars(args))
