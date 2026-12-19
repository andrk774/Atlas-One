package ru.atlas;
import android.app.job.*;
import android.os.PersistableBundle;
import java.io.*;
import java.util.*;
import java.nio.file.Files;
public class Routine extends JobService{
    final Map<Integer,Thread> jobs=new HashMap<>();
    static synchronized void log(android.content.Context context,int id,String status){
        android.content.SharedPreferences p=context.getSharedPreferences("settings",0);
        String key="routine."+id;
        String msg=android.text.format.DateFormat.format("dd.MM HH:mm",new Date())+" · "+status.replace('\n',' ');
        String previous=p.getString(key,"");
        String[] entries=previous.split("\n",20);
        StringBuilder log=new StringBuilder(msg);
        for(int i=0;i<Math.min(entries.length,19);i++)if(!entries[i].isEmpty())log.append('\n').append(entries[i]);
        p.edit().putString("lastjob",msg).putString(key,log.toString()).apply();
    }
    public boolean onStartJob(JobParameters params){
        if(ru.atlas.one.BackgroundPage.paused(this,6))return false;
        int id=params.getJobId();
        Thread t=new Thread(()->{
            Thread current=Thread.currentThread();
            String status;
            try{status=run(params.getExtras());}catch(Exception e){status="Задание прервано • "+e.getMessage();}
            log(this,id,status);
            new android.os.Handler(getMainLooper()).post(()->{
                if(jobs.get(id)==current){jobs.remove(id);jobFinished(params,false);}
            });
        });
        jobs.put(id,t);t.start();return true;
    }
    public boolean onStopJob(JobParameters p){
        Thread t=jobs.remove(p.getJobId());if(t!=null)t.interrupt();return false;
    }
    static void verify(File archive)throws IOException{
        byte[] bytes=new byte[65536];
        try(java.util.zip.ZipFile zip=new java.util.zip.ZipFile(archive)){
            Enumeration<? extends java.util.zip.ZipEntry> list=zip.entries();
            while(list.hasMoreElements()){
                java.util.zip.ZipEntry entry=list.nextElement();
                if(entry.isDirectory())continue;
                java.util.zip.CRC32 crc=new java.util.zip.CRC32();
                try(InputStream in=zip.getInputStream(entry)){
                    int n;while((n=in.read(bytes))!=-1){Ops.check();crc.update(bytes,0,n);}
                }
                if(crc.getValue()!=entry.getCrc())throw new IOException("Ошибка сверки ZIP");
            }
        }
    }
    static String run(PersistableBundle b)throws Exception{
        File src=new File(b.getString("src"));Ops.regular(src);
        if(!b.getBoolean("sort")){
            File folder=new File(b.getString("dest"));
            if(folder.getCanonicalFile().toPath().startsWith(src.getCanonicalFile().toPath()))
                throw new IOException("Выберите папку вне источника");
            File dest=Ops.child(folder,"Atlas-"+System.currentTimeMillis()+".zip");
            Packs.pack(Collections.singletonList(src),dest,0,null,s->Ops.check());
            verify(dest);return "ZIP сохранён и проверен";
        }
        int count=0;
        for(File f:Ops.list(src)){
            Ops.check();if(!f.isFile()||f.isHidden()||Files.isSymbolicLink(f.toPath()))continue;
            String ext=Packs.ext(f);
            String cat=ru.tools.Formats.category(f.getName());if(cat==null)cat=ext.matches("pdf|docx|txt|xlsx")?"Документы":Packs.known(f)?"Архивы":null;
            if(cat==null)continue;
            File folder=new File(src,cat);if(Files.isSymbolicLink(folder.toPath())||!folder.mkdir()&&!folder.isDirectory())continue;
            File next=new File(folder,f.getName());if(!next.exists()){Ops.move(f,next);count++;}
        }
        return "Перемещено • "+count;
    }
}
