"""Run the embedded detector offline with the LiteRT Python interpreter, Pillow and NumPy."""
import sys, zipfile, hashlib
from pathlib import Path
import numpy as np
from PIL import Image
from ai_edge_litert.interpreter import Interpreter
with zipfile.ZipFile('Atlas-One.apk') as apk:
    labels=apk.read('assets/vision/labelmap.txt').decode().splitlines()
    model=apk.read('assets/vision/detect.tflite')
print('model',hashlib.sha256(model).hexdigest())
image=Path(sys.argv[1])
print('image',hashlib.sha256(image.read_bytes()).hexdigest())
pixels=np.asarray(Image.open(image).convert('RGB').resize((300,300),Image.Resampling.BILINEAR),dtype=np.uint8)
runner=Interpreter(model_content=model,num_threads=2)
runner.allocate_tensors()
runner.set_tensor(runner.get_input_details()[0]['index'],pixels[None])
runner.invoke()
boxes,ids,scores,count=[runner.get_tensor(v['index']) for v in runner.get_output_details()]
print('tensor shapes',boxes.shape,ids.shape,scores.shape,count.shape)
assert boxes.shape==(1,10,4) and ids.shape==(1,10) and scores.shape==(1,10) and count.shape==(1,)
found=[]
for j in range(int(count[0])):
    if scores[0,j]>=0.5:
        tag=labels[int(ids[0,j])+1]
        found.append(tag)
        print('detected',tag,round(float(scores[0,j]),4))
if len(sys.argv)>2:assert sys.argv[2] in found
