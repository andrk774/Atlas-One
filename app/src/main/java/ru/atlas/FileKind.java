package ru.atlas;
import android.content.pm.PackageManager;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class FileKind {
    static int magic(InputStream in)throws IOException{
        int v=0;for(int i=0;i<4;i++){int next=in.read();if(next<0)return -1;v=v<<8|next;}return v;
    }
    static String detect(File f,PackageManager pm)throws IOException{
        int m;
        try(InputStream in=new FileInputStream(f)){m=magic(in);}
        if(m==0x52617221)return "rar";
        if(m==0x377abcaf)return "7z";
        if(m==0x89504e47)return "png";
        if((m>>>8)==0xffd8ff)return "jpg";
        if(m==0x47494638)return "gif";
        if(m!=0x504b0304&&m!=0x504b0506&&m!=0x504b0708)return "";
        try(ZipFile z=new ZipFile(f)){
            if(z.size()>120000)return "?";
            boolean index=false;int manifest=0,apk=0;
            Enumeration<? extends ZipEntry> files=z.entries();
            while(files.hasMoreElements()){
                ZipEntry e=files.nextElement();String name=e.getName();
                if(name.equals("AndroidManifest.xml"))manifest++;
                if(name.equals("toc.pb")||name.equals("manifest.json"))index=true;
                if(name.toLowerCase(Locale.ROOT).endsWith(".apk")){
                    if(++apk>500)return "?";
                    try(InputStream in=z.getInputStream(e)){if(magic(in)!=0x504b0304)return "?";}
                }
            }
            if(manifest>0){
                if(manifest!=1||index||pm==null)return "?";
                return pm.getPackageArchiveInfo(f.getAbsolutePath(),0)!=null?"apk":"?";
            }
            if(apk>0)return index||apk>1?"apks":"?";
            return "zip";
        }catch(ZipException malformed){return "?";}
    }
    static boolean mismatch(String type,String ext){
        if(type.equals("?"))return true;
        if(type.isEmpty())return ext.matches("apk|apks|xapk|zip|rar|7z");
        if(type.equals("zip"))return !ext.matches("zip|jar|cbz|epub|docx|pptx|xlsx|odt|ods|odp|aab|kmz");
        if(type.equals("rar"))return !ext.matches("rar|cbr");
        if(type.equals("jpg"))return !ext.matches("jpg|jpeg|jpe");
        if(type.equals("apks"))return !ext.matches("apks|xapk|apkm");
        return !type.equals(ext);
    }
    static String label(String type){
        return type.isEmpty()||type.equals("?")?"не определён":type.equals("apks")?"предположительно набор APK":type.toUpperCase(Locale.ROOT);
    }
}
