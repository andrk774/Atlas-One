"""Read-only checks on a separately selected physical test device. Never installs, launches or changes settings."""
import argparse, datetime, hashlib, json, re, subprocess
from pathlib import Path

def check(device_page,abi,version,hashes,expected):
    if str(device_page).strip()!='16384':raise ValueError('Нужен размер страницы 16384')
    if 'arm64-v8a' not in abi.split(','):raise ValueError('Нет ABI ARM64')
    if version!='0.35.1-preview':raise ValueError('Другая версия')
    if not expected or hashes!=[expected]:raise ValueError('Неверный или составной APK')
    return {'version':version,'page_bytes':16384,'abi':'arm64-v8a','sha256':expected,
            'scope':'Проверена среда и идентичность установки. Функции нужно проверять отдельно.'}

def inspect(serial,apk):
    def shell(*args):
        return subprocess.check_output(['adb','-s',serial,'shell',*args],text=True,timeout=150).strip()
    if shell('getprop','ro.kernel.qemu')=='1':raise ValueError('Выберите телефон')
    pkg='ru.atlas.one'
    found=re.search(r'versionName=(\S+)',shell('dumpsys','package',pkg))
    paths=shell('pm','path',pkg).splitlines()
    hashes=[]
    for line in paths:
        if not re.fullmatch(r'package:/data/app/[A-Za-z0-9_./~=+-]+\.apk',line):raise ValueError('Неизвестный формат пути APK')
        hashes.append(shell('sha256sum',line[8:]).split()[0])
    with apk.open('rb') as f:expected=hashlib.file_digest(f,'sha256').hexdigest()
    return check(shell('getconf','PAGE_SIZE'),shell('getprop','ro.product.cpu.abilist'),found[1] if found else '',hashes,expected)

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('serial');p.add_argument('apk',type=Path)
    a=p.parse_args()
    print(json.dumps(inspect(a.serial,a.apk),ensure_ascii=False,indent=2))
