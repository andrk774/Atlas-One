"""Audit the saved judgments or a replay. A new translation needs a fresh judgment."""
from collections import Counter
import csv
import hashlib
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
RATINGS = ('OK', 'PARTIAL', 'ERROR', 'REFUSED')
SETS = {'dialogues':24,'reserve':16,'earlier':50,'variants':16,'round1':24,'holdout':24}


def rows(path, header):
    result = {}
    with path.open(encoding='utf-8', newline='') as stream:
        reader = csv.DictReader(stream, delimiter='\t', quoting=csv.QUOTE_NONE)
        if reader.fieldnames != header.split():
            raise ValueError(f'Invalid columns in {path}')
        for row in reader:
            key = row['id']
            if not key or key in result or None in row or None in row.values():
                raise ValueError(f'Invalid or duplicate ID {key} in {path}')
            result[key] = row
    return result


def fingerprint(case, result):
    fields = [case[k] for k in ('id','from','to','input','reference','tags','invariants')]
    fields += [result[k] for k in ('status','output')]
    return hashlib.sha256('\0'.join(fields).encode('utf-8')).hexdigest()


def audit(before, after):
    cases = rows(HERE/'cases.tsv', 'id from to input reference tags invariants')
    notes = rows(HERE/'grades.tsv', 'id group before_sha before_grade after_sha after_grade reason')
    if cases.keys() != notes.keys() or Counter(x['group'] for x in notes.values()) != SETS:
        raise ValueError('Missing or extra cases')
    scores = Counter()
    unknown = []
    for version, path in [('before',before),('after',after)]:
        result = rows(path,'id status engine output')
        if cases.keys() != result.keys():
            raise ValueError(f'ID mismatch in {path}')
        for key, case in cases.items():
            item, label = result[key], notes[key]
            grade = label[version+'_grade']
            if fingerprint(case, item) != label[version+'_sha']:
                unknown.append((version,key))
                continue
            if grade not in RATINGS or not label['reason'] or (item['status']=='ok') != bool(item['output']) or (grade=='REFUSED') != (item['status']!='ok'):
                raise ValueError(f'Invalid judgment {version} {key}')
            scores[label['group'],version,grade] += 1
    if unknown:
        raise ValueError(f'New judgment needed for {unknown}')
    for group, size in SETS.items():
        for version in ['before','after']:
            counts = [scores[group, version, g] for g in RATINGS]
            print(group,version,size,*(f'{g}={n}' for g,n in zip(RATINGS,counts)))


if __name__ == '__main__':
    if len(sys.argv) > 2:
        raise SystemExit('Usage: python3 score.py [new-run.tsv]')
    audit(HERE/'baseline.tsv',Path(sys.argv[1]) if len(sys.argv)==2 else HERE/'result.tsv')
