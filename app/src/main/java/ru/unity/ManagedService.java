package ru.unity;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Non-exported service. Keep Mono calls on one thread, away from the UI process. */
public final class ManagedService extends Service {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final HandlerThread worker=new HandlerThread("Mono analysis");
    private Messenger endpoint;
    private final Runnable stopWorker=()->android.os.Process.killProcess(android.os.Process.myPid());
    @Override public void onCreate(){
        super.onCreate();worker.start();
        endpoint=new Messenger(new Handler(worker.getLooper(),this::handle));
    }
    private boolean handle(Message msg){
        Bundle b=msg.getData();
        ResultReceiver reply=androidx.core.os.BundleCompat.getParcelable(b,"reply",ResultReceiver.class);
        ParcelFileDescriptor input=androidx.core.os.BundleCompat.getParcelable(b,"src",ParcelFileDescriptor.class),output=androidx.core.os.BundleCompat.getParcelable(b,"dest",ParcelFileDescriptor.class);
        if(reply==null||input==null||output==null){
            if(input!=null)try{input.close();}catch(IOException ignored){}
            if(output!=null)try{output.close();}catch(IOException ignored){}
            if(reply!=null){
                Bundle error=new Bundle();
                error.putString("error","Нет входного или выходного файла");
                reply.send(-1,error);
            }
            return true;
        }
        main.postDelayed(stopWorker,155000);
        int status=-1;
        Bundle info=new Bundle();
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(input);
            OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(output)){
            int size=msg.arg1;
            if(size<=0||size>32*UnityFile.MB)throw new IOException("Объём DLL вне диапазона");
            byte[] buf=new byte[size];new DataInputStream(in).readFully(buf);
            byte[] answer=AtlasBridge.run(this,buf,msg.what);
            if(answer.length<2||answer[0]!='+')throw new IOException(answer.length>1?
                new String(answer,1,Math.min(300,answer.length-1),StandardCharsets.UTF_8):"Пустой ответ ILSpy");
            out.write(answer,1,answer.length-1);
            out.flush();status=answer.length-1;
        }catch(Throwable e){
            status=-1;info.putString("error",String.valueOf(e.getMessage()));
        }finally{main.removeCallbacks(stopWorker);}
        reply.send(status,info);
        return true;
    }
    @Override public IBinder onBind(Intent intent){return endpoint.getBinder();}
    @Override public void onDestroy(){
        super.onDestroy();
        // This process is dedicated to one private service. Release the JIT, its
        // thread state and any unfinished analysis after the last client leaves.
        stopWorker.run();
    }
}
