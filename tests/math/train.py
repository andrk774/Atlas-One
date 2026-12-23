"""Offline build helper for the small one-line glyph classifier. Not used in Android."""
from pathlib import Path
from PIL import Image,ImageFont,ImageDraw,ImageFilter
import json,random,subprocess,numpy as np,sys
from sklearn.datasets import load_digits
from sklearn.neural_network import MLPClassifier
from sklearn.model_selection import train_test_split
from sklearn.metrics import accuracy_score
r=random.Random(35)
np.random.seed(35)
labels="0123456789+-x/=()y"
fonts=sorted(set(subprocess.check_output(['fc-list',':lang=en','-f','%{file}\n'],text=True).splitlines()))
fonts=[ImageFont.truetype(f,48) for f in fonts if f.endswith(('.ttf','.otf')) and any(x in f for x in ('liberation','lato','dejavu','lmroman','NotoSans-','NotoSerif-','urw-base35','lmmono','texgyre'))]
def sample(a):
 a=a.rotate(r.uniform(-9,9),resample=Image.Resampling.BILINEAR)
 if r.random()<.42:a=a.filter(ImageFilter.MaxFilter(3))
 a=a.transform(a.size,Image.Transform.AFFINE,(1,r.uniform(-.19,.19),0,0,r.uniform(.75,1.2),0),Image.Resampling.BILINEAR)
 a=a.point(lambda p:255 if p>120 else 0)
 if not a.getbbox():return None
 a=a.crop(a.getbbox())
 k=16/max(a.size)
 w,h=(max(1,int(v*k+.5)) for v in a.size)
 buf=Image.new('L',(18,18))
 buf.paste(a.resize((w,h),Image.Resampling.BOX),((18-w)//2,(18-h)//2))
 return np.array(buf).flatten()/255
def scripted(c):
 im=Image.new('L',(96,96)); draw=ImageDraw.Draw(im)
 if c in '+-x/=()y1470' and r.random()<.4:
  paths={'+':[[1,5,9,5],[5,1,5,9]],'-':[[1,5,9,5]],'x':[[1,1,9,9],[9,1,1,9]],'/':[[8,0,2,10]],'=':[[1,3,9,3],[1,7,9,7]],'(':[[7,0,5,2,4,5,5,8,7,10]],')':[[3,0,5,2,6,5,5,8,3,10]],'y':[[1,1,5,6,8,1,3,10]],'1':[[2,3,6,0,6,10]],'4':[[6,0,1,7,9,7],[7,3,7,10]],'7':[[1,0,9,0,4,10]],'0':[[5,0,2,1,1,5,2,9,5,10,8,9,9,4,8,1,5,0]]}
  stroke=r.randint(2,7)
  for path in paths[c]: draw.line([28+4*x+r.randint(-2,2) for x in path],fill=255,width=stroke,joint="curve")
 else:
  f=r.choice(fonts); char={'x':r.choice('x×X'),'1':r.choice('11l'),'0':r.choice('0O')}.get(c,c)
  draw.text((48,46),char,255,font=f,anchor="mm",stroke_width=r.choice([0,0,1]))
 return sample(im)
x=[];y=[]
for i,c in enumerate(labels):
 for _ in range(850):
  z=scripted(c)
  if z is not None:x.append(z);y.append(i)
data=load_digits()
# Separate handwritten holdout before augmentation.
for image,target in zip(data.images[:1500],data.target[:1500]):
 for _ in range(4):
  im=Image.new("L",(96,96))
  im.paste(Image.fromarray((image*15.9).astype('uint8')).resize((46,54),Image.Resampling.BILINEAR),(25,20))
  x.append(sample(im));y.append(target)
X,T,Y,V=train_test_split(np.asarray(x,dtype=np.float32),y,test_size=.12,random_state=35)
print(len(X),len(T),len(fonts),flush=True)
net=MLPClassifier(hidden_layer_sizes=(96,48),max_iter=45,early_stopping=True,random_state=35,learning_rate_init=.003,n_iter_no_change=6).fit(X,Y)
layers=[]
for w,b in zip(net.coefs_,net.intercepts_):
 scale=float(abs(w).max()/127)
 layers.append([len(b),scale,(w/scale).round().astype('int8').flatten().tolist(),b.astype(float).round(6).tolist()])
out=Path(__file__).resolve().parents[2]/'app/src/main/assets/math/glyphs.js'
out.write_text("self.glyphs="+json.dumps([labels,layers],separators=(',',':'))+';\n')
print('Validation, isolated characters, synthetic + augmented',net.score(T,V),flush=True)
test=[]
for image in data.images[1500:]:
 im=Image.new('L',(96,96));im.paste(Image.fromarray((image*15.9).astype('uint8')).resize((46,54),Image.Resampling.BILINEAR),(25,20))
 test.append(sample(im))
print('Handwritten holdout, isolated digits',net.score(test,data.target[1500:]))
