package ru.atlas.one;
import android.content.Context;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.json.JSONObject;

/** Opt-in, bounded, immutable pre-trash snapshots. Manual snapshots are never evicted. */
public final class AutoVersions {
    static final String PREF="atlas.versions";
    static final int[] LIMITS={0,16,64,256,1024};
    static int limit(Context c){return c.getSharedPreferences(PREF,0).getInt("limit",0);}
    public static synchronized void beforeTrash(Context c,File src)throws IOException{
        long max=limit(c)*1048576L;
        if(max<=0||!src.isFile()||Files.isSymbolicLink(src.toPath()))return;
        File dir=new File(c.getNoBackupFilesDir(),"snapshots");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Недоступны версии файлов");
        long size=src.length(),time=src.lastModified();
        if(size>max||size+16777216>dir.getUsableSpace())throw new IOException("Файл сохранён на месте. Проверьте место и лимит автоматических версий");
        String id=System.currentTimeMillis()+"-"+UUID.randomUUID();
        File data=new File(dir,id),meta=new File(dir,id+".json");
        boolean saved=false;
        try{
            String hash;
            try(InputStream in=new FileInputStream(src);FileOutputStream out=new FileOutputStream(data)){
                hash=DocumentsPage.digest(in,out);out.getFD().sync();
            }
            if(size!=data.length()||time!=src.lastModified())throw new IOException("Исходник изменился");
            try(InputStream in=new FileInputStream(data)){
                if(!hash.equals(DocumentsPage.digest(in,null)))throw new IOException("Ошибка проверки копии");
            }
            JSONObject doc=new JSONObject().put("name",src.getName()).put("sha",hash).put("auto",true).put("date",System.currentTimeMillis());
            try(FileOutputStream file=new FileOutputStream(meta)){file.write(doc.toString().getBytes("UTF-8"));file.getFD().sync();}
            saved=true;
            File[] list=dir.listFiles((d,n)->n.endsWith(".json"));
            if(list==null)return;
            Arrays.sort(list,Comparator.comparing(File::getName).reversed());
            long used=size;int kept=1;
            for(File desc:list){
                if(meta.equals(desc)||!desc.getName().matches("[0-9]+-[a-f0-9-]{36}\\.json"))continue;
                try{
                    if(!new JSONObject(new String(Files.readAllBytes(desc.toPath()),"UTF-8")).optBoolean("auto"))continue;
                    File other=new File(dir,desc.getName().replace(".json",""));
                    if(other.length()+used<=max&&kept<1000){used+=other.length();kept++;}
                    else if(other.delete())desc.delete();
                }catch(Exception ignored){/* skip unreadable records */}
            }
        }catch(Exception ex){throw new IOException("Автокопия не создана. Файл оставлен на месте",ex);}
        finally{if(!saved){meta.delete();data.delete();}}
    }
}
