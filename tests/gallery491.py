"""Render a standalone gallery from actual ThemeAudit PNGs. No external content."""
from pathlib import Path
import base64
import html
import re
import sys

base = Path(__file__).resolve().parents[1]
current, previous, output = map(Path, sys.argv[1:])
entries = re.findall(r'^    ([A-Z]+)\("([^"]+)"', (base / 'app/src/main/java/ru/atlas/one/Section.java').read_text(), re.M)
assert len(entries) == 19
themes = {'light':'Светлая', 'dark':'Тёмная', 'black':'AMOLED'}
changes = {'torrent':'Контраст значков действий', 'files':'Заполнение шкалы памяти', 'light':'Яркость и белый свет'}

def picture(root, key, title):
    raw = (root / (key+'.png')).read_bytes()
    assert raw[:8] == b'\x89PNG\r\n\x1a\n' and raw[16:24] == bytes.fromhex('000001880000030c')
    return f'<img width="392" height="780" loading="lazy" alt="{html.escape(title)}" src="data:image/png;base64,{base64.b64encode(raw).decode()}">'

result = ["""<!doctype html><html lang="ru"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data:; style-src 'unsafe-inline'">
<title>Атлас One 0.49.1 · Проверка интерфейса</title>
<style>
*{box-sizing:border-box}body{margin:auto;background:#eff4f7;color:#122943;font:16px/1.5 system-ui,sans-serif;max-width:1280px;padding:24px}
h1,h2,p{margin:0 0 12px}h1{font-size:clamp(24px,4vw,42px);letter-spacing:-.04em}p{max-width:780px;color:#405671}
header{padding:18px 0}small{font-size:13px;text-transform:uppercase;letter-spacing:.09em;font-weight:750;color:#00695e}
input{position:absolute;opacity:0}label{display:inline-block;border-radius:14px;color:#183852;background:#fff;cursor:pointer;font-weight:620;padding:11px 15px;margin:2px 4px 8px 0}
input:checked+label{background:#00695e;color:white}input:focus-visible+label{outline:3px solid #296dda}
section{display:none;margin:18px 0;grid-template-columns:repeat(auto-fit,minmax(min(320px,100%),1fr));gap:16px}
#light:checked~.light,#dark:checked~.dark,#black:checked~.black,#compare:checked~.compare{display:grid}
figure{background:#fff;border-radius:20px;padding:12px;margin:0;max-width:416px}figcaption{font-size:17px;font-weight:660;padding:4px 6px 14px}
img{display:block;border-radius:12px;width:100%;height:auto}article{grid-column:1/-1}article div{display:flex;gap:12px}article figure{min-width:0;flex:1}
@media(max-width:570px){body{padding:12px}article div{flex-wrap:wrap}article figure{min-width:100%}label{padding:10px 12px}}
</style><body><header><small>Атлас One · 0.49.1-preview</small><h1>Проверка интерфейса</h1>
<p>19 разделов в трёх темах. Снимки первых экранов сделаны в Robolectric на API 35 при размере 392 × 780. Данные в приложении тестовые. Вкладка «До и после» показывает три исправления светлой темы.</p></header>"""]
for key, title in [*themes.items(),('compare','До и после')]:
    checked = 'checked' if key=='light' else ''
    result.append(f'<input type="radio" id="{key}" name="theme" {checked}><label for="{key}">{title}</label>')
for theme, title in themes.items():
    result.append(f'<section class="{theme}">')
    for key,name in entries:
        result.append(f'<figure><figcaption>{name}</figcaption>'+picture(current,theme+'-'+key.lower(),name+' · '+title)+'</figure>')
    result.append('</section>')
result.append('<section class="compare">')
for key, detail in changes.items():
    name = dict(entries)[key.upper()]
    result.append(f'<article><h2>{name}</h2><p>{detail}</p><div>')
    for root, label in [(previous,'До исправления'),(current,'После исправления')]:
        result.append(f'<figure><figcaption>{label}</figcaption>'+picture(root,'light-'+key,name+' · '+label)+'</figure>')
    result.append('</div></article>')
result.append('</section></body></html>')
output.write_text('\n'.join(result),encoding='utf-8')
