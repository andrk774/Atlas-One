package ru.volna;
import ru.atlas.one.R;

import android.app.*;
import android.content.*;
import android.media.AudioManager;
import android.os.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.content.res.Configuration;
import org.videolan.libvlc.*;
import org.videolan.libvlc.util.VLCVideoLayout;
import java.util.*;

public class Player extends Screen {
    Extras extra=new Extras(this);Voice voice;LibVLC engine;
    Audio audio;
    Controls panel;
    Silence silence;
    Cast cast;
    VLCVideoLayout video;
    Remote remote;
    Frames frames;
    TextView lyric,secondLyric,unlock;
    boolean live,hidden;
    long until;
    void restart(){
        if(requested){hint("Сначала остановите запись");return;}
        getIntent().putExtra("sleep",until);recreate();
    }
    public void onRequestPermissionsResult(int id,String[] names,int[] results){
        super.onRequestPermissionsResult(id,names,results);
        if(id==46&&results.length>0&&results[0]==0&&audio!=null)audio.spectrum();
    }
    protected void onActivityResult(int id,int result,android.content.Intent data){
        super.onActivityResult(id,result,data);
        if(id==CaptionBridge46.ONE||id==CaptionBridge46.MANY){
            if(panel!=null)panel.bridge.receive(this,id,result,data);
            return;
        }
        if(result!=RESULT_OK||data==null||player==null)return;
        if(id==32){panel.command(data);return;}
        if(data.getData()==null)return;
        if(id==736){Intelligence.convert(this,data.getData(),true,true);return;}
        if(id==33&&!hidden&&!kids())try{getContentResolver().takePersistableUriPermission(data.getData(),1);prefs().edit().putString("subsTree",data.getData().toString()).apply();}catch(Exception ignored){}
        if(id==34||id==35){Intelligence.convert(this,data.getData(),id==35);return;}
        if(id==743){panel.readSecond(data.getData());return;}
        if(id==29||id==33)panel.read(data.getData(),id==33);
        if(id==30||id==31)frames.write(data.getData(),id==31);
    }
    MediaPlayer player;
    ParcelFileDescriptor file;
    Handler handler=new Handler(Looper.getMainLooper());
    LinearLayout top,bottom;
    TextView toggle,time,status,feedback,rec,title,track;
    Artwork art;
    boolean music,recording,requested;
    Uri uri;
    SeekBar seek;
    String key;
    boolean dragging,ended,background,openFailed;
    static boolean saveable(boolean playing,boolean error,long position,long duration){
        return playing&&!error&&position>3000&&position<duration-5000;
    }
    boolean skipStation(){
        if(live&&!background&&!requested&&!hidden&&!kids()&&getIntent().getBooleanExtra("routeSkip",false)
            &&panel.index>=0&&panel.index+1<panel.urls.size()){
            panel.next(1,false);return true;
        }
        return false;
    }
    void stationResult(boolean ok){
        if(!live||hidden||kids())return;
        String suffix=Playlist.token(uri.toString());
        if(ok)prefs().edit().putLong("played/"+suffix,System.currentTimeMillis()).apply();
        else prefs().edit().putInt("drops/"+suffix,prefs().getInt("drops/"+suffix,0)+1).apply();
    }
    boolean routePaused,watchingOutput;
    final BroadcastReceiver noisy=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(!AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction()))return;
            routePaused=true;
            if(cast!=null)cast.resumeAfterSettings=false;
            if(player!=null&&player.isPlaying()){
                player.pause();
                hint("Аудиовыход отключён. Нажмите ▶, чтобы продолжить.");
            }
        }
    };
    void playSelected(){
        routePaused=false;
        extra.syncRoute(true);
        player.play();
    }
    Runnable hide=()->controls(false);
    void controls(boolean show){
        if(isInPictureInPictureMode()||(panel!=null&&panel.locked))show=false;
        if(show&&top.getVisibility()!=View.VISIBLE){reveal(top);reveal(bottom);}
        top.setVisibility(show?View.VISIBLE:View.GONE);
        bottom.setVisibility(top.getVisibility());
        handler.removeCallbacks(hide);
        if(show&&!music&&!cast.connected()&&player!=null&&player.isPlaying())handler.postDelayed(hide,4500);
    }
    String clock(long ms){
        long s=Math.max(ms,0)/1000;
        return String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60);
    }
    long displayedSecond=Long.MIN_VALUE,displayedLength=Long.MIN_VALUE;
    Runnable tick=new Runnable(){
        public void run(){
            if(player==null)return;
            boolean playing=player.isPlaying();
            long len=player.getLength(),pos=player.getTime();
            if(playing&&player.getAudioTracksCount()>0){
                boolean audio=player.getVideoTracksCount()==0;
                if(audio!=music){
                    music=audio;
                    art.setVisibility(audio?View.VISIBLE:View.GONE);
                    track.setVisibility(audio?View.VISIBLE:View.GONE);
                    controls(true);
                }
            }
            panel.tick(pos,len);
            if(silence!=null)silence.tick(pos,playing);
            art.active(music&&playing&&!background);
            boolean can=player.isSeekable()&&len>0;
            seek.setEnabled(can);
            if(!dragging)seek.setProgress(can?(int)(10000*pos/len):0);
            long second=Math.max(pos,0)/1000,length=len>0?len/1000:-1;
            if(second!=displayedSecond||length!=displayedLength){
                time.setText(clock(pos)+(len>0?"  /  "+clock(len):""));
                displayedSecond=second;displayedLength=length;
            }
            String action=playing?"Ⅱ":"▶";
            if(!action.contentEquals(toggle.getText()))toggle.setText(action);
            if(!background)handler.postDelayed(this,playing?500:1500);
        }
    };
    void jump(long delta){
        if(player.isSeekable())player.setTime(Math.max(0,player.getTime()+delta));
        else hint("Перемотка недоступна для этого потока");
        controls(true);
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        uri=Uri.parse(getIntent().getStringExtra("url"));
        hidden=getIntent().getBooleanExtra("private",false);
        live=getIntent().getBooleanExtra("live",false);
        if(hidden)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        voice=new Voice(this);panel=new Controls(this);silence=new Silence(this);
        if(!live&&!hidden&&!kids()&&prefs().contains("subsTree"))panel.read(Uri.parse(prefs().getString("subsTree","")),true);cast=new Cast(this);
        until=getIntent().getLongExtra("sleep",0);
        if(until>0)handler.postDelayed(panel.sleep,Math.max(0,until-SystemClock.elapsedRealtime()));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xff000000);
        video=new VLCVideoLayout(this);
        root.addView(video,FULL,FULL);
        art=new Artwork(this);art.setVisibility(View.GONE);root.addView(art,FULL,FULL);
        track=label(getIntent().getStringExtra("title"),19,WHITE);
        track.setGravity(Gravity.CENTER);track.setSingleLine();track.setEllipsize(android.text.TextUtils.TruncateAt.END);
        track.setVisibility(View.GONE);
        FrameLayout.LayoutParams caption=new FrameLayout.LayoutParams(FULL,dp(88),Gravity.BOTTOM);
        caption.setMargins(dp(20),0,dp(20),dp(102));root.addView(track,caption);
        frames=new Frames(this,root);
        lyric=label("",18,0xffffffff);lyric.setGravity(Gravity.CENTER);lyric.setBackgroundColor(0x99000000);
        lyric.setVisibility(View.GONE);
        if(!hidden&&!kids()){
            lyric.setOnClickListener(v->panel.bridge.menu(this));
            lyric.setPadding(dp(8),dp(5),dp(8),dp(5));
        }
        FrameLayout.LayoutParams lines=new FrameLayout.LayoutParams(AUTO,AUTO,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        lines.bottomMargin=dp(148);root.addView(lyric,lines);
        secondLyric=label("",18,0xffffe4ab);secondLyric.setGravity(Gravity.CENTER);secondLyric.setBackgroundColor(0x99000000);
        secondLyric.setVisibility(View.GONE);
        root.addView(secondLyric,new FrameLayout.LayoutParams(AUTO,AUTO,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(!panel.second.lines.isEmpty()&&b-t!=ob-ot)panel.arrange();
        });
        unlock=button("Удерживайте • снять блокировку",false,v->{});unlock.setVisibility(View.GONE);
        unlock.setOnLongClickListener(v->{panel.locked=false;v.setVisibility(View.GONE);controls(true);return true;});
        root.addView(unlock,new FrameLayout.LayoutParams(AUTO,AUTO,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        status=label("Открываем…",16,WHITE);status.setGravity(Gravity.CENTER);
        root.addView(status,FULL,FULL);
        feedback=label("",22,WHITE);feedback.setGravity(Gravity.CENTER);
        feedback.setBackgroundColor(0x55000000);feedback.setVisibility(View.GONE);
        root.addView(feedback,FULL,FULL);
        root.setOnTouchListener(new Gestures(this));
        rec=label("●  REC",13,0xffff7777);rec.setGravity(Gravity.CENTER);
        rec.setBackground(bg(0xcc260e19));rec.setVisibility(View.GONE);
        FrameLayout.LayoutParams mark=new FrameLayout.LayoutParams(dp(76),dp(30),Gravity.TOP|Gravity.END);
        mark.setMargins(0,dp(66),dp(10),0);root.addView(rec,mark);
        top=box(true);bottom=box(false);
        for(LinearLayout b:new LinearLayout[]{top,bottom}){
            b.setBackground(new android.graphics.drawable.GradientDrawable(
                b==top?android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM:android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xf5090e1c,0x99090e1c,0x33090e1c})); b.setPadding(dp(8),dp(5),dp(8),dp(5));
        }
        top.addView(button("‹ Назад",false,v->finish()));gap(top,10);
        title=label(getIntent().getStringExtra("title"),16,WHITE);
        title.setSingleLine();title.setEllipsize(android.text.TextUtils.TruncateAt.END);flex(top,title);
        if(!hidden&&!kids()){
            TextView output=button("",false,v->cast.show());
            output.setCompoundDrawablesWithIntrinsicBounds(R.drawable.cast_screen,0,0,0);
            output.setContentDescription("На другой экран • Miracast и Google Cast");top.addView(output);gap(top,6);
        }
        top.addView(menuAnchor=button("Меню",false,v->menu()));
        root.addView(top,new FrameLayout.LayoutParams(FULL,AUTO,Gravity.TOP));
        seek=new SeekBar(this); seek.setMax(10000);focus(seek);
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(MINT));
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(MINT));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean user){
                if(user&&dragging&&player!=null)frames.show(player.getLength()*p/10000);
                if(user&&!dragging&&player!=null&&player.isSeekable())player.setTime(player.getLength()*p/10000);
            }
            public void onStartTrackingTouch(SeekBar s){dragging=true;handler.removeCallbacks(hide);}
            public void onStopTrackingTouch(SeekBar s){
                dragging=false;frames.hide();
                if(player.isSeekable())player.setTime(player.getLength()*s.getProgress()/10000);
                controls(true);
            }
        });
        bottom.addView(seek,FULL,dp(36));
        LinearLayout buttons=box(true);
        time=label("",13,WHITE);flex(buttons,time);
        buttons.addView(button("−10",false,v->jump(-10000)));gap(buttons,6);
        toggle=button("▶",true,v->{
            if(ended){recreate();return;}
            if(player.isPlaying())player.pause();else playSelected();
            controls(true);
        });
        buttons.addView(toggle,dp(56),dp(48));gap(buttons,6);
        buttons.addView(button("+10",false,v->jump(10000)));
        if(flag("left"))buttons.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bottom.addView(buttons,FULL,AUTO);
        root.addView(bottom,new FrameLayout.LayoutParams(FULL,AUTO,Gravity.BOTTOM));
        setContentView(root);
        if("content".equals(uri.getScheme()))readCover();
        key=hidden?"private":"position:"+uri;
        try{
            ArrayList<String> options=new ArrayList<>(Arrays.asList("--network-caching=1500","--no-video-title-show"));
            if(flag("slow")){options.set(0,"--network-caching=5000");options.add("--preferred-resolution=720");}audio=new Audio(this,options);
            float[] fx=Controls.effects(this);
            boolean adjust=fx[0]!=1||fx[1]!=1||fx[2]!=1;
            if(adjust)Collections.addAll(options,"--video-filter=adjust","--brightness="+fx[0],"--contrast="+fx[1],"--saturation="+fx[2]);
            engine=new LibVLC(this,options);
            player=new MediaPlayer(engine);
            player.attachViews(video,null,true,false);
            Media media;
            if("content".equals(uri.getScheme())){
                file=getContentResolver().openFileDescriptor(uri,"r");
                media=new Media(engine,file.getFileDescriptor());
            }else media=new Media(engine,uri);
            int mode=Codecs.mode(this);
            media.setHWDecoderEnabled(mode!=2,mode==1);
            long resume=hidden||live?0:prefs().getLong(key,0);
            if(!hidden&&!live){String imported="import:"+Broadcast.hash(key);if(prefs().contains(imported)){resume=prefs().getLong(imported,0);prefs().edit().remove(imported).putLong(key,resume).apply();}}
            resume=getIntent().getLongExtra("offset",resume);if(resume>0)media.addOption(":start-time="+resume/1000);
            player.setMedia(media);media.release();extra.route=extra.output();audio.load();
            player.setEventListener(e->{
                if(player==null||isFinishing())return;
                switch(e.type){
                    case MediaPlayer.Event.RecordChanged:
                        recording=e.getRecording();requested=recording;
                        rec.setVisibility(recording?View.VISIBLE:View.GONE);
                        if(!recording&&e.getRecordPath()!=null)hint("Запись завершена • Меню → Мои записи");
                        break;
                    case MediaPlayer.Event.Buffering:
                        if(e.getBuffering()<100&&!extra.buffering&&extra.played)extra.stalls++;
                        extra.buffering=e.getBuffering()<100;break;
                    case MediaPlayer.Event.Playing:
                        if(routePaused){player.pause();controls(true);break;}
                        Scenes.play(this,0);if(!extra.played){stationResult(true);handler.postDelayed(()->SeriesLanguage.restore(this),600);}extra.played=true;extra.syncRoute(true);
                        if(live)prefs().edit().putString("health:"+uri,"В эфире").apply();
                        cast.playing(); if(background)player.pause(); controls(true); break;
                    case MediaPlayer.Event.Paused:Scenes.play(this,1); controls(true); break;
                    case MediaPlayer.Event.EndReached:Scenes.play(this,2);
                        if(extra.played&&!openFailed&&!live&&player.getLength()>0)prefs().edit().remove(key).apply();
                        if(live){stationResult(false);if(skipStation())return;}
                        ended=true;toggle.setText("▶");
                        if(!routePaused&&!background&&!live&&flag("autoplay"))panel.next(1,false);
                        status.setText("Просмотр завершён"); controls(true);break;
                    case MediaPlayer.Event.EncounteredError:openFailed=true;stationResult(false);if(skipStation())return;Scenes.play(this,2);
                        if(live&&!kids()&&!hidden&&!requested&&!getIntent().getBooleanExtra("backup",false)){
                            String alt=prefs().getString("alt:"+uri,"");
                            if(Playlist.valid(alt)){getIntent().putExtra("url",alt).putExtra("backup",true);hint("Перехожу на резерв");restart();return;}
                        }
                        if(!live&&!requested&&!background&&frames.local()&&!cast.connected()&&Codecs.mode(this)==0){
                            getIntent().putExtra("software",true);
                            hint("Повтор с программным декодером");
                            restart();return;
                        }
                        if(live)prefs().edit().putString("health:"+uri,"Ошибка").apply();
                        ended=true; status.setText("Ошибка воспроизведения\nНажмите ▶ для повтора");controls(true);break;
                }
            });
            IntentFilter outputFilter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,outputFilter,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(noisy,outputFilter);
            watchingOutput=true;
            player.play();handler.removeCallbacks(tick);handler.post(tick);
        }catch(Exception|UnsatisfiedLinkError e){hint("Не удалось открыть источник");finish();}
    }
    void readCover(){
        new Thread(()->{
            android.media.MediaMetadataRetriever meta=new android.media.MediaMetadataRetriever();
            try{
                meta.setDataSource(this,uri);
                String name=meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE);
                String artist=meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST);
                byte[] image=meta.getEmbeddedPicture();
                android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
                if(image!=null){
                    opts.inJustDecodeBounds=true;
                    android.graphics.BitmapFactory.decodeByteArray(image,0,image.length,opts);
                    opts.inSampleSize=1;
                    while(Math.max(opts.outHeight,opts.outWidth)/opts.inSampleSize>1024)opts.inSampleSize*=2;
                    opts.inJustDecodeBounds=false;
                }
                android.graphics.Bitmap bitmap=image==null?(!hidden&&!kids()&&name!=null&&artist!=null&&flag("covers")&&!flag("eco")?Covers.find(artist,name):null):android.graphics.BitmapFactory.decodeByteArray(image,0,image.length,opts);
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    art.cover=bitmap;
                    if(bitmap!=null)art.tint=android.graphics.Bitmap.createScaledBitmap(bitmap,1,1,true).getPixel(0,0);
                    art.invalidate();
                    if(name!=null)track.setText(artist==null?name:artist+"   •   "+name);
                });
            }catch(Exception ignored){}finally{try{meta.release();}catch(Exception ignored){}}
        }).start();
    }
    void record(){
        if(kids()||!Playlist.valid(uri.toString()))return;
        if(!requested&&!player.isPlaying()){hint("Сначала включите канал");return;}
        boolean start=!requested;
        if(player.record(start?recordings().getAbsolutePath():null)){
            requested=start;
            hint(start?"Запуск записи…":"Завершение записи…");
        }else hint("Запись недоступна для этого потока");
    }
    void pip(){
        if(music||!player.isPlaying()){hint("Включите видео");return;}
        try{
            if(getPackageManager().hasSystemFeature("android.software.picture_in_picture")
                &&enterPictureInPictureMode(new PictureInPictureParams.Builder().build()))return;
        }catch(RuntimeException ignored){}
        hint("Режим недоступен. Проверьте разрешение «Картинка в картинке»");
    }
    public void onPictureInPictureModeChanged(boolean small,Configuration config){
        super.onPictureInPictureModeChanged(small,config);
        controls(!small);if(player!=null)player.updateVideoSurfaces();
    }
    static final int[] BUTTONS={KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS,KeyEvent.KEYCODE_MEDIA_NEXT,KeyEvent.KEYCODE_MEDIA_REWIND,KeyEvent.KEYCODE_MEDIA_FAST_FORWARD};
    void keys(){
        choose("Профиль кнопок",new String[]{"Музыка","Аудиокнига"},profile->{
            prefs().edit().putInt("headsetMode",profile).apply();
            choose("Активный профиль • кнопка",new String[]{"Пуск / пауза","Гарнитура","Предыдущая","Следующая","Назад","Вперёд"},i->
                choose("Действие",new String[]{"По умолчанию","Пуск / пауза","Назад на 15 с","Вперёд на 30 с","Предыдущая","Следующая"},n->
                    prefs().edit().putInt("headset/"+profile+"/"+BUTTONS[i],n).apply()));
        });
    }
    public boolean dispatchKeyEvent(KeyEvent e){
        if(e.getAction()==KeyEvent.ACTION_DOWN&&player!=null){
            int k=e.getKeyCode();
            if(!background&&!hidden&&!kids()&&hasWindowFocus()&&!live){
                for(int button:BUTTONS)if(k==button){
                    int profile=prefs().getInt("headsetMode",0);
                    switch(prefs().getInt("headset/"+profile+"/"+button,0)){
                        case 1:toggle.performClick();return true;
                        case 2:jump(-15000);return true;
                        case 3:jump(30000);return true;
                        case 4:panel.next(-1,true);return true;
                        case 5:panel.next(1,true);return true;
                    }
                }
            }
            if(k==KeyEvent.KEYCODE_MENU){menu();return true;}
            if(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||k==KeyEvent.KEYCODE_MEDIA_PLAY||k==KeyEvent.KEYCODE_MEDIA_PAUSE){
                if(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||(k==KeyEvent.KEYCODE_MEDIA_PLAY)!=player.isPlaying())toggle.performClick();
                return true;
            }
            if(k==KeyEvent.KEYCODE_MEDIA_REWIND||k==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD){
                jump(k==KeyEvent.KEYCODE_MEDIA_REWIND?-10000:10000);return true;
            }
            if((k>=KeyEvent.KEYCODE_DPAD_UP&&k<=KeyEvent.KEYCODE_DPAD_CENTER)||k==KeyEvent.KEYCODE_ENTER){
                boolean hidden=top.getVisibility()!=View.VISIBLE;
                controls(true);
                if(hidden){toggle.requestFocus();return true;}
            }
        }
        return super.dispatchKeyEvent(e);
    }
    void menu(){
        ArrayList<String> choices=new ArrayList<>(Arrays.asList("Скорость","Аудиодорожка","Субтитры","Масштаб видео","Картинка в картинке"));
        choices.addAll(Arrays.asList("Звук и таймер","Видео и субтитры","Предыдущий","Следующий","Голосовая команда"));
        choices.add("Кодеки и декодирование");
        if(!kids()&&!hidden)choices.addAll(Arrays.asList("На другой экран","Приём пульта • Bluetooth"));
        if(!kids()&&Playlist.valid(uri.toString()))choices.add(requested?"Остановить запись":"Начать запись");
        if(!kids()&&!hidden)choices.addAll(Arrays.asList("Кино • ИИ и озвучка","Инструменты просмотра"));
        if(!kids()&&!hidden)choices.addAll(Arrays.asList("Очередь воспроизведения","Аудиоцентр","Кнопки гарнитуры"));
        String skip="Пропуск пауз в подкасте";
        if(!kids()&&!hidden&&!live&&music)choices.add(skip+(silence.enabled()?" · вкл.":" · выкл."));
        Drop.show(this,menuAnchor,"Воспроизведение",choices.toArray(new String[0]),-1,i->{
            if(choices.get(i).startsWith(skip)){silence.option();return;}
            if(choices.get(i).equals("Кнопки гарнитуры")){keys();return;}
            if(choices.get(i).equals("Аудиоцентр")){openAudioCenter();return;}
            if(choices.get(i).equals("Очередь воспроизведения")){panel.editQueue();return;}
            if(choices.get(i).equals("Инструменты просмотра")){extra.menu();return;}if(choices.get(i).equals("Кино • ИИ и озвучка")){voice.menu();return;}if(i==4){pip();return;}
            if(i==5){panel.audio();return;}
            if(i==6){panel.video();return;}
            if(i==7||i==8){panel.next(i==7?-1:1,true);return;}
            if(i==9){panel.voice();return;}
            if(i==10){Codecs.show(this);return;}
            if(i==11){cast.show();return;}
            if(i==12){if(remote!=null)remote.close();remote=new Remote();remote.receive(this);return;}
            if(i==13){record();return;}
            if(i==0)new ru.tools.FieldDialog(this).setTitle("Скорость воспроизведения").setItems(new String[]{"0.5×","0.75×","1×","1.25×","1.5×","2×"},
              (a,n)->player.setRate(new float[]{.5f,.75f,1,1.25f,1.5f,2}[n])).show();
            else if(i==3)new ru.tools.FieldDialog(this).setTitle("Масштаб видео").setItems(new String[]{"Вписать","Заполнить","Растянуть","16:9","4:3"},
              (a,n)->player.setVideoScale(MediaPlayer.ScaleType.values()[n])).show();
            else{
                MediaPlayer.TrackDescription[] tracks=i==1?player.getAudioTracks():player.getSpuTracks();
                if(tracks==null||tracks.length==0){hint("Дорожки не найдены");return;}
                String[] labels=new String[tracks.length];
                for(int j=0;j<labels.length;j++)labels[j]=tracks[j].id==-1?"Отключить":tracks[j].name;
                new ru.tools.FieldDialog(this).setTitle(i==1?"Звуковая дорожка":"Субтитры").setItems(labels,(a,n)->{
                    if(i==1)player.setAudioTrack(tracks[n].id);else if(player.setSpuTrack(tracks[n].id))panel.cancelTranslations(false);
                    SeriesLanguage.remember(this,tracks[n].id,i==1);
                }).show();
            }
        });
    }
    public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        if(player!=null)player.updateVideoSurfaces();
    }
    public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused){
            Window window=getWindow();
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window,false);
            androidx.core.view.WindowInsetsControllerCompat bars=
                androidx.core.view.WindowCompat.getInsetsController(window,window.getDecorView());
            bars.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
        }
    }
    protected void onStart(){
        super.onStart();ru.drive.DriveService.stopLocal();background=false;handler.removeCallbacks(tick);handler.post(tick);
        if(cast.resumeAfterSettings&&player!=null){cast.resumeAfterSettings=false;player.play();}
    }
    protected void onStop(){
        if(silence!=null)silence.stop();
        if(audio!=null)audio.stopRhythm();
        background=true;extra.cancelPause();handler.removeCallbacks(tick);handler.removeCallbacks(hide);panel.flush();
        if(requested&&player!=null){player.record(null);requested=false;}
        art.active(false);
        if(player!=null&&!ended){
            long pos=player.getTime();
            if(!hidden&&!live&&player.isSeekable()&&saveable(extra.played,openFailed,pos,player.getLength()))
                prefs().edit().putLong(key,pos).apply();
            if(player.isPlaying())player.pause();
        }
        super.onStop();
    }
    protected void onDestroy(){
        if(silence!=null)silence.stop();
        if(watchingOutput){unregisterReceiver(noisy);watchingOutput=false;}
        if(extra.played)Scenes.play(this,2);
        handler.removeCallbacksAndMessages(null);
        if(voice!=null){voice.cancelTranslation();voice.closeTts();}if(audio!=null)audio.release();
        if(remote!=null)remote.close();cast.release();frames.release();
        if(player!=null){
            player.setEventListener(null);player.stop();player.detachViews();player.release();player=null;
        }
        if(engine!=null)engine.release();
        if(file!=null)try{file.close();}catch(Exception ignored){}
        if(isFinishing()&&getIntent().getBooleanExtra("temporaryMedia",false)&&uri!=null&&"file".equals(uri.getScheme())){
            java.io.File tmp=new java.io.File(uri.getPath());
            if(new java.io.File(getCacheDir(),"compat").equals(tmp.getParentFile()))tmp.delete();
        }
        super.onDestroy();
    }
}
