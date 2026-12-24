"""Offline editor and graph acceptance tests, using the exact packaged scripts."""
import sys, os
from pathlib import Path
from playwright.sync_api import sync_playwright
import standalone
out=Path(sys.argv[1] if len(sys.argv)>1 else 'build/math')/'screens'
out.mkdir(parents=True,exist_ok=True)
with sync_playwright() as pw:
    browser=pw.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),headless=True,args=['--disable-dev-shm-usage','--disable-background-networking'])
    page=browser.new_page(viewport=dict(width=390,height=844),is_mobile=True,has_touch=True,locale="ru-RU")
    errors=[]
    page.on('pageerror',lambda exc:errors.append(str(exc)))
    page.route('**/*',lambda r:r.fulfill(body=standalone.standalone(),content_type='text/html') if r.request.url=='https://local.invalid/' else r.abort())
    page.set_default_timeout(5000)
    def click(name):page.click('#'+name)
    def fill(name,text):page.fill('#'+name,text)
    def snap(name):
        page.wait_for_timeout(320)
        assert page.evaluate('document.documentElement.scrollWidth<=innerWidth+1')
        page.screenshot(path=out/(name+'.png'))
    for width,theme in [(390,'day'),(320,'dusk'),(820,'amoled')]:
        page.set_viewport_size({'width':width,'height':844})
        page.goto('https://local.invalid/#'+theme)
        page.reload()
        for name,x,y,answer in [('fraction','3','4','3/4'),('radical','81','','9'),('power','2','5','32'),('systemEq','x+y=7','x-y=1','x = 4, y = 3')]:
            click('clear');click(name);fill('topPart',x)
            if y:fill('bottomPart',y)
            if name=='fraction' and width==390:snap('14-fraction-editor')
            click('usePart')
            assert page.is_visible('#typeset'),name
            click('solve')
            assert answer in page.inner_text('#answer'),(answer,page.inner_text('#status'),page.inner_text('#answer'))
        click('clear');click('fraction');fill('topPart','8');click('usePart')
        assert page.inner_text('#partHint')
        click('cancelPart');fill('expr','x^2')
        click('mode');page.locator('#choices').get_by_text('График',exact=True).click();click('solve')
        def slide(id,n):
            page.eval_on_selector('#'+id,"(s,v)=>{s.value=v;s.dispatchEvent(new Event('input'))}",n)
        for n,phrase in [(-4,'Два корня · -2 и 2'),(0,'Один корень'),(1,'Нет действительных')]:
            slide('offset',n)
            assert phrase in page.inner_text('#roots'),page.inner_text('#roots')
        slide('offset',-4)
        page.eval_on_selector('#plot','x=>x.scrollIntoView()')
        snap('15-graph-'+theme)
        page.click('[data-page="library"]');page.click('[data-page="desk"]')
        assert page.input_value('#offset')=='-4'
        slide('scale',2);fill('point','2');click('evaluate')
        assert 'y = 4' in page.inner_text('#coords')
        click('defaultParams')
        assert page.input_value('#offset')=='0' and page.input_value('#scale')=='1'
        assert not errors, errors
        print('PASS',width,theme,'fraction, square root, power, system, graph, saved state, trace, reset')
    browser.close()
