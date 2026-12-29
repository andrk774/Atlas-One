"""Validate RunAudit logs against the checked-in test tree and the 19-section launcher."""
import csv
from pathlib import Path
import re
import sys

root = Path(__file__).resolve().parents[1]
test = root / 'app/src/test/java'
logs = Path(sys.argv[1])
expected = {'.'.join(path.relative_to(test).with_suffix('').parts) for path in test.rglob('*.java')}
groups = {}
for line in (logs/'classes.txt').read_text().splitlines():
    group, name = line.split()
    groups.setdefault(group, []).append(name)
assert {x for group in groups.values() for x in group} == expected
assert sum(map(len, groups.values())) == len(expected)
rows = []
for group, members in groups.items():
    data = (logs/(group+'.log')).read_text(errors='replace')
    summary = re.findall(r'^DONE (\d+) passed 0 failed 0 skipped, JUnit failures 0$', data, re.M)
    cases = [x.split('\t') for x in data.splitlines() if x.startswith('CASE\t')]
    assert summary == [str(len(cases))] and cases, (group, summary, len(cases))
    assert set(members) == {x[2] for x in cases}, (group, set(members) ^ {x[2] for x in cases})
    for _, status, name, method in cases:
        assert status == 'PASS', (name, method)
        rows.append((group, name, method, status))
    print(group, len(cases))

seen = {(name, method) for _, name, method, _ in rows}
assert len(seen) == len(rows)
sections = re.findall(r'^    ([A-Z]+)\("([^"]+)"', (root/'app/src/main/java/ru/atlas/one/Section.java').read_text(), re.M)
assert len(sections) == 19
package = 'ru.atlas.one.'
apis = list(range(26,37))
themes = ('light','dark','black')
for version in apis:
    name = package + ('OneTest' if version == 35 else f'Api{version}Test')
    for method in ['phone','narrow','tablet','landscape','shortcuts'] + ['open'+code for code, _ in sections]:
        assert (name, method) in seen, (name, method)
for key, label in sections:
    for theme in themes:
        assert (package+'ThemeAudit', theme+'_'+key) in seen, (theme, key)

with (logs/'results.csv').open('w', encoding='utf-8-sig', newline='') as stream:
    out = csv.writer(stream, delimiter=';')
    out.writerow(['Группа','Класс','Сценарий','Итог'])
    out.writerows(sorted(rows))
print(f'{len(rows)} passed, {len(expected)} classes. {len(sections)} sections x {len(apis)} API levels. '
      f'{len(themes)*len(sections)} theme checks at API 35.')
