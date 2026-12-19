package ru.tools;

import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.util.concurrent.Callable;

/** Process-local transfer status. Never retain a URI, credentials, context or a worker. */
public final class Downloads {
    private static final LinkedList<Item> jobs=new LinkedList<>();
    private static final ThreadLocal<Item> current=new ThreadLocal<>();
    public static final class Item {
        public final String protocol,destination;
        private final long started=SystemClock.elapsedRealtime();
        public volatile String status="Загрузка";
        private volatile long bytes,finished;
        private volatile boolean cancel;
        Item(String protocol,String destination){this.protocol=protocol;this.destination=destination;}
        public void cancel(){cancel=true;}
        public boolean active(){return finished==0;}
        public long speed(){
            long end=finished;
            return bytes*1000/Math.max(1,(end==0?SystemClock.elapsedRealtime():end)-started);
        }
        public String label(){
            return protocol+" · "+(cancel&&active()?"Отмена…":status)+"\n"+destination+"\n"+bytes/1024+" КиБ · в среднем "+speed()/1024+" КиБ/с";
        }
    }
    public static synchronized List<Item> list(){return new ArrayList<>(jobs);}
    public static <T> T run(String protocol,String destination,Callable<T> action)throws Exception{
        Item job=new Item(protocol,destination);
        synchronized(Downloads.class){
            jobs.addFirst(job);
            int keep=0;
            for(Iterator<Item> i=jobs.iterator();i.hasNext();)if(!i.next().active()&&++keep>24)i.remove();
        }
        current.set(job);
        try{T result=action.call();job.status="Завершено";return result;}
        catch(Exception ex){job.status=job.cancel?"Отменено":ex instanceof java.net.SocketTimeoutException?"Тайм-аут":"Ошибка · "+ex.getClass().getSimpleName();throw ex;}
        finally{job.finished=Math.max(1,SystemClock.elapsedRealtime());current.remove();}
    }
    public static InputStream track(InputStream source){
        Item job=current.get();
        if(job==null)return source;
        return new FilterInputStream(source){
            void check()throws InterruptedIOException{if(job.cancel)throw new InterruptedIOException("Загрузка отменена");}
            public int read()throws IOException{check();int b=super.read();check();if(b>=0)job.bytes++;return b;}
            public int read(byte[] b,int off,int n)throws IOException{
                check();int got=super.read(b,off,n);check();if(got>0)job.bytes+=got;return got;
            }
        };
    }
}
