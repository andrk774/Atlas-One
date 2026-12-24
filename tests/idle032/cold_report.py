"""Independently check signed-off Android 9 cold boot evidence. No ADB access."""
import json
from pathlib import Path
import re
import sys
from uuid import UUID

import launch

CHECKS = ('initial', 'settling-0', 'settling-1', 'settling-2', 'before-install')


def check(path):
    state = json.loads((path/'supervisor.json').read_text())
    if not isinstance(state, dict) or any(state.get(k) != v for k,v in (
        ('stage','boot_passed'), ('acceleration','kvm'), ('boot_verdict','passed')
    )) or state.get('boot_anr') is not False:
        raise ValueError('Нет подтверждения чистого старта KVM')
    guest = UUID(str(state.get('guest_boot_id')))
    if not guest.int:
        raise ValueError('Пустой идентификатор загрузки')
    pid = ''
    for tag in CHECKS:
        events = (path/(tag+'.log')).read_text()
        focus = (path/(tag+'-focus.log')).read_text()
        matches = re.findall(r'^PID ([1-9]\d*)$', focus, re.MULTILINE)
        if len(matches) != 1:
            raise ValueError('Нет однозначного PID System UI')
        pid = pid or matches[0]
        launch.ready(focus, events, pid, matches[0])
    return str(guest),pid


def audit(root):
    seen = set()
    rows = []
    for number in range(1,5):
        try:
            guest,pid = check(root/str(number))
            if guest in seen:
                raise ValueError('Повтор идентификатора загрузки')
            seen.add(guest)
            rows.append(f'{number}. Пройдена · System UI PID {pid} · {guest}')
        except (OSError, ValueError, RuntimeError, TypeError) as exc:
            rows.append(f'{number}. Не засчитана · {exc}')
    return len(seen) == 4, rows


if __name__ == '__main__':
    root = Path(sys.argv[1])
    passed, rows = audit(root)
    report = '# Android 9 x86 · четыре запуска до установки приложения\n\n'+'\n'.join(rows)+'\n'
    print(report)
    (root/'cold-review.md').write_text(report)
    sys.exit(0 if passed else 1)
