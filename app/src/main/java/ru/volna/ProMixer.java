package ru.volna;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.function.*;
import ru.tools.FieldDialog;
import ru.tools.SystemBars;
import static ru.volna.MixState.*;

/** Foreground, session-local mixer. Android playback, simulated PA outputs and external JBL control are distinct. */
public final class ProMixer extends Screen {
    static final int LOAD=611,IMPORT=612,SAVE=613,WAVE=614,MIC=615,LOAD_BOOK=616;
    static final String JBL="com.harman.jbl.pro.connect";
    static final String[] PAGES={"Микшер","Канал","Эффекты","Выход","Сцены"};
    static final String[] GROUPS={"Без группы","Группа A","Группа B","Группа C","Группа D"};
    final Handler ui=new Handler(Looper.getMainLooper());
    MixState mix=new MixState(),undo;
    MixTransport transport;
    MixScenes scenes;
    LinearLayout root,wrap,body,nav;
    ScrollView scroll;
    SeekBar timeline;
    TextView mode,play,time,route,micStatus,filterStatus,repeat;
    final ArrayList<Meter> meters=new ArrayList<>();
    boolean advanced,full,seeking,active,registered;
    int tab,slot,band,outputBand,loading,accent,rail,hot;
    long lastTap;
    Uri current;
    LinearLayout expandedDesk;

