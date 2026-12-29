#!/usr/bin/env python3
"""Reproduce directional sentence chrF2 means from OpusCheck.java output.

Run python3 -B mul_chrf2.py in any directory. No packages are required.
The script reads mul.tsv beside this file and writes mul_chrf2.tsv there.
Each row is an independent translation in each direction. back_* translates
the human source, never the output of out_*. This is not a round-trip test.

chrF2 on a 0–100 scale, case sensitive, no whitespace or word n-grams.
Average precision and recall over effective character orders 1 through 6
before applying F-beta with beta=2. No Unicode or punctuation normalization.
The final rows are arithmetic means of sentence scores including failures
as zeros. Each language has five items, so language means have equal weight.
"""
from collections import Counter
import csv
from pathlib import Path
from statistics import mean

import sys
ROOT = Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).resolve().parents[2]/"docs/0.49"
CODES = 'ab br chm cv fy hil hsb la lzh rom sr-Latn to ty'.split()
DIRECTIONS = (('en-mul', 'out', 'source'), ('mul-en', 'back', 'english'))


def error(hyp):
    text = hyp.strip()
    return not text or text.startswith('ERR') or text in ('NO_TAG', 'UNKNOWN')


def chrf2(hyp, ref):
    if error(hyp):
        return 0.0
    hyp, ref = (''.join(s.split()) for s in (hyp, ref))
    order = min(6, len(hyp), len(ref))
    if not order:
        return 0.0
    precision = recall = 0.0
    for n in range(1, order + 1):
        h, r = (Counter(s[i:i+n] for i in range(len(s) - n + 1)) for s in (hyp, ref))
        common = sum((h & r).values())
        precision += common / (len(hyp) - n + 1)
        recall += common / (len(ref) - n + 1)
    precision /= order
    recall /= order
    return 500 * precision * recall / (4 * precision + recall) if precision + recall else 0.0


def evaluate(rows):
    yield ('direction', 'code', 'n', 'chrF2_048', 'chrF2_049', 'delta_049_minus_048',
           'better', 'equal', 'worse', 'errors_048', 'errors_049')
    for direction, prefix, ref in DIRECTIONS:
        for code in CODES + ['MEAN']:
            batch = [r for r in rows if code == 'MEAN' or r['code'] == code]
            cols = [prefix + suffix for suffix in ('_048', '_049')]
            old, new = ([chrf2(r[col], r[ref]) for r in batch] for col in cols)
            errors = [sum(error(r[col]) for r in batch) for col in cols]
            changes = [round(b - a, 10) for a, b in zip(old, new)]
            yield (direction, code, len(batch), f'{mean(old):.6f}', f'{mean(new):.6f}',
                   f'{mean(new) - mean(old):+.6f}', sum(d > 0 for d in changes),
                   changes.count(0), sum(d < 0 for d in changes), *errors)


def main():
    assert chrf2('п р и в е т', 'привет') == 100 and chrf2('A', 'a') == 0
    assert all(chrf2(x, x) == 0 for x in ('ERR', 'ERROR_Exception', 'UNKNOWN', 'NO_TAG', ''))
    assert abs(chrf2('aa', 'aaa') - 500 * (7/12) / (4 + 7/12)) < 1e-10
    with (ROOT / 'mul.tsv').open(encoding='utf-8', newline='') as src:
        reader = csv.DictReader(src, delimiter='\t', quoting=csv.QUOTE_NONE)
        if reader.fieldnames != 'code source english out_048 back_048 out_049 back_049'.split():
            raise ValueError('Unexpected OpusCheck column names')
        rows = list(reader)
    if Counter(r['code'] for r in rows) != Counter({c: 5 for c in CODES}):
        raise ValueError('Expected 5 rows for each of the 13 experimental codes')
    if any(None in r or None in r.values() or not r['source'].strip() or not r['english'].strip() for r in rows):
        raise ValueError('Malformed row or empty reference')
    result = list(evaluate(rows))
    with (ROOT / 'mul_chrf2.tsv').open('w', encoding='utf-8', newline='') as out:
        csv.writer(out, delimiter='\t', lineterminator='\n').writerows(result)
    for row in result:
        if row[1] == 'MEAN':
            print(*row, sep='\t')


if __name__ == '__main__':
    main()
