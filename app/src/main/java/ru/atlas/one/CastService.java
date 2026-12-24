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
    private volatile boolean paused;
    private volatile long transferred;
    private String access="экран";
    private void notification(boolean guest,boolean media){
        PendingIntent cancel=PendingIntent.getService(this,710,new Intent(this,CastService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent change=PendingIntent.getService(this,711,new Intent(this,CastService.class).setAction(paused?"resume":"pause"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        startForeground(772,new Notification.Builder(this,"peer")
            .setContentTitle(paused?"Атлас One • приватная пауза":"Атлас One • экран транслируется")
            .setContentText(paused?"Экран скрыт, звук и пульт отключены":guest?"Гость · только экран · 10 минут":(sound?"Запрошен звук приложений":"Без звука")+(media?" • пульт включён":"")+(server!=null?" • повтор 20 с":""))
            .setSmallIcon(R.drawable.one_devices).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(null,paused?"Продолжить":"Приватная пауза",change).build())
            .addAction(new Notification.Action.Builder(null,"Остановить",cancel).build()).build());
    }
    private boolean monitoring;
    private final BroadcastReceiver screenOff=new BroadcastReceiver(){
        public void onReceive(Context context,Intent intent){
            if(Intent.ACTION_SCREEN_OFF.equals(intent.getAction()))terminate();
        }
    };
    private boolean unlocked(){
        return getSystemService(PowerManager.class).isInteractive()&&!getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    static final class Grant {
        final String recipient;
        final long since=SystemClock.elapsedRealtime();
        final boolean guest;
        final long expires;
        volatile boolean sound,remote,pointer;
        private volatile boolean ended;
        volatile String quality="";
        Grant(String who,boolean audio,boolean controls){this(who,audio,controls,false);}
        Grant(String who,boolean audio,boolean controls,boolean guest){
            this.guest=guest;recipient=who;sound=!guest&&audio;remote=!guest&&controls;
            expires=since+(guest?600000L:1800000L);
        }
        boolean visible(boolean unlocked,long now){
            if(!unlocked)end();
            return liveAt(now);
        }
        boolean liveAt(long now){return !ended&&now>=since&&now<expires;}
        boolean mayReconnect(long now){return !guest&&liveAt(now);}
        void end(){ended=true;sound=false;remote=false;pointer=false;}
        void revoke(boolean audio){if(audio)sound=false;else remote=false;}
        String description(){
            long seconds=(SystemClock.elapsedRealtime()-since)/1000;
            if(!liveAt(SystemClock.elapsedRealtime()))return "Сеанс завершён";
            if(guest)return "Гость · "+recipient+"\nТолько экран · осталось "+Math.max(0,600-seconds)+" с"+quality+
                "\nЗвук, пульт, буфер обмена, файлы и повторное подключение отключены.";
            return recipient+" · "+seconds/60+" мин "+seconds%60+" с\nЭкран · разрешён"+quality+"\nЗвук · "+(sound?"разрешён":"выключен или недоступен")+"\nПульт · "+(remote?"разрешён":"выключен")+(pointer?"\nЛокальный указатель • разрешён":"");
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
        public void onStop(){terminate();}
    };
    public int onStartCommand(Intent i,int flags,int id){
        if(i==null||"stop".equals(i.getAction())){terminate();return START_NOT_STICKY;}
        if("pause".equals(i.getAction())||"resume".equals(i.getAction())){
            if(!running||grant==null||!live()){terminate();return START_NOT_STICKY;}
            paused="pause".equals(i.getAction());notification(grant.guest,grant.remote);
            return START_NOT_STICKY;
        }
        if(running){Peer.close(invited);invited=null;Peer.close(waiting);waiting=null;return START_NOT_STICKY;}
        boolean guest=i.getBooleanExtra("guest",false);
        server=invited;invited=null;
        if(guest){Peer.close(server);server=null;}
        sound=!guest&&i.getBooleanExtra("sound",false);
        peer=waiting;waiting=null;running=true;
        try{
            NotificationManager mgr=getSystemService(NotificationManager.class);
            mgr.createNotificationChannel(new NotificationChannel("peer","Показ экрана",NotificationManager.IMPORTANCE_LOW));
            boolean media=!guest&&i.getBooleanExtra("media",false);
            notification(guest,media);
            IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(screenOff,filter,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(screenOff,filter);
            monitoring=true;
            if(peer==null||!unlocked())throw new IllegalStateException();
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
            active=grant=new Grant(peer.getInetAddress().getHostAddress(),sound,media,guest);
            grant.pointer=!guest&&i.getBooleanExtra("pointer",false);
            access=(guest?"гость • ":"")+"экран"+(sound?", звук":"")+(media?", пульт":"");
            until=grant.expires;
            timer.postDelayed(this::terminate,Math.max(0,until-SystemClock.elapsedRealtime()));
            thread=new Thread(()->send(w,h,m,media),"Atlas cast");thread.start();
        }catch(Exception e){stopSelf();}
        return START_NOT_STICKY;
    }
    private boolean reconnect(String ticket){
        if(server==null||ticket.isEmpty()||!live()||!grant.mayReconnect(SystemClock.elapsedRealtime()))return false;
        long deadline=Math.min(until,SystemClock.elapsedRealtime()+20000);
        java.net.InetAddress previous=peer.getInetAddress();
        Peer.close(peer);
        while(live() && SystemClock.elapsedRealtime()<deadline){
            SSLSocket next=null;
            try{
                server.setSoTimeout((int)Math.max(1,deadline-SystemClock.elapsedRealtime()));
                next=(SSLSocket)server.accept();
                next.setSoTimeout(3000);
                if(previous.equals(next.getInetAddress())&&ticket.equals(new DataInputStream(next.getInputStream()).readUTF())
                    && live() && SystemClock.elapsedRealtime()<deadline){
                    peer=next;
                    if(live())return true;
                }
            }catch(IOException e){if(server.isClosed())return false;}
            Peer.close(next);
        }
        return false;
    }
    private void send(int w,int h,int mode,boolean controls){
        try{
            do{
                byte[] token=new byte[24];new java.security.SecureRandom().nextBytes(token);
                String ticket=server==null?"":Peer.hex(token);
                try{stream(w,h,mode,controls,ticket);return;}
                catch(IOException e){if(!reconnect(ticket))return;}
            }while(live());
        }catch(Exception ignored){/* Permission or projection ended. */}
        finally{stopSelf();}
    }
    // Use a single capture surface for the whole grant, including Android 14+.
    private static final class Frames implements AutoCloseable {
        final Bitmap source;
        final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
        final Rect bounds=new Rect();
        java.nio.ByteBuffer packed;
        Bitmap scaled,previous;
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
        boolean unchanged(Bitmap current){
            if(previous!=null&&previous.sameAs(current))return true;
            if(previous!=null)previous.recycle();
            previous=current.copy(Bitmap.Config.ARGB_8888,false);
            return false;
        }
        void releaseScaled(){
            if(scaled!=null){canvas.setBitmap(null);canvas=null;scaled.recycle();scaled=null;}
        }
        public void close(){releaseScaled();source.recycle();if(previous!=null)previous.recycle();}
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
            long windowStart=SystemClock.elapsedRealtime(),windowBytes=transferred;
            int sentFrames=0,late=0,lastWidth=0,lastHeight=0;
            final int ceiling=rate.fps();
            boolean extended=false,hidden=false;
            ByteArrayOutputStream buf=new ByteArrayOutputStream(65536);

            while(live()){
                long then=SystemClock.elapsedRealtime();
                Bitmap bitmap=null;
                try(Image frame=reader.acquireLatestImage()){
                    if(frame!=null&&!paused)bitmap=frames.get(frame,rate.edge());
                }
                buf.reset();
                if(paused){
                    // Legacy viewers also receive a neutral replacement frame.
                    if(!hidden){
                        Bitmap placeholder=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
                        placeholder.eraseColor(Color.DKGRAY);
                        placeholder.compress(Bitmap.CompressFormat.JPEG,60,buf);placeholder.recycle();
                    }
                    hidden=true;bitmap=null;
                    if(audio!=null){audio.release();audio=null;}
                }else if(bitmap!=null){
                    boolean same=frames.unchanged(bitmap);
                    if(same&&!hidden)bitmap=null;
                    hidden=false;
                }
                if(bitmap!=null){
                    bitmap.compress(Bitmap.CompressFormat.JPEG,rate.jpeg,buf);
                    lastWidth=bitmap.getWidth();lastHeight=bitmap.getHeight();sentFrames++;
                }
                if(audioChannel){
                    int count=0;
                    if(!paused&&audio==null&&grant.sound){
                        audio=PlaybackPipe.capture(projection);
                        if(audio==null)grant.revoke(true);
                    }
                    if(audio!=null&&grant.sound&&!paused){
                        try{count=audio.read(pcm,0,pcm.length,AudioRecord.READ_NON_BLOCKING);}
                        catch(RuntimeException e){count=-1;}
                        if(count<0)grant.revoke(true);
                    }
                    if(!grant.sound||paused){
                        count=0;
                        if(audio!=null){audio.release();audio=null;}
                    }
                    if(!live())break;
                    if(paused&&!hidden)continue;
                    out.writeShort(count);out.write(pcm,0,count);transferred+=count;
                }
                if(!live())break;
                if(paused&&!hidden){
                    // The PCM header may already be buffered. Suppress the captured frame.
                    buf.reset();
                }
                if(extended){
                    out.writeInt(PlaybackPipe.METADATA);
                    out.writeByte(ceiling);out.writeByte(paused?4:((grant.remote?1:0)|(grant.sound?2:0)|(grant.pointer?8:0)));
                }
                out.writeInt(buf.size());buf.writeTo(out);out.flush();transferred+=buf.size();
                int cmd=in.readUnsignedByte();
                if(cmd==PlaybackPipe.REQUEST_METADATA)extended=true;
                if(live()&&!paused&&controls&&grant.remote&&cmd!=0){
                    AudioManager am=getSystemService(AudioManager.class);
                    if(cmd==1)for(int a:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})am.dispatchMediaKeyEvent(new KeyEvent(a,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                    else if(cmd==2||cmd==3)am.adjustStreamVolume(AudioManager.STREAM_MUSIC,cmd==2?1:-1,0);
                }
                long elapsed=SystemClock.elapsedRealtime()-then;
                if(bitmap!=null){
                    if(elapsed>1000/rate.fps())late++;
                    rate.sample(elapsed);
                }
                long now=SystemClock.elapsedRealtime(),window=now-windowStart;
                if(window>=2000){
                    grant.quality=paused?"\nТрансляция приостановлена":"\nАвто · "+lastWidth+" × "+lastHeight+
                        " · "+sentFrames*1000/window+" из "+rate.fps()+" кадров/с · "+(transferred-windowBytes)*8/window+
                        " кбит/с · медленных отправок "+late+(late>0?" • попробуйте снизить качество":"");
                    windowStart=now;windowBytes=transferred;sentFrames=late=0;
                }
                Thread.sleep(Math.max(1,1000/rate.fps()-elapsed));
            }
        }finally{if(audio!=null)audio.release();}
    }
    private boolean live(){return !stopped&&grant.visible(unlocked(),SystemClock.elapsedRealtime());}
    private void terminate(){
        revoke();
        stopSelf();
    }
    private void revoke(){
        stopped=true;
        if(grant!=null)grant.end();
        Peer.close(server);Peer.close(peer);
        if(thread!=null)thread.interrupt();
    }
    public void onDestroy(){
        if(active==grant)active=null;
        if(grant!=null){
            android.content.SharedPreferences prefs=getSharedPreferences("cast.usage",0);
            if(prefs.getBoolean("enabled",false)){
                long seconds=Math.max(0,SystemClock.elapsedRealtime()-grant.since)/1000;
                String entry=java.text.DateFormat.getDateTimeInstance().format(new java.util.Date())+" • "+seconds+" с • "+transferred+" Б • "+access;
                String old=prefs.getString("log","");
                StringBuilder records=new StringBuilder(entry);
                String[] previous=old.split("\n");
                for(int n=0;n<previous.length&&n<9;n++)if(!previous[n].isEmpty())records.append('\n').append(previous[n]);
                prefs.edit().putString("log",records.toString()).apply();
            }
        }
        revoke();timer.removeCallbacksAndMessages(null);
        if(monitoring){unregisterReceiver(screenOff);monitoring=false;}
        if(display!=null)display.release();
        if(reader!=null)reader.close();
        if(projection!=null){projection.unregisterCallback(end);projection.stop();}
        running=false;super.onDestroy();
    }
}
