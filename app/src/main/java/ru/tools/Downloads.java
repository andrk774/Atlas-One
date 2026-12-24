package ru.tools;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.widget.Toast;
import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.concurrent.Callable;

/** Process-local history. No remote credentials, activity or worker references. */
public final class Downloads {
    private static final LinkedList<Item> jobs=new LinkedList<>();
    private static final ThreadLocal<Item> current=new ThreadLocal<>();
    public interface Retry {void request(Activity host);}
    public static final class Item {
        public final String protocol,destination,source;
        // Only equal HTTPS release URLs and destinations identify the same task.
        // Do not collapse two server files with the same leaf name but different paths.
        private final Object progressKey;
        public Object progressKey(){return progressKey;}
        public long expected(){return total;}
        public long received(){return Math.max(0,offset+bytes);}
        private static Object identity(String protocol,String name,String endpoint){
            if(!"HTTPS".equals(protocol)||!endpoint.startsWith("https://"))return new Object();
            try{
                byte[] bytes=(endpoint+"\n"+name).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                return java.util.Base64.getEncoder().encodeToString(
                    java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
            }catch(java.security.NoSuchAlgorithmException impossible){return new Object();}
        }
        private final long started=SystemClock.elapsedRealtime();
        public volatile String status="Загрузка";
        private volatile long bytes,total,finished,offset;
        private volatile boolean cancel,paused,committing;
        private long pausedFor,pauseAt;
        private void unpause(){
            if(paused){pausedFor+=Math.max(0,SystemClock.elapsedRealtime()-pauseAt);paused=false;}
        }
        synchronized void finishClock(){unpause();finished=Math.max(1,SystemClock.elapsedRealtime());}
        static long average(long bytes,long elapsed,long pausedFor){return (long)(bytes*1000d/Math.max(1,elapsed-pausedFor));}
        private volatile Retry retry;
        Item(String protocol,String destination,String endpoint,long total){
            this.protocol=protocol;
            this.progressKey=identity(protocol,destination,endpoint);
            this.destination=clean(destination);this.total=total;
            String host=null;
            try{host=URI.create(endpoint).getHost();}catch(IllegalArgumentException ignored){}
            source=host==null?"":host;
        }
        private static String clean(String name){
            if(name.contains("://")||name.contains("?")||name.contains("@"))return "Файл";
            return name.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ");
        }
        public synchronized void cancel(){if(controllable()){unpause();cancel=true;notifyAll();}}
        public synchronized void pause(boolean value){if(controllable()&&value!=paused){if(value){pauseAt=SystemClock.elapsedRealtime();paused=true;}else unpause();notifyAll();}}
        public boolean paused(){return paused;}
        public boolean active(){return finished==0;}
        public boolean controllable(){return active()&&!committing&&!cancel;}
        public boolean canRetry(){return !active()&&retry!=null;}
        public void retry(Activity host){Retry action=retry;if(canRetry()&&action!=null)action.request(host);}
        synchronized void check()throws InterruptedIOException{
            while(paused&&!cancel){
                try{wait();}
                catch(InterruptedException ex){Thread.currentThread().interrupt();break;}
            }
            if(cancel||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Загрузка отменена");
        }
        public synchronized long speed(){
            long end=finished;
            return average(bytes,(paused?pauseAt:end==0?SystemClock.elapsedRealtime():end)-started,pausedFor);
        }
        public String label(){
            long have=offset+bytes,all=total;
            String state=cancel&&active()?"Отмена…":paused?"Пауза":status;
            String progress=all>0?Math.min(100,(int)(100.0*have/all))+"% · "+have/1024+" из "+all/1024+" КиБ":have/1024+" КиБ";
            return protocol+(source.isEmpty()?"":" · "+source)+" · "+state+"\n"+destination+"\n"+progress+" · в среднем "+speed()/1024+" КиБ/с";
        }
    }
    public static synchronized List<Item> list(){return new ArrayList<>(jobs);}
    public static <T> T run(String protocol,String destination,Callable<T> action)throws Exception{
        return run(protocol,destination,"",-1,action);
    }
    public static <T> T run(String protocol,String destination,String endpoint,long total,Callable<T> action)throws Exception{
        return run(protocol,destination,endpoint,total,null,action);
    }
    public static <T> T run(String protocol,String destination,String endpoint,long total,Retry retry,Callable<T> action)throws Exception{
        Item job=new Item(protocol,destination,endpoint,total);
        synchronized(Downloads.class){
            jobs.addFirst(job);
            int keep=0;
            for(Iterator<Item> i=jobs.iterator();i.hasNext();)if(!i.next().active()&&++keep>24)i.remove();
        }
        current.set(job);
        try{T result=action.call();job.status="Завершено";return result;}
        catch(Exception ex){
            job.retry=retry;
            job.status=job.cancel?"Отменено":ex instanceof java.net.SocketTimeoutException?"Тайм-аут":"Ошибка · "+ex.getClass().getSimpleName();
            throw ex;
        }finally{job.finishClock();current.remove();}
    }
    public static void progress(long offset,long total){
        Item job=current.get();if(job!=null){job.offset=offset;job.total=total;}
    }
    public static void commitFile()throws InterruptedIOException{
        Item job=current.get();
        if(job!=null)synchronized(job){job.check();job.committing=true;job.status="Проверка и сохранение";}
    }
    public static InputStream track(InputStream source){
        Item job=current.get();
        if(job==null)return source;
        return new FilterInputStream(source){
            public int read()throws IOException{job.check();int b=super.read();job.check();if(b>=0)job.bytes++;return b;}
            public int read(byte[] b,int off,int n)throws IOException{
                job.check();int got=super.read(b,off,n);job.check();if(got>0)job.bytes+=got;return got;
            }
        };
    }
    /** A retry is a fresh download. Only a validated release can offer APK inspection. */
    public static void repeat(Activity host,Callable<Uri> request){
        if(!StudioUI.submit(host,()->{
            try{
                Uri file=request.call();
                host.runOnUiThread(()->{
                    if(host.isDestroyed()||host.isFinishing())return;
                    if(file==null)Toast.makeText(host,"Файл сохранён",Toast.LENGTH_SHORT).show();
                    else new FieldDialog(host).setTitle("APK проверен").setMessage("Открыть в «Пакете»?")
                        .setPositiveButton("Открыть",(d,i)->host.startActivity(new Intent("ru.paket.CHECK")
                            .setClassName(host.getPackageName(),"ru.paket.Main").setData(file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)))
                        .setNegativeButton("Закрыть",null).show();
                });
            }catch(Exception error){
                host.runOnUiThread(()->{if(!host.isDestroyed()&&!host.isFinishing())Toast.makeText(host,"Загрузка не завершена. Проверьте доступ и свободное место.",Toast.LENGTH_LONG).show();});
            }
        }))Toast.makeText(host,"Дождитесь окончания других операций",Toast.LENGTH_LONG).show();
    }
}
