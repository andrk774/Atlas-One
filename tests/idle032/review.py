"""Read-only audit of one attempt. Never join different runs or update raw logs."""
import csv
from datetime import datetime, timezone
import io
import json
import math
from pathlib import Path
import sys
from checkpoint import validate
from launch import VERSION, VERSION_CODE, EXPECTED, SERIAL, AVD
from observe import GOAL, STEP, PKG

TOTAL = GOAL // STEP + 1


def dt(text):
    stamp = datetime.fromisoformat(text)
    if stamp.tzinfo is None:
        raise ValueError('missing UTC offset')
    return stamp


def boot_id():
    return Path('/proc/sys/kernel/random/boot_id').read_text().strip()


def alive(pid, keyword):
    try:
        return int(pid) > 0 and keyword.encode() in Path(f'/proc/{int(pid)}/cmdline').read_bytes()
    except (OSError, TypeError, ValueError):
        return False


def check(folder, instant=None):
    clock = instant or datetime.now(timezone.utc)
    errors = []

    def require(ok, reason):
        if not ok and reason not in errors:
            errors.append(reason)
        return ok

    def read_json(filename):
        try:
            value = json.loads((folder / filename).read_text())
            if isinstance(value, dict):
                return value
        except (OSError, ValueError):
            pass
        require(False, 'missing or corrupt ' + filename)
        return {}

    meta = read_json('supervisor.json')
    s = read_json('status.json')
    try:
        table = (folder / 'samples.csv').read_text()
        if table and not table.endswith('\n'):
            require(False, 'incomplete last CSV line')
            table = table[:table.rfind('\n') + 1]
        rows = list(csv.DictReader(io.StringIO(table)))
    except (OSError, ValueError, csv.Error):
        rows = []
        require(False, 'missing or corrupt samples.csv')

    require(not meta.get('boot_anr') and not meta.get('boot_error') and not s.get('system_events_before'), 'failed boot')
    require(s.get('version') == meta.get('version') == VERSION, 'wrong version')
    require(EXPECTED and len(EXPECTED)==64, 'missing APK hash')
    events=s.get('events',[])
    if not isinstance(events,list) or not all(isinstance(e,list) and len(e)==3 and all(isinstance(x,str) for x in e) for e in events):
        require(False,'malformed events')
        events=[]
    require(not any(a[2] in ('com.android.systemui','system_server') for a in events), 'system event')
    finished = s.get('status') == 'complete'
    reason = s.get('reason') or meta.get('reason')
    require(finished or s.get('status') == 'running', reason or 'run incomplete')
    require(meta.get('serial') == s.get('serial') == SERIAL and
            s.get('package') == PKG and s.get('sha256') == s.get('expected_sha256') == EXPECTED and
            s.get('target_s') == GOAL and s.get('interval_s') == STEP and
            s.get('expected_samples') == TOTAL, 'identity')
    require(s.get('android') == '9' and s.get('abi') == 'x86' and s.get('emulator') is True, 'wrong Android')
    require(s.get('samples') == len(rows) and 1 <= len(rows) <= TOTAL and s.get('missed') == 0,
            'sample count or errors')
    require(s.get('events_before_for_app') == 0, 'app event at start')
    require(str(s.get('pid', '')).isdigit() and int(s['pid']) > 0, 'missing app PID')
    require(s.get('app_anr') == s.get('app_crash') == 0 and
            not any(a[2].split(':')[0] == PKG for a in events), 'app event')
    require(meta.get('expected_sha256') == EXPECTED, 'supervisor identity')

    def age_of(obj):
        try:
            return (clock - dt(obj['updated_utc'])).total_seconds()
        except (ValueError, TypeError, KeyError):
            return None

    age = age_of(s)
    ctrl_age = age_of(meta)
    missing_workers = []
    if not finished:
        require(age is not None and 0 <= age <= 180, 'stale status')
        require(meta.get('stage') == 'monitoring' and ctrl_age is not None and
                0 <= ctrl_age <= 90, 'stale supervisor')
        require(meta.get('boot_id') == boot_id(), 'host restarted')
        for pid, keyword in [(meta.get('host_pid'), 'launch.py'), (meta.get('emulator_pid'), AVD),
                             (s.get('observer_pid'), 'observe.py')]:
            if not require(alive(pid, keyword), 'missing ' + keyword):
                missing_workers.append(keyword)
    else:
        require(s.get('final_sha256') == EXPECTED and meta.get('stage') == 'complete',
                'final signature or supervisor')

    # Recompute only the continuous good prefix, even if a subsequent record is damaged.
    start = None
    try:
        start = dt(s['started_utc'])
        require(abs((dt(s['due_utc']) - start).total_seconds() - GOAL) < 1, 'deadline')
    except (ValueError, KeyError, TypeError):
        require(False, 'invalid start or deadline')
    mem = []
    previous = None
    last = None
    maximum = [0., 0., 0.]
    anr = crashes = unfocused = 0
    for i, row in enumerate(rows):
        try:
            stamp = dt(row['utc'])
            elapsed, wall = float(row['elapsed_s']), float(row['wall_s'])
            pss = int(row['pss_kib'])
            new_anr, new_crash = int(row['new_app_anr']), int(row['new_app_crash'])
            utc = (stamp - start).total_seconds()
            if None in row or any(x is None for x in row.values()):
                raise ValueError('partial row')
        except (ValueError, TypeError, KeyError, OverflowError):
            require(False, 'invalid CSV row ' + str(i + 1))
            break
        anr += new_anr
        crashes += new_crash
        if not require(not row['error'] and row['pid'] == s.get('pid') and pss > 0
                       and row['in_foreground'] in ('0', '1'), 'PID changed or sample failed'):
            break
        if not require(new_anr == new_crash == 0, 'app event'):
            break
        if not require(i < TOTAL and all(math.isfinite(x) and x >= 0 and abs(x - i * STEP) <= 60
                                        for x in (elapsed, wall, utc)) and
                       abs(utc - wall) <= 1 and abs(utc - elapsed) <= 60 and
                       (i > 0 or max(elapsed, wall, utc) < 1), 'schedule drift'):
            break
        if previous:
            gaps = (round(elapsed - previous[0], 3), (stamp - previous[1]).total_seconds(),
                    round(wall - previous[2], 3))
            if not require(all(0 < x <= 180 for x in gaps), 'observation gap'):
                break
            maximum = list(map(max, maximum, gaps))
        previous = elapsed, stamp, wall
        last = row
        mem.append(pss)
        unfocused += int(row['in_foreground'] == '0')

    confirmed = previous[0] if previous else None
    if mem:
        require(confirmed == s.get('elapsed_s') and previous[2] == s.get('wall_s'), 'elapsed')
        require((mem[0], mem[-1], max(mem)) ==
                (s.get('first_pss_kib'), s.get('last_pss_kib'), s.get('max_pss_kib')), 'memory')
        require(unfocused == s.get('samples_not_foreground', 0) and
                int(last['in_foreground']) == s.get('last_foreground'), 'focus counters')
        if not finished:
            require(0 <= (clock - previous[1]).total_seconds() <= 180, 'stale sample')
    if finished:
        require(len(mem) == TOTAL and confirmed >= GOAL and
                (previous[1] - start).total_seconds() >= GOAL - 0.001, '24 h not observed')

    trace = []
    checkpoint_ok=validate(folder,s,rows)
    require(checkpoint_ok,'checkpoint mismatch')
    require(s.get('format')==meta.get('format')==3 and
            s.get('version_code')==meta.get('version_code')==VERSION_CODE,'wrong protocol or version code')
    require(meta.get('source_sha256')==EXPECTED and
            (not finished or meta.get('final_source_sha256')==EXPECTED),'reference APK changed or not verified')
    if finished:
        require(previous is not None and previous[2]>=GOAL-0.001,'wall time too short')
        require(not unfocused,'lost foreground')
    if meta.get('format') in (2,3):
        require(meta.get('observer_pid') == s.get('observer_pid') and
                bool(s.get('observer_pid')), 'observer identity')
        require((round(maximum[0], 3), round(maximum[1], 3)) ==
                (s.get('max_gap_s'), s.get('max_wall_gap_s')), 'gap counters')
        try:
            for line in (folder / 'heartbeat.jsonl').read_text().splitlines():
                beat = json.loads(line)
                require(beat['boot_id'] == meta['boot_id'] and beat['host_pid'] == meta['host_pid'],
                        'different supervisor or boot')
                if beat['stage'] == 'monitoring':
                    require(beat['emulator_exit'] is None and beat['observer_exit'] in (None,0),
                            'monitoring process exited')
                    require(beat['emulator_pid'] == meta['emulator_pid'] and
                            beat['observer_pid'] == meta['observer_pid'], 'worker identity changed')
                    if trace:
                        seconds = (dt(beat['updated_utc']) - dt(trace[-1]['updated_utc'])).total_seconds()
                        delta = beat['monotonic_s'] - trace[-1]['monotonic_s']
                        require(0 < seconds <= 180 and 0 < delta <= 180 and abs(seconds-delta) <= 60,
                                'supervisor gap')
                    trace.append(beat)
            require(bool(trace), 'no monitoring heartbeat')
            if finished:
                terminal = bool(trace) and beat['stage'] == 'complete'
                require(terminal and beat.get('observer_exit') == 0 and beat.get('samples') == TOTAL
                        and beat.get('emulator_exit') is None and beat.get('emulator_pid') == meta['emulator_pid']
                        and beat.get('observer_pid') == meta['observer_pid'], 'no terminal heartbeat')
                if terminal and start and previous:
                    end = dt(beat['updated_utc'])
                    seconds = (end - dt(trace[-1]['updated_utc'])).total_seconds()
                    delta = beat['monotonic_s'] - trace[-1]['monotonic_s']
                    require(dt(trace[0]['updated_utc']) <= start and previous[1] <= end <= clock and
                            0 < seconds <= 180 and 0 < delta <= 180 and abs(seconds-delta) <= 60,
                            'incomplete supervisor history')
        except (OSError, TypeError, ValueError, KeyError):
            require(False, 'missing or corrupt heartbeat')

    boot_events=set()
    for name in ('boot-events','initial','settling-0','settling-1','settling-2','before-install','postinstall'):
        try:
            boot_events.update(line for line in (folder/(name+'.log')).read_text().splitlines()
                               if 'am_anr' in line or 'am_crash' in line)
        except FileNotFoundError:pass
    require(not boot_events,'failed boot')
    verdict = 'invalid' if errors else ('complete' if finished else 'running')
    interrupted = bool(missing_workers) or s.get('status') == 'interrupted' or meta.get('stage') == 'failed' or (
        not finished and any(e in errors for e in ('stale status', 'stale supervisor', 'host restarted',
                                                    'stale sample', 'supervisor gap', 'observation gap')))
    return dict(verdict=verdict, missing_workers=missing_workers, checkpoint_ok=checkpoint_ok, boot_log_events=sorted(boot_events),
                version_code=s.get('version_code'), source_sha256=meta.get('source_sha256'),
                final_source_sha256=meta.get('final_source_sha256'),
                system_events=[a for a in events if a[2] in ('system_server','com.android.systemui')],
                app_events=[a for a in events if a[2].split(':')[0]==PKG], effective_status='interrupted' if interrupted else verdict,
                errors=errors, status_recorded=s.get('status'), recorded_reason=reason,
                supervisor_reason=meta.get('reason') or None,
                sha256=s.get('sha256'), final_sha256=s.get('final_sha256'), pid=s.get('pid'),
                samples=len(rows), confirmed_samples=len(mem), expected_samples=TOTAL,
                remaining_samples=TOTAL-len(mem), elapsed_s=confirmed,
                last_confirmed_utc=last['utc'] if last else None,
                age_s=round(age, 2) if age is not None else None,
                max_gap_s=maximum[0], max_wall_gap_s=round(maximum[1], 3),
                max_utc_gap_exact_s=maximum[1], first_pss=mem[0] if mem else None,
                last_pss=mem[-1] if mem else None, max_pss=max(mem, default=None),
                anr=anr, crashes=crashes, not_foreground=unfocused,
                system_events_before=s.get('system_events_before'), due_utc=s.get('due_utc'),
                supervisor_updated=meta.get('updated_utc'), heartbeat_count=len(trace))


if __name__ == '__main__':
    try:
        result = check(Path(sys.argv[1]))
    except Exception as e:
        result = dict(verdict='invalid', error=str(e))
    print(json.dumps(result, indent=2, ensure_ascii=False))
    sys.exit(1 if result['verdict'] == 'invalid' else 0)
