#!/usr/bin/env python3
"""Score Quality491 text pairs. Run with CHECKS [--candidate raw0491.tsv]."""
import argparse
from collections import Counter
import csv
from math import ceil
from pathlib import Path
import re
from statistics import mean, median

from mul_chrf2 import chrf2, error

ASSETS = Path(__file__).resolve().parents[2] / 'app/src/main/assets'
DIRECTIONS = {'from-en': 'из английского', 'to-en': 'на английский'}
BASE, NEW = '0.49', '0.49.1'


def rows(path, header):
    with path.open(encoding='utf-8-sig', newline='') as f:
        data = csv.DictReader(f, delimiter='\t', quoting=csv.QUOTE_NONE)
        if data.fieldnames != header.split():
            raise ValueError(f'{path}: unexpected header')
        for row in data:
            if None in row or None in row.values():
                raise ValueError(f'{path}:{data.line_num}: incomplete or malformed row')
            yield row


def engine(tag):
    if tag.startswith('~'):
        return 'MADLAD'
    if tag.startswith('+b:'):
        return 'OPUS Bible'
    if tag.startswith('+p:'):
        return 'OPUS pair'
    return 'OPUS mul' if tag.startswith('+') else 'NLLB'


def references(path):
    routes = {}
    for line in (ASSETS / 'neural48/routes.tsv').read_text(encoding='utf-8').splitlines():
        code, tag, kind, _ = line.split('\t', 3)
        if tag not in ('-', 'eng_Latn'):
            routes[code] = (tag, kind)
    result = {}
    for row in rows(path, 'id code english reference credit'):
        i, code, credit = int(row['id']), row['code'], row['credit']
        if i in result or not all(v.strip() for v in row.values()):
            raise ValueError(f'Duplicate id or missing reference at {i}')
        tag, kind = routes[code]
        source = credit.split(' ')[0]
        if (i > 203) != (source == 'Atlas') or (i > 203 and code != 'ru'):
            raise ValueError(f'Unexpected supplementary item {i}')
        links = re.findall(r' · (\d+) ', credit) if source == 'Tatoeba' else []
        if source == 'Tatoeba' and len(links) != 2:
            raise ValueError(f'Incomplete Tatoeba credit at {i}')
        result[i] = dict(row, engine=engine(tag), tag=tag, kind=kind, corpus=source,
                         links=' '.join('https://tatoeba.org/en/sentences/show/' + n for n in links))
    if (set(result) != set(range(1, 214))
            or {result[i]['code'] for i in range(1, 204)} != routes.keys()
            or Counter(r['corpus'] for r in result.values()) != {'Tatoeba': 169, 'Offline47': 34, 'Atlas': 10}):
        raise ValueError('Expected one item per supported non-English code and ten extra Russian items')
    return result


def score(path, refs):
    result = {}
    for raw in rows(path, 'id code direction status ms output'):
        i, direction = int(raw['id']), raw['direction']
        ref = refs[i]
        ms, output, status = int(raw['ms']), raw['output'], raw['status']
        key = i, direction
        if (key in result or raw['code'] != ref['code'] or direction not in DIRECTIONS
                or ms < 0 or not status.strip()):
            raise ValueError(f'{path}: invalid result {key}')
        src, target = ref['english'], ref['reference']
        if direction == 'to-en':
            src, target = target, src
        failed = status != 'OK' or error(output)
        result[key] = dict(ref, direction=direction, src=src, target=target, ms=ms,
                           output=output, status=status, failed=failed,
                           exact=not failed and output == target,
                           score=0.0 if failed else chrf2(output, target))
    if len(result) != len(refs) * 2:
        raise ValueError(f'{path}: got {len(result)} of {len(refs)*2} results, refusing partial comparison')
    return result


def groups(items):
    for direction, name in DIRECTIONS.items():
        part = [k for k in sorted(items) if k[1] == direction]
        for source, label in [('Tatoeba', 'Фразы Tatoeba'), ('Offline47', 'Словарь Offline47'),
                              ('Atlas', 'Русский · дополнительные'), (None, '203 кода · смешанная')]:
            keys = [k for k in part if (items[k]['corpus'] == source if source else k[0] <= 203)]
            yield label, name, keys
            if source != 'Atlas':
                for model in sorted({items[k]['engine'] for k in keys}):
                    yield f'{label} / {model}', name, [k for k in keys if items[k]['engine'] == model]
                for kind in sorted({items[k]['kind'] for k in keys}):
                    yield f'{label} / route={kind}', name, [k for k in keys if items[k]['kind'] == kind]


