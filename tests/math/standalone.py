"""Build an offline HTML workbook from the same assets as the Android activity."""
from pathlib import Path
import base64,hashlib,re,sys
assets=Path(__file__).resolve().parents[2]/'app/src/main/assets/math'
def content(path):
    return (assets/path).read_text(encoding='utf-8')
def android_index():
    worker=''.join(content(f)+';\n' for f in ['nerdamer.min.js','engine.js','symbolic.js'])
    assert '</script' not in worker.lower()
    return content('index.html').replace('/*WORKER*/',worker)
def standalone():
    data=android_index().replace('<link rel="stylesheet" href="styles.css">','<style>'+content('styles.css')+'</style>')
    hashes=[]
    for path in re.findall(r'<script src="([a-z.]+)"></script>',data):
        code=content(path)
        assert '</script' not in code.lower()
        hashes.append("'sha256-"+base64.b64encode(hashlib.sha256(code.encode()).digest()).decode()+"'")
        data=data.replace('<script src="'+path+'"></script>','<script>'+code+'</script>')
    data=data.replace("script-src 'self'","script-src "+' '.join(hashes))
    license_text=content('../licenses/nerdamer.txt').replace('--','—')
    return data+'\n<!--\nNerdamer 1.1.13\n'+license_text+'\n-->'
if __name__=='__main__':
    Path(sys.argv[1]).write_text(standalone(),encoding='utf-8')
