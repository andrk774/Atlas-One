"""Local release gates. No network, no keys."""
from pathlib import Path
from xml.etree import ElementTree as ET
import argparse, collections, hashlib, json, os, re, zipfile
BASE=Path(__file__).resolve().parents[1]
SIGNER='ceebbc81a2e6a6d4fa3c3a9fd03e486042d7225ce208fe914b2f0871e4f8bcaf'
A='{http://schemas.android.com/apk/res/android}'
def verify_signer(text,channel,release):
    allowed=SIGNER if channel=='preview' else release.strip().lower()
    if channel not in ('preview','stable') or not re.fullmatch('[a-f0-9]{64}',allowed) or (channel=='stable' and allowed==SIGNER):
        raise ValueError('Нет допустимого сертификата для выбранного канала')
    # apksigner 37 identifies a v3 signer by scheme rather than by number.
    # A single recognised digest must never mask additional signers.
    counts=re.findall(r'^Number of signers:[ \t]*(.*)$',text,re.M)
    if counts and counts!=['1']:raise ValueError('Ожидается одна подпись APK')
    records=[s for s in text.splitlines() if 'certificate SHA-256 digest:' in s]
    actual=re.findall(r'^(?:Signer #1|V3\.0 Signer:) certificate SHA-256 digest: ([a-f0-9]{64})[ \t]*$',text,re.M)
    if len(records)!=1 or ('V3.0 Signer:' in records[0] and counts!=['1']):
        raise ValueError('Не удалось проверить единственную подпись APK')
    if actual!=[allowed]:raise ValueError('Сертификат APK не соответствует каналу')
def external(root):
    entries={}
    for e in root.find('application'):
        if e.tag not in ('activity','activity-alias','provider','receiver','service'):continue
        published=e.get(A+'exported')
        if published=='false' or published is None and not e.findall('intent-filter'):continue
        if published not in ('true',None):raise ValueError('Неопределённый доступ '+str(e.get(A+'name')))
        name=e.tag+' '+e.get(A+'name')
        if name in entries:raise ValueError(name)
        entries[name]={'target':e.get(A+'targetActivity',''),'permission':e.get(A+'permission',''),
           'actions':sorted(a.get(A+'name','') for a in e.findall('intent-filter/action'))}
    return entries
def compare_components(current,expected):
    changed=[k for k in sorted(set(current)|set(expected)) if current.get(k)!=expected.get(k)]
    if changed:raise ValueError('Проверьте внешний доступ для '+', '.join(changed))
def fields(text):
    args=re.findall(r'%(?:(\d+)\$)?[-#+ 0,(]*\d*(?:\.\d+)?([a-zA-Z%])',text)
    return sorted((int(n or i),fmt.lower()) for i,(n,fmt) in enumerate(((n,f) for n,f in args if f not in ('n','%')),1))
def translations(res):
    def values(folder):
        out={}
        for f in folder.glob('*.xml'):
            for e in ET.parse(f).getroot().findall('string'):
                if e.get('translatable')=='false':continue
                text=''.join(e.itertext()).strip()
                if not text or re.search(r'\b(?:TODO|FIXME|TRANSLATE_ME)\b',text):
                    raise ValueError(str(f)+' '+e.attrib['name'])
                out[e.get('name')]=(f,fields(text))
        return out
    default=values(res/'values')
    for folder in res.glob('values-ru*'):
        for name,(f,args) in values(folder).items():
            if name in default and args!=default[name][1]:raise ValueError(str(f)+' '+name)
def filehash(stream):
    digest=hashlib.sha256()
    while part:=stream.read(1024*256):digest.update(part)
    return digest.hexdigest()
def inventory(z):
    paths={}
    for n in z.namelist():
        if n.startswith(('lib/arm64-v8a/','assets/','res/')) or n in ('AndroidManifest.xml','resources.arsc') or re.fullmatch('classes[0-9]*[.]dex',n):
            if n.startswith('assets/ilspy/') and n.rsplit('/',1)[1] in ('armeabi-v7a.zip','x86.zip','x86_64.zip'):continue
            with z.open(n) as f:paths[n]=filehash(f)
    return paths
def parity(a,b):
    if not any(n.startswith('lib/arm64-v8a/') for n in a):raise ValueError('ARM64 не найден')
    diff=[n for n in sorted(set(a)|set(b)) if a.get(n)!=b.get(n)]
    if diff:raise ValueError('Отличаются элементы APK '+', '.join(diff[:40]))
def copies(z):
    by=collections.defaultdict(list)
    for i in z.infolist():
        if i.file_size<1048576:continue
        with z.open(i) as f:by[filehash(f)].append(i)
    return [{'paths':[x.filename for x in g],'possible_saved_bytes':sum(x.compress_size for x in g)-min(x.compress_size for x in g)}
            for g in by.values() if len(g)>1]
def bom(z,variant):
    deps=[]
    gradle=(BASE/'app/build.gradle').read_text(encoding='utf-8')
    versions=re.findall(r"""^\s*versionName\s+['"]([^'"]+)['"]\s*$""",gradle,re.M)
    if len(versions)!=1:raise ValueError('Ожидается одна версия в app/build.gradle')
    for group,name,version in sorted(set(re.findall(r"""(?:implementation|runtimeOnly)[( ]+['"]([^:'"]+):([^:'"]+):([^:'"]+)['"]""",gradle))):
        for arch in (['arm64'] if variant=='arm64' else ['arm','arm64','x86','x86_64']) if '$' in name else ['']:
            key=name.replace('$'+'{arch}',arch)
            deps.append({'type':'library','group':group,'name':key,'version':version,'purl':'pkg:maven/'+group+'/'+key+'@'+version})
    for n in sorted(z.namelist()):
        if not (n.startswith('lib/') and n.endswith('.so') or n.startswith(('assets/licenses/','assets/neural48/'))):continue
        with z.open(n) as f:digest=filehash(f)
        deps.append({'type':'file','name':n,'hashes':[{'alg':'SHA-256','content':digest}]})
    return {'bomFormat':'CycloneDX','specVersion':'1.5','version':1,
            'metadata':{'component':{'type':'application','name':'Atlas One '+variant,'version':versions[0]},
             'properties':[{'name':'atlas.scope','value':'Declared direct dependencies, native binaries, translation models and bundled license files'}]},'components':deps}
def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--apk',type=Path);parser.add_argument('--arm64',type=Path)
    parser.add_argument('--variant',default='universal',choices=['arm64','universal'])
    parser.add_argument('--output',type=Path,default=Path('.'))
    args=parser.parse_args()
    compare_components(external(ET.parse(BASE/'app/src/main/AndroidManifest.xml').getroot()),
        json.loads((BASE/'tests/exported.json').read_text()))
    translations(BASE/'app/src/main/res')
    if args.apk:
        args.output.mkdir(parents=True,exist_ok=True)
        with zipfile.ZipFile(args.apk) as z:
            for name,content in [('copies',copies(z)),('sbom',bom(z,args.variant))]:
                (args.output/(args.variant+'-'+name+'.json')).write_text(json.dumps(content,ensure_ascii=False,indent=2)+'\n')
            if args.arm64:
                with zipfile.ZipFile(args.arm64) as arm:
                    if any(n.startswith('lib/') and not n.startswith('lib/arm64-v8a/') for n in arm.namelist()):
                        raise ValueError('Обнаружена лишняя архитектура')
                    parity(inventory(z),inventory(arm))
    print('PASS',args.variant)
if __name__=='__main__':main()
