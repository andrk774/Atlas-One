package ru.atlas;
import android.app.job.*;
import android.os.PersistableBundle;
import java.io.*;
import java.util.*;
import java.nio.file.Files;
public class Routine extends JobService{
    final Map<Integer,Thread> jobs=new HashMap<>();
    public boolean onStartJob(JobParameters params){
        Thread t=new Thread(()->{
            String status;
            try{status=run(params.getExtras());}catch(Exception e){status="Задание прервано • "+e.getMessage();}
            getSharedPreferences("settings",0).edit().putString("lastjob",new Date()+" "+status).apply();jobFinished(params,false);
        });jobs.put(params.getJobId(),t);t.start();return true;
    }
    public boolean onStopJob(JobParameters p){Thread t=jobs.remove(p.getJobId());if(t!=null)t.interrupt();return false;}
    static String run(PersistableBundle b)throws Exception{
        File src=new File(b.getString("src"));Ops.regular(src);
        if(!b.getBoolean("sort")){
            Packs.pack(Collections.singletonList(src),Ops.child(new File(b.getString("dest")),"Atlas-"+System.currentTimeMillis()+".zip"),0,null,s->Ops.check());
            return "ZIP сохранён";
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
