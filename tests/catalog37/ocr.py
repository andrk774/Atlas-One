"""Compare local Tesseract on labelled test text at a selected crop. No photos collected."""
from pathlib import Path
import subprocess as sp,tempfile
from PIL import Image,ImageDraw,ImageFont
def distance(a,b):
    row=list(range(len(b)+1))
    for i,x in enumerate(a):
        prev=row;row=[i+1]
        for j,y in enumerate(b):
            row.append(min(row[-1]+1,prev[j+1]+1,prev[j]+(x!=y)))
    return row[-1]
def recognize(img,lang):
    import io
    buf=io.BytesIO();img.save(buf,format='PNG')
    return sp.run(['tesseract','stdin','stdout','-l',lang,'--psm','7'],input=buf.getvalue(),stdout=sp.PIPE,timeout=10,check=True).stdout.decode().strip()
def run():
    font=ImageFont.truetype('DejaVuSans.ttf',40)
    for lang,target in [('rus','Солнце встаёт над рекой'),('eng','Local reading without a network')]:
        page=Image.new('L',(860,235),255)
        draw=ImageDraw.Draw(page)
        draw.text((22,12),'1234567',fill=0,font=font)
        draw.text((22,114),target,fill=0,font=font)
        text=recognize(page.crop((0,94,860,195)),lang)
        assert text and '1234567' not in text
        print(lang,'reference',target,'read',text,'CER',distance(target,text)/len(target))
if __name__=='__main__':run()