def summary(runs):
    for group, name, keys in groups(runs[BASE]):
        for version, items in runs.items():
            sample = [items[k] for k in keys]
            count = len(keys)
            fail = sum(r['failed'] for r in sample)
            times = sorted(r['ms'] for r in sample)
            changes = [round(items[k]['score'] - runs[BASE][k]['score'], 10) for k in keys]
            gains, losses = sum(d > 0 for d in changes), sum(d < 0 for d in changes)
            yield dict(group=group, direction=name, version=version, n=count,
                       chrF2=round(mean(r['score'] for r in sample), 5),
                       exact=sum(r['exact'] for r in sample), failed=fail, failed_pct=round(100 * fail / count, 2),
                       median_ms=median(times), p95_ms=times[ceil(count * .95) - 1],
                       delta=round(mean(changes), 5) if version == NEW else '',
                       better=gains if version == NEW else '', equal=changes.count(0) if version == NEW else '',
                       worse=losses if version == NEW else '')


def pairs(runs):
    for key in sorted(runs[BASE]):
        r = runs[BASE][key]
        row = {k: r[k] for k in ('id', 'code', 'direction', 'engine', 'tag', 'kind', 'corpus', 'src', 'target')}
        for version, items in runs.items():
            p = items[key]
            for field in ('output', 'status', 'ms', 'failed', 'exact', 'score'):
                row[f'{field}_{version}'] = round(p[field], 6) if field == 'score' else p[field]
        if NEW in runs:
            row['delta'] = round(runs[NEW][key]['score'] - r['score'], 6)
        yield dict(row, credit=r['credit'], links=r['links'] or 'sources.txt')


def write_csv(path, data):
    data = list(data)
    with path.open('w', encoding='utf-8-sig', newline='') as f:
        writer = csv.writer(f, delimiter=';')
        writer.writerow(data[0])
        for row in data:
            # Avoid formula interpretation in spreadsheets, including dialogue with a leading dash.
            writer.writerow("'" + v if isinstance(v, str) and v.lstrip().startswith(('=', '+', '-', '@'))
                            else v for v in row.values())


