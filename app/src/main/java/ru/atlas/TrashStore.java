package ru.atlas;

import android.app.job.*;
import android.content.*;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.text.DateFormat;
import java.util.*;

/** Only private, dated records are candidates for unattended expiry. No filesystem-wide search. */
final class TrashStore {
    static final String DAYS="trash.days";
    static final int JOB=918023;
    static final int[] PERIODS={0,1,7,30,90};
    final SharedPreferences prefs;

    TrashStore(SharedPreferences prefs){this.prefs=prefs;}

    static boolean inTrash(File f){
        for(File p=f;p!=null;p=p.getParentFile())if(".AtlasTrash".equalsIgnoreCase(p.getName()))return true;
        return false;
    }

    static boolean expired(long date,long now,int days){
        return date>0&&now>=date&&(days==1||days==7||days==30||days==90)&&now-date>=days*CleanScan.DAY;
    }
    private static String identity(File file)throws IOException{
        BasicFileAttributes a=CleanScan.attrs(file);
        if(!a.isRegularFile()||a.fileKey()==null)return "";
        return a.fileKey()+"|"+a.size()+"|"+a.lastModifiedTime().toMillis();
    }

    interface Check {void run()throws IOException;}

    File move(File src,Check beforeMove)throws IOException{
        Ops.regular(src);
        if(inTrash(src)||!src.getCanonicalFile().equals(src.getAbsoluteFile()))throw new IOException("Путь изменён или уже в корзине");
        File bin=new File(src.getParentFile(),".AtlasTrash");
        if(Files.isSymbolicLink(bin.toPath())||(!bin.isDirectory()&&!bin.mkdir()))throw new IOException("Корзина недоступна");
        String id=UUID.randomUUID().toString();
        File record=Ops.child(bin,id);
        if(!record.mkdir())throw new IOException("Не удалось создать запись");
        File dest=new File(record,src.getName());
        boolean moved=false;
        try{
            String stamp=identity(src);
            if(!prefs.edit().putString("trash:"+id,dest.getPath()).putLong("trash.time:"+id,System.currentTimeMillis())
                .putString("trash.mark:"+id,stamp).commit())throw new IOException("Не удалось записать путь восстановления");
            Ops.check();
            if(!record.getCanonicalFile().equals(record))throw new IOException("Корзина изменилась");
            beforeMove.run();
            Ops.move(src,dest);moved=true;
            return dest;
        }finally{
            if(!moved){
                if(!dest.exists())forget(prefs,id);
                record.delete();
            }
        }
    }

