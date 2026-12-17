package ru.unity;

import android.content.Context;
import android.os.Process;
import java.io.*;
import java.util.zip.*;

/** Called only in the private Mono service, on its single worker thread. */
final class AtlasBridge {
    private static File managed;
    private static native byte[] analyze(String root,String libs,byte[] data,int operation);
    static byte[] run(Context context,byte[] data,int operation)throws IOException{
        if(managed==null){
            String abi=System.getProperty("os.arch","");
            if(abi.equals("aarch64")||abi.equals("arm64"))abi="arm64-v8a";
            else if(abi.startsWith("arm"))abi="armeabi-v7a";
            else if(Process.is64Bit())abi="x86_64";
            else abi="x86";
            File dir=new File(context.getCodeCacheDir(),"cs24");
            if(!dir.isDirectory()&&!dir.mkdir())throw new IOException("Нет места для ILSpy");
            unpack(context,dir,"common");unpack(context,dir,abi);
            System.loadLibrary("System.Security.Cryptography.Native.Android");
            System.loadLibrary("atlasmanaged");managed=dir;
        }
        byte[] result=analyze(managed.getAbsolutePath(),context.getApplicationInfo().nativeLibraryDir,data,operation);
        if(result==null)throw new IOException("Не удалось запустить ILSpy");
        return result;
    }
    private static void unpack(Context c,File dir,String key)throws IOException{
        try(ZipInputStream z=new ZipInputStream(c.getAssets().open("ilspy/"+key+".zip"))){
            ZipEntry e;
            byte[] buffer=new byte[32768];
            while((e=z.getNextEntry())!=null){
                String name=e.getName();
                if(!name.matches("[a-zA-Z0-9._-]+[.]dll"))throw new IOException("Повреждены файлы ILSpy");
                File dest=new File(dir,name);
                if(dest.exists()&&!dest.delete())throw new IOException("Ошибка подготовки ILSpy");
                try(OutputStream out=new FileOutputStream(dest)){
                    dest.setReadOnly();
                    int n;while((n=z.read(buffer))!=-1)out.write(buffer,0,n);
                }
            }
        }
    }
}
