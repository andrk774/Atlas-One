package ru.kadr;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.Locale;

public class Capture extends Service {
    static volatile String trialDetails="";
    static File interrupted;
    static volatile File trial;boolean test;int targetFps;static volatile String state="Готово к записи";
    static volatile boolean running,paused,started;
    static long since,elapsed;
    final Handler handler=new Handler(Looper.getMainLooper());
    MediaProjection projection;VirtualDisplay display;MediaRecorder encoder;
    final java.util.List<File> parts=new java.util.ArrayList<>();
    final java.util.List<Long> boundaries=new java.util.ArrayList<>();
    File pendingPart;
    void info(int code){
        if(stopping)return;
        if(code==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED){finish("Достигнут предел размера файла");return;}
        if(code==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_APPROACHING&&pendingPart==null&&!internal&&!test){
            try{
                pendingPart=File.createTempFile("capture-",".part",temp.getParentFile());
                encoder.setNextOutputFile(pendingPart);
            }catch(Exception unavailable){
                if(pendingPart!=null&&pendingPart.length()==0)pendingPart.delete();
                pendingPart=null;toast("Следующая часть недоступна. Запись остановится по размеру.");
            }
        }else if(code==MediaRecorder.MEDIA_RECORDER_INFO_NEXT_OUTPUT_FILE_STARTED&&pendingPart!=null){
            parts.add(pendingPart);pendingPart=null;
            boundaries.add(elapsed+(paused?0:Math.max(0,SystemClock.elapsedRealtime()-since)));
            toast("Часть "+(parts.size()+1));
        }
    }
    // Marks are recorded on the session clock. Rebase only after the part has a final filename.
    private void moveMoments(File part,long start,long end){
        SharedPreferences prefs=getSharedPreferences("moments",0);
        java.util.Set<String> remaining=new java.util.HashSet<>(prefs.getStringSet(result.getName(),java.util.Collections.emptySet()));
        java.util.Set<String> local=new java.util.HashSet<>();
        for(java.util.Iterator<String> it=remaining.iterator();it.hasNext();){
            long mark;
            try{mark=Long.parseLong(it.next());}catch(NumberFormatException invalid){continue;}
            if(mark>=start&&mark<end){
                local.add(Long.toString(mark-start));
                it.remove();
            }
        }
        if(!local.isEmpty())prefs.edit().putStringSet(result.getName(),remaining).putStringSet(part.getName(),local).apply();
    }
    String publishParts(boolean recorded){
        if(pendingPart!=null){
            if(pendingPart.length()>0)parts.add(pendingPart);
            else pendingPart.delete();
        }
        if(parts.isEmpty())return "";
        long total=0;
        boolean knownStart=true;
        StringBuilder timing=new StringBuilder("Часть 1");
        int saved=0;
        for(int i=0;i<=parts.size();i++){
            File part=i==0?temp:parts.get(i-1);
            if(part==null){knownStart=false;continue;}
            long duration;
            try{duration=RecordingCheck.videoDuration(part)/1000;}
            catch(Exception unreadable){knownStart=false;continue;}
            if(duration<=0){knownStart=false;continue;}
            try{
                total+=duration;
                timing.append(" • ").append(duration).append(" мс");
                if(i<boundaries.size())timing.append("\nГраница ").append(boundaries.get(i)).append(" мс • расхождение ")
                    .append(boundaries.get(i)-total).append(" мс\nЧасть ").append(i+2);
                if(i>0&&recorded&&RecordingCheck.verified(RecordingCheck.inspect(part,mic))){
                    File next=new File(part.getParentFile(),"Kadr-"+(Long.parseLong(result.getName().substring(5,result.getName().length()-4))+i)+".mp4");
                    if(!next.exists()&&part.renameTo(next)){
                        saved++;
                        if(knownStart)moveMoments(next,total-duration,total);
                    }
                }
            }catch(Exception ignored){}
        }
        return "\nДополнительные части • "+saved+" из "+parts.size()+"\n"+timing+"\nГраницы оценены по времени уведомления кодека.";
    }
    Surface surface;File temp,result;volatile boolean stopping;
    boolean mic,bubble,ownsCapture;
    String streamTicket;
    static volatile long sessionId;
    static Intent command(Context context,String action){
        return new Intent(context,Capture.class).setAction(action).putExtra("recording",sessionId);
    }
    WindowManager wm;TextView floating;
    Mix mix;Layers layers;Live live;boolean internal,front;int limit;long nextDiskCheck;
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(layers!=null&&!stopping)layers.rotate();
    }
    public IBinder onBind(Intent i){return null;}
    // Activity and service callbacks are dispatched on the main thread.
    private static final java.util.Set<Runnable> screens=new java.util.HashSet<>();
    static void observe(Runnable listener){screens.add(listener);}
    static void unobserve(Runnable listener){screens.remove(listener);}
    static void changed(){
        for(Runnable listener:screens)listener.run();
    }
    static String clock(){
        long s=(elapsed+(started&&!paused?SystemClock.elapsedRealtime()-since:0))/1000;
        return String.format(Locale.ROOT,"%02d:%02d:%02d",s/3600,s/60%60,s%60);
    }
    PendingIntent control(String cmd,int request){
        return PendingIntent.getService(this,request,command(this,cmd),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_CANCEL_CURRENT);
    }
    Notification notice(){
        Notification.Builder b=new Notification.Builder(this,"screen").setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("Кадр • "+state).setContentText(live!=null?"Эфир RTMP":internal?"Звук приложений":mic?"Экран и микрофон":"Только экран").setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(this,3,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE));
        if(started&&!stopping&&live==null&&(layers==null||getSharedPreferences("capture",0).getBoolean("momentAction",false)))
            b.addAction(new Notification.Action.Builder(null,"Момент",control("moment",5)).build());
        else if(started&&!stopping&&layers!=null)b.addAction(new Notification.Action.Builder(null,"Перо",control("draw",4)).build());if(started&&!stopping&&live==null)b.addAction(new Notification.Action.Builder(null,paused?"Продолжить":"Пауза",control("pause",1)).build());
        if(!stopping)b.addAction(new Notification.Action.Builder(null,"Стоп",control("stop",2)).build());return b.build();
    }
    void update(){
        changed();
        getSystemService(NotificationManager.class).notify(72,notice());
        if(floating!=null)floating.setText(paused?"▶":"Ⅱ");
    }
    public int onStartCommand(Intent i,int flags,int id){
        if(i==null){stopSelf();return START_NOT_STICKY;}
        String action=i.getAction();
        if(!"start".equals(action)&&(!running||stopping||!i.hasExtra("recording")||i.getLongExtra("recording",-1)!=sessionId)){
            if(!running)stopSelf(id);
            return START_NOT_STICKY;
        }
        try{
            if("refreshNotice".equals(action)){if(started&&!stopping)update();else if(!running)stopSelf(id);return START_NOT_STICKY;}
            if("moment".equals(action)){
                if(started&&!stopping&&live==null&&result!=null){
                    long mark=elapsed+(paused?0:Math.max(0,SystemClock.elapsedRealtime()-since));
                    android.content.SharedPreferences prefs=getSharedPreferences("moments",0);
                    java.util.Set<String> marks=new java.util.HashSet<>(prefs.getStringSet(result.getName(),java.util.Collections.emptySet()));
                    marks.add(Long.toString(mark));prefs.edit().putStringSet(result.getName(),marks).apply();
                    toast("Момент • "+mark/1000+" с");
                }else if(!running)stopSelf(id);
                return START_NOT_STICKY;
            }
            if("stop".equals(action)){finish(null);return START_NOT_STICKY;}
            if("draw".equals(action)){if(!running)stopSelf(id);else if(!stopping&&started&&layers!=null)layers.draw();return START_NOT_STICKY;}if("pause".equals(action)){if(live!=null)return START_NOT_STICKY;
                if(!running)stopSelf();
                else if(started&&!stopping){
                    if(paused){encoder.resume();since=SystemClock.elapsedRealtime();if(mix!=null)mix.resumeAt(since,elapsed);paused=false;state="Идёт запись";}
                    else{encoder.pause();elapsed+=SystemClock.elapsedRealtime()-since;paused=true;state="На паузе";}
                    update();
                }
                return START_NOT_STICKY;
            }
            if(running||stopping)return START_NOT_STICKY;
            streamTicket=i.getStringExtra("stream");ownsCapture=true;sessionId=SystemClock.elapsedRealtimeNanos();interrupted=null;running=true;paused=started=false;elapsed=0;state="Подготовка";changed();
            test=i.getBooleanExtra("test",false);front=i.getBooleanExtra("front",false);internal=i.getBooleanExtra("internal",false);mic=i.getBooleanExtra("mic",false);bubble=i.getBooleanExtra("bubble",false);limit=i.getIntExtra("limit",0);
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("screen","Управление записью",NotificationManager.IMPORTANCE_LOW));
            if(Build.VERSION.SDK_INT>=29)startForeground(72,notice(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION|
                (front&&Build.VERSION.SDK_INT>=30?ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA:0)|(mic&&Build.VERSION.SDK_INT>=30?ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE:0));
            else startForeground(72,notice());
            Intent token=androidx.core.content.IntentCompat.getParcelableExtra(i,"grant",Intent.class);
            if(token==null)throw new IOException("Нет разрешения на захват экрана");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,token);
            if(projection==null)throw new IOException();
            projection.registerCallback(new MediaProjection.Callback(){
                public void onStop(){finish("Android прекратил доступ к экрану");}
            },handler);
            countdown(i,i.getIntExtra("delay",3));
        }catch(Exception ex){finish("Не удалось начать или продолжить запись. Проверьте разрешения.");}
        return START_NOT_STICKY;
    }
    int videoCodec(){
        return getSharedPreferences("capture",0).getBoolean("hevc",false)?MediaRecorder.VideoEncoder.HEVC:MediaRecorder.VideoEncoder.H264;
    }
    void countdown(Intent i,int seconds){
        if(stopping)return;
        try{
            if(seconds>0){state="Старт через "+seconds+" с";update();handler.postDelayed(()->countdown(i,seconds-1),1000);return;}
            if(i.getStringExtra("stream")!=null){
                live=new Live();int x=i.getIntExtra("width",480),y=i.getIntExtra("height",854);double scale=Math.min(1,854.0/Math.max(x,y));
                live.start(this,Live.take(i.getStringExtra("stream")),(int)(x*scale)/2*2,(int)(y*scale)/2*2);
                started=true;since=SystemClock.elapsedRealtime();state="Эфир RTMP";update();
                if(limit>0)handler.postDelayed(()->finish(null),limit*60000L);
                return;
            }
            File folder=Video.dir(this);
            if(folder.getUsableSpace()<(64L<<20)){finish("Мало свободного места");return;}
            temp=File.createTempFile("capture-",".part",folder);result=new File(folder,"Kadr-"+System.currentTimeMillis()+".mp4");
            encoder=ru.tools.Platform.recorder(this);
            if(mic&&!internal)encoder.setAudioSource(MediaRecorder.AudioSource.MIC);
            encoder.setVideoSource(MediaRecorder.VideoSource.SURFACE);encoder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            int w=i.getIntExtra("width",720),h=i.getIntExtra("height",1280);
            int fps=i.getIntExtra("fps",30);
            int bits=i.getIntExtra("bits",4000000);
            android.content.SharedPreferences config=getSharedPreferences("capture",0);
            if(config.getBoolean("autoQuality",false)){
                int[] budget=RecordingCheck.budget(w,h,fps,bits,test?0:config.getInt("pressure",0));
                bits=budget[3];
                int[] profile=RecordingCheck.supported(budget[0],budget[1],budget[2],bits,
                    videoCodec()==MediaRecorder.VideoEncoder.HEVC);
                if(w!=profile[0]||h!=profile[1]||fps!=profile[2])
                    toast("Качество • "+profile[0]+" × "+profile[1]+" • "+profile[2]+" кадр/с");
                w=profile[0];h=profile[1];fps=profile[2];
            }
            encoder.setVideoSize(w,h);encoder.setVideoEncoder(videoCodec());
            targetFps=fps;encoder.setVideoFrameRate(fps);encoder.setVideoEncodingBitRate(bits);
            if(mic&&!internal){encoder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);encoder.setAudioSamplingRate(44100);encoder.setAudioEncodingBitRate(128000);}
            encoder.setOutputFile(temp.getPath());
            encoder.setOnErrorListener((r,a,b)->finish(temp.getUsableSpace()<(40L<<20)?"Мало свободного места":"Ошибка кодирования"));
            int split=config.getInt("splitMb",0);
            if(split>=64&&!internal&&!test)encoder.setMaxFileSize((long)split<<20);
            encoder.setOnInfoListener((r,a,b)->info(a));
            encoder.prepare();surface=encoder.getSurface();
            display=projection.createVirtualDisplay("Kadr",w,h,getResources().getDisplayMetrics().densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,surface,null,handler);
            if(display==null)throw new IOException();
            if(internal)mix=new Mix(projection,mic,getCacheDir());
            if(!i.getBooleanExtra("clean",false)&&Settings.canDrawOverlays(this)){layers=new Layers(this);if(front)layers.front();}
            encoder.start();since=SystemClock.elapsedRealtime();started=true;if(mix!=null)mix.begin(since);state="Идёт запись";update();
            if(bubble&&Settings.canDrawOverlays(this))showBubble();
            handler.post(check);
        }catch(Exception ex){finish("Запись недоступна. Попробуйте 480p, 24 кадра/с без микрофона.");}
    }
    final Runnable check=new Runnable(){
        public void run(){
            if(!started||stopping)return;
            long now=SystemClock.elapsedRealtime();
            if(test&&elapsed+(paused?0:now-since)>=5000){finish(null);return;}if(limit>0&&elapsed+(paused?0:now-since)>=limit*60000L){finish(null);return;}
            if(now>=nextDiskCheck){nextDiskCheck=now+3000;if(temp.getUsableSpace()<(40L<<20)){finish("Мало свободного места");return;}}
            handler.postDelayed(this,test||limit>0?500:1500);
        }
    };
    void showBubble(){
        wm=getSystemService(WindowManager.class);int style=Main.optionIndex(getSharedPreferences("capture",0),"style",0,3);int size=(int)(new int[]{54,44,64}[style]*getResources().getDisplayMetrics().density);
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(size,size,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.START;p.x=12;p.y=size*2;
        TextView b=new TextView(this);b.setText("Ⅱ");b.setGravity(Gravity.CENTER);b.setTextSize(20);b.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(new int[]{0xeece3746,0xee545dbf,0xee008886}[style]);bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);b.setBackground(bg);
        Intent pause=command(this,"pause");
        b.setOnClickListener(v->startService(pause));
        b.setOnLongClickListener(v->{finish(null);return true;});
        b.setOnTouchListener(new View.OnTouchListener(){
            float x,y;int a,c;boolean drag;
            public boolean onTouch(View v,MotionEvent e){
                if(e.getAction()==MotionEvent.ACTION_DOWN){x=e.getRawX();y=e.getRawY();a=p.x;c=p.y;drag=false;}
                if(e.getAction()==MotionEvent.ACTION_MOVE){
                    float dx=e.getRawX()-x,dy=e.getRawY()-y;
                    if(Math.abs(dx)+Math.abs(dy)>12){drag=true;v.cancelLongPress();p.x=a+(int)dx;p.y=c+(int)dy;if(v.isAttachedToWindow())wm.updateViewLayout(v,p);}
                }
                if(drag&&e.getAction()==MotionEvent.ACTION_UP){v.setPressed(false);return true;}return false;
            }
        });
        try{wm.addView(b,p);floating=b;}catch(Exception ignored){toast("Плавающая кнопка недоступна. Используйте уведомление.");}
    }
    void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    static String saveMessage(String reason,boolean saved,boolean sound){
        String prefix=reason==null?"":reason+" • ";
        if(!saved)return prefix+"Ошибка сохранения";
        return prefix+(reason==null?"Запись сохранена":"Сохранена часть записи")+(sound?"":" без звука");
    }
    synchronized void finish(String error){
        if(stopping)return;stopping=true;handler.removeCallbacksAndMessages(null);
        Live.take(streamTicket);streamTicket=null;
        boolean recorded=started;
        if(recorded&&!paused)elapsed+=Math.max(0,SystemClock.elapsedRealtime()-since);
        started=false;
        if(layers!=null)try{layers.close();}catch(RuntimeException ignored){}
        if(mix!=null){mix.done=true;if(mix.getState()==Thread.State.NEW)mix.release();}
        if(floating!=null)try{wm.removeView(floating);}catch(Exception ignored){}
        floating=null;
        state=recorded?"Завершение записи":"Остановка";
        try{update();}catch(RuntimeException ignored){}
        // MediaRecorder.stop() waits for the encoder to drain and for the MP4 trailer.
        // Keep the foreground service alive and reject new requests until finalization.
        new Thread(()->finalizeRecording(recorded,error),"Kadr-finalize").start();
    }
    private void finalizeRecording(boolean recorded,String error){
        boolean valid=false;
        if(live!=null)try{live.close();}catch(RuntimeException|LinkageError ignored){}
        if(encoder!=null){
            if(recorded)try{encoder.stop();valid=true;}catch(RuntimeException ignored){}
            try{encoder.release();}catch(RuntimeException ignored){}
        }
        if(display!=null)try{display.release();}catch(RuntimeException ignored){}
        if(surface!=null)try{surface.release();}catch(RuntimeException ignored){}
        if(projection!=null)try{projection.stop();}catch(RuntimeException ignored){}
        String partsReport=publishParts(recorded);
        if(!valid&&!parts.isEmpty()&&temp!=null&&temp.length()>0)valid=true;
        if(!valid||temp==null||temp.length()==0){
            if(mix!=null)mix.pcm.delete();
            if(temp!=null&&temp.length()==0)temp.delete();
            String reason=live!=null&&error==null?"Эфир завершён":error!=null?error:
                    recorded?"Слишком короткая запись или сбой":"Запись отменена";
            complete(false,reason);
            return;
        }
        handler.post(()->{
            state=mix==null?"Проверка записи":"Сведение и проверка";
            try{update();}catch(RuntimeException ignored){}
        });
        boolean mixed=false;
        StringBuilder details=test?new StringBuilder():null;
        String issue="";
        if(mix!=null){
            File next=new File(result.getParent(),"mix-"+result.getName()+".tmp.mp4");
            try{
                mix.merge(temp,next);
                issue=RecordingCheck.inspect(next,true,details);
                if(RecordingCheck.verified(issue)&&!RecordingCheck.MISSING_AUDIO.equals(issue))mixed=next.renameTo(result);
                if(mixed)temp.delete();
            }catch(Exception|LinkageError failed){ /* Preserve original video on audio failure. */ }
            finally{mix.pcm.delete();next.delete();}
        }
        if(!mixed){
            if(details!=null)details.setLength(0);
            issue=RecordingCheck.inspect(temp,mic||internal,details);
            if(!RecordingCheck.verified(issue)){
                complete(false,(error==null?"":error+" • ")+issue);
                return;
            }
        }
        boolean saved=mixed||temp.renameTo(result);
        if(saved&&test){
            android.content.SharedPreferences config=getSharedPreferences("capture",0);
            final int[] measured={-1};
            trialDetails=RecordingCheck.trialInfo(result,(frames,us)->measured[0]=RecordingCheck.pressure(targetFps,frames,us));
            trialDetails+="\n"+details.toString().trim();
            if(measured[0]>=0&&config.getBoolean("autoQuality",false)){
                config.edit().putInt("pressure",measured[0]).apply();
                trialDetails+=measured[0]>0?"\nДля следующей записи снижена нагрузка. Статичный экран может давать мало кадров. Повторите пробу в движении.":"\nОграничение по пробе снято.";
            }
        }
        complete(saved,saveMessage(error,saved,mix==null||mixed)+(issue.isEmpty()?"":" • "+issue)+partsReport,error!=null);
    }
    private void complete(boolean saved,String message){
        complete(saved,message,false);
    }
    private void complete(boolean saved,String message,boolean partial){
        boolean draft=!saved&&temp!=null&&Main.draft(temp);
        handler.post(()->{
            if(draft)interrupted=temp;
            else if(saved&&partial)interrupted=result;
            else if(saved&&test)trial=result;
            state=message+(draft?" • Файл оставлен в черновиках":"");running=paused=false;changed();toast(state);
            stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
        });
    }
    public void onDestroy(){if(ownsCapture&&!stopping)finish(null);super.onDestroy();}
}
