package ru.atlas.one;

import java.io.*;
import java.util.concurrent.TimeUnit;
import okhttp3.*;

/** One explicitly requested, bounded download over Android's default route. */
final class WifiSpeed {
    static final int SIZE=4*1024*1024;
    private static final String URL="https://speed.cloudflare.com/__down?bytes="+SIZE;
    private final Call call;
    WifiSpeed(){
        this(new OkHttpClient.Builder().connectTimeout(7,TimeUnit.SECONDS).readTimeout(9,TimeUnit.SECONDS)
            .callTimeout(25,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).cookieJar(CookieJar.NO_COOKIES).build());
    }
    WifiSpeed(Call.Factory factory){
        call=factory.newCall(new Request.Builder().url(URL).header("Accept-Encoding","identity")
            .header("Cache-Control","no-cache").build());
    }
    void cancel(){call.cancel();}
    static final class Result {
        final double mbps;
        final long firstMillis;
        Result(long first,long duration,int bytes)throws IOException{
            if(bytes!=SIZE||duration<=0)throw new IOException("Получен неполный ответ");
            firstMillis=first/1000000;
            mbps=8.0*bytes*1000.0/duration;
        }
    }
    Result measure()throws IOException{
        long begin=System.nanoTime();
        try(Response response=call.execute()){
            ResponseBody body=response.body();
            if(response.code()!=200||body==null||!response.request().isHttps()
                    ||(body.contentLength()>=0&&body.contentLength()!=SIZE))
                throw new IOException("Сервер не вернул тестовый файл");
            InputStream stream=body.byteStream();
            byte[] buffer=new byte[32768];
            int total=0,n;long first=0;
            while(total<SIZE){
                if(call.isCanceled()||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                n=stream.read(buffer,0,Math.min(SIZE-total,buffer.length));
                if(n<0)break;
                if(n>0&&total==0)first=System.nanoTime();
                total+=n;
            }
            long end=System.nanoTime();
            return new Result(first-begin,end-begin,total);
        }
    }
}
