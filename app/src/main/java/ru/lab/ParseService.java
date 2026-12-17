package ru.lab;

import android.app.Service;
import android.content.Intent;
import android.os.*;

/** Only source bytes and numeric syntax records cross the isolated process boundary. */
public final class ParseService extends Service {
    static final String ID="ru.lab.syntax";
    private final Binder endpoint=new Binder(){
        @Override protected boolean onTransact(int code, Parcel in,Parcel out,int flags)throws RemoteException{
            if(code!=FIRST_CALL_TRANSACTION)return super.onTransact(code,in,out,flags);
            in.enforceInterface(ID);
            byte[] bytes=in.createByteArray();
            int[] result=bytes!=null&&bytes.length<=524288?PyTree.parse(bytes):null;
            out.writeNoException();out.writeIntArray(result);return true;
        }
    };
    @Override public IBinder onBind(Intent intent){return endpoint;}
    static Diagram analyze(IBinder service,byte[] bytes)throws Exception{
        if(bytes.length>524288)throw new IllegalArgumentException("Для схемы выберите фрагмент Python до 512 КиБ.");
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(ID);in.writeByteArray(bytes);
            if(!service.transact(IBinder.FIRST_CALL_TRANSACTION,in,out,0))throw new RemoteException();
            out.readException();
            return new Diagram(bytes,out.createIntArray());
        }finally{in.recycle();out.recycle();}
    }
}
