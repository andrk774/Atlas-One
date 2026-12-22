package ru.most;

import java.io.*;
import java.util.function.BooleanSupplier;

final class Transfer {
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
