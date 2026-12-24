"""Small original, procedural glTF 2.0 sample. Flat-shaded octahedron, Y up, metres."""
import json,struct,math
from pathlib import Path
def make():
    equator=[(1.,0.,0.),(0.,0.,1.),(-1.,0.,0.),(0.,0.,-1.)]
    vertices=[];normals=[]
    for s in [-1,1]:
        for i,v in enumerate(equator):
            other=equator[(i+1)%4]
            face=[(0.,float(s),0.),v,other]
            if s>0:face.reverse()
            vertices.extend(face)
            normals.extend([tuple(n/math.sqrt(3) for n in (v[0]+other[0],s,v[2]+other[2]))]*3)
    data=b''.join(struct.pack('<3f',*v) for v in vertices+normals)
    spec={'asset':{'version':'2.0','generator':'Atlas One test geometry'},'scene':0,'scenes':[{'nodes':[0]}],
          'nodes':[{'name':'Octahedron','mesh':0}],'meshes':[{'primitives':[{'attributes':{'POSITION':0,'NORMAL':1},'material':0}]}],
          'materials':[{'pbrMetallicRoughness':{'baseColorFactor':[.02,.55,.43,1.0],'metallicFactor':.15,'roughnessFactor':.38}}],
          'buffers':[{'byteLength':len(data)}],'bufferViews':[{'buffer':0,'byteOffset':n*288,'byteLength':288,'target':34962} for n in (0,1)],
          'accessors':[{'bufferView':n,'componentType':5126,'count':24,'type':'VEC3'} for n in (0,1)]}
    spec['accessors'][0].update(min=[-1]*3,max=[1]*3)
    meta=json.dumps(spec,separators=(',',':')).encode()
    meta+=b' '*(-len(meta)%4)
    return struct.pack('<4sIII4s',b'glTF',2,28+len(meta)+len(data),len(meta),b'JSON')+meta+struct.pack('<I4s',len(data),b'BIN\0')+data
if __name__=='__main__':
    target=Path(__file__).resolve().parents[2]/'app/src/gltfProbe/assets/gem.glb'
    target.write_bytes(make())
