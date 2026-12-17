"""Headless Chromium test for the loopback companion. Uses simulated devices only."""
from pathlib import Path
import shutil, tempfile, threading, time
from playwright.sync_api import sync_playwright
from test_center import Sim
from atlas_center import ROOT, STATIC, Android, Center, LocalServer

CHECKS=Path(__file__).resolve().parent.parent/"checks"
class Lab(Sim):
    def __call__(self,args,**kw):
        if "screencap" in args:
            names=['phone','light','files','media','package','torrent','reader','capture','lab']
            return (CHECKS/(names[(int(args[2])-1)%len(names)]+'.png')).read_bytes()
        return super().__call__(args,**kw)
def wait(check):
    for i in range(150):
        if check():return
        time.sleep(.05)
    raise AssertionError("check timed out")
def test(center,sim,engine):
    b=engine.chromium.launch(executable_path=shutil.which('chromium'),headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    p=b.new_page(viewport={'width':1400,'height':1000})
    errors=[]
    p.on("pageerror",lambda e:errors.append(str(e)))
    p.set_default_timeout(6000)
    p.goto(ROOT+'/')
    p.fill('#code',center.desktop)
    p.click('#login button')
    p.wait_for_selector('.card')
    click=lambda sel:p.locator(sel).first.click()
    click('.screen');p.click('#choices .primary')
    p.wait_for_selector('#shade',state='hidden')
    assert len(center.allowed)==1
    for k in center.devices:center.approve(k,True)
    p.click('#sync');wait(lambda:p.evaluate('document.querySelectorAll(".card input:enabled").length===4'))
    p.click('#cols')
    p.wait_for_selector('dialog[open] .choiceOption')
    assert p.inner_text('#choiceTitle')=='Сетка экранов'
    p.keyboard.press('End')
    p.keyboard.press('Enter')
    assert p.input_value('#cols')=='5'
    p.click('#cols');p.click('.choiceClose')
    assert p.input_value('#cols')=='5'
    assert p.evaluate('document.activeElement.id')=='cols'
    for n in range(2,6):
        p.select_option('#cols',str(n))
        assert p.locator('.card').count()==n*n
    print("Grids 2x2 .. 5x5 and explicit approval OK",flush=True)
    p.click('#all');p.click('#preview')
    wait(lambda:p.evaluate('document.querySelectorAll(".screen img[src]").length===25'))
    wait(lambda:p.evaluate('document.querySelector(".stats").textContent.includes("CPU")'))
    p.screenshot(path=str(CHECKS/'panel-grid.png'))
    p.select_option('#cols','3')
    wait(lambda:p.evaluate('document.querySelectorAll(".screen img[src]").length===9'))
    p.screenshot(path=str(CHECKS/'panel-desktop.png'))
    click('.screen')
    p.click('#remote');click('#remoteBar button')
    wait(lambda:any('tap' in a for a in sim.calls) and any('KEYCODE_BACK' in a for a in sim.calls))
    p.click('#close')
    print("25 simultaneous previews, tap and back OK",flush=True)
    click('[data-tab="transfer"]')
    p.set_input_files('#file',dict(name='test.dat',mimeType='application/octet-stream',buffer=b'Atlas One'))
    p.click('#push');p.click('#choices .primary')
    p.wait_for_selector('#journal')
    wait(lambda:len(sim.data)==25 and not center.busy)
    assert all(v==b'Atlas One' for v in sim.data.values())
    click('[data-tab="plans"]');p.select_option('#recipe','stats,events')
    p.click('#remember')
    wait(lambda:(center.folder/'scenario.json').is_file())
    p.select_option('#recipe','');p.click('#restore')
    wait(lambda:p.evaluate('document.querySelectorAll("#steps .line").length===2'))
    p.click('#run');p.click('#choices .primary')
    p.wait_for_selector('#journal')
    wait(lambda:len(center.jobs)==50 and not center.busy)
    assert all(j['status']=='ok' for j in center.jobs.values())
    p.click('#export');wait(lambda:len(list(center.folder.glob('atlas-*.json')))==1)
    print("Browser upload and saved scenario on 25 simulated devices, JSON export OK",flush=True)
    click('[data-tab="transfer"]')
    p.click('#backup');p.locator('#body input[type=checkbox]').first.check()
    p.click('#choices .primary')
    wait(lambda:not center.busy and len(list(center.folder.glob('*backup.zip')))==1)
    click('[data-tab="plans"]')
    p.select_option('#metric','battery');p.fill('#limit','50')
    p.select_option('#step','reference');p.click('#append')
    p.screenshot(path=str(CHECKS/'panel-rules.png'),full_page=True)
    import datetime
    p.fill('#when',(datetime.datetime.now()+datetime.timedelta(days=1)).strftime('%Y-%m-%dT%H:%M'))
    p.click('#schedule');p.click('#choices .primary')
    p.wait_for_selector('#pending button')
    assert len(center.planned)==1
    p.click('#pending button');wait(lambda:not center.planned)
    click('[data-tab="board"]');p.click('#videoOpts')
    fps=p.locator('#body select').first
    fps.click()
    p.wait_for_selector('dialog[open]')
    assert p.inner_text('#choiceTitle')=='Кадров/с · scrcpy'
    p.keyboard.press('Escape')
    p.wait_for_selector('dialog[open]',state='hidden')
    assert p.is_visible('#shade') and fps.input_value()=='30'
    fps.press('Enter')
    p.locator('dialog .choiceOption').last.click()
    assert fps.input_value()=='60' and p.is_visible('#shade')
    print('Selection sheet, nested modal, keyboard, Escape, close and focus restoration OK',flush=True)
    p.click('#choices .primary');p.wait_for_selector('#shade',state='hidden')
    click('.screen')
    p.wait_for_selector('#remote')
    p.fill('#body input[placeholder]', 'Studio')
    p.check('#body input[type=checkbox]')
    p.get_by_text('Сохранить группу',exact=True).click()
    wait(lambda:p.locator('#groups option').count()==3)
    p.select_option('#groups','*')
    assert p.locator('.card').count()==1
    p.select_option('#groups','')
    print('ZIP backup, conditional schedule, cancellation, stream quality and groups OK',flush=True)
    sim.gone.add(25)
    click('[data-tab="board"]');p.click('#sync')
    wait(lambda:p.evaluate('document.getElementById("count").textContent==="24"'))
    assert len(center.allowed)==24
    p.click('#pair');p.click('#choices .primary')
    p.wait_for_selector('#body h1')
    m=b.new_page(viewport={'width':390,'height':844},has_touch=True,is_mobile=True)
    m.on("pageerror",lambda e:errors.append(str(e)))
    m.set_default_timeout(7500)
    m.route(ROOT+'/center',lambda r:r.fulfill(path=str(STATIC/'index.html'),content_type='text/html; charset=utf-8'))
    m.goto(ROOT+'/center')
    m.screenshot(path=str(CHECKS/'panel-entry.png'))
    m.fill('#code',center.pair['pin'])
    m.click('#login button')
    m.wait_for_selector('.card')
    assert not m.is_visible('#pair') and not m.is_visible('#wifi')
    assert p.locator('#body canvas').count()==1
    p.click('#close');p.click('#clipboard')
    p.fill('#body textarea','Обмен')
    p.click('#choices .primary')
    m.click('#clipboard');m.get_by_text('Получить',exact=True).click()
    wait(lambda:m.input_value('#body textarea')=='Обмен')
    m.click('#close')
    print("QR canvas, mobile clipboard exchange OK",flush=True)
    m.tap('#cols')
    m.wait_for_selector('dialog[open]')
    m.wait_for_timeout(250)
    m.screenshot(path=str(CHECKS/'panel-choice.png'))
    assert m.evaluate('window.atlasBack()')
    assert not m.is_visible('dialog[open]')
    m.tap('#cols');m.tap('dialog .choiceOption')
    assert m.input_value('#cols')=='2'
    print('Touch selection and Android back simulation OK',flush=True)
    m.click('#preview')
    wait(lambda:m.evaluate('document.querySelectorAll(".screen img[src]").length===3'))
    m.wait_for_timeout(1250)
    m.screenshot(path=str(CHECKS/'panel-phone.png'))
    for width in (320,390,600):
        m.set_viewport_size({'width':width,'height':820})
        for t in ('board','plans','transfer','journal'):
            m.click('[data-tab="'+t+'"]')
            assert m.evaluate('document.body.scrollWidth<=innerWidth'),(width,t)
    center.unpair()
    m.click('#sync')
    m.wait_for_selector('#entry')
    assert not errors,errors
    print("Disconnect, mobile login, revocation and four tabs at 320/390/600 CSS pixels OK")
    b.close()
if __name__=="__main__":
    sim=Lab(25)
    with tempfile.TemporaryDirectory() as folder, sync_playwright() as engine:
        center=Center(Android(run=sim),Path(folder))
        with LocalServer(center) as server:
            threading.Thread(target=server.serve_forever,daemon=True).start()
            try:test(center,sim,engine)
            finally:server.shutdown();center.close()
