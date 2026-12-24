"""Optional app-only measurement after a rejected software boot. Never certify the boot."""
import re
import time
import subprocess
from xml.etree import ElementTree

def lines(text):
    return [line for line in text.splitlines() if re.search(r'\bam_(?:anr|crash)\s*:',line)]

def baseline(text, pid):
    records=lines(text)
    if len(records)!=1 or not pid.isdigit():
        raise RuntimeError('expected one pre-install System UI ANR')
    event=re.search(r'^(\d\d-\d\d [\d:.]+).*?\bam_anr\s*:\s*\[0,(\d+),com.android.systemui,',records[0])
    if not event or event[2]!=pid:raise RuntimeError('different system event or PID')
    return [event[1],'am_anr','com.android.systemui']

def unchanged(text,initial):
    if lines(text)!=lines(initial):raise RuntimeError('changed event history during preparation')

def wait_point(xml):
    if '<hierarchy' not in xml or '</hierarchy>' not in xml:raise RuntimeError('no system hierarchy')
    tree=ElementTree.fromstring(xml[xml.index('<hierarchy'):xml.index('</hierarchy>')+12])
    buttons=[x for x in tree.iter('node') if x.get('resource-id')=='android:id/aerr_wait'
             and x.get('enabled')=='true' and x.get('package')=='android']
    if len(buttons)!=1:raise RuntimeError('no unique system Wait button')
    bounds=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',buttons[0].get('bounds',''))
    if not bounds:raise RuntimeError('unknown dialog bounds')
    a,b,c,d=map(int,bounds.groups())
    return str((a+c)//2),str((b+d)//2)

def settle(out,phone,stage,initial,pid):
    event=baseline(initial,pid)
    if phone('shell','pm path ru.atlas.one || true'):raise RuntimeError('nonempty profile')
    stage('preparing_app_only',boot_anr=True,boot_verdict='failed',app_only_baseline=event)
    # No input during the observation. Handle only the identified pre-install OS dialog.
    waited=False
    end=time.monotonic()+420
    for i in range(40):
        if time.monotonic()>end:raise RuntimeError('System UI did not recover')
        focus=phone('shell','dumpsys window windows | grep mCurrentFocus || true')
        (out/('preparation-'+str(i)+'.log')).write_text(focus)
        if 'Application Not Responding' in focus and ('com.android.systemui' in focus or 'System UI' in focus):
            if not waited and i<6:
                try:
                    # No controlling TTY is required by adb. This is a fresh disposable guest.
                    path='/data/local/tmp/atlas0391-dialog-'+str(i)+'.xml'
                    phone('shell','uiautomator','dump',path,timeout=90)
                    body=phone('shell','cat',path,timeout=30)
                    (out/('dialog-'+str(i)+'.xml')).write_text(body)
                    point=wait_point(body)
                    if focus!=phone('shell','dumpsys window windows | grep mCurrentFocus || true'):
                        continue
                    stage('waiting_for_system_ui',before_install_wait=True)
                    phone('shell','input','tap',*point)
                    waited=True
                except (RuntimeError,ValueError,ElementTree.ParseError,TimeoutError,subprocess.TimeoutExpired) as e:
                    (out/('dialog-error-'+str(i)+'.log')).write_text(str(e))
            time.sleep(12)
            continue
        if 'mCurrentFocus=Window{' in focus:break
        time.sleep(8)
    else:raise RuntimeError('System UI still blocked')
    stage('checking_recovery')
    return event
