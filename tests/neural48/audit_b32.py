"""Cross-check the B32 report and an optional replay without Android or network access."""
import argparse
import csv
from collections import Counter
from pathlib import Path

DATA = Path(__file__).resolve().parents[2] / 'docs' / '0.49.18-b32'
GRADES = ('OK', 'PARTIAL', 'ERROR', 'REFUSED')


def rows(path, ids):
    with path.open(encoding='utf-8', newline='') as stream:
        result = list(csv.DictReader(stream, delimiter='\t', quoting=csv.QUOTE_NONE))
    if [row['id'] for row in result] != ids:
        raise ValueError(f'{path}: missing, repeated or out-of-order samples')
    return {row['id']: row for row in result}


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--replay', type=Path, help='TSV output of run_blind499.sh')
    args = cli.parse_args()
    groups = {'B31': (24, 0, 0, 0), 'C32': (23, 1, 0, 0), 'D32': (14, 4, 6, 0)}
    graded = [f'{group}-{n:02}' for group in groups for n in range(1, 25)]
    ids = graded + [f'G{n}' for n in range(1, 17)]
    inputs = rows(DATA / 'examples.tsv', ids)
    outputs = rows(DATA / 'expected.tsv', ids)
    scores = rows(DATA / 'assessment.tsv', graded)
    counts = {group: Counter() for group in groups}
    for key, sample in inputs.items():
        if any(sample[field] != '-' for field in ('reference', 'tags', 'invariants')):
            raise ValueError(f'{key}: unexpected hints in model input')
        if outputs[key]['status'] != 'ok' or not outputs[key]['output'].strip():
            raise ValueError(f'{key}: invalid recorded output')
        if key not in scores:
            continue
        score = scores[key]
        direction = f"{sample['from']} → {sample['to']}".upper()
        if score['source'] != sample['input'] or score['direction'] != direction:
            raise ValueError(f'{key}: source mismatch')
        if any(score[field] != outputs[key][field] for field in ('output', 'engine')):
            raise ValueError(f'{key}: output mismatch')
        grade = max(score['a'], score['b'], key=GRADES.index)
        if grade != score['grade']:
            raise ValueError(f'{key}: inconsistent grade')
        counts[key.split('-')[0]][grade] += 1
    for group, summary in groups.items():
        if tuple(counts[group][grade] for grade in GRADES) != summary:
            raise ValueError(f'{group}: totals disagree with the published report')
        print(group, dict(counts[group]))
    if args.replay:
        actual = rows(args.replay, ids)
        for key in ids:
            if actual[key] != outputs[key]:
                raise ValueError(f'{key}: replay mismatch')
        print(f'Replay matched all {len(ids)} outputs')


if __name__ == '__main__':
    main()
