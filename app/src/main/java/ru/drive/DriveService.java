package ru.drive;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.media.*;
import android.media.browse.MediaBrowser.MediaItem;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import android.service.media.MediaBrowserService;
import android.speech.tts.*;
import java.util.*;
import java.util.concurrent.*;
import static android.media.session.PlaybackState.*;
import static ru.drive.Library.*;

public class DriveService extends MediaBrowserService {
    static final String ROOT="drive",RECENT="recent";
    static final int PAGE=40;
    final Handler main=new Handler(Looper.getMainLooper());
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final ArrayList<Runnable> waiting=new ArrayList<>();
    List<Track> tracks=Collections.emptyList();
    MediaSession session;
    MediaPlayer player;
    AudioManager manager;
    AudioFocusRequest focus;
    TextToSpeech tts;
    Track current;
    String owner;
    SharedPreferences prefs,account,profilePrefs,appData;
    boolean loaded,ready,resumeOnGain,foreground,destroyed,ducked;
    volatile int revision;
    int request,focusRevision,state=STATE_NONE;
    long length,position;
    final SharedPreferences.OnSharedPreferenceChangeListener change=(store,key)->{
        if(key==null||key.equals("shelf")||key.equals("stars")||key.equals("pin")||key.equals("profile")||
            key.startsWith("publish.")||key.equals("doc")||key.equals("text")||key.startsWith("card"))refresh();
    };
    final BroadcastReceiver noisy=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){if(AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(i.getAction()))pause(false);}
    };
    static DriveService instance;
    public static void stopLocal(){
        DriveService s=instance;if(s!=null)s.halt();
    }
    public static final class Keys extends BroadcastReceiver {
        public void onReceive(Context context,Intent i){
            DriveService s=instance;if(s==null||s.session==null)return;
            MediaController.TransportControls t=s.session.getController().getTransportControls();
            switch(i.getIntExtra("button",0)){
                case 1:t.skipToPrevious();break;
                case 2:t.play();break;
                case 3:t.pause();break;
                case 4:t.skipToNext();break;
                case 5:t.stop();break;
            }
        }
    }
    @Override public void onCreate(){
        super.onCreate();instance=this;
        session=new MediaSession(this,"Drive");
        // Media sessions handle transport controls and media buttons by default on API 26+.
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){resume();}
            @Override public void onPause(){pause(false);}
            @Override public void onStop(){halt();}
            @Override public void onSkipToNext(){step(1,false);}
            @Override public void onSkipToPrevious(){step(-1,false);}
            @Override public void onSeekTo(long ms){seek(ms);}
            @Override public void onFastForward(){seek(at()+30000);}
            @Override public void onRewind(){seek(at()-15000);}
            @Override public void onPlayFromMediaId(String id,Bundle extras){
                select(()->find(tracks,id));
            }
            @Override public void onPlayFromSearch(String q,Bundle args){
                String query=q==null?"":q.trim();
                if(query.isEmpty()&&args!=null)query=args.getString(android.provider.MediaStore.EXTRA_MEDIA_TITLE,"");
                final String requested=query;
                if(requested.isEmpty()){resume();return;}
                select(()->match(tracks,requested));
            }
        },main);
        setSessionToken(session.getSessionToken());
        manager=getSystemService(AudioManager.class);
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("drive","Аудио в автомобиле",NotificationManager.IMPORTANCE_LOW));
        IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(noisy,filter);
        account=getSharedPreferences("account",0);appData=data(this);
        account.registerOnSharedPreferenceChangeListener(change);
        appData.registerOnSharedPreferenceChangeListener(change);
        cards(this).registerOnSharedPreferenceChangeListener(change);
        refresh();publish(STATE_NONE,null);
    }
    
    @Override public BrowserRoot onGetRoot(String pkg,int uid,Bundle hints){
        boolean own=uid==android.os.Process.myUid()&&getPackageName().equals(pkg);
        String[] callers=getPackageManager().getPackagesForUid(uid);
        boolean platform=uid==android.os.Process.SYSTEM_UID||
            (callers!=null&&Arrays.asList(callers).contains(pkg)&&
            checkPermission("android.permission.MEDIA_CONTENT_CONTROL",-1,uid)==PackageManager.PERMISSION_GRANTED);
        boolean host="com.google.android.projection.gearhead".equals(pkg)||"com.android.car.media".equals(pkg)
            ||"com.google.android.car.media".equals(pkg)||"com.google.android.googlequicksearchbox".equals(pkg)
            ||"com.google.android.apps.automotive.assistant".equals(pkg);
        if(!own&&!platform&&!host)return null;
        return new BrowserRoot(hints!=null&&hints.getBoolean("android.service.media.extra.RECENT")?RECENT:ROOT,null);
    }
    private boolean canRead(Track t){
        if(LESSON.equals(t.group))return shared(this,"fraza");
        return t.source.equals(settings(this).getString("text","")) ||
            (shared(this,"reader") && t.source.equals(appData.getString("doc","")));
    }
    boolean access(){return !destroyed&&profile(this).equals(owner)&&allowed(this);}
    void refresh(){
        if(destroyed)return;
        String next=profile(this);
        if(owner!=null&&(!next.equals(owner)||!allowed(this)||current!=null && current.speech() && !canRead(current)))halt();
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(change);
        if(profilePrefs!=null)profilePrefs.unregisterOnSharedPreferenceChangeListener(change);
        owner=next;prefs=settings(this);profilePrefs=getSharedPreferences(owner,0);
        prefs.registerOnSharedPreferenceChangeListener(change);profilePrefs.registerOnSharedPreferenceChangeListener(change);
        int generation=++revision;loaded=false;tracks=Collections.emptyList();
        worker.execute(()->{
            // Multiple preference changes can invalidate a queued library scan.
            if(generation!=revision)return;
            List<Track> items;
            try{items=Library.read(this);}catch(Exception e){items=Collections.emptyList();}
            final List<Track> result=items;
            main.post(()->{
                if(generation!=revision||destroyed)return;
                tracks=access()?result:Collections.emptyList();loaded=true;
                if(current!=null){
                    int at=find(tracks,current.id);
                    if(at<0){
                        if(access()&&current.group.equals(Library.POD)&&!current.live()&&state==STATE_PLAYING){
                            // Let the current episode finish even if it left the queue.
                        }else halt();
                    }else if(!Objects.equals(current.words,tracks.get(at).words))halt();
                }
                List<Runnable> queue=new ArrayList<>(waiting);waiting.clear();
                for(Runnable r:queue)r.run();
                notifyChildrenChanged(ROOT);notifyChildrenChanged(RECENT);
                for(String group:new String[]{MUSIC,LIVE,BOOK,POD,TEXT,LESSON})notifyChildrenChanged("g/"+group+"/0");
            });
        });
    }
    @Override public void onLoadChildren(String parent,Result<List<MediaItem>> result){
        if(loaded){result.sendResult(browse(parent));return;}
        result.detach();waiting.add(()->result.sendResult(browse(parent)));
    }
    static MediaItem item(String id,String title,String sub,boolean folder){
        return new MediaItem(new MediaDescription.Builder().setMediaId(id).setTitle(title).setSubtitle(sub).build(),
            folder?MediaItem.FLAG_BROWSABLE:MediaItem.FLAG_PLAYABLE);
    }
    static MediaItem item(Track t){return item(t.id,t.title,t.group,false);}
    int last(){
        int n=find(tracks,prefs.getString("last",""));
        if(shared(this,"reader")&&(n<0||tracks.get(n).paragraph>=0)){
            String doc=appData.getString("doc","");
            int index=appData.getInt(doc,0);
            if(index>=0&&index<tracks.size()&&tracks.get(index).paragraph==index&&doc.equals(tracks.get(index).source)
                    &&(n<0||doc.equals(tracks.get(n).source)))return index;
        }
        return n;
    }
    List<MediaItem> browse(String parent){
        List<MediaItem> out=new ArrayList<>();
        if(!access())return out;
        if(ROOT.equals(parent)||RECENT.equals(parent)){
            int last=last();
            if(last>=0){Track t=tracks.get(last);out.add(item(t.id,t.title,"Продолжить · "+t.group,false));}
            if(RECENT.equals(parent))return out;
            Map<String,Integer> groups=new LinkedHashMap<>();
            for(Track t:tracks)groups.put(t.group,groups.getOrDefault(t.group,0)+1);
            for(String key:groups.keySet())out.add(item("g/"+key+"/0",key,"В коллекции · "+groups.get(key),true));
        }else if(parent.startsWith("g/")){
            String[] parts=parent.split("/");
            if(parts.length!=3)return out;
            int skip;try{skip=Integer.parseInt(parts[2]);}catch(Exception bad){return out;}
            if(skip<0||skip>tracks.size())return out;
            int n=0;
            for(Track t:tracks)if(t.group.equals(parts[1])&&n++>=skip){
                if(out.size()==PAGE){out.add(item("g/"+parts[1]+"/"+(skip+PAGE),"Далее","Со строки "+(skip+PAGE+1),true));break;}
                out.add(item(t));
            }
        }
        return out;
    }
    interface Index {int get();}
    void select(Index pick){
        if(destroyed)return;
        int command=++request;
        Runnable play=()->{
            if(command!=request||destroyed)return;
            int n=pick.get();
            if(!access()||n<0||n>=tracks.size()){fail("Запись не найдена. Проверьте коллекцию.");return;}
            if(current!=null&&current.id.equals(tracks.get(n).id)){resume();return;}
            open(tracks.get(n));
        };
        if(loaded)play.run();else waiting.add(play);
    }
    void resume(){
        if(!access()){halt();return;}
        if(current==null||state==STATE_ERROR){
            select(()->Math.max(0,last()));return;
        }
        if(resumeOnGain||state==STATE_PLAYING||state==STATE_BUFFERING)return;
        if(!ready){Track t=current;open(t);return;}
        if(begin())start();
    }
    void step(int delta,boolean auto){
        if(!loaded){
            // Resolve the requested direction against the refreshed list, not "last".
            int command=++request;
            waiting.add(()->{if(command==request&&!destroyed)step(delta,auto);});
            return;
        }
        int n=current==null?-1:find(tracks,current.id);
        if(n<0){
            if(current!=null&&current.group.equals(Library.POD)&&access()){
                for(int k=0;k<tracks.size();k++){
                    Track candidate=tracks.get(delta<0?tracks.size()-1-k:k);
                    if(candidate.group.equals(Library.POD)){open(candidate);return;}
                }
                halt();return;
            }
            if(auto)halt();else resume();return;
        }
        int destination=n+delta;
        for(int i=0;i<tracks.size();i++,destination+=delta){
            if(auto&&(destination<0||destination>=tracks.size()))break;
            Track next=tracks.get(Math.floorMod(destination,tracks.size()));
            if(Library.settings(this).getBoolean("allTracks",false)||next.group.equals(current.group)){open(next);return;}
        }
        halt();
    }
    long at(){
        if(player!=null&&ready)try{return Math.max(0,player.getCurrentPosition());}catch(Exception ignored){}
        return position;
    }
    void save(){
        if(current==null||!access())return;
        if(current.paragraph>=0&&shared(this,"reader")&&current.source.equals(appData.getString("doc","")))
            appData.edit().putInt(current.source,current.paragraph).apply();
        if(ready&&!current.live()&&!current.speech())prefs.edit().putLong("at/"+current.id,at()).apply();
    }
    void seek(long ms){
        if(!access()||player==null||!ready||current.live()||length<=0)return;
        position=Math.max(0,Math.min(ms,length-1));
        try{player.seekTo(position,MediaPlayer.SEEK_CLOSEST_SYNC);}catch(Exception e){fail("Перемотка недоступна");}
    }
    final Runnable tick=new Runnable(){public void run(){
        if(!access()){halt();return;}
        if(state==STATE_PLAYING){save();main.postDelayed(this,10000);}
    }};
    void open(Track t){
        if(t.speech()&&current!=null&&current.speech()&&state==STATE_PLAYING&&tts!=null&&focus!=null&&access()){
            // QUEUE_FLUSH supersedes the previous utterance without restarting the engine.
            utterance=null;current=t;ready=true;metadata();start();return;
        }
        release();if(!access()){halt();return;}
        current=t;length=0;position=t.live()||t.speech()?0:prefs.getLong("at/"+t.id,0);
        metadata();session.setActive(true);publish(STATE_BUFFERING,null);
        if(!begin())return;
        if(t.speech()){speakInit(t);return;}
        MediaPlayer m=new MediaPlayer();player=m;
        try{
            m.setAudioAttributes(attributes());
            m.setOnPreparedListener(p->{
                if(p!=player||!access()){if(p==player)halt();return;}
                length=Math.max(0,p.getDuration());metadata();
                p.setOnSeekCompleteListener(done->{if(done==player){save();publish(state,null);}});
                ready=true;
                if(position>0&&position<length-500)seek(position);
                if(state==STATE_BUFFERING)start();
            });
            m.setOnCompletionListener(p->{if(p==player)finished();});
            m.setOnErrorListener((p,w,e)->{if(p==player)fail("Не удалось воспроизвести аудио");return true;});
            if(t.source.startsWith("content://"))m.setDataSource(this,Uri.parse(t.source));
            else m.setDataSource(t.source);
            m.prepareAsync();
        }catch(Exception e){fail("Проверьте доступ к аудио и соединение");}
    }
    int speechGeneration;
    void speakInit(Track t){
        final int generation=++speechGeneration;
        try{
            tts=new TextToSpeech(this,code->main.post(()->{
                if(generation!=speechGeneration||current!=t||tts==null||destroyed)return;
                if(code!=TextToSpeech.SUCCESS){fail("Недоступен синтез речи");return;}
                tts.setAudioAttributes(attributes());
                tts.setSpeechRate(appData.getFloat("rate",1f));
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                    public void onStart(String id){}
                    @Override @SuppressWarnings("deprecation") // Abstract on older and current Android SDKs.
                    public void onError(String id){onError(id,TextToSpeech.ERROR);}
                    @Override public void onError(String id,int code){main.post(()->{if(id.equals(utterance))fail("Проверьте установленный голос");});}
                    public void onDone(String id){main.post(()->{if(id.equals(utterance)&&state==STATE_PLAYING)finished();});}
                });
                ready=true;if(state==STATE_BUFFERING)start();
            }));
        }catch(Exception error){fail("Движок озвучки недоступен");}
    }
    String utterance;
    void start(){
        if(!access()){halt();return;}
        try{
            if(current.speech()){
                utterance=UUID.randomUUID().toString();
                if(tts.speak(current.words,TextToSpeech.QUEUE_FLUSH,null,utterance)<0){fail("Проверьте голос озвучки");return;}
            }else player.start();
            prefs.edit().putString("last",current.id).apply();
            notifyChildrenChanged(RECENT);notifyChildrenChanged(ROOT);
            main.removeCallbacks(tick);main.postDelayed(tick,10000);
            publish(STATE_PLAYING,null);save();notification();
        }catch(Exception e){fail("Невозможно начать воспроизведение");}
    }
    void finished(){
        if(current==null)return;
        ready=false;
        prefs.edit().remove("at/"+current.id).apply();
        if(current.live())halt();else step(1,true);
    }
    void pause(boolean transientLoss){
        request++;resumeOnGain=transientLoss;
        if(current==null)return;
        try{
            if(tts!=null){utterance=null;tts.stop();}
            if(player!=null&&ready&&player.isPlaying())player.pause();
            save();main.removeCallbacks(tick);publish(STATE_PAUSED,null);
            if(!transientLoss){abandon();if(foreground){notification();stopForeground(0);foreground=false;}stopSelf();}
            else notification();
        }catch(Exception e){halt();}
    }
    AudioAttributes attributes(){
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(current.spoken()?AudioAttributes.CONTENT_TYPE_SPEECH:AudioAttributes.CONTENT_TYPE_MUSIC).build();
    }
    void volume(float value){
        ducked=value<1;
        if(player!=null)try{player.setVolume(value,value);}catch(Exception ignored){}
    }
    void focusChanged(int event){
        if(current==null||focus==null)return;
        if(event==AudioManager.AUDIOFOCUS_GAIN){
            volume(1);if(resumeOnGain){resumeOnGain=false;resume();}
        }else if(event==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK&&!current.spoken()){
            volume(.2f);
        }else if(event==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT||event==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){
            if(state==STATE_PLAYING||state==STATE_BUFFERING)pause(true);
        }else if(event==AudioManager.AUDIOFOCUS_LOSS)pause(false);
    }
    boolean begin(){
        try{
            startForegroundService(new Intent(this,getClass()).setAction("ru.drive.PLAYING"));
            notification();
            if(focus==null){
                int token=++focusRevision;
                focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes())
                  .setWillPauseWhenDucked(current.spoken()).setOnAudioFocusChangeListener(event->{if(token==focusRevision)focusChanged(event);},main).build();
                if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){fail("Аудиоканал занят");return false;}
            }
            return true;
        }catch(Exception error){fail("Откройте плеер для начала воспроизведения");return false;}
    }
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(current==null||state==STATE_PAUSED&&!resumeOnGain)stopSelf(id);
        return START_NOT_STICKY;
    }
    void abandon(){
        focusRevision++;
        if(focus!=null){manager.abandonAudioFocusRequest(focus);focus=null;}
        if(ducked)volume(1);
    }
    void release(){
        ++speechGeneration;
        save();main.removeCallbacks(tick);resumeOnGain=false;utterance=null;ready=false;
        if(player!=null){player.release();player=null;}
        if(tts!=null){tts.stop();tts.shutdown();tts=null;}
        abandon();current=null;position=length=0;
    }
    void halt(){
        request++;release();
        session.setActive(false);session.setMetadata(null);publish(STATE_STOPPED,null);
        stopForeground(STOP_FOREGROUND_REMOVE);getSystemService(NotificationManager.class).cancel(608);foreground=false;stopSelf();
    }
    void fail(String why){halt();publish(STATE_ERROR,why);}
    void metadata(){
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,current.title)
          .putString(MediaMetadata.METADATA_KEY_MEDIA_ID,current.id).putString(MediaMetadata.METADATA_KEY_ARTIST,current.group)
          .putLong(MediaMetadata.METADATA_KEY_DURATION,length).build());
    }
    void publish(int mode,String error){
        state=mode;
        long actions=ACTION_PLAY|ACTION_PLAY_PAUSE|ACTION_PLAY_FROM_SEARCH|ACTION_PLAY_FROM_MEDIA_ID|ACTION_PAUSE|ACTION_STOP|ACTION_SKIP_TO_NEXT|ACTION_SKIP_TO_PREVIOUS;
        if(current!=null&&!current.live()&&!current.speech()&&length>0)actions|=ACTION_SEEK_TO|ACTION_REWIND|ACTION_FAST_FORWARD;
        session.setPlaybackState(new PlaybackState.Builder().setActions(actions).setState(mode,at(),mode==STATE_PLAYING?1f:0f).setErrorMessage(error).build());
    }
    Notification.Action key(int n,int icon,String caption){
        Intent i=new Intent(this,Keys.class).putExtra("button",n);
        return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,icon),caption,PendingIntent.getBroadcast(this,n,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT)).build();
    }
    void notification(){
        boolean play=state==STATE_PAUSED;
        Notification.Builder b=new Notification.Builder(this,"drive").setSmallIcon(getApplicationInfo().icon)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentTitle(current.title).setContentText(current.group)
            .setOnlyAlertOnce(true).setOngoing(!play).setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(key(1,android.R.drawable.ic_media_previous,"Назад"))
            .addAction(key(play?2:3,play?android.R.drawable.ic_media_play:android.R.drawable.ic_media_pause,play?"Пуск":"Пауза"))
            .addAction(key(4,android.R.drawable.ic_media_next,"Далее"))
            .addAction(key(5,android.R.drawable.ic_delete,"Стоп"))
            .setStyle(new Notification.MediaStyle().setShowActionsInCompactView(0,1,2).setMediaSession(session.getSessionToken()));
        startForeground(608,b.build());foreground=true;
    }
    @Override public void onDestroy(){
        halt();destroyed=true;revision++;worker.shutdownNow();
        main.removeCallbacksAndMessages(null);waiting.clear();
        for(SharedPreferences store:Arrays.asList(account,appData,cards(this),profilePrefs,prefs))store.unregisterOnSharedPreferenceChangeListener(change);
        unregisterReceiver(noisy);session.release();if(instance==this)instance=null;super.onDestroy();
    }
}
