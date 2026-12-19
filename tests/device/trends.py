"""Summarize observed data only. The independent soak validator decides coverage."""
import csv, json, statistics, sys
from pathlib import Path
def describe(folder):
    with (folder/'samples.csv').open(encoding='utf-8',newline='') as f:
        rows=list(csv.DictReader(f))
    accepted=[row for row in rows if row.get('pss_kib') and not row.get('error')]
    if not accepted:raise ValueError("No usable measurements")
    pids=sorted({row['pid'] for row in accepted})
    memory=[int(row['pss_kib']) for row in accepted]
    window=min(30,len(accepted)//2)
    res={'valid_rows':len(accepted),'other_rows':len(rows)-len(accepted),'pids':pids,
         'pss_kib_first_last_max':[memory[0],memory[-1],max(memory)]}
    if window>=5 and len(pids)==1:
        res['window_samples']=window
        res['median_change_kib']=statistics.median(memory[-window:])-statistics.median(memory[:window])
    for key in ('battery_temperature_c','battery_percent'):
        values=[float(r[key]) for r in accepted if r.get(key)]
        if values:res[key+'_first_last_max']=[values[0],values[-1],max(values)]
    return res
if __name__=='__main__':
    print(json.dumps(describe(Path(sys.argv[1])),indent=2))
