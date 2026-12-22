package ru.drive;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.browse.MediaBrowser;
import android.media.browse.MediaBrowser.MediaItem;
import android.media.session.*;
import android.media.session.MediaController;
import android.media.MediaMetadata;
import android.net.Uri;
import android.os.*;
import android.speech.RecognizerIntent;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static ru.drive.Library.*;

public final class DriveActivity extends ru.tools.BackActivity {
    static final int FULL=-1,AUTO=-2;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Handler ui=new Handler(Looper.getMainLooper());
    MediaBrowser browser;
    MediaController controller;
    String owner,folder=DriveService.ROOT,section="Коллекция";
    final ArrayList<MediaItem> rows=new ArrayList<>();
    TextView title,line,about,start,breadcrumb,time,voice;
    LinearLayout shell,group;
    ListView list;
    SeekBar slider;
    int bg,card,ink,accent,sub;
    boolean started,dragging;
    long length;
    public static boolean available(Context context){return allowed(context);}
    public static void launch(Activity a){
        a.startActivity(new Intent(a,DriveActivity.class));
    }
    public static void addFile(Activity a,File f){
        String name=f.getName();
        if(!f.isFile()||!name.toLowerCase(Locale.ROOT).matches(".*\\.(mp3|aac|flac|wav|ogg|opus|m4a|m4b|oga|amr|wma|mid)")){
            Toast.makeText(a,"Выберите аудиофайл",Toast.LENGTH_LONG).show();return;
        }
        String[] categories={MUSIC,BOOK,POD};
        new ru.tools.FieldDialog(a).setTitle("В автомобильную коллекцию").setItems(categories,(d,n)->{
            try{add(settings(a),Collections.singletonList(entry(name,categories[n],f.getAbsolutePath())));launch(a);}
            catch(Exception e){Toast.makeText(a,"Проверьте коллекцию",Toast.LENGTH_LONG).show();}
        }).show();
    }
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    LinearLayout row(boolean vertical){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);
        r.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);return r;
    }
    GradientDrawable box(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    TextView label(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setGravity(Gravity.CENTER_VERTICAL);
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);return t;
    }
    void grow(LinearLayout parent,View v,int height){parent.addView(v,new LinearLayout.LayoutParams(0,dp(height),1));}
    TextView button(String s,int size,boolean primary,Runnable task){
        int normal=primary?accent:card;
        TextView b=label(s,size,primary?bg:ink);
        b.setGravity(Gravity.CENTER);b.setTypeface(Typeface.DEFAULT_BOLD);b.setFocusable(true);
        b.setBackground(box(normal,18));b.setOnClickListener(v->task.run());
        b.setOnFocusChangeListener((v,on)->{
            GradientDrawable style=box(normal,18);if(on)style.setStroke(dp(3),primary?ink:accent);v.setBackground(style);
        });return b;
    }
    void space(LinearLayout r,int w){r.addView(new View(this),dp(w),dp(w));}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);owner=profile(this);
        if(!allowed(this)){finish();return;}
        boolean dark=ru.atlas.one.SectionAppearance.mode(this)!=1;
        ru.atlas.one.OnePalette palette=new ru.atlas.one.OnePalette(this);
        bg=palette.window;card=palette.card;
        ink=palette.ink;accent=palette.accent;sub=palette.muted;
        ru.tools.SystemBars.colors(getWindow(),bg,bg);
        if(!dark)ru.tools.SystemBars.lightIconsOnDark(getWindow(),false,false);
        shell=row(true);shell.setBackgroundColor(bg);int pad=dp(15);shell.setPadding(pad,dp(10),pad,dp(10));
        LinearLayout top=row(false);TextView back=button("‹",29,false,this::onBackPressed);back.setContentDescription("Назад");
        top.addView(back,dp(50),dp(50));space(top,10);
        TextView brand=label("В дороге",23,ink);brand.setTypeface(Typeface.DEFAULT_BOLD);grow(top,brand,52);
        voice=button("Голос",15,false,this::voice);top.addView(voice,dp(78),dp(50));space(top,8);
        TextView plus=button("+",28,true,this::options);plus.setContentDescription("Добавить или настроить");
        top.addView(plus,dp(50),dp(50));shell.addView(top,FULL,AUTO);space(shell,10);
        breadcrumb=label(section,15,accent);breadcrumb.setTypeface(Typeface.DEFAULT_BOLD);shell.addView(breadcrumb,FULL,dp(26));
        list=new ListView(this);list.setDivider(null);list.setDividerHeight(dp(6));list.setSelector(android.R.drawable.list_selector_background);
        list.setDrawSelectorOnTop(true);list.setAdapter(new BaseAdapter(){
            public int getCount(){return rows.size();}
            public Object getItem(int n){return rows.get(n);}
            public long getItemId(int n){return n;}
            public View getView(int i,View ignored,ViewGroup parent){
                MediaItem item=rows.get(i);
                LinearLayout r=row(false);r.setPadding(dp(14),dp(5),dp(14),dp(5));r.setBackground(box(card,16));r.setMinimumHeight(dp(72));
                LinearLayout l=row(true);
                TextView t=label(String.valueOf(item.getDescription().getTitle()),18,ink);t.setTypeface(Typeface.DEFAULT_BOLD);
                l.addView(t,FULL,dp(29));l.addView(label(String.valueOf(item.getDescription().getSubtitle()),14,sub),FULL,dp(23));
                grow(r,l,60);r.addView(label(item.isBrowsable()?"›":"▶",item.isBrowsable()?32:20,accent),dp(26),dp(55));return r;
            }
        });
        list.setOnItemClickListener((p,v,i,id)->{
            MediaItem item=rows.get(i);
            if(item.isBrowsable())show(item.getMediaId(),item.getDescription().getTitle().toString());
            else if(controller!=null)controller.getTransportControls().playFromMediaId(item.getMediaId(),null);
        });
        FrameLayout frame=new FrameLayout(this);
        about=label("",17,sub);about.setSingleLine(false);about.setGravity(Gravity.CENTER);about.setPadding(dp(14),0,dp(14),0);
        about.setCompoundDrawablesRelative(null,ru.atlas.one.Design.glyph(this,ru.atlas.one.R.drawable.atlas_car,accent,50),null,null);
        about.setCompoundDrawablePadding(dp(14));about.setText("Подключение к медиатеке…");frame.addView(about,new FrameLayout.LayoutParams(FULL,AUTO,Gravity.CENTER));frame.addView(list);list.setEmptyView(about);
        shell.addView(frame,new LinearLayout.LayoutParams(FULL,0,1));
        group=row(true);group.setBackground(ru.atlas.one.Design.banner(this,palette,accent));group.setPadding(dp(12),dp(12),dp(12),dp(12));
        title=label("Выберите запись",19,ink);title.setTypeface(Typeface.DEFAULT_BOLD);
        group.addView(title,FULL,dp(30));line=label("Чтобы добавить аудио, нажмите +",14,sub);group.addView(line,FULL,dp(24));
        LinearLayout seek=row(false);slider=new SeekBar(this);slider.setMax(10000);
        slider.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        slider.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){dragging=true;}
            public void onProgressChanged(SeekBar bar,int progress,boolean user){if(user)time.setText(clock(length*progress/10000));}
            public void onStopTrackingTouch(SeekBar bar){
                dragging=false;if(controller!=null)controller.getTransportControls().seekTo(length*bar.getProgress()/10000);
            }
        });
        grow(seek,slider,36);time=label("",13,sub);time.setGravity(Gravity.CENTER);seek.addView(time,dp(76),dp(36));
        group.addView(seek,FULL,AUTO);seek.setVisibility(View.GONE);
        LinearLayout keys=row(false);
        TextView prev=button("◀◀",20,false,()->{if(controller!=null)controller.getTransportControls().skipToPrevious();});
        prev.setContentDescription("Предыдущая запись");grow(keys,prev,64);space(keys,8);
        start=button("Пуск",18,true,()->{
            if(controller==null)return;
            if(playing())controller.getTransportControls().pause();else controller.getTransportControls().play();
        });grow(keys,start,64);space(keys,8);
        TextView next=button("▶▶",20,false,()->{if(controller!=null)controller.getTransportControls().skipToNext();});
        next.setContentDescription("Следующая запись");grow(keys,next,64);space(keys,8);
        TextView stop=button("■",24,false,()->{if(controller!=null)controller.getTransportControls().stop();});
        stop.setContentDescription("Стоп");keys.addView(stop,dp(56),dp(64));
        group.addView(keys,FULL,AUTO);shell.addView(group,FULL,AUTO);
        if(getResources().getConfiguration().screenHeightDp<400){
            breadcrumb.setVisibility(View.GONE);
            line.setVisibility(View.GONE);
            shell.setPadding(pad,dp(3),pad,dp(3));
        }
        setContentView(shell);
        if(Build.VERSION.SDK_INT>=35)shell.setOnApplyWindowInsetsListener((v,w)->{
            android.graphics.Insets x=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(pad+x.left,dp(10)+x.top,pad+x.right,dp(10)+x.bottom);return w;
        });
        if(state!=null){folder=state.getString("folder",folder);section=state.getString("section",section);}
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("folder",folder);b.putString("section",section);}
    boolean playing(){
        if(controller==null||controller.getPlaybackState()==null)return false;
        int s=controller.getPlaybackState().getState();
        return s==PlaybackState.STATE_PLAYING||s==PlaybackState.STATE_BUFFERING;
    }
    @Override protected void onStart(){
        super.onStart();if(isFinishing())return;
        if(!profile(this).equals(owner)||!allowed(this)){finish();return;}
        started=true;
        browser=new MediaBrowser(this,new ComponentName(this,ru.volna.Car.class),new MediaBrowser.ConnectionCallback(){
            public void onConnected(){
                if(!started||!browser.isConnected())return;
                controller=new MediaController(DriveActivity.this,browser.getSessionToken());
                controller.registerCallback(callback);setMediaController(controller);
                show(folder,section);update.run();if(pendingVoice!=null){String q=pendingVoice;pendingVoice=null;command(q);}
            }
            public void onConnectionFailed(){about.setText("Не удалось открыть медиатеку");}
        },null);browser.connect();
    }
    @Override protected void onStop(){
        started=false;ui.removeCallbacks(update);
        if(controller!=null){controller.unregisterCallback(callback);controller=null;}
        if(browser!=null){browser.disconnect();browser=null;}super.onStop();
    }
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
    final MediaController.Callback callback=new MediaController.Callback(){
        public void onPlaybackStateChanged(PlaybackState s){render();}
        public void onMetadataChanged(MediaMetadata m){render();}
    };
    final Runnable update=new Runnable(){public void run(){if(started){render();ui.postDelayed(this,1000);}}};
    String clock(long ms){
        long seconds=Math.max(ms,0)/1000;
        return String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    }
    void render(){
        if(controller==null)return;
        if(!profile(this).equals(owner)||!allowed(this)){finish();return;}
        MediaMetadata m=controller.getMetadata();PlaybackState s=controller.getPlaybackState();
        if(getResources().getConfiguration().screenHeightDp<400)
            line.setVisibility(s!=null&&s.getErrorMessage()!=null?View.VISIBLE:View.GONE);
        start.setText(playing()?"Пауза":"Пуск");
        length=m==null?0:m.getLong(MediaMetadata.METADATA_KEY_DURATION);
        title.setText(m==null?"Выберите запись":m.getString(MediaMetadata.METADATA_KEY_TITLE));
        line.setText(s!=null&&s.getErrorMessage()!=null?s.getErrorMessage():m==null?"Чтобы настроить коллекцию, нажмите +":m.getString(MediaMetadata.METADATA_KEY_ARTIST));
        boolean seek=length>0&&s!=null&&(s.getActions()&PlaybackState.ACTION_SEEK_TO)!=0;
        ((View)slider.getParent()).setVisibility(seek?View.VISIBLE:View.GONE);
        if(seek&&!dragging){
            long pos=s.getPosition()+(long)(s.getPlaybackSpeed()*(SystemClock.elapsedRealtime()-s.getLastPositionUpdateTime()));
            slider.setProgress((int)Math.min(10000,10000*pos/length));time.setText(clock(pos));
        }
    }
    void show(String id,String caption){
        if(browser==null||!browser.isConnected())return;
        browser.unsubscribe(folder);folder=id;section=caption;breadcrumb.setText(caption);
        browser.subscribe(id,new MediaBrowser.SubscriptionCallback(){
            public void onChildrenLoaded(String parent,List<MediaItem> result){
                if(!started||!parent.equals(folder))return;
                about.setText("Нажмите +, чтобы выбрать аудио или настроить чтение");
                rows.clear();rows.addAll(result);((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
            }
        });
    }
    @Override public void navigateBack(){if(!folder.equals(DriveService.ROOT))show(DriveService.ROOT,"Коллекция");else finish();}
    void options(){
        List<String> names=new ArrayList<>();List<Runnable> tasks=new ArrayList<>();
        names.add("Единая очередь всех категорий"+(settings(this).getBoolean("allTracks",false)?" · вкл":" · выкл"));
        tasks.add(()->settings(this).edit().putBoolean("allTracks",!settings(this).getBoolean("allTracks",false)).apply());
        // Reading and lessons are separately opt-in for each car profile.
        for(String source:new String[]{"reader","fraza"}){
            String type=source.equals("reader")?"Озвучивать открытую книгу":"Озвучивать карточки и переводы";
            names.add(type+(shared(this,source)?" · вкл":" · выкл"));
            tasks.add(()->{
                settings(this).edit().putBoolean("publish."+source,!shared(this,source)).apply();
                show(DriveService.ROOT,"Коллекция");
            });
        }
        {
            names.add("Добавить музыку");tasks.add(()->pick(101));
            names.add("Добавить аудиокнигу");tasks.add(()->pick(102));
            names.add("Добавить выпуск подкаста");tasks.add(()->pick(103));
            names.add("Добавить лекцию");tasks.add(()->pick(105));
        }
        {
            names.add("Интернет-радио · HTTPS");tasks.add(()->network(false));
            names.add("Загрузить выпуски из RSS");tasks.add(()->network(true));
        }
        {
            names.add("Озвучить TXT или Markdown");tasks.add(()->pick(104));
            if(settings(this).contains("text")){
                names.add("Убрать текст из коллекции");tasks.add(()->settings(this).edit().remove("text").apply());
            }
        }
        if(Library.rows(settings(this)).length()>0){names.add("Убрать из коллекции");tasks.add(this::remove);}
        new TripTools(this).options(names,tasks);
        names.add("Управление в автомобиле");tasks.add(()->new ru.tools.FieldDialog(this).setTitle("В дороге")
          .setMessage("Настраивайте коллекцию на стоянке. На экране автомобиля выберите приложение в списке источников звука. Для голосового поиска назовите запись. Кнопка воспроизведения продолжает с последнего места. Доступность команд зависит от магнитолы.")
          .setPositiveButton("Готово",null).show());
        new ru.tools.FieldDialog(this).setTitle("Коллекция для автомобиля").setItems(names.toArray(new String[0]),(d,i)->tasks.get(i).run()).show();
    }
    void remove(){
        SharedPreferences store=settings(this);JSONArray a=Library.rows(store);
        String[] names=new String[a.length()];for(int i=0;i<a.length();i++)names[i]=a.optJSONArray(i).optString(0);
        new ru.tools.FieldDialog(this).setTitle("Убрать из коллекции").setItems(names,(d,n)->{
            a.remove(n);store.edit().putString("shelf",a.toString()).apply();show(DriveService.ROOT,"Коллекция");
        }).show();
    }
    void voice(){
        try{startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT,"Название, пауза, дальше или продолжить"),110);}
        catch(ActivityNotFoundException missing){toast("Голосовой ввод недоступен");}
    }
    String pendingVoice;
    void command(String phrase){
        if(controller==null){pendingVoice=phrase;return;}
        MediaController.TransportControls keys=controller.getTransportControls();
        switch(phrase.toLowerCase(Locale.ROOT).trim()){
            case "стоп":keys.stop();break;
            case "пауза":keys.pause();break;
            case "дальше":case "следующий":keys.skipToNext();break;
            case "назад":case "предыдущий":keys.skipToPrevious();break;
            case "продолжить":case "пуск":keys.play();break;
            case "перемотай вперед":case "перемотай вперёд":case "вперед":case "вперёд":keys.fastForward();break;
            case "перемотай назад":keys.rewind();break;
            default:keys.playFromSearch(phrase,null);
        }
    }
    void pick(int n){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(n==104?"text/*":"audio/*")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,n!=104)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),n);}
        catch(ActivityNotFoundException missing){toast("Системный выбор файлов недоступен");}
    }
    interface Job {String run()throws Exception;}
    void async(Job job){
        if(!allowed(this)||!profile(this).equals(owner))return;
        toast("Загрузка коллекции…");
        worker.execute(()->{
            String status;
            try{status=job.run();}catch(Exception e){status="Не удалось добавить. Проверьте формат и доступ к источнику.";}
            String result=status;ui.post(()->{if(!isDestroyed()){toast(result);show(DriveService.ROOT,"Коллекция");}});
        });
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK||data==null||!allowed(this)||!owner.equals(profile(this)))return;
        if(code==110){
            ArrayList<String> answers=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(answers!=null&&!answers.isEmpty())command(answers.get(0));return;
        }
        if(code<101||code>105)return;
        SharedPreferences store=settings(this);
        ArrayList<Uri> files=new ArrayList<>();ClipData clip=data.getClipData();
        if(clip!=null){for(int j=0;j<Math.min(clip.getItemCount(),MAX);j++)files.add(clip.getItemAt(j).getUri());}
        else if(data.getData()!=null)files.add(data.getData());
        async(()->{
            ArrayList<JSONArray> entries=new ArrayList<>();
            for(Uri uri:files)try{
                if(uri==null||!"content".equals(uri.getScheme()))continue;
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if(code==104){
                    ArrayList<Track> test=new ArrayList<>();document(this,uri.toString(),test);
                    if(test.isEmpty())throw new IOException();
                    store.edit().putString("text",uri.toString()).apply();return "Текст добавлен";
                }
                String type=getContentResolver().getType(uri);
                if(type!=null&&type.startsWith("audio/"))entries.add(entry(title(this,uri),code==101?MUSIC:code==102?BOOK:code==105?"Лекции":POD,uri.toString()));
            }catch(Exception ignored){}
            if(entries.isEmpty())throw new IOException();
            if(code==102)entries.sort((a,b)->chapterOrder(a.optString(0),b.optString(0)));
            add(store,entries);return "Добавлено · "+entries.size();
        });
    }
    void network(boolean rss){
        LinearLayout l=row(true);l.setPadding(dp(24),0,dp(24),0);
        EditText name=new EditText(this),url=new EditText(this);
        if(!rss){name.setHint("Название станции");l.addView(name,FULL,AUTO);}
        ru.tools.Fields.label(url,"Ссылка");url.setHint(rss?"https://…/feed.xml":"Прямая ссылка https://…");url.setSingleLine();l.addView(url,FULL,AUTO);
        new ru.tools.FieldDialog(this).setTitle(rss?"Подкаст · RSS":"Добавить радио").setView(l)
            .setNegativeButton("Отмена",null).setPositiveButton("Добавить",(d,i)->{
                String address=url.getText().toString().trim(),label=name.getText().toString().trim();
                if(!link(address)||!rss&&label.isEmpty()){toast("Проверьте название и HTTPS-адрес");return;}
                SharedPreferences store=settings(this);
                java.util.function.IntConsumer load=limit->async(()->{
                    List<JSONArray> entries=rss?feed(address):Collections.singletonList(entry(label,LIVE,address));
                    if(rss)store.edit().putInt("history/"+entries.get(0).optString(4),limit).apply();
                    add(store,entries);return "Загружено • "+entries.size();
                });
                if(!rss)load.accept(0);
                else new ru.tools.FieldDialog(this).setTitle("Выпусков в ленте • начатые останутся")
                    .setItems(new String[]{"5","10","25","100"},(x,n)->load.accept(new int[]{5,10,25,100}[n])).show();
            }).show();
    }
}