    String exportScene;
    int cacheMb;
    final Runnable tick=new Runnable(){public void run(){
        update();if(active)ui.postDelayed(this,transport.playing?80:420);
    }};
    final BroadcastReceiver noisy=new BroadcastReceiver(){
        public void onReceive(Context context,Intent event){if(transport.playing){transport.stop();update();}}
    };
    final AudioDeviceCallback devices=new AudioDeviceCallback(){
        public void onAudioDevicesRemoved(AudioDeviceInfo[] list){
            if(transport.device==null)return;
            for(AudioDeviceInfo d:list)if(d.getId()==transport.device.getId()){
                if(transport.playing)transport.stop();transport.device=null;update();
                hint("Выбранный выход отключён");break;
            }
        }
    };
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(kids()){finish();return;}
        if(style==11||Color.luminance(BG)>.5){
            BG=0xffedf3f5;CARD=Color.WHITE;WHITE=0xff112d3a;DIM=0xff4c6370;
            accent=0xff006e65;hot=0xffad431d;
        }else{
            CARD=0xff172534;WHITE=0xfff5f9fc;DIM=0xffa6bcce;accent=0xff69ead0;hot=0xffffac78;
        }
        rail=AudioCenter.mix(WHITE,CARD,.13f);MINT=accent;
        advanced=prefs().getBoolean("mix.pro",true);
        cacheMb=Math.min(2048,Math.max(64,prefs().getInt("mix.cache",512)));
        try{mix=MixState.decode(prefs().getString("mix.session",""));}catch(Exception ignored){}
        if(state!=null){
            loading=state.getInt("load");tab=state.getInt("tab");slot=state.getInt("slot");
        }
        current=getIntent().getData();
        transport=new MixTransport(this);scenes=new MixScenes(this);
        publish();
        root=box(false);root.setBackgroundColor(BG);
        SystemBars.colors(getWindow(),BG,BG);
        SystemBars.lightIconsOnDark(getWindow(),Color.luminance(BG)<.5,Color.luminance(BG)<.5);
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        root.setOnApplyWindowInsetsListener((v,in)->{
            Rect b=SystemBars.edges(in);v.setPadding(b.left,b.top,b.right,b.bottom);return in;
        });
        wrap=box(false);root.addView(wrap,FULL,FULL);
        wrap.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int margin=Math.max(dp(12),(r-l-dp(890))/2);
            if(v.getPaddingLeft()!=margin)v.setPadding(margin,dp(4),margin,0);
        });
        wrap.setPadding(dp(12),dp(4),dp(12),0);
        setContentView(root);
        structure();
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        transport.audio.registerAudioDeviceCallback(devices,ui);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        registered=true;
    }
    @Override protected void onStart(){
        super.onStart();if(transport==null)return;
        if(kids()||profile!=getSharedPreferences("account",0).getInt("profile",0)){finish();return;}
        active=true;ui.post(tick);
    }
    @Override protected void onPause(){
        if(transport!=null){
            transport.mic=false;
            if(transport.playing)transport.stop();
            saveSettings();
        }
        super.onPause();
    }
    @Override protected void onStop(){active=false;if(scenes!=null)scenes.cloud.cancel();ui.removeCallbacks(tick);super.onStop();}
    @Override protected void onDestroy(){
        if(registered){unregisterReceiver(noisy);transport.audio.unregisterAudioDeviceCallback(devices);}
        ui.removeCallbacksAndMessages(null);
        if(transport!=null)transport.close();super.onDestroy();
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);if(transport!=null)structure();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putInt("load",loading);
        state.putInt("tab",tab);state.putInt("slot",slot);
    }
    void saveSettings(){prefs().edit().putString("mix.session",mix.encode()).putBoolean("mix.pro",advanced).putInt("mix.cache",cacheMb).apply();}
    void publish(){transport.snapshot=mix.copy();}
    void apply(MixState next){
        undo=mix;mix=next;band=outputBand=0;transport.mic=false;publish();drawPage();saveSettings();
    }
    void confirm(String title,String info,Runnable yes){
        new FieldDialog(this).setTitle(title).setMessage(info).setNegativeButton("Отмена",null)
            .setPositiveButton("Продолжить",(d,i)->yes.run()).show();
    }
    void back(){
        if(full){full=false;structure();return;}
        if(transport.busy){hint("Дождитесь завершения операции");return;}
        if(transport.length()==0){finish();return;}
        confirm("Закрыть микшер?","Временные дорожки будут удалены. Исходные файлы и настройки сохранятся.",this::finish);
    }
    @SuppressWarnings("deprecation") @Override public void onBackPressed(){back();}
    TextView bold(String str,int sp,int color){
        TextView v=label(str,sp,color);v.setTypeface(Typeface.DEFAULT_BOLD);return v;
    }
    TextView key(String name,boolean on,Runnable fn){
        TextView v=button(name,on,x->fn.run());
        v.setPadding(dp(5),0,dp(5),0);v.setTextSize(14);
        if(!on){
            v.setTextColor(WHITE);
            v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x4053bfc4),bg(AudioCenter.mix(accent,CARD,.09f)),null));
        }
        v.setSelected(on);return v;
    }
    void fit(TextView t,int min,int max){
        t.setSingleLine();t.setHorizontallyScrolling(false);
        t.setAutoSizeTextTypeUniformWithConfiguration(min,max,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    }
    void addKey(LinearLayout p,String name,Runnable fn){gap(p,6);p.addView(key(name,false,fn),FULL,AUTO);}
    void pair(LinearLayout p,TextView... items){
        LinearLayout r=box(true);gap(p,6);p.addView(r,FULL,AUTO);
        for(TextView t:items){if(r.getChildCount()>0)gap(r,6);fit(t,10,14);r.addView(t,new LinearLayout.LayoutParams(0,dp(48),1));}
    }
    LinearLayout card(String title){
        LinearLayout l=box(false);l.setBackground(bg(CARD));l.setPadding(dp(14),dp(14),dp(14),dp(14));
        if(title!=null){l.addView(bold(title,17,WHITE));gap(l,5);}
        body.addView(l,FULL,AUTO);gap(body,12);return l;
    }
    TextView note(LinearLayout l,String msg){
        TextView v=label(msg,13,DIM);v.setLineSpacing(dp(2),1);v.setPadding(0,dp(5),0,dp(4));l.addView(v,FULL,AUTO);return v;
    }
    static String clock(long frames){
        long t=frames/RATE;return (t/60)+":"+(t%60<10?"0":"")+t%60;
    }
    void structure(){
        wrap.removeAllViews();expandedDesk=null;

        LinearLayout top=box(true);wrap.addView(top,FULL,AUTO);
        TextView close=key(full?"↙":"‹",false,this::back);
        close.setContentDescription(full?"Свернуть пульт":"Вернуться в Аудиоцентр");close.setTextSize(24);
        top.addView(close,dp(48),dp(48));gap(top,10);
        TextView title=bold("Микшер",23,WHITE);fit(title,15,23);flex(top,title);
        mode=key(advanced?"Профи  ▾":"Базовый  ▾",false,()->Drop.show(this,null,"Управление",
            new String[]{"Базовый","Профессиональный","Во весь экран"},advanced?1:0,i->{
                if(i==2){full=true;tab=0;}else{advanced=i==1;full=false;tab=0;}
                structure();
            }));
        fit(mode,10,14);top.addView(mode,dp(100),dp(48));
        LinearLayout transportBar=box(true);gap(wrap,6);wrap.addView(transportBar,FULL,AUTO);
        play=key("Пуск",true,()->{
            if(transport.busy)return;
            if(transport.length()==0){pick(0,true);return;}
            if(transport.playing)transport.stop();else transport.play();update();
        });
        fit(play,10,14);play.setTag("play");transportBar.addView(play,dp(71),dp(48));
        timeline=new SeekBar(this);timeline.setMax(10000);timeline.setContentDescription("Позиция микса");
        tint(timeline);timeline.setOnSeekBarChangeListener(new Listener(){
            boolean resume;
            public void onStartTrackingTouch(SeekBar b){
                seeking=true;resume=transport.playing;if(resume)transport.stop();
            }
            public void onProgressChanged(SeekBar b,int pos,boolean user){
                if(!user)return;
                boolean restart=transport.playing;if(restart)transport.stop();
                transport.cursor=transport.length()*pos/10000;
                if(restart)transport.play();update();
            }
            public void onStopTrackingTouch(SeekBar b){seeking=false;if(resume)transport.play();}
        });
        transportBar.addView(timeline,new LinearLayout.LayoutParams(0,dp(48),1));
        time=bold("",13,WHITE);fit(time,9,13);time.setGravity(Gravity.CENTER);
        transportBar.addView(time,dp(86),dp(44));
        repeat=key("↻",false,()->{transport.repeat=!transport.repeat;update();});
        repeat.setTextSize(21);repeat.setContentDescription("Повтор микса");transportBar.addView(repeat,dp(44),dp(48));
        route=label("",12,DIM);route.setSingleLine();route.setEllipsize(TextUtils.TruncateAt.END);
        route.setPadding(0,dp(5),0,dp(6));wrap.addView(route,FULL,AUTO);
        nav=box(true);wrap.addView(nav,FULL,AUTO);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);body=box(false);body.setPadding(0,dp(10),0,dp(30));scroll.addView(body,FULL,AUTO);
        wrap.addView(scroll,new LinearLayout.LayoutParams(FULL,0,1));
        if(full){nav.setVisibility(View.GONE);route.setVisibility(View.GONE);}
        if(full){
            top.setVisibility(View.GONE);
            wrap.removeView(top);
            top.removeView(close);
            transportBar.addView(close,0,new LinearLayout.LayoutParams(dp(48),dp(48)));
            close.setText("×");
        }
        drawPage();
    }
    void page(int n){tab=n;full=false;drawPage();}
    void drawPage(){
        if(isFinishing()||isDestroyed())return;
        meters.clear();micStatus=filterStatus=null;
        nav.removeAllViews();body.removeAllViews();scroll.scrollTo(0,0);
        for(int i=0;i<PAGES.length;i++){
            if(!advanced&&(i==1||i==2))continue;
            final int n=i;
            TextView v=key(PAGES[n],i==tab,()->page(n));v.setTag("mix-page"+i);fit(v,9,14);
            if(nav.getChildCount()!=0)gap(nav,3);
            nav.addView(v,new LinearLayout.LayoutParams(0,dp(48),i==2?1.23f:i==0?1.1f:1));
        }
        if(tab==0)console();
        if(tab==1)channel();
        if(tab==2)effects();
        if(tab==3)output();
        if(tab==4)scenes.draw();
        update();
    }
    void update(){
        if(transport==null||play==null)return;
        MixTransport tr=transport;
        play.setText(tr.busy?"Ждите…":tr.playing?"Пауза":tr.length()==0?"+ Аудио":"Пуск");
        play.setEnabled(!tr.busy);timeline.setEnabled(!tr.busy&&tr.length()>0);
        if(!seeking)timeline.setProgress((int)(tr.cursor*10000/Math.max(1,tr.length())));
        time.setText(clock(tr.cursor)+" / "+clock(tr.length()));
        repeat.setSelected(tr.repeat);repeat.setTextColor(tr.repeat?accent:DIM);
        String name=!tr.routed.isEmpty()?tr.routed:tr.device==null?"Авто":tr.device.getProductName().toString();
        route.setText(tr.busy?"Обработка файла…":(tr.playing&&tr.mic?"МИКРОФОН  •  ":"")+name+"   /   "+mix.out().title+"   •   44,1 кГц");
        if(micStatus!=null)micStatus.setText(!tr.mic?"Микрофон выключен":tr.playing?"Датчик речи активен  •  "+db(tr.micLevel):"Датчик включится при пуске");
        if(filterStatus!=null)filterStatus.setText(tr.engine!=null&&tr.engine.suppress.hz>0?"Ослабление на "+tr.engine.suppress.hz+" Гц":"Нет активного фильтра");
        for(Meter m:meters)m.invalidate();
    }
    static String db(float v){return v<.0001f?"−∞ дБ":Math.round(20*Math.log10(v))+" дБ";}
    static String level(int value){return value<=-80?"−∞":(value>0?"+":"")+value;}
    class Meter extends View {
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);final int index;
        Meter(int i){super(ProMixer.this);index=i;meters.add(this);}
        protected void onDraw(Canvas c){
            int cols=index==N?2:1;
            for(int side=0;side<cols;side++){
                MixEngine fx=transport.playing?transport.engine:null;
                float amp=fx==null?0:fx.peaks[index+side];
                float val=(float)(1+20*Math.log10(Math.max(.001,amp))/60);
                float step=getWidth()/24f,h=(float)getHeight()/cols;
                for(int k=0;k<24;k++){
                    pen.setColor(k<24*val?(k>20?hot:accent):rail);
                    c.drawRoundRect(k*step,side*h,(k+1)*step-1,(side+1)*h-2,1,1,pen);
                }
            }
        }
    }
    static class Listener implements SeekBar.OnSeekBarChangeListener {
        public void onStartTrackingTouch(SeekBar b){}
        public void onStopTrackingTouch(SeekBar b){}
        public void onProgressChanged(SeekBar b,int p,boolean user){}
    }
    void tint(SeekBar b){
        b.setProgressTintList(ColorStateList.valueOf(accent));b.setThumbTintList(ColorStateList.valueOf(accent));
        b.setProgressBackgroundTintList(ColorStateList.valueOf(rail));
    }
    void slide(LinearLayout p,String title,int[] a,int at,int min,int max,String unit){
        LinearLayout r=box(true);gap(p,7);p.addView(r,FULL,AUTO);
        flex(r,label(title,14,WHITE));TextView v=bold("",14,accent);r.addView(v);
        IntConsumer show=n->v.setText((unit.equals(" Q")?String.valueOf(n/10f):min==-80?level(n):String.valueOf(n))+unit);
        show.accept(a[at]);SeekBar b=new SeekBar(this);tint(b);b.setContentDescription(title);
        b.setMax(max-min);b.setProgress(a[at]-min);
        b.setOnSeekBarChangeListener(new Listener(){
            public void onProgressChanged(SeekBar b,int value,boolean user){
                if(!user)return;
                a[at]=value+min;show.accept(a[at]);publish();
                for(int j=0;j<p.getChildCount();j++)if(p.getChildAt(j) instanceof ResponseCurve)p.getChildAt(j).invalidate();
            }
        });p.addView(b,FULL,dp(48));
    }
    void toggle(LinearLayout p,String title,int[] a,int k){
        TextView t=key("",false,()->{});t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(11),dp(7),dp(11),dp(7));
        Runnable paint=()->{t.setSelected(a[k]!=0);t.setTextColor(a[k]!=0?accent:DIM);t.setText((a[k]!=0?"●   ":"○   ")+title);};
        t.setOnClickListener(v->{a[k]=1-a[k];paint.run();publish();});
        paint.run();gap(p,5);p.addView(t,FULL,AUTO);
    }
    void console(){
        if(full){expanded();return;}
        LinearLayout master=card(null),r=box(true);master.addView(r,FULL,AUTO);
        TextView label=bold("МАСТЕР",13,accent);r.addView(label);gap(r,12);
        r.addView(new Meter(N),new LinearLayout.LayoutParams(0,dp(18),1));gap(r,10);
        TextView mute=key("Mute",mix.main[SILENT]!=0,()->{mix.main[SILENT]^=1;publish();drawPage();});
        r.addView(mute,dp(63),dp(48));
        slide(master,"Общий уровень",mix.main,MASTER,-80,6," дБ");
        {
            if(current!=null)addKey(master,"Загрузить из плеера в канал 1",()->replace(0,Collections.singletonList(current)));
            pair(master,key("Добавить файлы",false,()->pick(0,true)),key("Экспорт WAV",false,this::wave));
        }
        LinearLayout row=box(true);
        TextView head=bold("Каналы",19,WHITE);flex(row,head);
        row.addView(key(full?"Свернуть":"Развернуть",false,()->{full=!full;structure();}),dp(112),dp(48));
        body.addView(row,FULL,AUTO);gap(body,8);
        HorizontalScrollView bank=new HorizontalScrollView(this);bank.setHorizontalScrollBarEnabled(true);
        LinearLayout desk=box(true);bank.addView(desk,AUTO,AUTO);body.addView(bank,FULL,AUTO);
        for(int i=0;i<N;i++){
            int j=i;int[] a=mix.ch[j];
            LinearLayout col=box(false);col.setBackground(bg(CARD));col.setPadding(dp(7),dp(10),dp(7),dp(9));
            if(i>0)gap(desk,7);desk.addView(col,dp(112),AUTO);
            boolean loaded=transport.files[j]!=null;
            TextView id=bold("0"+(j+1)+(a[GROUP]==0?"":"   /   "+" ABCD".charAt(a[GROUP])),12,loaded?hot:DIM);
            id.setGravity(Gravity.CENTER);col.addView(id,FULL,AUTO);
            TextView name=key(mix.names[j],false,()->{
                slot=j;band=0;
                if(!advanced){pick(j,false);return;}
                if(full){full=false;tab=1;structure();}else page(1);
            });
            fit(name,10,14);name.setEllipsize(TextUtils.TruncateAt.END);gap(col,6);col.addView(name,FULL,dp(48));
            TextView load=key(loaded?clock(transport.lengths[j]):"+ Файл",false,()->pick(j,false));
            load.setContentDescription((loaded?"Заменить файл, ":"Загрузить файл, ")+mix.names[j]);
            load.setTextColor(loaded?accent:DIM);load.setBackgroundColor(Color.TRANSPARENT);col.addView(load,FULL,dp(48));
            col.addView(new Meter(j),FULL,dp(9));gap(col,5);
            TextView value=bold(level(a[LEVEL])+" дБ",15,WHITE);value.setGravity(Gravity.CENTER);col.addView(value,FULL,AUTO);
            col.addView(new Fader(this,a[LEVEL],rail,accent,mix.names[j],n->{
                a[LEVEL]=n;value.setText(level(n)+" дБ");publish();
            }),FULL,dp(156));
            for(int k=MUTE;k<=(advanced?SOLO:MUTE);k++){
                int field=k;
                TextView btn=key(k==MUTE?"Mute":"Solo",false,()->{});
                Runnable paint=()->{
                    btn.setSelected(a[field]==1);btn.setTextColor(a[field]==0?DIM:field==MUTE?hot:accent);
                    btn.setBackground(bg(a[field]==0?rail:AudioCenter.mix(field==MUTE?hot:accent,CARD,.23f)));
                };
                btn.setOnClickListener(v->{a[field]^=1;paint.run();publish();});
                btn.setContentDescription(btn.getText()+" • "+mix.names[j]);paint.run();gap(col,4);col.addView(btn,FULL,dp(48));
            }
        }
        note(body,"Прокрутите каналы вбок. Уровень можно сбросить долгим нажатием. Файлы звучат вместе с начала микса.");
        if(advanced){
            LinearLayout group=card("Группы каналов");
            note(group,"Назначьте входы на вкладке «Канал». Уровень группы меняет все назначенные входы.");
            for(int j=1;j<=4;j++)slide(group,GROUPS[j],mix.group,j,-80,6," дБ");
        }
    }
    void expanded(){
        HorizontalScrollView bank=new HorizontalScrollView(this);bank.setFillViewport(true);
        expandedDesk=box(true);bank.addView(expandedDesk,AUTO,AUTO);body.addView(bank,FULL,AUTO);
        int width=Math.max(dp(94),Math.min(dp(109),dp((getResources().getConfiguration().screenWidthDp-62)/8)));
        for(int j=0;j<=N;j++){
            final int i=j;boolean master=i==N;int[] a=master?mix.main:mix.ch[i];
            int k=master?MASTER:LEVEL;
            String title=master?"Мастер":mix.names[i];
            LinearLayout strip=box(false);strip.setBackground(bg(master?AudioCenter.mix(accent,CARD,.10f):CARD));
            strip.setPadding(dp(4),dp(3),dp(4),dp(5));
            if(i>0)gap(expandedDesk,4);
            expandedDesk.addView(strip,new LinearLayout.LayoutParams(width,dp(285)));
            TextView name=key(title,false,()->{
                if(master){full=false;tab=3;structure();}
                else if(transport.files[i]==null||!advanced)pick(i,false);
                else{slot=i;band=0;full=false;tab=1;structure();}
            });
            name.setTextColor(master?accent:WHITE);fit(name,9,14);
            strip.addView(name,FULL,dp(46));gap(strip,4);
            strip.addView(new Meter(i),FULL,dp(12));
            TextView value=bold(level(a[k])+" дБ",14,master?hot:accent);value.setGravity(Gravity.CENTER);
            strip.addView(value,FULL,dp(23));
            Fader fader=new Fader(this,a[k],rail,master?hot:accent,title,n->{
                a[k]=n;value.setText(level(n)+" дБ");publish();
            });
            strip.addView(fader,new LinearLayout.LayoutParams(FULL,0,1));
            LinearLayout buttons=box(true);strip.addView(buttons,FULL,dp(48));
            int last=master||!advanced?MUTE:SOLO;
            for(int b=MUTE;b<=last;b++){
                int field=b;
                TextView btn=key(last==MUTE?"Mute":field==MUTE?"M":"S",false,()->{});
                Runnable paint=()->{
                    btn.setSelected(a[field]==1);btn.setTextColor(a[field]==0?DIM:field==MUTE?hot:accent);
                    btn.setBackground(bg(a[field]==0?rail:AudioCenter.mix(field==MUTE?hot:accent,CARD,.23f)));
                };
                btn.setOnClickListener(v->{a[field]^=1;paint.run();publish();});
                btn.setContentDescription((field==MUTE?"Mute":"Solo")+" • "+title);
                paint.run();if(field==SOLO)gap(buttons,2);
                buttons.addView(btn,new LinearLayout.LayoutParams(0,FULL,1));
            }
        }
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->sizeBank(b-t));
        sizeBank(scroll.getHeight());
        note(body,"M — выключить канал. S — слушать соло. Нажмите на имя пустого канала для загрузки файла.");
    }
    void sizeBank(int height){
        if(expandedDesk==null||height<=0)return;
        for(int i=0;i<expandedDesk.getChildCount();i+=2){
            View strip=expandedDesk.getChildAt(i);ViewGroup.LayoutParams params=strip.getLayoutParams();
            int size=Math.max(dp(235),Math.min(dp(650),height-dp(14)));
            if(params.height!=size){params.height=size;strip.setLayoutParams(params);}
        }
    }
    void channel(){
        int[] a=mix.ch[slot];LinearLayout box=card(null);
        addKey(box,"0"+(slot+1)+"   /   "+mix.names[slot]+"   ▾",()->Drop.show(this,null,"Канал",mix.names,slot,i->{slot=i;band=0;drawPage();}));
        pair(box,key("Файл",false,()->pick(slot,false)),key("Название",false,()->ask("Название канала",mix.names[slot],s->{
            try{mix.names[slot]=MixState.name(s);publish();drawPage();}catch(IllegalArgumentException e){hint(e.getMessage());}
        })),key("Группа",false,()->Drop.show(this,null,"Группа канала",GROUPS,a[GROUP],i->{a[GROUP]=i;publish();drawPage();})));
        note(box,GROUPS[a[GROUP]]+"   •   "+(transport.files[slot]==null?"Нет дорожки":clock(transport.lengths[slot])));
        if(transport.files[slot]!=null)addKey(box,"Убрать дорожку",()->confirm("Убрать дорожку?","Исходный файл сохранится.",()->{transport.remove(slot);drawPage();}));
        slide(box,"Уровень",a,LEVEL,-80,6," дБ");slide(box,"Панорама  •  Л / П",a,PAN,-100,100," %");
        addKey(box,"Пресеты обработки   ▾",this::tonePreset);
        curve(mix.eq[slot],false);
        box=card("Динамика");
        slide(box,"Порог гейта",a,GATE,-80,-15," дБ");
        slide(box,"Порог компрессора",a,COMP,-48,0," дБ");
        slide(box,"Сжатие",a,RATIO,1,12," : 1");
        slide(box,"Атака",a,ATTACK,1,100," мс");slide(box,"Восстановление",a,REL,30,1500," мс");
        note(box,"Гейт выключен при −∞, компрессор при пороге 0 дБ.");
        box=card("Посылы на эффекты");
        toggle(box,"До фейдера канала",a,PRE);
        slide(box,"Реверберация",a,REVERB,0,100," %");slide(box,"Эхо",a,ECHO,0,100," %");
        slide(box,"Хорус",a,CHORUS,0,100," %");
        box=card("Управление приглушением");toggle(box,"Датчик речи",a,SENSOR);
        slide(box,"Чувствительность",a,SENS,-24,24," дБ");
        note(box,"Включите приглушение на вкладке «Эффекты». Каналы-датчики сохраняют собственную громкость.");
        addKey(box,"Сбросить обработку канала",()->{
            MixState n=mix.copy();n.ch[slot]=CH.clone();n.eq[slot]=bands(4);apply(n);
        });
    }
    void resizeEq(int count){
        if(mix.out().eq.length==count*3)return;
        confirm("Изменить число полос?","Эквалайзер текущего выхода вернётся к ровной кривой.",()->{
            MixState next=mix.copy();next.out().eq=bands(count);apply(next);
        });
    }
    void curve(int[] v,boolean out){
        LinearLayout l=card("Параметрический EQ  •  "+(v.length/3));
        l.addView(new ResponseCurve(this,v),FULL,dp(116));
        if(out)pair(l,key("6 полос",v.length==18,()->resizeEq(6)),
            key("8 полос",v.length==24,()->resizeEq(8)),key("12 полос",v.length==36,()->resizeEq(12)));
        int ix=out?outputBand:band;if(ix>=v.length/3)ix=0;
        int index=ix*3;
        String[] names=new String[v.length/3];
        for(int i=0;i<names.length;i++)names[i]="Полоса "+(i+1)+"   ·   "+v[i*3]+" Гц";
        int initial=ix;
        addKey(l,"Выбрать полосу   •   "+(initial+1)+" из "+names.length+"   ▾",()->Drop.show(this,null,"Полосы EQ",names,initial,i->{
            if(out)outputBand=i;else band=i;refreshHere();
        }));
        slide(l,"Частота",v,index,20,20000," Гц");slide(l,"Усиление",v,index+1,-15,15," дБ");
        slide(l,"Добротность",v,index+2,2,120," Q");
        pair(l,key("Точно, Гц",false,()->ask("Частота • 20–20000 Гц","Частота",s->{
            try{int hz=Integer.parseInt(s);if(hz<20||hz>20000)throw new NumberFormatException();
                v[index]=hz;publish();refreshHere();}catch(NumberFormatException e){hint("Нужно целое число от 20 до 20000");}
        })),key("Пресеты",false,()->choose("Эквалайзер",new String[]{"Ровный","Вокал","Тепло","Глубокий бас","Разборчивость","Мягкий верх"},j->{
            int[] reset=bands(v.length/3);
            for(int k=0;k<reset.length;k+=3){
                int f=reset[k];reset[k+1]=j==1?(f<100?-5:f>=800&&f<6000?3:0):
                    j==2?(f<300?3:-1):j==3?(f<150?5:0):j==4?(f>1000&&f<8000?4:-2):j==5&&f>4000?-5:0;
            }
            System.arraycopy(reset,0,v,0,v.length);publish();refreshHere();
        })));
    }
    void refreshHere(){int pos=scroll.getScrollY();drawPage();scroll.post(()->scroll.scrollTo(0,pos));}
    void tonePreset(){
        choose("Пресет обработки • "+mix.names[slot],new String[]{
            "Без обработки","Ведущий","Вокал","Подкаст","Конференция","Акустика","Большой зал","Фоновая музыка"
        },i->{
            MixState state=mix.copy();
            // Preserve levels, group and routing, replace processing only.
            int[] c=state.ch[slot];
            for(int j=REVERB;j<PRE;j++)c[j]=CH[j];
            state.eq[slot]=bands(4);
            int[][] gains={{0,0,0,0},{-6,-2,3,0},{-4,0,3,2},{-7,-2,4,-1},
                    {-8,-3,4,-2},{1,-2,1,2},{-3,0,1,1},{2,1,-2,-2}};
            for(int j=0;j<4;j++)state.eq[slot][3*j+1]=gains[i][j];
            if(i>0){
                c[COMP]=i<=4?-20:-12;c[RATIO]=i<=4?3:2;c[GATE]=i<=4?-52:-80;
                c[REVERB]=i==2?18:i==5?13:i==6?32:0;
                c[ECHO]=i==6?15:0;c[CHORUS]=i==2?7:i==5?10:0;
            }
            apply(state);
        });
    }
    void effects(){
        int[] a=mix.main;
        LinearLayout l=card("Приглушение музыки");
        toggle(l,"Автоматическое приглушение",a,DUCK);
        note(l,"Сигнал любого назначенного канала или микрофона уменьшает уровень остальных дорожек.");
        addKey(l,"Каналы-датчики   ▾",()->{
            String[] labels=new String[N];
            for(int i=0;i<N;i++)labels[i]=(mix.ch[i][SENSOR]!=0?"●   ":"○   ")+mix.names[i];
            choose("Переключить датчик",labels,i->{mix.ch[i][SENSOR]^=1;publish();refreshHere();});
        });
        StringJoiner sensors=new StringJoiner(", ");
        for(int i=0;i<N;i++)if(mix.ch[i][SENSOR]!=0)sensors.add(mix.names[i]);
        note(l,sensors.length()==0?"Нет каналов-датчиков":sensors.toString());
        slide(l,"Порог",a,THRESH,-60,-4," дБ");slide(l,"Ослабление",a,RANGE,0,48," дБ");
        slide(l,"Возврат уровня",a,RECOVER,40,3500," мс");
        addKey(l,"Микрофон как датчик   •   вкл / выкл",this::microphone);
        micStatus=note(l,"");
        note(l,"Только измерение уровня во время воспроизведения. Голос не записывается в файл и не выводится на динамики.");
        l=card("Эхо и пространство");
        note(l,"Настройте посыл на вкладке «Канал». Темп задаётся двумя или несколькими касаниями.");
        slide(l,"Задержка эха",a,TIME,40,1500," мс");
        addKey(l,"Tap Tempo   •   "+60000/a[TIME]+" уд/мин",()->{
            long now=SystemClock.elapsedRealtime(),ms=now-lastTap;lastTap=now;
            if(ms>=100&&ms<=1500){a[TIME]=(int)ms;publish();refreshHere();}else hint("Коснитесь ещё раз в ритм");
        });
        slide(l,"Повторы эха",a,FEEDBACK,0,85," %");slide(l,"Размер комнаты",a,ROOM,0,92," %");
        slide(l,"Глубина хоруса",a,MOD,1,30,"");slide(l,"Возврат FX",a,FX,-80,6," дБ");
        toggle(l,"Отключить эффекты",a,FXMUTE);
        l=card("Защита выхода");slide(l,"Потолок лимитера",a,LIMIT,-24,0," дБ");
        toggle(l,"Автофильтр свиста",a,NOTCH);filterStatus=note(l,"");
        note(l,"Экспериментальный фильтр ослабляет одну устойчивую частоту в миксе. Может задеть протяжную ноту. Не управляет аппаратным dbx AFS.");
    }
    void output(){
        LinearLayout l=card("Выход Android");
        addKey(l,"Пульт колонок JBL   ›",()->startActivity(new Intent(this,SpeakerDesk.class)));
        note(l,"Прослушивание одного выхода за раз. Маршрут выбирает Android с учётом предпочтения.");
        addKey(l,(transport.device==null?"Автоматически":transport.device.getProductName().toString())+"   ▾",()->{
            AudioDeviceInfo[] list=transport.audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
            String[] names=new String[list.length+1];names[0]="Автоматически";int checked=0;
            for(int i=0;i<list.length;i++){
                names[i+1]=list[i].getProductName()+"  ·  "+list[i].getId();
                if(transport.device!=null&&transport.device.getId()==list[i].getId())checked=i+1;
            }
            Drop.show(this,null,"Предпочитаемый выход",names,checked,i->{
                if(transport.playing)transport.stop();
                transport.device=i==0?null:list[i-1];drawPage();
            });
        });
        addKey(l,"Открыть JBL Pro Connect",()->{
            Intent open=getPackageManager().getLaunchIntentForPackage(JBL);
            if(open==null)open=new Intent(Intent.ACTION_VIEW,Uri.parse("https://jblpro.com/en-US/products/jbl-pro-connect-app"));
            try{startActivity(open);}catch(ActivityNotFoundException e){hint("Приложение JBL и браузер недоступны");}
        });
        note(l,"Для фирменного сопряжения и установки прошивки откройте JBL. Если оно не установлено, откроется сайт JBL.");
        Zone z=mix.out();int[] v=z.set;
        l=card("Виртуальные выходы   •   "+mix.zones.size()+" / 10");
        note(l,"Настройки действуют на микс в телефоне. Профиль задаёт число полос и стартовый фильтр НЧ. Звучание конкретной акустики не моделируется.");
        String[] zones=new String[mix.zones.size()];
        for(int i=0;i<zones.length;i++)zones[i]=(i+1)+"   /   "+mix.zones.get(i).title;
        addKey(l,zones[mix.selected]+"   ▾",()->Drop.show(this,null,"Активный выход",zones,mix.selected,i->{
            mix.selected=i;outputBand=0;publish();drawPage();
        }));
        pair(l,key("+ Выход",false,()->{
            if(mix.zones.size()>=MAX_ZONES){hint("В сцене уже 10 выходов");return;}
            choose("Добавить виртуальный выход",MODELS,i->{
                mix.zones.add(new Zone(i));mix.selected=mix.zones.size()-1;outputBand=0;publish();drawPage();
            });
        }),key("Название",false,()->ask("Название выхода",z.title,s->{
            try{z.title=MixState.name(s);publish();drawPage();}catch(IllegalArgumentException e){hint(e.getMessage());}
        })),key("Убрать",false,()->{
            if(mix.zones.size()==1){hint("Оставьте хотя бы один выход");return;}
            confirm("Удалить выход?",z.title,()->{MixState n=mix.copy();n.zones.remove(n.selected);n.selected=0;apply(n);});
        }));
        addKey(l,"Профиль   •   "+MODELS[v[MODEL]]+"   ▾",()->Drop.show(this,null,"Модель для демонстрации",MODELS,v[MODEL],i->{
            if(i==v[MODEL])return;
            confirm("Сменить профиль?","Изменятся имя, эквалайзер и фильтр НЧ текущего выхода.",()->{
                MixState n=mix.copy();n.out().model(i);apply(n);
            });
        }));
        int model=v[MODEL];
        note(l,(z.eq.length/3)+" полос EQ   •   "+(INPUTS[model]==0?"Сабвуфер":INPUTS[model]+" регуляторов в профиле")+
            (model==0?"":model<=3?"   •   Реверберация, хорус и эхо":model<7?"   •   Приглушение":model<12?"   •   Лимитер":"   •   Полярность и задержка"));
        slide(l,"Громкость выхода",v,VOL,-80,6," дБ");toggle(l,"Выключить выход",v,OFF);
        addKey(l,GROUPS[v[LINK]]+"   ▾",()->Drop.show(this,null,"Группа выходов",GROUPS,v[LINK],i->{v[LINK]=i;publish();refreshHere();}));
        if(v[LINK]>0){
            slide(l,"Уровень группы выходов",mix.zoneGroup,v[LINK],-80,6," дБ");
            addKey(l,"Передать EQ всей группе",()->confirm("Применить EQ к группе?",
                "Кривые эквалайзера других выходов группы будут заменены.",()->{
                MixState n=mix.copy();for(Zone dest:n.zones)if(dest.set[LINK]==v[LINK])dest.eq=z.eq.clone();apply(n);
            }));
        }
        if(advanced){
            curve(z.eq,true);
            l=card("Обработка выхода");
            String[] sides={"Стерео","Левый на оба канала","Правый на оба канала"};
            addKey(l,sides[v[STEREO]]+"   ▾",()->Drop.show(this,null,"Каналы",sides,v[STEREO],i->{v[STEREO]=i;publish();refreshHere();}));
            slide(l,"Задержка выхода",v,DELAY,0,500," мс");
            slide(l,"Фильтр НЧ  •  0 выкл.",v,LP,0,250," Гц");
            note(l,"Ниже 20 Гц используется частота 20 Гц.");
            toggle(l,"Инверсия полярности",v,INVERT);
            toggle(l,"MIX OUT до мастер-фейдера",mix.main,BEFORE);
            note(l,"Влияет только на экспорт WAV. Лимитер, Mute и уровень виртуального выхода сохраняются.");
        }
        addKey(l,"Экспортировать микс WAV",this::wave);
    }
    void microphone(){
        if(transport.mic){transport.mic=false;update();return;}
        confirm("Включить датчик речи?","Во время воспроизведения микрофон будет измерять громкость рядом с телефоном. При уходе с экрана датчик отключится.",()->{
            if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=0)requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
            else enableMic();
        });
    }
    void enableMic(){transport.mic=true;mix.main[DUCK]=1;publish();refreshHere();}
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        if(code==MIC&&transport!=null&&active){
            if(results.length>0&&results[0]==0)enableMic();else hint("Микрофон выключен. Можно выбрать канал-датчик.");
        }
    }
    void document(int code,Intent intent){
        if(transport.busy){hint("Дождитесь обработки файла");return;}
        try{startActivityForResult(intent.addCategory(Intent.CATEGORY_OPENABLE),code);}
        catch(ActivityNotFoundException e){hint("Системный выбор файла недоступен");}
    }
    void pick(int at,boolean multiple){
        if(multiple)for(int i=0;i<N;i++)if(transport.files[i]==null){at=i;break;}
        loading=at;
        document(LOAD,new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,multiple));
    }
    void replace(int at,List<Uri> list){
        if(list.size()>N-at){hint("Выберите до "+(N-at)+" файлов, начиная с канала "+(at+1));return;}
        Runnable act=()->transport.load(list,at,(long)cacheMb<<20);
        for(int j=at;j<at+list.size();j++)if(transport.files[j]!=null){
            confirm("Заменить занятые дорожки?","Каналы "+(at+1)+"–"+(at+list.size())+". Исходные файлы сохранятся.",act);return;
        }
        act.run();
    }
    void wave(){
        if(transport.length()==0){hint("Сначала добавьте дорожку");return;}
        confirm("Сохранить стереомикс?",mix.out().title+"   •   44,1 кГц, 16 бит. "+(mix.main[BEFORE]!=0?"До":"После")+
            " мастер-фейдера. Учитываются датчики на дорожках, без микрофона.",()->
            document(WAVE,new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("audio/wav").putExtra(Intent.EXTRA_TITLE,"Atlas-Mix.wav")));
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(transport==null||kids()||result!=RESULT_OK||data==null)return;
        if((code==SAVE&&exportScene==null)||(code==WAVE&&transport.length()==0)){
            hint("Сеанс прерван. Выберите файлы и повторите экспорт.");return;
        }
        if(profile!=getSharedPreferences("account",0).getInt("profile",0))return;
        Uri uri=data.getData();
        if(code==LOAD){
            ArrayList<Uri> uris=new ArrayList<>();
            if(data.getClipData()!=null){
                ClipData clip=data.getClipData();
                if(clip.getItemCount()>N){hint("До семи дорожек");return;}
                for(int i=0;i<clip.getItemCount();i++){
                    Uri u=clip.getItemAt(i).getUri();if(u!=null)uris.add(u);
                }
            }else if(uri!=null)uris.add(uri);
            replace(loading,uris);return;
        }
        if(uri==null||!"content".equals(uri.getScheme()))return;
        if(code==WAVE)transport.export(uri);
        if(code==IMPORT||code==SAVE||code==LOAD_BOOK)scenes.document(code,uri);
    }
}