    static void forget(SharedPreferences prefs,String id){
        prefs.edit().remove("trash:"+id).remove("trash.time:"+id).remove("trash.mark:"+id).commit();
    }
    private static final class Record {
        final File dest,parent;
        final String id;
        final long date;
        Record(String id,File dest,long date)throws IOException{
            this.id=id;this.dest=dest;this.date=date;
            File record=dest.getParentFile(),bin=record==null?null:record.getParentFile();
            if(bin==null||bin.getParentFile()==null||!id.matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")
               ||!record.getName().equals(id)||!bin.getName().equals(".AtlasTrash")
               ||!dest.isAbsolute()||!dest.getCanonicalFile().equals(dest))throw new IOException("Запись корзины изменилась");
            parent=bin.getParentFile();
            Ops.regular(dest);
        }
        String title(){
            String when=date>0?DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(date)):"Без даты";
            return dest.getName()+" · "+when+"\n"+parent;
        }
    }

    private List<Record> records()throws IOException{
        List<Record> result=new ArrayList<>();
        for(Map.Entry<String,?> pair:prefs.getAll().entrySet()){
            Ops.check();
            if(!pair.getKey().startsWith("trash:")||!(pair.getValue() instanceof String))continue;
            String id=pair.getKey().substring(6);
            try{result.add(new Record(id,new File((String)pair.getValue()),prefs.getLong("trash.time:"+id,0)));}
            catch(IOException|SecurityException ignored){/* Keep unavailable volumes indexed. */}
        }
        result.sort(Comparator.comparingLong((Record r)->r.date).reversed());
        return result;
    }
    static File restoreTarget(File parent,String name)throws IOException{
        Ops.name(name);
        int dot=name.lastIndexOf('.');
        if(dot<=0)dot=name.length();
        for(int n=1;n<=10000;n++){
            Ops.check();
            String candidate=n==1?name:name.substring(0,dot)+" ("+n+")"+name.substring(dot);
            File f=new File(parent,candidate);
            if(Files.notExists(f.toPath(),LinkOption.NOFOLLOW_LINKS))return f;
        }
        throw new IOException("Не удалось подобрать свободное имя");
    }
    private File resolve(Record r,File folder,boolean automatic)throws IOException{
        synchronized(TrashStore.class){
            File dest=r.dest;
            if(!dest.getPath().equals(prefs.getString("trash:"+r.id,null))||!dest.getCanonicalFile().equals(dest))
                throw new IOException("Запись корзины изменилась");
            Ops.regular(dest);
            File result=null;
            if(folder!=null){
                if(inTrash(folder)||!folder.isDirectory()||!folder.equals(folder.getCanonicalFile()))
                    throw new IOException("Выберите доступную папку вне корзины");
                result=restoreTarget(folder,dest.getName());
                if(folder.equals(r.parent))Ops.move(dest,result);
                else Ops.staged(dest,result,true,h->{},new byte[65536]);
            }
            else if(automatic){
                String mark=prefs.getString("trash.mark:"+r.id,"");
                if(mark.isEmpty()||!mark.equals(identity(dest)))throw new IOException("Файл в корзине изменился");
                Files.delete(dest.toPath());
            }else{
                Ops.discard(dest);
                if(Files.exists(dest.toPath(),LinkOption.NOFOLLOW_LINKS))throw new IOException("Не удалось удалить объект");
            }
            dest.getParentFile().delete();
            forget(prefs,r.id);return result;
        }
    }

    int sweep(long now)throws IOException{
        int count=0;
        if(prefs.getInt(DAYS,0)==0)return 0;
        for(Record record:records()){
            Ops.check();
            if(!expired(record.date,now,prefs.getInt(DAYS,0)))continue;
            try{resolve(record,null,true);count++;}
            catch(IOException|SecurityException ignored){/* Changed or unavailable. Keep for manual review. */}
        }
        return count;
    }

    void schedule(Context c,int days)throws IOException{
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        if(jobs==null)throw new IOException("Расписание Android недоступно");
        if(days==0)jobs.cancel(JOB);
        else{
            JobInfo job=new JobInfo.Builder(JOB,new ComponentName(c,CleanJob.class))
                .setRequiresBatteryNotLow(true).setPeriodic(CleanScan.DAY).setPersisted(true).build();
            if(jobs.schedule(job)!=JobScheduler.RESULT_SUCCESS)throw new IOException("Android не принял расписание");
        }
        prefs.edit().putInt(DAYS,days).apply();
    }
    void menu(FilesActivity h){
        h.task("Чтение корзины",this::records,items->{
            int days=prefs.getInt(DAYS,0);
            List<String> labels=new ArrayList<>();
            labels.add("Автоочистка · "+(days==0?"выключена":days+" дн."));
            for(Record r:items)labels.add(r.title());
            h.choose("Корзина · доступно "+items.size(),labels.toArray(new String[0]),i->{
                if(i==0){
                    h.choose("Срок хранения файлов",new String[]{"Выключить","1 день","7 дней","30 дней","90 дней"},j->{
                        int period=PERIODS[j];
                        Runnable apply=()->{
                            try{schedule(h,period);menu(h);}
                            catch(Exception error){h.error(error);}
                        };
                        if(period==0)apply.run();
                        else h.confirm("Включить автоочистку?","Раз в сутки Android сможет удалить навсегда неизменённые файлы, помещённые в корзину "+period+" дн. назад или раньше. Папки и старые записи без даты останутся. Срок отсчитывается с момента удаления.","Включить",apply);
                    });
                    return;
                }
                Record r=items.get(i-1);
                h.choose(r.title(),new String[]{"Восстановить","Удалить навсегда","Восстановить сюда • "+h.dir},n->{
                    File folder=n==0?r.parent:n==2?h.dir:null;
                    Runnable run=()->h.task("Корзина",()->resolve(r,folder,false),saved->{
                        if(saved!=null)h.toast("Восстановлено • "+saved);
                        h.go(h.dir);
                    });
                    if(n!=1)run.run();
                    else h.confirm("Удалить без восстановления?",r.title()+(r.dest.isDirectory()?"\nВключая всё содержимое папки.":""),"Удалить",run);
                });
            });
        });
    }
}
