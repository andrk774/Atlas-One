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
import javax.net.ssl.SSLSocket;

public final class CastService extends Service {
    static volatile SSLSocket waiting;
    static volatile boolean running;
    private SSLSocket peer;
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
        if(running){Peer.close(waiting);waiting=null;return START_NOT_STICKY;}
        peer=waiting;waiting=null;running=true;
        try{
            NotificationManager mgr=getSystemService(NotificationManager.class);
            mgr.createNotificationChannel(new NotificationChannel("peer","Показ экрана",NotificationManager.IMPORTANCE_LOW));
            PendingIntent cancel=PendingIntent.getService(this,710,new Intent(this,CastService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            boolean media=i.getBooleanExtra("media",false);
            startForeground(772,new Notification.Builder(this,"peer").setContentTitle("Атлас One • экран транслируется")
                .setContentText(media?"Включён пульт музыки и громкости":"Второй телефон видит экран")
                .setSmallIcon(R.drawable.one_devices).setOngoing(true)
                .addAction(new Notification.Action.Builder(null,"Остановить",cancel).build()).build());
            if(peer==null)throw new IllegalStateException();
            Intent intent=i.getParcelableExtra("grant");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,intent);
            projection.registerCallback(end,new Handler(Looper.getMainLooper()));
            int m=Math.max(0,Math.min(2,i.getIntExtra("mode",0)));
            DisplayMetrics dm=getResources().getDisplayMetrics();
            double factor=Math.min(1.0,(480.0+240*m)/Math.max(dm.widthPixels,dm.heightPixels));
            int w=Math.max(2,(int)(dm.widthPixels*factor)),h=Math.max(2,(int)(dm.heightPixels*factor));
            reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);
            display=projection.createVirtualDisplay("Atlas",w,h,dm.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,null);
            thread=new Thread(()->send(w,h,m,media),"Atlas cast");thread.start();
        }catch(Exception e){stopSelf();}
        return START_NOT_STICKY;
    }
    private void send(int w,int h,int mode,boolean controls){
        try{
            peer.setSoTimeout(8000);
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(peer.getOutputStream()));
            DataInputStream in=new DataInputStream(peer.getInputStream());
            out.writeBoolean(controls);
            Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888),padded=null;
            Canvas canvas=new Canvas(bitmap);
            ByteArrayOutputStream buf=new ByteArrayOutputStream(65536);
            long until=SystemClock.elapsedRealtime()+1800000;
            while(!stopped&&SystemClock.elapsedRealtime()<until){
                long then=SystemClock.elapsedRealtime();
                boolean ready=false;
                try(Image frame=reader.acquireLatestImage()){
                    if(frame!=null){
                        Image.Plane p=frame.getPlanes()[0];
                        int row=p.getRowStride()/p.getPixelStride();
                        if(padded==null||padded.getWidth()!=row)padded=Bitmap.createBitmap(row,h,Bitmap.Config.ARGB_8888);
                        padded.copyPixelsFromBuffer(p.getBuffer());canvas.drawBitmap(padded,0,0,null);
                        ready=true;
                    }
                }
                buf.reset();
                if(ready)bitmap.compress(Bitmap.CompressFormat.JPEG,58+10*mode,buf);
                out.writeInt(buf.size());buf.writeTo(out);out.flush();
                int cmd=in.readUnsignedByte();
                if(controls&&cmd!=0){
                    AudioManager am=getSystemService(AudioManager.class);
                    if(cmd==1)for(int a:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})am.dispatchMediaKeyEvent(new KeyEvent(a,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                    else if(cmd==2||cmd==3)am.adjustStreamVolume(AudioManager.STREAM_MUSIC,cmd==2?1:-1,0);
                }
                Thread.sleep(Math.max(1,1000/(5+mode*5)-(SystemClock.elapsedRealtime()-then)));
            }
        }catch(Exception ignored){/* A closed socket or revoked projection ends this one-shot session. */}
        finally{stopSelf();}
    }
    public void onDestroy(){
        stopped=true;Peer.close(peer);if(thread!=null)thread.interrupt();
        if(display!=null)display.release();
        if(reader!=null)reader.close();
        if(projection!=null){projection.unregisterCallback(end);projection.stop();}
        running=false;super.onDestroy();
    }
}
