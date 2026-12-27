package ru.tools;

import android.app.Service;
import android.content.*;
import android.os.*;
import java.util.concurrent.*;
import static ru.tools.StudioProject.*;
import static ru.tools.AiNet.require;

/** Separate isolated UID. The caller sends only source and examples, never a file descriptor or key. */
public final class StudioSandbox extends Service {
    private static final String API="ru.atlas.one.STUDIO_TEST";
    private final Binder endpoint=new Binder(){
        @Override protected synchronized boolean onTransact(int action,Parcel in,Parcel out,int flags)throws RemoteException{
            if(action!=1&&action!=2)return super.onTransact(action,in,out,flags);
            in.enforceInterface(API);
            String file=in.readString(),code=in.readString(),method=in.readString(),cases=in.readString();
            Handler timer=new Handler(Looper.getMainLooper());
            Runnable stop=()->{
                if(android.os.Process.myUid()%100000>=90000)android.os.Process.killProcess(android.os.Process.myPid());
            };
            timer.postDelayed(stop,12000);
            try{
                Review r;
                if(action==1)r=inspect(file,code,method,cases);
                else{
                    ru.atlas.one.StudioJava.Result t=test(code,method,cases);
                    r=new Review();r.text="Предложение · "+t.passed+" из "+t.total+"\n"+t.report;
                }
                out.writeNoException();out.writeString(null);out.writeString(r.text);
                out.writeString(r.change==null?null:r.change.after);
                if(r.change!=null)out.writeString(r.change.note);
            }catch(Exception|LinkageError|StackOverflowError e){
                out.writeNoException();out.writeString(AiMemory.clip(String.valueOf(e.getMessage()),400));
            }finally{timer.removeCallbacks(stop);}
            return true;
        }
    };
    @Override public IBinder onBind(Intent i){return endpoint;}
    static Review check(Context app,String file,String code,String method,String cases,boolean suggest)throws Exception{
        require(code.length()<=24000&&method.length()<=100&&cases.length()<=4096,"Для теста Java допустимо 24 000 знаков кода и 4 096 знаков примеров");
        ArrayBlockingQueue<IBinder> connected=new ArrayBlockingQueue<>(1);
        ServiceConnection connection=new ServiceConnection(){
            public void onServiceConnected(ComponentName name,IBinder service){connected.offer(service);}
            public void onServiceDisconnected(ComponentName name){}
        };
        require(app.bindService(new Intent(app,StudioSandbox.class),connection,Context.BIND_AUTO_CREATE),"Проверка недоступна");
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            IBinder remote=connected.poll(5,TimeUnit.SECONDS);
            require(remote!=null,"Не запустился изолированный процесс");
            in.writeInterfaceToken(API);
            in.writeString(file);in.writeString(code);in.writeString(method);in.writeString(cases);
            require(remote.transact(suggest?1:2,in,out,0),"Не удалось проверить Java");
            out.readException();
            String error=out.readString();require(error==null,error);
            Review result=new Review();result.text=out.readString();
            String after=out.readString();if(after!=null)result.change=new Change(file,code,after,out.readString());
            return result;
        }catch(RemoteException e){throw new AiNet.Problem("Процесс проверки завершился. Сократите пример.");}
        finally{in.recycle();out.recycle();app.unbindService(connection);}
    }
}
