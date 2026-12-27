"""Report a separate app-only interval, retaining the unmodified strict boot verdict."""
from pathlib import Path
import json
import sys
import preparation
import review
import launch


def audited_baseline(folder, meta, state):
    if (meta.get('acceleration')!='software' or meta.get('boot_verdict')!='failed'
        or meta.get('boot_anr') is not True or meta.get('boot_error')
        or state.get('scope')!='app_only_after_failed_boot'):
        raise ValueError('no explicit scope')
    pid=meta['system_ui_pid']
    initial=(folder/'boot-events.log').read_text()
    event=preparation.baseline(initial, pid)
    if meta['app_only_baseline']!=event or state['system_events_before']!=[event]:
        raise ValueError('inconsistent pre-install event')
    for name in ('initial','settling-0','settling-1','settling-2','before-install','postinstall'):
        preparation.unchanged((folder/(name+'.log')).read_text(),initial)
        focus=(folder/(name+'-focus.log')).read_text()
        window,actual=focus.rsplit('\nPID ',1)
        launch.ready(window,'',pid,actual.strip())
    beats=[json.loads(row) for row in (folder/'heartbeat.jsonl').read_text().splitlines()]
    a,b=[next(beat for beat in beats if beat['stage']==k) for k in ('checking_recovery','installing')]
    wall=(review.dt(b['updated_utc'])-review.dt(a['updated_utc'])).total_seconds()
    delta=b['monotonic_s']-a['monotonic_s']
    if (min(wall,delta)<120 or abs(wall-delta)>60 or not all(
            entry['boot_id']==meta['boot_id'] and entry['emulator_pid']==meta['emulator_pid']
            and entry['emulator_exit'] is None for entry in (a,b))
            or review.dt(b['updated_utc'])>=review.dt(state['started_utc'])):
        raise ValueError('unconfirmed stabilization before install')
    return round(delta,3)


def assess(folder):
    strict=review.check(folder)
    result={'strict_audit':strict, 'app_idle':strict['verdict'], 'scope':'standard'}
    if 'failed boot' not in strict['errors']:
        return result
    result.update(scope='app_only_after_failed_boot',app_idle='invalid')
    try:
        meta=json.loads((folder/'supervisor.json').read_text())
        state=json.loads((folder/'status.json').read_text())
        result['pre_install_stabilization_s']=audited_baseline(folder,meta,state)
        if strict['errors']!=['failed boot']:
            return result
        result['app_idle']={'running':'running','complete':'complete'}.get(state['status'],'invalid')
    except (ValueError,RuntimeError,OSError,TypeError,KeyError,StopIteration) as exc:
        result['preparation_error']=str(exc) or type(exc).__name__
    return result


if __name__=='__main__':
    data=assess(Path(sys.argv[1]))
    print(json.dumps(data,ensure_ascii=False,indent=2))
    sys.exit(1 if data['app_idle']=='invalid' else 0)
