"""Small known-answer host tests. This benchmark is not a phone or an object-detector accuracy score."""
import os,time,json,statistics,resource
os.environ.setdefault("OMP_NUM_THREADS","1")
from pathlib import Path
import numpy as np
from ai_edge_litert.interpreter import Interpreter
import onnx,onnxruntime as ort
from onnx import helper as H, TensorProto as T
import flatbuffers, tflite as L
ort.disable_telemetry_events()
ort.set_default_logger_severity(3)
def relu():
    b=flatbuffers.Builder(512)
    def vec(name,values,add):
        getattr(L,name+'Vector')(b,len(values))
        for v in reversed(values):add(v)
        return b.EndVector()
    def table(name,**kw):
        getattr(L,name+'Start')(b)
        for k,v in kw.items():getattr(L,name+'Add'+k)(b,v)
        return getattr(L,name+'End')(b)
    ints=lambda n,*v:vec(n,v,b.PrependInt32)
    refs=lambda n,*v:vec(n,v,b.PrependUOffsetTRelative)
    ts=[table('Tensor',Name=b.CreateString(n),Type=L.TensorType.FLOAT32,Shape=ints('TensorStartShape',1,8)) for n in ('x','y')]
    op=table('Operator',Inputs=ints('OperatorStartInputs',0),Outputs=ints('OperatorStartOutputs',1))
    graph=table('SubGraph',Name=b.CreateString('main'),Inputs=ints('SubGraphStartInputs',0),Outputs=ints('SubGraphStartOutputs',1),Tensors=refs('SubGraphStartTensors',*ts),Operators=refs('SubGraphStartOperators',op))
    code=table('OperatorCode',BuiltinCode=L.BuiltinOperator.RELU,DeprecatedBuiltinCode=L.BuiltinOperator.RELU)
    model=table('Model',Version=3,OperatorCodes=refs('ModelStartOperatorCodes',code),Subgraphs=refs('ModelStartSubgraphs',graph),Buffers=refs('ModelStartBuffers',table('Buffer')))
    b.Finish(model,file_identifier=b'TFL3')
    return bytes(b.Output())
def onnx_model():
    desc=lambda n:H.make_tensor_value_info(n,T.FLOAT,[1,8])
    model=H.make_model(H.make_graph([H.make_node('Relu',['x'],['y'])],'probe',[desc('x')],[desc('y')]),opset_imports=[H.make_opsetid('',13)],ir_version=9)
    onnx.checker.check_model(model)
    return model.SerializeToString()
def open_model(data,kind):
    if kind=='onnx':
        options=ort.SessionOptions();options.intra_op_num_threads=1;options.inter_op_num_threads=1
        s=ort.InferenceSession(data,options,providers=['CPUExecutionProvider'])
        return lambda x:s.run(None,{'x':x})[0]
    engine=Interpreter(model_content=data,num_threads=1)
    engine.allocate_tensors()
    def run(x):
        engine.set_tensor(0,x);engine.invoke();return engine.get_tensor(1)
    return run
def check():
    data=Path('app/src/main/assets/vision/detect.tflite').read_bytes()
    t=Interpreter(model_content=data,num_threads=1)
    t.allocate_tensors()
    info=t.get_input_details()+t.get_output_details()
    assert [tuple(m['shape']) for m in info]==[(1,300,300,3),(1,10,4),(1,10),(1,10),(1,)]
    assert [m['dtype'] for m in info]==[np.uint8]+[np.float32]*4
    t.set_tensor(info[0]['index'],np.zeros((1,300,300,3),dtype=np.uint8));t.invoke()
    ops=sorted(set(x['op_name'] for x in t._get_ops_details()))
    print('SSD',len(data),[str(m['shape']) for m in info],ops)
    x=np.random.default_rng(123).standard_normal((100,1,8),dtype=np.float32)
    for name,model in [('tflite',relu()),('onnx',onnx_model())]:
        start=time.perf_counter_ns();predict=open_model(model,name)
        cold=(time.perf_counter_ns()-start)/1e6
        elapsed=[]
        for row in x:
            start=time.perf_counter_ns();output=predict(row)
            elapsed.append((time.perf_counter_ns()-start)/1e6)
            np.testing.assert_array_equal(output,np.maximum(row,0))
        print(name,'ReLU x100, host only',dict(bytes=len(model),startup_ms=cold,median_ms=statistics.median(elapsed),cumulative_host_peak_kib=resource.getrusage(resource.RUSAGE_SELF).ru_maxrss))
if __name__=='__main__':check()
