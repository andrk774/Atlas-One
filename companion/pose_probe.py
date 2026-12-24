"""Optional local MediaPipe preview of four Lumen arm angles. No image persistence or automatic model download."""
import argparse, math, time
from pathlib import Path

def joints(points,previous=None):
    values=[]
    for s,e,w,h in ((11,13,15,23),(12,14,16,24)):
        if not points or len(points)<=h:return previous
        for i in [s,e,w,h]:
            if len(points[i])!=3 or not all(map(math.isfinite,points[i])) or points[i][2]<.65:return previous
        def angle(i,j,k):
            a,b,c=(points[n] for n in (i,j,k))
            x,y=a[0]-b[0],a[1]-b[1];u,v=c[0]-b[0],c[1]-b[1]
            if min(math.hypot(x,y),math.hypot(u,v))<1e-6:return None
            return math.degrees(math.atan2(abs(x*v-y*u),x*u+y*v))
        shoulder,elbow=angle(h,s,e),angle(s,e,w)
        if shoulder is None or elbow is None:return previous
        values.extend((min(25,shoulder),min(90,180-elbow)))
    if previous is not None:values=[a*.65+b*.35 for a,b in zip(previous,values)]
    return tuple(round(v) for v in values)

def demo(model,index):
    if not model.is_file():raise ValueError('Select a local pose_landmarker.task model')
    import cv2,mediapipe as mp
    vision=mp.tasks.vision
    config=vision.PoseLandmarkerOptions(base_options=mp.tasks.BaseOptions(model_asset_path=str(model)),running_mode=vision.RunningMode.VIDEO,num_poses=1)
    cap=cv2.VideoCapture(index)
    last=None;stamp=0
    try:
        if not cap.isOpened():raise RuntimeError('Нет доступа к камере')
        with vision.PoseLandmarker.create_from_options(config) as detector:
            while True:
                ok,bgr=cap.read()
                if not ok:break
                h,w=bgr.shape[:2]
                rgb=mp.Image(image_format=mp.ImageFormat.SRGB,data=cv2.cvtColor(bgr,cv2.COLOR_BGR2RGB))
                stamp=max(stamp+1,time.monotonic_ns()//1000000)
                result=detector.detect_for_video(rgb,stamp)
                points=[(p.x*w,p.y*h,p.visibility or 0) for p in result.pose_landmarks[0]] if result.pose_landmarks else []
                last=joints(points,last)
                cv2.putText(bgr,'Lumen '+str(last or '-'),(12,30),cv2.FONT_HERSHEY_SIMPLEX,.65,(0,250,180),2)
                cv2.imshow('Lumen',bgr)
                if cv2.waitKey(10)==27 or cv2.getWindowProperty('Lumen',cv2.WND_PROP_VISIBLE)<1:break
    finally:cap.release();cv2.destroyAllWindows()

if __name__=='__main__':
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('model',type=Path);cli.add_argument('--camera',type=int,required=True)
    args=cli.parse_args();demo(args.model,args.camera)
