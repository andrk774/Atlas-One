package ru.most;

import java.io.*;
import java.util.function.BooleanSupplier;

final class Transfer {
    static final int PROBE=2*1024*1024;
    static final class Estimate {
        private long time=-1,bytes;
        private double rate;
        String sample(long now,long done,long total){
            if(time>=0&&now>time&&done>bytes){
                double instant=(done-bytes)*1000.0/(now-time);
                rate=rate==0?instant:rate*.8+instant*.2;
            }
            if(time<0||done>bytes){time=now;bytes=done;}
            if(done>=total)return "";
            if(now-time>=6000)return " • ожидание";
            if(rate<=0)return " • оценка скорости";
            return " • около "+(long)Math.ceil((total-done)/rate)+" с";
        }
    }
    interface Progress { void show(long bytes,long total); }
    private static void checkStop(BooleanSupplier stop)throws InterruptedIOException{
        if(stop.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Остановлено");
    }
    static String range(long start,long count){
        return count==0?"bytes */"+start:"bytes "+start+"-"+(start+count-1)+"/"+(start+count);
    }
    static boolean validRange(String header,long start,long count){
        return start>0&&count>=0&&count<=Long.MAX_VALUE-start&&range(start,count).equals(header);
    }
    static void copy(InputStream source,OutputStream target,long amount,long offset,
                     BooleanSupplier cancelled,Progress progress)throws IOException{
        if(amount<0||offset<0||amount>Long.MAX_VALUE-offset)throw new IOException("Неверная длина");
        checkStop(cancelled);
        if(amount==0)return;
        byte[] buf=new byte[65536];
        long left=amount,last=0;
        while(left>0){
            checkStop(cancelled);
            int n=source.read(buf,0,(int)Math.min(left,buf.length));
            checkStop(cancelled);
            if(n<=0)throw new EOFException("Передача прервалась. Можно продолжить приём");
            target.write(buf,0,n);
            checkStop(cancelled);
            left-=n;
            long now=System.nanoTime();
            if(left==0||now-last>=250000000L){
                progress.show(offset+amount-left,offset+amount);
                last=now;
            }
        }
    }
}
