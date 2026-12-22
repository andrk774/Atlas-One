package ru.kadr;
import java.net.*;
import java.io.*;
import android.media.*;
import android.graphics.PixelFormat;
import android.os.*;
import com.antonkarpenko.ffmpegkit.*;
class Live{
    // The system service Intent carries only a single-use random ticket.
    private static String ticket,destination;
    static synchronized String stage(String address){
        if(address==null)return null;
        destination=address;
        return ticket=java.util.UUID.randomUUID().toString();
    }
    static synchronized String take(String id){
        if(id==null||!id.equals(ticket))return null;
        String address=destination;
        destination=ticket=null;
        return address;
    }
    static void scrub(String[] args){args[args.length-1]="rtmp://hidden";}
    String pipe;FileOutputStream client;ImageReader reader;HandlerThread thread;
    FFmpegSession session;volatile boolean closed;
    void start(Capture c,String address,int w,int h)throws Exception{
        
        if(address==null)throw new IOException("Повторите запуск эфира");
        reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,3);
        thread=new HandlerThread("RTMP");thread.start();
        Handler queue=new Handler(thread.getLooper());
        try{
            pipe=FFmpegKitConfig.registerNewFFmpegPipe(c);if(pipe==null)throw new IOException();
            session=FFmpegSession.create(new String[]{"-nostdin","-loglevel","quiet","-f","rawvideo","-pixel_format","rgba","-video_size",w+"x"+h,
                "-framerate","10","-i",pipe,"-pix_fmt","yuv420p","-c:v","flv","-b:v","1200k","-f","flv","rtmp://hidden"},
                s->{scrub(s.getArguments());c.handler.post(()->{if(!closed)c.finish("Эфир прерван");});});
            // The bundled kit registers every session on creation and has no
            // per-session eviction API. Detach before installing the real URL.
            FFmpegKitConfig.clearSessions();
            String[] args=session.getArguments();
            args[args.length-1]=address;
            try{FFmpegKitConfig.asyncFFmpegExecute(session);}
            catch(RuntimeException|LinkageError failure){scrub(args);throw failure;}
        }catch(LinkageError e){throw new IOException();}
        queue.post(()->{
            try{
                for(int attempt=0;attempt<100&&!closed;attempt++){
                    try{
                        java.io.FileDescriptor fd=android.system.Os.open(pipe,android.system.OsConstants.O_WRONLY|android.system.OsConstants.O_NONBLOCK,0);
                        android.system.Os.fcntlInt(fd,android.system.OsConstants.F_SETFL,0);
                        synchronized(Live.this){
                            if(closed){android.system.Os.close(fd);return;}
                            client=new FileOutputStream(fd);
                        }
                        break;
                    }catch(android.system.ErrnoException e){SystemClock.sleep(100);}
                }
                if(client==null)throw new IOException();
                OutputStream out=client;byte[] rgba=new byte[w*h*4];
                new Runnable(){
                    boolean frame;
                    public void run(){
                        if(closed)return;
                        try(Image im=reader.acquireLatestImage()){
                            if(im!=null){
                                Image.Plane plane=im.getPlanes()[0];java.nio.ByteBuffer buf=plane.getBuffer();
                                for(int y=0;y<h;y++){buf.position(y*plane.getRowStride());buf.get(rgba,y*w*4,w*4);}
                                frame=true;
                            }
                            if(frame)out.write(rgba);queue.postDelayed(this,100);
                        }catch(Exception e){if(!closed)c.handler.post(()->c.finish("Нет соединения"));}
                    }
                }.run();
            }catch(IOException e){if(!closed)c.handler.post(()->c.finish("Ошибка RTMP"));}
        });
        c.display=c.projection.createVirtualDisplay("Kadr Live",w,h,c.getResources().getDisplayMetrics().densityDpi,16,reader.getSurface(),null,c.handler);
        if(c.display==null)throw new IOException("Нет доступа к экрану");
    }
    synchronized void close(){
        closed=true;
        try{if(pipe!=null)FFmpegKitConfig.closeFFmpegPipe(pipe);}catch(Exception|LinkageError ignored){}
        try{if(client!=null)android.system.Os.close(client.getFD());}catch(Exception ignored){}
        if(thread!=null)thread.quitSafely();if(reader!=null)reader.close();if(session!=null)session.cancel();
    }
}
