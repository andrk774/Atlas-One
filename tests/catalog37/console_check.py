"""Offline xterm.js paste interception on the exact bundled HTML and JS."""
from pathlib import Path
from playwright.sync_api import sync_playwright


def main():
    assets = Path(__file__).resolve().parents[2]/'app/src/main/assets/console'
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=True,executable_path='/usr/bin/chromium',
            args=['--disable-dev-shm-usage','--disable-background-networking'])
        page=browser.new_page(viewport={'width': 360, 'height': 720})
        errors=[]
        page.on('pageerror',lambda err:errors.append(str(err)))
        def route(r):
            uri=r.request.url
            prefix='https://atlas.invalid/'
            name=uri.removeprefix(prefix)
            if not uri.startswith(prefix) or name not in {'index.html','xterm.css','xterm.js','addon-fit.js','client.js'}:
                return r.abort()
            r.fulfill(path=assets/name)
        page.route('**/*',route)
        page.add_init_script('''window.data=[];window.prompts=[];
            window.Bridge={ready:()=>window.loaded=true,ack:()=>{},resize:()=>{},
                send:v=>data.push(v),paste:v=>prompts.push(v)}''')
        page.goto('https://atlas.invalid/index.html')
        assert not errors,errors
        page.wait_for_function('window.loaded === true',timeout=10000)
        for pasted in ['выбор', 'Первая строка\r\nВторая\n']:
            result=page.evaluate('''value=>{
                const transfer=new DataTransfer();transfer.setData('text/plain',value);
                const event=new ClipboardEvent('paste',{bubbles:true,cancelable:true,clipboardData:transfer});
                document.querySelector('textarea').dispatchEvent(event);
                return [event.defaultPrevented,prompts.pop(),data.length];
            }''',pasted)
            assert result==[True,pasted,0],result
        page.set_viewport_size({'width':720,'height':360})
        page.evaluate('focusTerm()')
        page.keyboard.press('k')
        assert page.evaluate('data')==['k']
        assert not errors,errors
        print('PASS local xterm.js single and multiline paste routed for approval, no direct send. Typing after resize OK.')
        browser.close()


if __name__=='__main__':
    main()
