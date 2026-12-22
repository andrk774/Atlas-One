package ru.atlas.one;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.*;
import java.util.*;

/** Isolated UID. Only a read-only package descriptor and its own save data cross Binder. */
public final class JavaSandbox extends Service {
    private static final String TOKEN="ru.atlas.one.JAVA1";
    private PocketVM vm;
    private String session;
    private JavaCheckpoint history;
    static final class Frame {
        String log;int remaining;
        boolean active,tick;
        List<String> draw,buttons,audio;
        int[] kinds;
        byte[] records,checkpoint;
    }
    private final Binder endpoint=new Binder(){
        @Override protected synchronized boolean onTransact(int action,Parcel in,Parcel out,int flags)throws RemoteException{
            if(action!=1&&action!=2&&action!=3)return super.onTransact(action,in,out,flags);
            in.enforceInterface(TOKEN);
            String requested=in.readString();
            Handler timer=new Handler(Looper.getMainLooper());
            Runnable abort=()->{
                if(android.os.Process.myUid()%100000>=90000)android.os.Process.killProcess(android.os.Process.myPid());
            };
            timer.postDelayed(abort,8000);
            try{
                if(action==1){
                    vm=null;session=null;
                    try(InputStream file=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.CREATOR.createFromParcel(in))){
                        String ext=in.readString(),entry=in.readString();boolean midlet=in.readInt()==1;
                        JavaLibrary.Profile p=JavaLibrary.Profile.restore(requested,in.createByteArray());
                        byte[] resume=in.createByteArray();
                        if(resume!=null&&!midlet)throw new IOException("Точки возврата доступны только для Java ME");
                        history=resume==null?new JavaCheckpoint(p.records):JavaCheckpoint.decode(resume);
                        p.records=history.initial;
                        PocketVM created=new PocketVM(p);
                        created.start(file,ext,entry,midlet,p.args);
                        if(resume!=null)history.replay(created);
                        session=requested;vm=created;
                    }
                }else{
                    if(vm==null||!requested.equals(session))throw new IOException("Запустите программу заново");
                    if(action==2){
                        int kind=in.readInt(),x=in.readInt(),y=in.readInt();
                        String[] fields=in.createStringArray();
                        if(fields!=null)for(int k=0;k<fields.length;k++)if(fields[k]!=null)vm.edit(k,fields[k]);
                        JavaCheckpoint.dispatch(vm,kind,x,y);
                        if(vm.screen!=null)history.add(kind,x,y);
                    }
                }
                byte[] saved=vm.save(),checkpoint=action==3?history.encode(vm):null;
                int[] kinds=new int[vm.kinds.size()];for(int k=0;k<kinds.length;k++)kinds[k]=vm.kinds.get(k);
                out.writeNoException();out.writeString(null);out.writeString(vm.log.toString());
                out.writeInt(vm.screen!=null||!vm.labels.isEmpty()?1:0);out.writeStringList(vm.drawing);out.writeStringList(vm.labels);out.writeByteArray(saved);
                out.writeInt(vm.requested()?1:0);out.writeIntArray(kinds);out.writeStringList(vm.audio);out.writeByteArray(checkpoint);out.writeInt(vm.remaining);vm.audio.clear();
                return true;
            }catch(Exception|StackOverflowError|LinkageError ex){
                if(action!=3){vm=null;session=null;}out.writeNoException();
                String s=ex.getMessage();if(s==null||s.isEmpty())s=ex.getClass().getSimpleName();
                out.writeString(s.substring(0,Math.min(s.length(),360)));return true;
            }finally{timer.removeCallbacks(abort);}
        }
    };
    @Override public IBinder onBind(Intent i){return endpoint;}
    static Frame transact(IBinder service,String session,File file,JavaLibrary.Info item,JavaLibrary.Profile p,int key,boolean down)throws Exception{
        return event(service,session,file,item,p,down?JavaCheckpoint.DOWN:JavaCheckpoint.UP,key,0,null,null);
    }
    static Frame event(IBinder service,String session,File file,JavaLibrary.Info item,JavaLibrary.Profile p,int kind,int x,int y,String[] fields,byte[] resume)throws Exception{
        if(service==null)throw new IOException("Локальный процесс остановлен");
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(TOKEN);in.writeString(session);
            if(file!=null){
                try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)){
                    fd.writeToParcel(in,0);
                }
                in.writeString(item.ext);
                boolean me=!item.midlet.isEmpty();
                in.writeString(me?item.midlet:item.main);in.writeInt(me?1:0);in.writeByteArray(p.backup(session));in.writeByteArray(resume);
            }else{in.writeInt(kind);in.writeInt(x);in.writeInt(y);in.writeStringArray(fields);}
            if(!service.transact(file!=null?1:kind==0?3:2,in,out,0))throw new IOException("Нет ответа от Java");
            out.readException();
            String problem=out.readString();if(problem!=null)throw new IOException(problem);
            Frame frame=new Frame();frame.log=out.readString();frame.active=out.readInt()==1;
            frame.draw=out.createStringArrayList();frame.buttons=out.createStringArrayList();frame.records=out.createByteArray();
            frame.tick=out.readInt()==1;frame.kinds=out.createIntArray();frame.audio=out.createStringArrayList();frame.checkpoint=out.createByteArray();frame.remaining=out.readInt();
            return frame;
        }finally{out.recycle();in.recycle();}
    }
}
