package ru.atlas.one;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import java.io.*;
import javax.net.ssl.*;

public final class CastService extends Service {
    static volatile SSLSocket waiting;
    static volatile boolean running;
    static volatile SSLServerSocket invited;
    private SSLServerSocket server;
    private volatile SSLSocket peer;
    private boolean sound;
    static final class Grant {
        final String recipient;
        final long since=SystemClock.elapsedRealtime();
        volatile boolean sound,remote;
        volatile String quality="";
        Grant(String who,boolean audio,boolean controls){recipient=who;sound=audio;remote=controls;}
        void revoke(boolean audio){if(audio)sound=false;else remote=false;}
        String description(){
            long seconds=(SystemClock.elapsedRealtime()-since)/1000;
            return recipient+" · "+seconds/60+" мин "+seconds%60+" с\nЭкран · разрешён"+quality+"\nЗвук · "+(sound?"разрешён":"выключен или недоступен")+"\nПульт · "+(remote?"разрешён":"выключен");
        }
    }
    static volatile Grant active;
    private Grant grant;
    private long until;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private Thread thread;
    private volatile boolean stopped;
    public IBinder onBind(Intent i){return null;}
    private final MediaProjection.Callback end=new MediaProjection.Callback(){
        public void onStop(){stopSelf();}
    };
    public int onStartCommand(Intent i,int flags,int id){
        if(i==null||"stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        if(running){Peer.close(invited);invited=null;Peer.close(waiting);waiting=null;return START_NOT_STICKY;}
        server=invited;invited=null;sound=i.getBooleanExtra("sound",false);
        peer=waiting;waiting=null;running=true;
        try{
            NotificationManager mgr=getSystemService(NotificationManager.class);
            mgr.createNotificationChannel(new NotificationChannel("peer","Показ экрана",NotificationManager.IMPORTANCE_LOW));
            PendingIntent cancel=PendingIntent.getService(this,710,new Intent(this,CastService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            boolean media=i.getBooleanExtra("media",false);
            startForeground(772,new Notification.Builder(this,"peer").setContentTitle("Атлас One • экран транслируется")
                .setContentText((sound?"Запрошен звук приложений":"Без звука")+(media?" • пульт включён":"")+(server!=null?" • повтор 20 с":""))
                .setSmallIcon(R.drawable.one_devices).setOngoing(true)
                .addAction(new Notification.Action.Builder(null,"Остановить",cancel).build()).build());
            if(peer==null)throw new IllegalStateException();
            Intent intent=androidx.core.content.IntentCompat.getParcelableExtra(i,"grant",Intent.class);
            if(intent==null)throw new IllegalStateException("Нет разрешения на трансляцию");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,intent);
            projection.registerCallback(end,new Handler(Looper.getMainLooper()));
            int m=Math.max(0,Math.min(2,i.getIntExtra("mode",0)));
            DisplayMetrics dm=getResources().getDisplayMetrics();
            double factor=Math.min(1.0,(480.0+240*m)/Math.max(dm.widthPixels,dm.heightPixels));
            int w=Math.max(2,(int)(dm.widthPixels*factor)),h=Math.max(2,(int)(dm.heightPixels*factor));
            reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);
            display=projection.createVirtualDisplay("Atlas",w,h,dm.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,null);
            active=grant=new Grant(peer.getInetAddress().getHostAddress(),sound,media);
            thread=new Thread(()->send(w,h,m,media),"Atlas cast");thread.start();
        }catch(Exception e){stopSelf();}
        return START_NOT_STICKY;
    }
    private boolean reconnect(String ticket){
        if(server==null||ticket.isEmpty()||stopped)return false;
        long deadline=Math.min(until,SystemClock.elapsedRealtime()+20000);
        java.net.InetAddress previous=peer.getInetAddress();
        Peer.close(peer);
        while(!stopped && SystemClock.elapsedRealtime()<deadline){
            SSLSocket next=null;
            try{
                server.setSoTimeout((int)Math.max(1,deadline-SystemClock.elapsedRealtime()));
                next=(SSLSocket)server.accept();
                next.setSoTimeout(3000);
                if(previous.equals(next.getInetAddress())&&ticket.equals(new DataInputStream(next.getInputStream()).readUTF())
                    && !stopped && SystemClock.elapsedRealtime()<deadline){
                    peer=next;return true;
                }
            }catch(IOException e){if(server.isClosed())return false;}
            Peer.close(next);
        }
        return false;
    }
    private void send(int w,int h,int mode,boolean controls){
        until=SystemClock.elapsedRealtime()+1800000;
        timer.postDelayed(this::stopSelf,1800000);
        try{
            do{
                byte[] token=new byte[24];new java.security.SecureRandom().nextBytes(token);
                String ticket=server==null?"":Peer.hex(token);
                try{stream(w,h,mode,controls,ticket);return;}
                catch(IOException e){if(!reconnect(ticket))return;}
            }while(!stopped);
        }catch(Exception ignored){/* Permission or projection ended. */}
        finally{stopSelf();}
    }
    // Use a single capture surface for the whole grant, including Android 14+.
    private static final class Frames implements AutoCloseable {
        final Bitmap source;
        final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
        final Rect bounds=new Rect();
        java.nio.ByteBuffer packed;
        Bitmap scaled;
        Canvas canvas;
        Frames(int w,int h){source=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);}
        Bitmap get(Image frame,int edge){
            int w=source.getWidth(),h=source.getHeight();
            Image.Plane p=frame.getPlanes()[0];
            java.nio.ByteBuffer pixels=p.getBuffer();
            int stride=p.getRowStride();
            if(stride==w*4)source.copyPixelsFromBuffer(pixels);
            else{
                // Some vendors omit the final row's padding from the buffer.
                if(packed==null)packed=java.nio.ByteBuffer.allocateDirect(w*h*4);
                packed.clear();
                for(int y=0;y<h;y++){
                    pixels.limit(y*stride+w*4).position(y*stride);
                    packed.put(pixels);
                }
                packed.flip();source.copyPixelsFromBuffer(packed);
            }
            int longest=Math.max(w,h);
            if(longest<=edge){releaseScaled();return source;}
            int x=Math.max(1,w*edge/longest),y=Math.max(1,h*edge/longest);
            if(scaled==null||scaled.getWidth()!=x||scaled.getHeight()!=y){
                releaseScaled();
                scaled=Bitmap.createBitmap(x,y,Bitmap.Config.ARGB_8888);
                bounds.set(0,0,x,y);canvas=new Canvas(scaled);
            }
            // Do not retain pixels from the previous app under a transparent frame.
            canvas.drawColor(Color.BLACK);
            canvas.drawBitmap(source,null,bounds,paint);
            return scaled;
        }
        void releaseScaled(){
            if(scaled!=null){canvas.setBitmap(null);canvas=null;scaled.recycle();scaled=null;}
        }
        public void close(){releaseScaled();source.recycle();}
    }
    private void stream(int w,int h,int mode,boolean controls,String ticket)throws Exception{
        AudioRecord audio=grant.sound?PlaybackPipe.capture(projection):null;
        if(audio==null)grant.revoke(true);
        boolean audioChannel=audio!=null;
        try(Frames frames=new Frames(w,h)){
            peer.setSoTimeout(6500);
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(peer.getOutputStream()));
            DataInputStream in=new DataInputStream(peer.getInputStream());
            out.writeBoolean(controls&&grant.remote);out.writeBoolean(audio!=null);out.writeUTF(ticket);out.flush();
            byte[] pcm=new byte[PlaybackPipe.MAX];
            PlaybackPipe.Adaptive rate=new PlaybackPipe.Adaptive(mode);
            int reportedEdge=0;
            ByteArrayOutputStream buf=new ByteArrayOutputStream(65536);

            while(!stopped&&SystemClock.elapsedRealtime()<until){
                long then=SystemClock.elapsedRealtime();
                Bitmap bitmap=null;
                try(Image frame=reader.acquireLatestImage()){
                    if(frame!=null)bitmap=frames.get(frame,rate.edge());
                }
                buf.reset();
                if(bitmap!=null){
                    bitmap.compress(Bitmap.CompressFormat.JPEG,rate.jpeg,buf);
                    if(reportedEdge!=rate.edge()){
                        reportedEdge=rate.edge();
                        grant.quality="\nАвто · "+bitmap.getWidth()+" × "+bitmap.getHeight()+" · до "+rate.fps()+" кадров/с";
                    }
                }
                if(audioChannel){
                    int count=0;
                    if(audio!=null&&grant.sound){
                        try{count=audio.read(pcm,0,pcm.length,AudioRecord.READ_NON_BLOCKING);}
                        catch(RuntimeException e){count=-1;}
                        if(count<0)grant.revoke(true);
                    }
                    if(!grant.sound){
                        count=0;
                        if(audio!=null){audio.release();audio=null;}
                    }
                    out.writeShort(count);out.write(pcm,0,count);
                }
                out.writeInt(buf.size());buf.writeTo(out);out.flush();
                int cmd=in.readUnsignedByte();
                if(controls&&grant.remote&&cmd!=0){
                    AudioManager am=getSystemService(AudioManager.class);
                    if(cmd==1)for(int a:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})am.dispatchMediaKeyEvent(new KeyEvent(a,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                    else if(cmd==2||cmd==3)am.adjustStreamVolume(AudioManager.STREAM_MUSIC,cmd==2?1:-1,0);
                }
                long elapsed=SystemClock.elapsedRealtime()-then;
                if(bitmap!=null)rate.sample(elapsed);
                Thread.sleep(Math.max(1,1000/rate.fps()-elapsed));
            }
        }finally{if(audio!=null)audio.release();}
    }
    public void onDestroy(){
        if(active==grant)active=null;
        stopped=true;timer.removeCallbacksAndMessages(null);Peer.close(server);Peer.close(peer);if(thread!=null)thread.interrupt();
        if(display!=null)display.release();
        if(reader!=null)reader.close();
        if(projection!=null){projection.unregisterCallback(end);projection.stop();}
        running=false;super.onDestroy();
    }
}
