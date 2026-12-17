"""Offline identity and version checks only. Never connects to a device."""
import hashlib, subprocess, re, sys
from pathlib import Path
def run(*args):
    return subprocess.check_output(args, text=True,stderr=subprocess.STDOUT)
def inspect(file):
    label=Path(file)
    dump=run("aapt2","dump","badging",file)
    pkg,code,name=re.search("package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'",dump).groups()
    sign=run("apksigner","verify","--verbose","--print-certs",file)
    ids=re.findall("Signer #\\d+ certificate SHA-256 digest: ([a-f0-9]+)",sign)
    assert ids and len(ids)==1
    with label.open("rb") as f:print(name,pkg,code,'SHA256',hashlib.file_digest(f,'sha256').hexdigest(),'signer',ids[0])
    return pkg,int(code),ids
old=inspect(sys.argv[1])
new=inspect(sys.argv[2])
assert old[0]==new[0]=="ru.atlas.one" and old[1]<new[1] and old[2]==new[2]
print("PASS identity, signer, increasing versionCode. No installation performed.")
