"""Read-only validation of an Atlas One 24 hour soak. Exit 1 for incomplete evidence."""
import argparse
import csv
from datetime import datetime, timezone
import json
import math
from pathlib import Path
import re


def validate(folder, sha, now):
    state = json.loads((folder / 'status.json').read_text(encoding='utf8'))
    with (folder / 'samples.csv').open(encoding='utf8', newline='') as f:
        records = list(csv.DictReader(f))
    issues = []

    def check(ok, label):
        if not ok:
            issues.append(label)

    check(state.get('package') == 'ru.atlas.one', 'другое приложение')
    complete = state.get('status') == 'complete'
    check(re.fullmatch('[a-f0-9]{64}', sha) and
          state.get('expected_sha256') == state.get('sha256') == sha and
          (not complete or state.get('final_sha256') == sha), 'SHA-256 не подтверждён')
    check(state.get('target_s') == 86400 and state.get('interval_s') == 120, 'неверный план')
    check(complete, 'прогон не завершён')
    updated = datetime.fromisoformat(state['updated_utc'])
    if state.get('status') == 'running':
        check(0 <= (now-updated).total_seconds() <= 180, 'нет свежих замеров')
    check(state.get('missed') == 0 and state.get('samples') == len(records) and
          (len(records) == 721 if complete else len(records) <= 721),
          'пропущены замеры')
    if not records:
        return issues + ['нет данных'], {}
    pid = state['pid']
    check(str(pid).isdigit() and all(row['pid'] == str(pid) for row in records), 'PID изменился')
    check(all(not row['error'] for row in records), 'ошибка замера')
    check(all(row['new_app_anr'] == row['new_app_crash'] == '0' for row in records)
          and not any(n.split(':')[0] == 'ru.atlas.one' for _, _, n in state['events']),
          'сбой или ANR приложения')
    times = [float(r['elapsed_s']) for r in records]
    utc = [datetime.fromisoformat(r['utc']) for r in records]
    start = datetime.fromisoformat(state['started_utc'])
    gaps = [b-a for a, b in zip(times, times[1:])]
    gaps_utc = [(b-a).total_seconds() for a, b in zip([start]+utc, utc)]
    check(0 <= times[0] <= 2 and times[-1] == state['elapsed_s'] and (not complete or times[-1] >= 86400)
          and all(math.isfinite(t) and abs(t-i*120) <= 60 for i, t in enumerate(times)),
          'недостаточная длительность или нарушение интервала')
    check(all(0 < g <= 180 for g in gaps) and all(0 <= g <= 180 for g in gaps_utc)
          and abs(max([times[0]]+gaps)-state['max_gap_s']) < .01, 'разрыв наблюдения')
    check(0 <= (updated-utc[-1]).total_seconds() <= 240 and
          all(-2 <= (u-start).total_seconds()-t <= 60 for u, t in zip(utc, times)),
          'расхождение времени UTC и таймера')
    pss = [int(row['pss_kib']) for row in records]
    check(min(pss) > 0 and [pss[0], pss[-1], max(pss)] ==
          [state[k+'_pss_kib'] for k in ('first','last','max')], 'ошибка PSS')
    return issues, dict(seconds=times[-1], samples=len(records), pid=pid,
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
