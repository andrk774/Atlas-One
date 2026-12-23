"""Offline, synthetic single-line OCR test. Requires Pillow, Node, fontconfig
and the six named fonts. Use --raw-minus to include the missing-glyph fixture.
"""
import argparse
import base64
import csv
import json
from pathlib import Path
import subprocess

from PIL import Image, ImageFont, ImageDraw

fonts = ['Liberation Serif', 'DejaVu Sans', 'Noto Sans', 'Liberation Mono', 'DejaVu Serif', 'Liberation Sans']
words = ['x² − 3x − 4 = 0', '2 + 3 = 5', '12 + 34', '2x + 3 = 7', '8 − 5', '(5 + 7) / 3', '7 + 5', '42 + 19']
engine = """global.self=global;require('./glyphs.js');require('./scan.js');
const io=require('readline').createInterface({input:process.stdin});
io.on('line',line=>{let [w,h,src]=JSON.parse(line);
try{console.log(JSON.stringify(readEquation(Buffer.from(src,'base64'),w,h).text))}
catch(e){console.log(JSON.stringify({error:e.message}))}})"""


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path)
    parser.add_argument('--raw-minus', action='store_true')
    args = parser.parse_args()
    assets = Path(__file__).resolve().parents[2]/'app/src/main/assets/math'
    total = ok = refused = wrong = 0
    with args.output.open('w', encoding='utf-8-sig', newline='') as out, subprocess.Popen(
            ['node', '-e', engine], cwd=assets, stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True) as proc:
        writer = csv.writer(out, delimiter=';')
        writer.writerow(['Шрифт', 'Размер px', 'Выражение', 'Ожидалось', 'Прочитано', 'Верно', 'Сообщение'])
        for font in fonts:
            name = subprocess.check_output(['fc-match', '-f', '%{file}', font], text=True)
            for size in [26, 46, 72]:
                face = ImageFont.truetype(name, size)
                assert face.getname()[0] == font, (font, face.getname())
                for word in words:
                    if font == 'Noto Sans' and not args.raw_minus:
                        word = word.replace('−', '-')
                    im = Image.new('RGBA', (round(face.getlength(word))+40, size*2+10), 'white')
                    ImageDraw.Draw(im).text((20, 6), word, fill='#272727', font=face)
                    proc.stdin.write(json.dumps([*im.size, base64.b64encode(im.tobytes()).decode()])+'\n')
                    proc.stdin.flush()
                    answer = json.loads(proc.stdout.readline())
                    ideal = word.replace('²', '^2').replace('−', '-').replace(' ', '')
                    error = answer.get('error') if isinstance(answer, dict) else ''
                    if error:
                        refused += 1
                        answer = ''
                    elif ideal == answer:
                        ok += 1
                    else:
                        wrong += 1
                    total += 1
                    writer.writerow([font, size, word, ideal, answer, int(answer == ideal), error])
        proc.stdin.close()
        assert proc.wait() == 0
    print(f'{total} strings, {ok} correct, {refused} refused, {wrong} incorrect')
    assert total == 144 and wrong == 0
    assert ok >= (138 if args.raw_minus else 144)


if __name__ == '__main__':
    main()