def report(runs, stats):
    latest = list(runs)[-1]
    out = [f'# Атлас One · оценка нейроперевода {" и ".join(runs)}', '',
           'Основная выборка содержит по одному примеру на каждый из 203 неанглийских кодов с нейромаршрутом. '
           '169 фраз и 34 словарных примера оценены отдельно. Ещё 10 русских предложений не входят в эти 203. '
           'Каждая пара проверена в обе стороны по исходным текстам, без обратного перевода результата.',
           '', '## Результаты по направлениям', '',
           '| Выборка | Направление | Версия | N | chrF2 | Точные | Отказы | Медиана, мс | p95, мс |',
           '|---|---|---|---:|---:|---:|---:|---:|---:|']
    for s in stats:
        if ' / ' not in s['group']:
            out.append('| {group} | {direction} | {version} | {n} | {chrF2:.2f} | {exact} | '
                       '{failed} ({failed_pct:.2f}%) | {median_ms:g} | {p95_ms} |'.format(**s))
    if NEW in runs:
        out += ['', '## Изменение chrF2 на тех же парах', '',
                '| Выборка | Направление | Разница | Выше | Без изменений | Ниже |',
                '|---|---|---:|---:|---:|---:|']
        for s in stats:
            if s['version'] == NEW and ' / ' not in s['group']:
                out.append('| {group} | {direction} | {delta:+.2f} | {better} | {equal} | {worse} |'.format(**s))
        changed = [k for k in sorted(runs[BASE]) if any(
            runs[BASE][k][field] != runs[NEW][k][field] for field in ('status', 'output'))]
        out += ['', f'Изменений текста ответа или статуса — {len(changed)} из {len(runs[NEW])}. '
                'Сравнение chrF2 не учитывает изменение времени работы.']
        if 0 < len(changed) <= 20:
            out += ['', '| № | Код | Направление | 0.49 | 0.49.1 | Разница chrF2 |',
                    '|---:|---|---|---|---|---:|']
            for i, d in changed:
                old, new = runs[BASE][i, d], runs[NEW][i, d]
                texts = [(p['status'] if p['failed'] else p['output']).replace('|', r'\|') for p in (old, new)]
                out.append(f"| {i} | {old['code']} | {DIRECTIONS[d]} | {texts[0]} | {texts[1]} | "
                           f"{new['score'] - old['score']:+.2f} |")
    out += ['', f'## Разбивка по моделям для {latest}', '',
            '| Выборка и модель | Направление | N | chrF2 | Точные | Отказы | Медиана, мс | p95, мс |',
            '|---|---|---:|---:|---:|---:|---:|---:|']
    for s in stats:
        if (s['version'] == latest and ' / ' in s['group'] and 'route=' not in s['group']
                and not s['group'].startswith('203')):
            out.append('| {group} | {direction} | {n} | {chrF2:.2f} | {exact} | '
                       '{failed} ({failed_pct:.2f}%) | {median_ms:g} | {p95_ms} |'.format(**s))
    out += ['', '## Отказы', '']
    for version, results in runs.items():
        failures = [f"№{i} {p['code']} {DIRECTIONS[d]} ({p['status']})"
                    for (i, d), p in sorted(results.items()) if p['failed']]
        out.append(f"- {version} · {len(failures)} из {len(results)}. " + ', '.join(failures))
    out += ['', f'## Примеры для ручной проверки в {latest}', '',
            'Показаны три ответа с наименьшим совпадением на фразах Tatoeba в каждом направлении. '
            'Низкая оценка возможна и у верного перефразирования. Авторы и ссылки указаны по номеру в pairs.csv.', '',
            '| № | Код | Исходный текст | Эталон | Ответ | chrF2 |', '|---:|---|---|---|---|---:|']
    for direction in DIRECTIONS:
        sample = [p for p in runs[latest].values() if p['direction'] == direction
                  and p['corpus'] == 'Tatoeba' and not p['failed']]
        for p in sorted(sample, key=lambda p: (p['score'], int(p['id'])))[:3]:
            text = [p[k].replace('|', r'\|') for k in ('id', 'code', 'src', 'target', 'output')]
            out.append('| ' + ' | '.join(text) + f" | {p['score']:.2f} |")
    out += ['', '## Как читать результаты', '',
            '- chrF2 от 0 до 100 измеряет сходство символов с одним эталоном. Это не процент верных переводов. '
            'Используется среднее по примерам, порядки 1–6, β = 2, без пробелов, с учётом регистра. '
            'Точное совпадение учитывает также пробелы. Пустой ответ, маркер ошибки или статус кроме OK дают 0.',
            '- Время включает загрузку модели при первом обращении и отказы. p95 выбран по ближайшему рангу вверх. '
            'Это одиночные замеры на хосте. Они не определяют скорость на телефоне.',
            '- Quality491 проверяет только движок. Словарные пары поступают в нейросеть без словарной подстановки. '
            'Результаты по отдельным словам не позволяют оценить перевод произвольных предложений. '
            'Варианты одного языка могут обращаться к одной модели. Совпадение с обучающими данными возможно.',
            '- Эталоны №86 (кашмири) и №113 (манипури) записаны латиницей. Перевод на другой письменности '
            'может получить ноль баллов независимо от смысла. Эти пары сохранены в выборке.',
            '- В pairs.csv приведены все входы, ответы, коды маршрутов и авторство. В summary.csv сохранены все группы. '
            'CSV использует разделитель «точка с запятой». Перед потенциальными формулами добавлен апостроф.',
            '- [Tatoeba](https://tatoeba.org) · [CC BY 2.0 FR](https://creativecommons.org/licenses/by/2.0/fr/). '
            'Адаптированный словарь Offline47 · [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). '
            'Сведения об отдельных источниках и лицензиях в [sources.txt](sources.txt). Дополнительные пары подготовлены Atlas QA.']
    return '\n'.join(out) + '\n'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('checks', type=Path)
    parser.add_argument('--candidate', type=Path)
    args = parser.parse_args()
    refs = references(args.checks / 'reference.tsv')
    runs = {BASE: score(args.checks / 'raw049.tsv', refs)}
    if args.candidate:
        runs[NEW] = score(args.checks / args.candidate, refs)
    stats = list(summary(runs))
    out = args.checks / 'quality'
    out.mkdir(exist_ok=True)
    write_csv(out / 'summary.csv', stats)
    write_csv(out / 'pairs.csv', pairs(runs))
    (out / 'sources.txt').write_bytes((ASSETS / 'licenses/offline47.txt').read_bytes())
    (out / 'report.md').write_text(report(runs, stats), encoding='utf-8')
    for s in stats:
        if ' / ' not in s['group']:
            print('{version} {group} {direction} n={n} chrF2={chrF2:.2f} exact={exact} failed={failed}'.format(**s))


if __name__ == '__main__':
    main()
