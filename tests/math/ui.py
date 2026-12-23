from playwright.sync_api import sync_playwright
from pathlib import Path
import os
import sys
import standalone
m=standalone.assets
F=Path(sys.argv[1] if len(sys.argv)>1 else 'build/math')
F.mkdir(parents=True,exist_ok=True)
(F/'Atlas-Math-0351.html').write_text(standalone.standalone(),encoding='utf-8')
errors=[]
screens=F/'screens'
screens.mkdir(exist_ok=True)
with sync_playwright() as pw:
 b=pw.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),headless=True,args=['--disable-dev-shm-usage','--disable-background-networking'])
 page=b.new_page(viewport={'width':390,'height':844},is_mobile=True,has_touch=True,locale="ru-RU")
 page.on("console",lambda msg: print(msg.type,msg.text[:180]) if msg.type in ['error','warning'] else None)
 page.on('pageerror',lambda err:errors.append(str(err)))
 page.route("**/*",lambda r:r.fulfill(body=standalone.android_index(),content_type='text/html') if r.request.url.split('#')[0]=='https://math.atlas.invalid/index.html' else r.continue_() if r.request.url.startswith('file:') else r.fulfill(path=m/r.request.url.split('/')[-1].split('#')[0]) if r.request.url.startswith('https://math.atlas.invalid/') and (m/r.request.url.split('/')[-1].split('#')[0]).is_file() else r.abort())
 page.goto('https://math.atlas.invalid/index.html#day')
 page.set_default_timeout(12000)
 def snap(name):
  page.wait_for_timeout(320)
  page.screenshot(path=screens/(name+'.png'))
 def click(id):page.locator('#'+id).click()
 def tab(name): page.locator('[data-page="'+name+'"]').click()
 snap('01-home')
 print('home',page.locator('#answer').inner_text())
 page.locator('#expr').fill('x^3 + sin(x)')
 click('mode')
 snap('02-modes')
 page.locator('#choices').get_by_text('Производная',exact=True).click()
 click('solve')
 page.wait_for_timeout(700)
 page.locator("#answer").filter(has_text="cos(x)").wait_for()
 print('diff',page.locator('#status').inner_text(),page.locator('#answer').inner_text())
 snap('03-diff')
 tab('library'); click('calculate'); page.evaluate('window.scrollTo(0,0)');snap('04-topics')
 tab('history');snap('05-log')
 tab('practice');snap('06-practice')
 page.goto('https://math.atlas.invalid/index.html#night')
 page.reload();snap('07-night')
 exprs=['x² − 3x − 4 = 0','2 + 3 = 5','12 + 34','2x + 3 = 7','8 − 5','(5 + 7) / 3','7 + 5','42 + 19']
 for s in exprs:
  r=page.evaluate("""s=>{let c=document.createElement('canvas'),ctx=c.getContext('2d');c.width=850;c.height=160;ctx.fillStyle='white';ctx.fillRect(0,0,850,160);ctx.fillStyle='black';ctx.font='72px Arial';ctx.fillText(s,20,104);return readEquation(ctx.getImageData(0,0,850,160).data,850,160,false)}""",s)
  print('ocr',s,r['text'],r['weak'])
  assert r['text']==s.replace(' ','').replace('²','^2').replace('−','-')
 page.set_viewport_size({'width':320,'height':640});snap('08-small')
 def assert_view():
  assert page.evaluate("document.documentElement.scrollWidth<=window.innerWidth+1")
 def mobile(src):
  page.locator('#expr').fill(src);click('solve');page.wait_for_timeout(250)
 page.set_viewport_size({'width':390,'height':844})
 page.goto('https://math.atlas.invalid/index.html#day');page.reload()
 page.locator('#methods button').nth(1).click()
 assert 'подбираем' in page.locator('#steps').inner_text()
 click('play');click('next');assert '2 из' in page.locator('#play').inner_text()
 click('all');assert_view()
 click('pin');tab('history');click('stars');assert 'x²' in page.locator('#past').inner_text()
 page.locator('.history-open').first.click()
 assert 'x₂ = 4' in page.locator('#answer').inner_text()
 page.locator('#point').fill('4');click('evaluate');assert 'y = 0' in page.locator('#coords').inner_text()
 click('plus');click('center')
 tab('library');click('topic');page.locator('#choices').get_by_text('Круг и сектор',exact=True).click()
 click('calculate');assert '78,539' in page.locator('#answer').inner_text()
 tab('practice');page.locator('#animations button').nth(1).click();page.locator('#choices input[type=range]').evaluate("x=>{x.value='8999';x.dispatchEvent(new Event('input'))}")
 snap('09-lesson');click('close')
 tab('desk');click('draw')
 page.evaluate("""()=>{const c=document.querySelector('#paper'),p=c.getContext('2d');p.strokeStyle='#121820';p.lineWidth=10;p.lineCap='round';p.beginPath();p.moveTo(160,100);p.lineTo(200,65);p.lineTo(200,245);p.moveTo(320,150);p.lineTo(450,150);p.moveTo(385,85);p.lineTo(385,215);p.moveTo(560,100);p.lineTo(600,65);p.lineTo(600,245);p.stroke()}""")
 click('read');print('ink',page.locator('#expr').input_value());assert page.locator('#expr').input_value()=='1+1';click('solve')
 assert page.locator('#answer').inner_text()=='2'
 page.evaluate("""()=>{const c=document.createElement('canvas'),ctx=c.getContext('2d');c.width=740;c.height=170;ctx.fillStyle='#fff';ctx.fillRect(0,0,740,170);ctx.fillStyle='#212121';ctx.font='72px Arial';ctx.fillText('x² − 3x − 4 = 0',90,106);window.receivePhoto(c.toDataURL('image/jpeg',.9))}""")
 page.wait_for_timeout(350);click('read')
 snap('10-scan');assert page.locator('#expr').input_value()=='x^2-3x-4=0'
 click('solve');assert 'x₂ = 4' in page.locator('#answer').inner_text()
 mobile('1/0');assert 'ноль' in page.locator('#status').inner_text()
 mobile('1/2+1/4');assert page.locator('#answer').inner_text()=='3/4'
 snap('11-fractions')
 mobile('x+y=7\nx-y=1');assert 'x = 4, y = 3' in page.locator('#answer').inner_text()
 # Switching tabs preserves a solution, even when history recording is disabled.
 tab('history');click('remember');tab('desk')
 mobile('x² − 3x − 4 = 0')
 page.locator('#methods button').nth(1).click();click('play');click('next')
 page.locator('#point').fill('sin(90)');click('evaluate')
 assert 'x = 1 ' in page.locator('#coords').inner_text()
 tab('library')
 assert page.locator('#output').is_visible() and '78,539' in page.locator('#answer').inner_text()
 tab('desk')
 assert '2 из' in page.locator('#play').inner_text() and 'x = 1 ' in page.locator('#coords').inner_text()
 assert page.locator('#methods button').nth(1).get_attribute('aria-pressed')=='true'
 tab('practice')
 question=page.locator('#question').inner_text()
 page.locator('#guess').fill(question);click('check')
 assert 'Введите число' in page.locator('#feedback').inner_text()
 page.locator('#guess').fill(str(sum(map(int,question.split('+')))));click('check')
 assert '1 из 1' in page.locator('#score').inner_text()
 tab('history');click('remember');tab('desk')
 def choose_mode(label):
  click('mode');page.locator('#choices').get_by_text(label,exact=True).click()
 def finished():
  page.locator("#solve:enabled").wait_for()
 choose_mode('График');mobile('1/(x-x)');assert page.locator('#output').is_hidden()
 assert 'нулю' in page.locator('#status').inner_text()
 choose_mode('Интеграл')
 page.locator('#upper').fill('3')
 mobile('tan(x)');finished()
 assert 'разрыв' in page.locator('#status').inner_text()
 snap('12-pole')
 page.locator('#upper').fill('π')
 mobile('sin(x)');finished()
 assert page.locator('#answer').inner_text()=='2'
 assert page.locator('#point').input_value()=='1'
 snap('13-integral')
 tab('history')
 if page.locator('#stars').inner_text()=='★':click('stars')
 assert 'от 0 до π' in page.locator('#past').inner_text()
 page.locator('.history-open').first.click();finished()
 assert page.locator('#upper').input_value()=='π' and page.locator('#answer').inner_text()=='2'
 choose_mode('Предел')
 mobile('abs(x)/x');finished()
 assert 'предел' in page.locator('#status').inner_text()
 # An input edit invalidates the old calculation (including delayed worker replies).
 page.evaluate("""()=>{document.querySelector('#solve').click();const f=document.querySelector('#expr');f.value='123';f.dispatchEvent(new Event('input'))}""")
 page.wait_for_timeout(450)
 assert page.locator('#output').is_hidden() and page.locator('#solve').is_enabled()
 page.evaluate("""()=>{let key='workbook.1.history';let list=JSON.parse(localStorage.getItem(key));list.unshift(null,{}, {spec:{topic:'missing'}}, {id:'1',ans:'2',date:42,spec:{topic:'constructor'}});localStorage.setItem(key,JSON.stringify(list))}""")
 page.reload();tab('history')
 assert 'от 0 до π' in page.locator('#past').inner_text()
 tab('desk');mobile('123456789012345');assert page.locator('#answer').inner_text()=='123456789012345'
 print('PASS preserved results, degree mode, practice scoring, interval guard, history restore, stale worker and malformed records')
 for w,h in [(320,580),(390,844),(820,1060)]:
  page.set_viewport_size({'width':w,'height':h})
  for k in ['library','practice','history','desk']:
   tab(k);assert_view()
 page.set_viewport_size({'width':390,'height':844})
 page.route('https://standalone.invalid/',lambda r:r.fulfill(path=F/'Atlas-Math-0351.html',content_type='text/html'));page.goto('https://standalone.invalid/');page.wait_for_timeout(400)
 assert 'x₂ = 4' in page.locator('#answer').inner_text()
 page.locator('#expr').fill('sin(x)/x')
 click('mode');page.locator('#choices').get_by_text('Предел',exact=True).click();click('solve')
 page.wait_for_timeout(600)
 assert page.locator('#answer').inner_text()=='1',page.locator('#status').inner_text()
 assert not errors,errors
 print('PASS interaction and standalone')

 b.close()
