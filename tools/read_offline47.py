#!/usr/bin/env python3
"""Inspect the built-in dictionaries and the Tatoeba attribution table without Android or internet."""
from pathlib import Path
from struct import unpack_from
import csv, gzip, sys, argparse
from zipfile import ZipFile

BASE=Path(__file__).resolve().parents[1]
ASSETS=BASE/'app/src/main/assets'
ROOT='language/offline47/'


def catalog(read):
    return {tag:(name,int(count),file) for tag,file,count,name in
            csv.reader(read(ROOT+'index.tsv').decode().splitlines(),delimiter='\t')}


def table(data):
    raw=gzip.decompress(data)
    n,=unpack_from('>I',raw)
    cursor=4
    last=0
    for _ in range(n):
        key,size=unpack_from('>IH',raw,cursor)
        cursor+=6
        if key<=last or not 0<size<=4096 or cursor+size>len(raw):
            raise ValueError("Invalid table row")
        phrases=raw[cursor:cursor+size].decode().split('\t')
        if not all(x.strip() for x in phrases):
            raise ValueError("Empty entry")
        yield key,phrases
        last=key
        cursor+=size
    if cursor!=len(raw):
        raise ValueError("Trailing data")


def verify(read,compare):
    entries=catalog(read)
    ref=list(csv.reader((BASE/'docs/0.46/languages46.csv').read_text(encoding='utf-8-sig').splitlines(),delimiter=';'))
    assert list(entries)==[row[0] for row in ref[1:]] and len(entries)==233
    languages={};seen={}
    for tag,(label,count,file) in entries.items():
        assert label and count>0
        if file not in seen:
            name=ROOT+file+'.bin'
            data=read(name)
            if compare:assert data==(ASSETS/name).read_bytes()
            bits=bytearray((entries['en'][1]+8)//8)
            n=0
            for num,_ in table(data):
                assert 1<=num<=entries['en'][1]
                bits[num//8]|=1<<(num%8)
                n+=1
            seen[file]=int.from_bytes(bits,'little')
        languages[tag]=seen[file]
        assert languages[tag].bit_count()==count
    report=list(csv.reader((BASE/'docs/0.47/languages47.csv').read_text(encoding='utf-8-sig').splitlines(),delimiter=';'))
    assert len(report)==234
    pair_counts=[]
    for code,label,n,n_ru,min_count,real in report[1:]:
        assert entries[code]==(label,int(n),real)
        bits=languages[code]
        assert (bits & languages['ru']).bit_count()==int(n_ru)
        counts=[(bits&other).bit_count() for t,other in languages.items() if t!=code]
        assert min(counts)==int(min_count)>0
        pair_counts.extend(counts)
    for f in ('licenses/offline47.txt','licenses/tatoeba47.bin','language/atlas-piqd.otf',ROOT+'index.tsv'):
        assert read(f)==(ASSETS/f).read_bytes()
    links=0
    for row in gzip.decompress(read('licenses/tatoeba47.bin')).decode().splitlines()[1:]:
        tag,num,english,author,target,contributor=row.split('\t')
        assert author and contributor and english.isdecimal() and target.isdecimal()
        assert (languages[tag]>>int(num)) & 1
        links+=1
    print(f'{len(entries)} language codes / {len(seen)} dictionary files / {links} attributed pairs')
    print(f'{len(pair_counts)} ordered combinations with shared entries, minimum {min(pair_counts)}')
    print('PASS file contents, coverage and attribution indices. No assessment of translation quality.')


def main():
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--apk',type=Path)
    cli.add_argument('--check',action='store_true')
    cli.add_argument('--credits',action='store_true')
    cli.add_argument('codes',nargs='*')
    args=cli.parse_args()
    apk=ZipFile(args.apk) if args.apk else None
    def read(name):
        return apk.read('assets/'+name) if apk else (ASSETS/name).read_bytes()
    if args.credits:
        sys.stdout.buffer.write(gzip.decompress(read('licenses/tatoeba47.bin')))
    elif args.check:
        verify(read,bool(apk))
    else:
        rows=catalog(read)
        if not args.codes:
            for k,(label,n,file) in rows.items():print(k,label,n,sep='\t')
        else:
            if len(args.codes)!=2 or not set(args.codes)<=rows.keys():
                cli.error('Give two supported codes, e.g. en ru')
            a,b=(dict(table(read(ROOT+rows[k][2]+'.bin'))) for k in args.codes)
            for i,phrases in a.items():
                if i in b:print(i,' | '.join(phrases),' | '.join(b[i]),sep='\t')
    if apk:apk.close()


if __name__=='__main__':
    main()
