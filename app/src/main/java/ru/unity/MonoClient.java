package ru.unity;

import android.content.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;
import static ru.unity.UnityFile.*;

/** Only called by the background Unity reader. Files travel as descriptors, not Binder payloads. */
final class MonoClient implements AutoCloseable,ServiceConnection,ManagedBackend {
    private final Context app;
    private final CountDownLatch ready=new CountDownLatch(1);
    private volatile Messenger remote;
    private volatile Answer current;
    private boolean bound;
    MonoClient(Context c){app=c.getApplicationContext();}
    static boolean present(Context c){
        try(InputStream in=c.getAssets().open("ilspy/common.zip")){return in.read()!=-1;}
        catch(IOException e){return false;}
    }
    @Override public void onServiceConnected(ComponentName name,IBinder binder){remote=new Messenger(binder);ready.countDown();}
    @Override public void onServiceDisconnected(ComponentName name){
        remote=null;ready.countDown();
        Answer a=current;if(a!=null)a.waiting.countDown();
    }
    @Override public void onBindingDied(ComponentName name){onServiceDisconnected(name);}
    private static final class Answer extends ResultReceiver {
        final CountDownLatch waiting=new CountDownLatch(1);
        int size;String error="Движок ILSpy остановлен";
        Answer(){super(null);}
        @Override protected void onReceiveResult(int status,Bundle b){
            size=status;if(status<0&&b!=null)error=b.getString("error",error);waiting.countDown();
        }
    }
    @Override public byte[] analyze(byte[] data,int operation)throws IOException{
        check();
        need(data.length>0&&data.length<=32*MB,"Размер DLL");
        File src=null,dest=null;
        try{
            synchronized(this){
                if(!bound)bound=app.bindService(new Intent(app,ManagedService.class),this,Context.BIND_AUTO_CREATE);
            }
            need(bound&&ready.await(18,TimeUnit.SECONDS),"Нет подключения к ILSpy");
            src=File.createTempFile("atlas-in-",".tmp",app.getCacheDir());
            dest=File.createTempFile("atlas-out-",".tmp",app.getCacheDir());
            try(OutputStream out=new FileOutputStream(src)){out.write(data);}
            Answer answer=new Answer();current=answer;
            Messenger engine=remote;
            need(engine!=null,"ILSpy недоступен");
            try(ParcelFileDescriptor in=ParcelFileDescriptor.open(src,ParcelFileDescriptor.MODE_READ_ONLY);
                ParcelFileDescriptor out=ParcelFileDescriptor.open(dest,ParcelFileDescriptor.MODE_WRITE_ONLY)){
                Bundle b=new Bundle();b.putParcelable("src",in);b.putParcelable("dest",out);// Send a platform ResultReceiver, never an app-specific Parcelable subclass.
                Parcel parcel=Parcel.obtain();
                try{
                    answer.writeToParcel(parcel,0);parcel.setDataPosition(0);
                    b.putParcelable("reply",ResultReceiver.CREATOR.createFromParcel(parcel));
                }finally{parcel.recycle();}
                Message m=Message.obtain();m.what=operation;m.arg1=data.length;m.setData(b);engine.send(m);
                need(answer.waiting.await(160,TimeUnit.SECONDS),"ILSpy не ответил");
            }
            need(answer.size>0,answer.error);
            need(answer.size<=32*MB&&dest.length()==answer.size,"Повреждён ответ ILSpy");
            byte[] bytes=new byte[answer.size];
            try(DataInputStream in=new DataInputStream(new FileInputStream(dest))){in.readFully(bytes);}
            return bytes;
        }catch(InterruptedException e){
            close();Thread.currentThread().interrupt();throw new InterruptedIOException("Прервано");
        }catch(RemoteException|SecurityException e){throw new IOException("Сервис ILSpy недоступен",e);}
        finally{current=null;if(src!=null)src.delete();if(dest!=null)dest.delete();}
    }
    @Override public synchronized void close(){if(bound){app.unbindService(this);bound=false;}}
}
