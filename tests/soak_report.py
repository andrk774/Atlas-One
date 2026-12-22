"""Read-only validation of an Atlas One 24 hour soak. Exit 1 for incomplete evidence."""
import argparse
import csv
import io
from datetime import datetime, timezone
import json
import math
from pathlib import Path
import re


def validate(folder, sha, now):
    state = json.loads((folder / 'status.json').read_text(encoding='utf8'))
    text = (folder / 'samples.csv').read_text(encoding='utf-8-sig')
    table = csv.DictReader(io.StringIO(text), strict=True)
    records = list(table)
    issues = []

    def check(ok, label):
        if not ok:
            issues.append(label)

    check(text.endswith('\n') and len(set(table.fieldnames or [])) == len(table.fieldnames or [])
          and all(None not in row and None not in row.values() for row in records),
          'неполная или повреждённая строка CSV')
    check(state.get('package') == 'ru.atlas.one', 'пакет приложения не подтверждён')
    complete = state.get('status') == 'complete'
    def matches(key):
        if key not in state:
            return None
        return bool(re.fullmatch('[a-f0-9]{64}',sha)) and state[key] == sha

    initial_match, final_match = matches('sha256'), matches('final_sha256')
    check(initial_match and (not complete or final_match), 'SHA-256 не подтверждён')
    check(matches('expected_sha256'), 'нет совпадающей эталонной суммы в журнале')
    check(state.get('target_s') == 86400 and state.get('interval_s') == 120, 'неверный план')
    check(complete, 'прогон не завершён')
    updated = datetime.fromisoformat(state['updated_utc'])
    check(updated <= now, 'время статуса в будущем')
    check(state.get('missed') == 0 and state.get('samples') == len(records) and
          (len(records) == 721 if complete else len(records) <= 721),
          'пропущены замеры')
    if not records:
        return issues + ['нет данных'], {}
    pid = state['pid']
    check(str(pid).isascii() and str(pid).isdigit() and int(pid)>0 and all(row['pid'] == str(pid) for row in records), 'PID изменился')
    check(all(not row['error'] for row in records), 'ошибка замера')
    check(all(row['new_app_anr'] == row['new_app_crash'] == '0' for row in records)
          and not any(n.split(':')[0] == 'ru.atlas.one' for _, _, n in state['events']),
          'сбой или ANR приложения')
    times = [float(r['elapsed_s']) for r in records]
    utc = [datetime.fromisoformat(r['utc']) for r in records]
    start = datetime.fromisoformat(state['started_utc'])
    stale = state.get('status') == 'running' and (
        not 0 <= (now-updated).total_seconds() <= 180 or not 0 <= (now-utc[-1]).total_seconds() <= 180)
    check(not stale, 'нет свежих замеров')
    check(not complete or (utc[-1]-start).total_seconds() >= 86399.999, 'неполные сутки по UTC')
    gaps = [b-a for a, b in zip(times, times[1:])]
    gaps_utc = [(b-a).total_seconds() for a, b in zip([start]+utc, utc)]
    check(0 <= times[0] <= 2 and times[-1] == state['elapsed_s'] and (not complete or times[-1] >= 86400)
          and all(math.isfinite(t) and abs(t-i*120) <= 60 for i, t in enumerate(times)),
          'недостаточная длительность или нарушение интервала')
    check(all(0 < g <= 180 for g in gaps) and 0 <= gaps_utc[0] <= 180 and all(0 < g <= 180 for g in gaps_utc[1:])
          and abs(max([times[0]]+gaps)-state['max_gap_s']) < .01, 'разрыв наблюдения')
    check(0 <= (updated-utc[-1]).total_seconds() <= 240 and
          all(-2 <= (u-start).total_seconds()-t <= 60 for u, t in zip(utc, times)),
          'расхождение времени UTC и таймера')
    pss = [int(row['pss_kib']) for row in records]
    check(min(pss) > 0 and [pss[0], pss[-1], max(pss)] ==
          [state[k+'_pss_kib'] for k in ('first','last','max')], 'ошибка PSS')
    return issues, dict(recorded_status=state.get('status'),
                        effective_status='interrupted' if stale else 'invalid' if complete and issues else state.get('status'),
                        seconds=times[-1], samples=len(records), pid=pid,
                        initial_sha256_matches=initial_match, final_sha256_matches=final_match,
                        target_s=state['target_s'], started_utc=state['started_utc'],
                        remaining_samples=max(0,721-len(records)), last_utc=records[-1]['utc'],
                        max_utc_gap_s=round(max(gaps_utc[1:],default=0),3),
                        anr=sum(int(row['new_app_anr']) for row in records),
                        crashes=sum(int(row['new_app_crash']) for row in records),
                        max_gap_s=round(max(gaps, default=0), 3), emulator=state['emulator'],
                        pss_kib_first_last_max=[pss[0], pss[-1], max(pss)],
                        events=state['events'])


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('folder', type=Path)
    parser.add_argument('sha256')
    args = parser.parse_args()
    try:
        issues, summary = validate(args.folder, args.sha256.lower(), datetime.now(timezone.utc))
    except (OSError, KeyError, ValueError, TypeError, IndexError, AttributeError, csv.Error) as err:
        issues, summary = ['нет полных данных ('+type(err).__name__+')'], {}
    print(json.dumps(dict(valid=not issues, issues=issues, **summary), ensure_ascii=False, indent=2))
    raise SystemExit(1 if issues else 0)
