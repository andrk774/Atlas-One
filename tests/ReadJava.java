package ru.paket;
import java.io.*;
/** Read the application's own class from an actual APK. */
public final class ReadJava {
    public static void main(String[] args)throws Exception{
        ApkIndex apk=new ApkIndex(new File(args[0]));
        int decoded=0;
        for(String file:apk.dex){
            for(String name:apk.classes(file)){
                if(!name.equals("ru.paket.Main")&&!name.equals("ru.paket.Main$App")&&!name.equals("ru.paket.ApkViewer"))continue;
                String source=JavaPreview.read(apk,file,name,new File(System.getProperty("java.io.tmpdir")));
                if(!source.contains("package ru.paket;")||!source.contains(name.endsWith("$App")?"class App":"onCreate("))throw new AssertionError(source.substring(0,Math.min(420,source.length())));
                System.out.println("PASS JADX "+name+", "+source.length()+" characters");
                decoded++;
            }
        }
        if(decoded!=3)throw new AssertionError(decoded);
        try{
            JavaPreview.read(apk,apk.dex.get(0),"no.SuchClass",new File(System.getProperty("java.io.tmpdir")));
            throw new AssertionError("Incorrect class");
        }catch(IOException expected){System.out.println("PASS unknown class");}
    }
}
