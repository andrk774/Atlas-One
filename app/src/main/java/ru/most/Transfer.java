package ru.most;

import java.io.*;
import java.util.function.BooleanSupplier;

final class Transfer {
    interface Progress { void show(long bytes,long total); }
    static void copy(InputStream source,OutputStream target,long amount,long offset,
                     BooleanSupplier cancelled,Progress progress)throws IOException{
        if(amount<0||offset<0||amount>Long.MAX_VALUE-offset)throw new IOException("Неверная длина");
        byte[] buf=new byte[65536];
        long left=amount,last=0;
        while(left>0){
            if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Остановлено");
            int n=source.read(buf,0,(int)Math.min(left,buf.length));
            if(n<=0)throw new EOFException("Передача прервалась. Можно продолжить приём");
            target.write(buf,0,n);
            left-=n;
            long now=System.nanoTime();
            if(left==0||now-last>=250000000L){
                progress.show(offset+amount-left,offset+amount);
                last=now;
            }
        }
    }
}
