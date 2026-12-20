package ru.atlas.one;
import android.content.Context;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.json.JSONObject;

/** Opt-in snapshots with separate pre-edit and pre-trash quotas. Manual snapshots are never evicted. */
public final class AutoVersions {
    static final String PREF="atlas.versions";
    static final int[] LIMITS={0,16,64,256,1024};
    static int limit(Context c){return c.getSharedPreferences(PREF,0).getInt("limit",0);}
    public static int editLimit(Context c){return c.getSharedPreferences(PREF,0).getInt("editLimit",0);}
    public static void editLimit(Context c,int mb){
        for(int n:LIMITS)if(mb==n){c.getSharedPreferences(PREF,0).edit().putInt("editLimit",mb).apply();return;}
        throw new IllegalArgumentException();
    }
    public static void beforeTrash(Context c,File src)throws IOException{
        if(!src.isFile()||Files.isSymbolicLink(src.toPath()))return;
        snapshot(c,src,"trash",limit(c)*1048576L);
    }
    public static void beforeEdit(Context c,File src)throws IOException{
        snapshot(c,src,"edit",editLimit(c)*1048576L);
    }
    public static void manual(Context c,File src)throws IOException{
        snapshot(c,src,"manual",Long.MAX_VALUE);
    }
    private static synchronized void snapshot(Context c,File src,String reason,long max)throws IOException{
        if(max<=0)return;
        if(!src.isFile()||!src.getCanonicalFile().equals(src.getAbsoluteFile()))throw new IOException("Выберите обычный файл");
        boolean automatic=!"manual".equals(reason);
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
            JSONObject doc=new JSONObject().put("name",src.getName()).put("sha",hash).put("auto",automatic).put("reason",reason).put("path",src.getAbsolutePath()).put("date",System.currentTimeMillis());
            try(FileOutputStream file=new FileOutputStream(meta)){file.write(doc.toString().getBytes("UTF-8"));file.getFD().sync();}
            saved=true;
            if(!automatic)return;
            File[] list=dir.listFiles((d,n)->n.endsWith(".json"));
            if(list==null)return;
            Arrays.sort(list,Comparator.comparing(File::getName).reversed());
            long used=size;int kept=1;
            for(File desc:list){
                if(meta.equals(desc)||!desc.getName().matches("[0-9]+-[a-f0-9-]{36}\\.json"))continue;
                try{
                    JSONObject previous=new JSONObject(new String(Files.readAllBytes(desc.toPath()),"UTF-8"));
                    if(!previous.optBoolean("auto")||!reason.equals(previous.optString("reason","trash")))continue;
                    File other=new File(dir,desc.getName().replace(".json",""));
                    if(other.length()+used<=max&&kept<1000){used+=other.length();kept++;}
                    else if(other.delete())desc.delete();
                }catch(Exception ignored){/* skip unreadable records */}
            }
        }catch(Exception ex){throw new IOException("Версия не сохранена. Файл оставлен на месте",ex);}
        finally{if(!saved){meta.delete();data.delete();}}
    }
}
