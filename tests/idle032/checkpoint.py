"""Independent durable checkpoint alongside the raw, fsynced CSV."""
import csv
import hashlib
import json
import io
from launch import write

class Journal:
    def __init__(self, folder, state, stream):
        self.file=stream
        self.path=folder/'checkpoint.json'
        if self.path.exists():raise FileExistsError('checkpoint exists')
        self.identity={k:state[k] for k in ('version','started_utc','pid','sha256','observer_pid')}
        self.digest=hashlib.sha256()
        self.line('utc elapsed_s pid pss_kib battery_percent new_app_anr new_app_crash error wall_s in_foreground'.split())
    def line(self, data):
        buffer=io.StringIO(newline='')
        csv.writer(buffer).writerow(data)
        row=buffer.getvalue().encode('utf-8')
        self.file.write(row)
        self.digest.update(row)
    def save(self, state, row):
        import os
        self.line(row)
        self.file.flush()
        os.fsync(self.file.fileno())
        write(self.path,dict(self.identity, rows=state['samples']+1, last_utc=row[0],
            elapsed_s=row[1], pss_kib=row[3], sample_error=row[7],
            bytes=self.file.tell(),csv_sha256=self.digest.hexdigest()))

def validate(folder,state,rows):
    try:
        check=json.loads((folder/'checkpoint.json').read_text())
        if not rows or any(state[k]!=check[k] for k in ('version','started_utc','pid','sha256','observer_pid')):
            return False
        raw=(folder/'samples.csv').read_bytes()
        last=rows[-1]
        return (check['rows']==len(rows) and check['bytes']==len(raw)
                and hashlib.sha256(raw).hexdigest()==check['csv_sha256']
                and check['last_utc']==last['utc'] and check['elapsed_s']==float(last['elapsed_s'])
                and check['pss_kib']==int(last['pss_kib']) and check['sample_error']==last['error']=='')
    except (OSError,TypeError,KeyError,ValueError):
        return False
