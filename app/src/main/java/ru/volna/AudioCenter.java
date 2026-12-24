package ru.volna;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.os.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.IntConsumer;
import static android.view.ViewGroup.LayoutParams.*;

/** A full-screen panel inside the current activity, so opening it never backgrounds the player. */
final class AudioCenter extends Dialog {
    static final int MIC=2015,BT=2016,MUSIC=2017;
    final Screen s;
    final Player p;
    final AudioManager manager;
    final int accent,surface,rail;
    final LinearLayout root,body;
    final ScrollView scroll;
    final TextView[] tabs=new TextView[3],presets=new TextView[4],numbers=new TextView[10];
    final EqBand[] bands=new EqBand[10];
    final AudioProbe probe=new AudioProbe();
    final BatteryRead battery=new BatteryRead();
    final Map<Integer,Integer> charges=new HashMap<>();
    final Handler ui=new Handler(Looper.getMainLooper());
    AudioTuning tuning;
    int page;
    boolean listening,refreshAfterRead;
    int readingDevice=-1;
    TextView issue,lightStatus,probeStatus;
    ProgressBar meter;
    Runnable grant;
    int pending;
    AudioCenter(Screen screen){
        super(screen,android.R.style.Theme_Material_NoActionBar);
        s=screen;p=s instanceof Player?(Player)s:null;
        manager=s.getSystemService(AudioManager.class);
        boolean light=Color.luminance(s.BG)>.5;
        accent=light?0xff006a69:Color.luminance(s.MINT)<.25?0xff73e9da:s.MINT;
        surface=light?0xffffffff:s.CARD;
        rail=light?0xffd4dfea:mix(s.WHITE,surface,0.16f);
        root=s.box(false);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{mix(accent,s.BG,.07f),s.BG,s.BG}));
        Window w=getWindow();
        ru.tools.SystemBars.colors(w,s.BG,s.BG);
        if(light)ru.tools.SystemBars.lightIconsOnDark(w,false,false);
        if(Build.VERSION.SDK_INT>=30){
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w,false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets b=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(b.left,b.top,b.right,b.bottom);return insets;
            });
        }
        LinearLayout wrap=s.box(false);
        root.addView(wrap,new LinearLayout.LayoutParams(MATCH_PARENT,MATCH_PARENT));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int x=Math.max(dp(14),(r-l-v.getPaddingLeft()-v.getPaddingRight()-dp(620))/2);
            if(wrap.getPaddingLeft()!=x)wrap.setPadding(x,dp(8),x,0);
        });
        wrap.setPadding(dp(14),dp(8),dp(14),0);
        LinearLayout top=s.box(true);top.setGravity(Gravity.CENTER_VERTICAL);
        View logo=new View(s){
            final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            final int[] heights={10,21,32,16,24};
            @Override protected void onDraw(Canvas c){
                pen.setStrokeWidth(dp(3));pen.setStrokeCap(Paint.Cap.ROUND);pen.setColor(accent);
                for(int i=0;i<heights.length;i++){
                    float half=dp(heights[i])/2f;
                    c.drawLine(dp(3+6*i),getHeight()/2f-half,dp(3+6*i),getHeight()/2f+half,pen);
                }
            }
        };
        top.addView(logo,dp(38),dp(48));
        TextView title=text("Аудиоцентр",24,s.WHITE,true);fit(title,16,24);
        s.flex(top,title);
        TextView exit=action("×",v->dismiss());exit.setTextSize(27);exit.setContentDescription("Закрыть аудиоцентр");
        top.addView(exit,dp(48),dp(48));wrap.addView(top);s.gap(wrap,10);
        LinearLayout nav=s.box(true);nav.setPadding(dp(3),dp(3),dp(3),dp(3));nav.setBackground(round(surface,16));
        String[] labels={"Звук","Устройства","Проверка"};
        for(int i=0;i<3;i++){
            final int index=i;
            TextView t=tabs[i]=action(labels[i],v->select(index));t.setTag("page"+i);
            fit(t,10,14);nav.addView(t,new LinearLayout.LayoutParams(0,dp(48),i==0?.82f:1.09f));
        }
        wrap.addView(nav);s.gap(wrap,6);
        scroll=new ScrollView(s);scroll.setVerticalScrollBarEnabled(false);
        body=s.box(false);body.setPadding(0,dp(6),0,dp(32));scroll.addView(body,MATCH_PARENT,WRAP_CONTENT);
        wrap.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        setContentView(root);
        w.setLayout(MATCH_PARENT,MATCH_PARENT);
        setOnDismissListener(d->{if(s.center==this)s.center=null;});
    }
    static int mix(int a,int b,float f){
        return Color.rgb(Math.round(Color.red(a)*f+Color.red(b)*(1-f)),Math.round(Color.green(a)*f+Color.green(b)*(1-f)),Math.round(Color.blue(a)*f+Color.blue(b)*(1-f)));
    }
    int dp(int n){return s.dp(n);}
    GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    TextView text(String str,int size,int color,boolean bold){
        TextView t=s.label(str,size,color);if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    void fit(TextView t,int min,int max){
        t.setSingleLine();t.setHorizontallyScrolling(false);t.setMaxLines(1);t.setAutoSizeTextTypeUniformWithConfiguration(min,max,1,TypedValue.COMPLEX_UNIT_SP);
    }
    TextView action(String str,View.OnClickListener fn){
        TextView t=s.button(str,false,fn);t.setTextColor(accent);t.setPadding(dp(4),0,dp(4),0);
        t.setBackground(round(mix(accent,surface,.09f),14));return t;
    }
    void mark(TextView t,boolean on){
        t.setSelected(on);t.setTextColor(on?(Color.luminance(accent)>.38?0xff061b20:Color.WHITE):s.DIM);
        t.setBackground(round(on?accent:Color.TRANSPARENT,12));
    }
    LinearLayout card(String title){
        LinearLayout box=s.box(false);box.setBackground(round(surface,20));box.setPadding(dp(15),dp(14),dp(15),dp(14));
        if(title!=null){box.addView(text(title,17,s.WHITE,true));s.gap(box,7);}
        body.addView(box,MATCH_PARENT,WRAP_CONTENT);s.gap(body,12);
        return box;
    }
    TextView note(LinearLayout parent,String message){
        TextView t=text(message,14,s.DIM,false);t.setLineSpacing(dp(2),1f);
        parent.addView(t,MATCH_PARENT,WRAP_CONTENT);return t;
    }
    @Override protected void onStart(){
        super.onStart();select(page);
        try{manager.registerAudioDeviceCallback(devices,ui);listening=true;}catch(RuntimeException ignored){}
    }
    @Override protected void onStop(){
        stopCheck();battery.close();readingDevice=-1;refreshAfterRead=false;grant=null;
        charges.clear();
        if(listening){try{manager.unregisterAudioDeviceCallback(devices);}catch(RuntimeException ignored){}listening=false;}
        ui.removeCallbacksAndMessages(null);
        super.onStop();
    }
    final AudioDeviceCallback devices=new AudioDeviceCallback(){
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] a){changed();}
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] a){
            for(AudioDeviceInfo d:a){
                charges.remove(d.getId());
                if(readingDevice==d.getId()){
                    battery.close();readingDevice=-1;refreshAfterRead=false;
                }
            }
            if(page==2)stopCheck();
            changed();
        }
        void changed(){
            ui.removeCallbacks(update);
            ui.postDelayed(update,250);
        }
        final Runnable update=()->{
            if(!isShowing())return;
            routeChanged();
            if(page==1&&pending==0){
                if(battery.busy())refreshAfterRead=true;
                else select(1);
            }
        };
    };
    void routeChanged(){routeChanged(false);}
    private void routeChanged(boolean showProfile){
        String name=Extras.output(s);
        if(p!=null&&p.audio!=null&&!name.equals(p.extra.route)){
            p.extra.route=name;p.extra.apply();p.audio.load();
        }
        if(showProfile||page==0&&tuning!=null&&!name.equals(tuning.route))select(0);
    }
    void select(int n){
        stopCheck();battery.close();readingDevice=-1;refreshAfterRead=false;grant=null;pending=0;page=n;
        for(int i=0;i<3;i++)mark(tabs[i],i==page);
        body.removeAllViews();scroll.scrollTo(0,0);
        if(page==0)sound();
        else if(page==1)outputs();
        else checks();
    }
    void sound(){
        tuning=new AudioTuning(s.prefs(),Extras.output(s));
        LinearLayout box=card(null);
        TextView mixer=action("Профессиональный микшер   ›",v->{
            if(s.kids()||p!=null&&p.hidden)return;
            Intent open=new Intent(s,ProMixer.class);
            if(p!=null&&p.uri!=null&&"content".equals(p.uri.getScheme())&&!p.live)
                open.setData(p.uri);
            s.startActivity(open);
        });
        mixer.setTag("mixer");mixer.setTextSize(16);
        box.addView(mixer,MATCH_PARENT,WRAP_CONTENT);
        note(box,"7 дорожек  •  Эффекты  •  Сцены  •  Экспорт WAV");
        s.gap(box,14);
        boolean automatic=s.prefs().getString("fixedRoute","").isEmpty();
        String label=tuning.route;
        if(label.startsWith("Bluetooth · ")){
            try{
                AudioDeviceInfo d=Extras.mediaDevice(manager);
                if(d!=null)label=d.getProductName()+" · "+label.substring(label.length()-4);
            }catch(RuntimeException ignored){}
        }
        TextView route=action((automatic?"Авто • ":"")+label+"   ▾",v->profileMenu());route.setTag("output");
        route.setContentDescription("Профиль выхода • "+tuning.route);
        box.addView(action("Сравнить A / B • эквалайзер",v->compareSound()),MATCH_PARENT,WRAP_CONTENT);
        box.addView(route,MATCH_PARENT,WRAP_CONTENT);s.gap(box,6);
        box.addView(action("Привязать профиль к устройству",v->bindOutput()),MATCH_PARENT,WRAP_CONTENT);
        s.gap(box,6);
        if(automatic)note(box,Build.VERSION.SDK_INT>=28?"«Авто» запоминает звук и задержку для каждого распознанного Bluetooth-устройства.":"На Android 8 выберите профиль вручную.");
        note(box,p==null?"Настройки применятся при воспроизведении в «Волне».":"Параметры меняют только звук этого плеера.");
        s.gap(box,10);
        LinearLayout list=s.box(true);
        for(int i=0;i<4;i++){
            int j=i;
            TextView t=presets[i]=action(AudioTuning.NAMES[i],v->preset(j));t.setTag("preset"+i);
            t.setPadding(dp(2),0,dp(2),0);fit(t,9,14);list.addView(t,new LinearLayout.LayoutParams(0,dp(48),i==3?1.35f:i==0?1.15f:.9f));
        }
        box.addView(list);s.gap(box,10);
        LinearLayout header=s.box(true);header.setGravity(Gravity.CENTER_VERTICAL);
        s.flex(header,text("Эквалайзер",17,s.WHITE,true));
        TextView reset=action("Сбросить",v->preset(-1));reset.setTag("flat");
        header.addView(reset,dp(88),dp(48));box.addView(header);
        LinearLayout graph=s.box(true);s.gap(box,6);box.addView(graph);
        for(int i=0;i<10;i++){
            int j=i;
            LinearLayout col=s.box(false);
            TextView db=numbers[i]=text("",12,accent,true);db.setGravity(Gravity.CENTER);fit(db,9,12);
            col.addView(db,MATCH_PARENT,dp(24));
            EqBand bar=bands[i]=new EqBand(s,rail,accent,tuning.bands[i],AudioTuning.BAND[i],value->{
                tuning.bands[j]=value;updateBands();apply(true);
            });
            bar.setTag("band"+i);col.addView(bar,MATCH_PARENT,dp(146));
            TextView hz=text(AudioTuning.BAND[i],11,s.DIM,false);hz.setGravity(Gravity.CENTER);fit(hz,9,12);
            col.addView(hz,MATCH_PARENT,dp(24));s.flex(graph,col);
        }
        s.gap(box,6);TextView axis=text("Частота, Гц     /     Усиление, дБ",12,s.DIM,false);
        axis.setGravity(Gravity.CENTER);box.addView(axis,MATCH_PARENT,WRAP_CONTENT);updateBands();
        LinearLayout fx=card("Стереозвук");
        slider(fx,"Баланс",tuning.balance+100,200,x->{tuning.balance=x-100;apply(false);});
        slider(fx,"Объём",tuning.space,100,x->{tuning.space=x;apply(false);});
        issue=note(fx,"");
        note(fx,"Удерживайте ползунок, чтобы сбросить. Баланс требует Android 9 и стереовыход. Объём зависит от устройства.");
        if(p!=null&&p.audio!=null)displayIssues(p.audio.eq==null);
        refreshLight();
    }
    void bindOutput(){
        String id=Extras.detected(s);
        if(id.equals("Общий")||id.equals("Динамик")||!id.contains(" · ")){
            s.hint("Нет однозначного внешнего выхода. Выберите профиль вручную.");return;
        }
        String key=Extras.binding(id);
        String profile=tuning.route;
        s.choose("Текущий выход · "+id,new String[]{"Применять «"+profile+"» автоматически","Снять привязку"},i->{
            if(!id.equals(Extras.detected(s))){s.hint("Выход изменился. Повторите выбор.");return;}
            android.content.SharedPreferences.Editor edit=s.prefs().edit();
            if(i==0)edit.putString(key,profile);else edit.remove(key);
            edit.putString("fixedRoute","").apply();routeChanged(true);
        });
    }
    void compareSound(){
        if(p==null||p.player==null||p.audio==null){s.hint("Сначала включите музыку в «Волне»");return;}
        AudioTuning initial=tuning;
        long mark=p.player.isSeekable()?p.player.getTime():-1;
        s.choose("B • сравнить с текущими полосами",AudioTuning.NAMES,j->{
            if(p.player==null||p.audio==null||tuning!=initial)return;
            AudioTuning other=new AudioTuning(s.prefs(),initial.route);other.preset(j);
            boolean[] accept={false};
            double reference=Math.min(AudioTuning.energy(initial.bands),AudioTuning.energy(other.bands));
            AudioTuning[] levels={new AudioTuning(s.prefs(),initial.route),new AudioTuning(s.prefs(),initial.route)};
            for(int k=0;k<2;k++){
                int[] source=k==0?initial.bands:other.bands;
                int reduction=(int)Math.round(AudioTuning.energy(source)-reference);
                for(int i=0;i<source.length;i++)levels[k].bands[i]=Math.max(-20,source[i]-reduction);
            }
            p.audio.setBands(levels[0]);
            AlertDialog dialog=new ru.tools.FieldDialog(s).setTitle("A / B • "+AudioTuning.NAMES[j])
                .setMessage("A — текущий звук. B — выбранный пресет. Уровни приближённо выровнены по полосам. "+(mark>=0?"При переключении повторяется фрагмент.":"Прямой эфир продолжается."))
                .setPositiveButton("Оставить B",(d,n)->{if(initial==tuning&&p.audio!=null){preset(j);accept[0]=true;}})
                .setNeutralButton("Слушать B",null).setNegativeButton("Отмена",null).show();
            dialog.setOnDismissListener(d->{if(!accept[0]&&p.audio!=null&&tuning==initial&&p.player!=null)p.audio.setBands(initial);});
            boolean[] b={false};
            dialog.getButton(-3).setOnClickListener(v->{
                if(tuning!=initial||p.audio==null||p.player==null){dialog.dismiss();return;}
                b[0]=!b[0];
                if(!p.audio.setBands(levels[b[0]?1:0])){s.hint("Эквалайзер недоступен");dialog.dismiss();return;}
                if(mark>=0&&p.player.isSeekable())p.player.setTime(mark);
                dialog.getButton(-3).setText(b[0]?"Слушать A":"Слушать B");
            });
        });
    }
    void profileMenu(){
        ArrayList<String> names=new ArrayList<>(Arrays.asList("Авто • по аудиовыходу","Динамик","Наушники 1","Наушники 2"));
        names.addAll(Arrays.asList("Razer","Sony","JBL","Samsung","Bose","Sennheiser","Xiaomi","Huawei"));
        names.addAll(new TreeSet<>(s.prefs().getStringSet("namedAudio",Collections.emptySet())));
        names.add("Новый профиль");
        s.choose("Профиль выхода",names.toArray(new String[0]),i->{
            if(i!=names.size()-1){setProfile(i==0?"":names.get(i));return;}
            s.ask("Новый профиль","Например, наушники для спорта",name->{
                if(name.length()>60){s.hint("Название длиннее 60 символов");return;}
                Set<String> existing=new TreeSet<>(s.prefs().getStringSet("namedAudio",Collections.emptySet()));
                String key="Мой • "+name;existing.add(key);
                s.prefs().edit().putStringSet("namedAudio",existing).apply();setProfile(key);
            });
        });
    }
    void setProfile(String name){
        android.content.SharedPreferences.Editor edit=s.prefs().edit().putString("fixedRoute",name);
        if(!name.isEmpty())edit.putString("lastManual",name);
        edit.apply();
        routeChanged(true);
    }
    void preset(int index){tuning.preset(index);updateBands();apply(true);}
    void updateBands(){
        int n=tuning.current();
        for(int i=0;i<4;i++)mark(presets[i],i==n);
        for(int i=0;i<10;i++){
            int amp=tuning.bands[i];bands[i].update(amp);
            numbers[i].setText((amp>0?"+":"")+amp);
        }
    }
    void slider(LinearLayout l,String label,int start,int max,IntConsumer changed){
        LinearLayout top=s.box(true);s.flex(top,text(label,15,s.WHITE,false));
        TextView val=text("",14,accent,true);top.addView(val);l.addView(top);
        SeekBar bar=new SeekBar(s);bar.setMax(max);bar.setProgress(start);bar.setContentDescription(label);bar.setTag(label);
        bar.setProgressTintList(ColorStateList.valueOf(accent));bar.setThumbTintList(ColorStateList.valueOf(accent));
        l.addView(bar,MATCH_PARENT,dp(48));
        IntConsumer caption=x->val.setText(max!=200?(x==0?"Выкл.":x+" %"):x==100?"Центр":(x<100?"Левый ":"Правый ")+Math.abs(x-100)+" %");
        caption.accept(start);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int x,boolean user){if(user){caption.accept(x);changed.accept(x);}}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        bar.setOnLongClickListener(v->{int reset=max==200?100:0;bar.setProgress(reset);caption.accept(reset);changed.accept(reset);return true;});
    }
    void apply(boolean eq){
        tuning.save();
        if(p==null||p.audio==null)return;
        if(!p.extra.route.equals(tuning.route)){routeChanged();return;}
        if(!eq)p.audio.effects.update(tuning);
        displayIssues(eq&&!p.audio.setBands(tuning));
    }
    void displayIssues(boolean eqFailure){
        PlayerEffects e=p.audio.effects;
        String msg=((eqFailure?"Эквалайзер недоступен. ":"")+e.balanceIssue+" "+e.spaceIssue).trim();
        issue.setText(msg);issue.setVisibility(msg.isEmpty()?View.GONE:View.VISIBLE);
    }
    void outputs(){
        LinearLayout speakers=card("Акустика JBL");
        TextView desk=action("Открыть пульт колонок   ›",v->s.startActivity(new Intent(s,SpeakerDesk.class)));
        desk.setTag("jbl-desk");speakers.addView(desk,MATCH_PARENT,WRAP_CONTENT);
        note(speakers,"Поиск Bluetooth • DSP • Группы • Прошивка");
        AudioDeviceInfo[] list;
        try{list=manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);}
        catch(RuntimeException ex){list=new AudioDeviceInfo[0];}
        LinearLayout summary=card("Выходы Android");
        note(summary,"Список обновляется при подключении и отключении. На телефоне могут быть видны разные режимы одной гарнитуры.");
        if(Build.VERSION.SDK_INT>=28)note(summary,Build.VERSION.SDK_INT>=33?
            "Автопрофиль следует за выходом для музыки. Если Android скрывает адрес, выберите профиль вручную.":
            "Для автопрофиля нужен единственный внешний выход A2DP. Android 9–12 показывают подключённые устройства без подтверждения активного выхода.");
        int count=0;
        for(AudioDeviceInfo d:list){
            String kind=kind(d.getType());if(kind==null)continue;
            count++;
            String name=String.valueOf(d.getProductName());
            LinearLayout box=card(kind);
            if(!name.isEmpty()&&!kind.equals(name))note(box,name);
            if(bluetooth(d.getType())){
                if(Build.VERSION.SDK_INT>=28&&d.getType()!=AudioDeviceInfo.TYPE_BLUETOOTH_SCO){
                    s.gap(box,8);
                    box.addView(action("Отдельный профиль Bluetooth",v->allow(BT,Manifest.permission.BLUETOOTH_CONNECT,()->{
                        String id;
                        try{id=Extras.bluetoothId(d.getAddress());}catch(RuntimeException ex){id="Общий";}
                        if("Общий".equals(id)||!id.equals(Extras.detected(s))){
                            s.hint("Выберите устройство для музыки в Android. Для автопрофиля нужен доступный адрес выхода.");return;
                        }
                        String selected=id;
                        new ru.tools.FieldDialog(s).setTitle(name)
                            .setMessage("Переключаться на собственные настройки устройства автоматически? Прежняя привязка к общему профилю будет снята.")
                            .setNegativeButton("Отмена",null).setPositiveButton("Включить",(dialog,index)->{
                                if(!selected.equals(Extras.detected(s))){s.hint("Выход изменился");return;}
                                s.prefs().edit().remove(Extras.binding(selected)).apply();setProfile("");
                            }).show();
                    })),MATCH_PARENT,WRAP_CONTENT);
                }
                Integer percent=charges.get(d.getId());
                TextView level=note(box,chargeLabel(percent));
                s.gap(box,8);
                TextView read=action("Проверить заряд",v->allow(BT,Manifest.permission.BLUETOOTH_CONNECT,()->{
                    String address;
                    try{address=Build.VERSION.SDK_INT>=28?d.getAddress():"";}
                    catch(RuntimeException ex){level.setText("Адрес устройства недоступен");return;}
                    if(address==null||!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(address)||"02:00:00:00:00:00".equals(address)){
                        level.setText("Android не сообщает адрес устройства");return;
                    }
                    if(battery.busy()){s.hint("Дождитесь ответа устройства");return;}
                    level.setText("Чтение заряда…");
                    readingDevice=d.getId();
                    battery.read(s,address,value->{
                        if(readingDevice!=d.getId()||!isShowing()||page!=1)return;
                        readingDevice=-1;
                        charges.put(d.getId(),value);level.setText(chargeLabel(value));
                        if(refreshAfterRead)select(1);
                    });
                }));
                box.addView(read,MATCH_PARENT,WRAP_CONTENT);
            }
        }
        if(count==0)note(card("Нет доступных выходов"),"Подключите гарнитуру или колонку. Нажмите «Обновить», если она не появилась.");
        body.addView(action("Обновить",v->select(1)),MATCH_PARENT,WRAP_CONTENT);s.gap(body,12);
        note(body,"Заряд доступен у сопряжённых устройств с BLE Battery Service, если Android сообщает адрес. Для подключения откройте системные настройки.");
        s.gap(body,12);
        body.addView(action("Настройки Bluetooth",v->{
            try{s.startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));}
            catch(ActivityNotFoundException|SecurityException e){s.hint("Настройки Bluetooth недоступны");}
        }),MATCH_PARENT,WRAP_CONTENT);
    }
    static String chargeLabel(Integer value){
        if(value==null)return "Нет данных";
        return value>=0&&value<=100?"Заряд  •  "+value+" %":"Нет данных";
    }
    static boolean bluetooth(int type){
        return type==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP||type==AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            ||type==AudioDeviceInfo.TYPE_BLE_HEADSET||type==AudioDeviceInfo.TYPE_BLE_SPEAKER||type==AudioDeviceInfo.TYPE_HEARING_AID;
    }
    static String kind(int type){
        switch(type){
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:return "Встроенный динамик";
            case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE:return "Разговорный динамик";
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:return "Проводная гарнитура";
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:return "Проводные наушники";
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:return "Bluetooth • звонки";
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:return "Bluetooth • музыка";
            case AudioDeviceInfo.TYPE_BLE_HEADSET:return "Гарнитура • LE Audio";
            case AudioDeviceInfo.TYPE_BLE_SPEAKER:return "Колонка • LE Audio";
            case AudioDeviceInfo.TYPE_HEARING_AID:return "Слуховой аппарат";
            case AudioDeviceInfo.TYPE_USB_HEADSET:return "Гарнитура • USB";
            case AudioDeviceInfo.TYPE_USB_DEVICE:case AudioDeviceInfo.TYPE_USB_ACCESSORY:return "Аудиоустройство • USB";
            case AudioDeviceInfo.TYPE_HDMI:case AudioDeviceInfo.TYPE_HDMI_ARC:case AudioDeviceInfo.TYPE_HDMI_EARC:return "Аудиовыход • HDMI";
            case AudioDeviceInfo.TYPE_LINE_ANALOG:case AudioDeviceInfo.TYPE_LINE_DIGITAL:return "Линейный выход";
            default:return null;
        }
    }
    private void allow(int id,String perm,Runnable work){
        if((id==BT&&Build.VERSION.SDK_INT<31)||s.checkSelfPermission(perm)==0){work.run();return;}
        grant=work;pending=id;s.requestPermissions(new String[]{perm},id);
    }
    void permission(int id,boolean ok){
        if(id!=pending||grant==null||!isShowing())return;
        Runnable task=grant;grant=null;pending=0;
        if(ok)task.run();else s.hint("Доступ не предоставлен");
    }
    void checks(){
        LinearLayout l=card("Проверка стерео");
        note(l,"Уменьшите громкость. Прозвучит короткий сигнал 440 Гц в выбранном канале текущего выхода Android.");
        s.gap(l,12);
        LinearLayout row=s.box(true);l.addView(row);
        s.flex(row,action("Левый",v->test(0)));s.gap(row,8);
        s.flex(row,action("Правый",v->test(1)));
        LinearLayout mic=card("Микрофон");
        note(mic,"Скажите несколько слов. Измеряем уровень 5 секунд. Запись не сохраняется и не передаётся.");
        s.gap(mic,12);
        mic.addView(action("Проверить микрофон",v->allow(MIC,Manifest.permission.RECORD_AUDIO,()->test(-1))),MATCH_PARENT,WRAP_CONTENT);
        LinearLayout status=card(null);
        probeStatus=note(status,"Готово к проверке");
        meter=new ProgressBar(s,null,android.R.attr.progressBarStyleHorizontal);meter.setMax(100);
        meter.setProgressTintList(ColorStateList.valueOf(accent));status.addView(meter,MATCH_PARENT,dp(36));
        status.addView(action("Остановить",v->stopCheck()),MATCH_PARENT,WRAP_CONTENT);
        note(body,"Проверка использует выбранный системой вход или выход. Во время проверки плеер будет поставлен на паузу.");
    }
    void test(int channel){
        if(p!=null&&p.requested){s.hint("Сначала остановите запись");return;}
        if(p!=null&&p.player!=null&&p.player.isPlaying())p.player.pause();
        probe.start(channel,(percent,message,done)->{
            meter.setProgress(percent);probeStatus.setText(message);
        });
    }
    void stopCheck(){
        probe.stop();
        if(meter!=null){meter.setProgress(0);probeStatus.setText("Проверка остановлена");}
    }
    void refreshLight(){
        if(page!=0)return;
        if(lightStatus!=null&&lightStatus.getParent()!=null&&((View)lightStatus.getParent()).getParent()==body){
            lightStatus.setText(lightTitle());return;
        }
        LinearLayout lights=card("Светомузыка");
        lights.addView(action("Задержка и ночная яркость",v->{
            int[] times={0,50,100,150,200,300,500};
            s.choose("Задержка WLED • "+s.prefs().getInt("beatDelay",0)+" мс",new String[]{"Без задержки","50 мс","100 мс","150 мс","200 мс","300 мс","500 мс"},i->{
                s.choose("Максимум с 22 до 7 часов",new String[]{"5 %","10 %","20 %","30 %","45 %"},n->{
                    s.prefs().edit().putInt("beatDelay",times[i]).putInt("beatNight",new int[]{5,10,20,30,45}[n]).apply();
                    s.hint("Настройки WLED сохранены");
                });
            });
        }),MATCH_PARENT,WRAP_CONTENT);
        note(lights,"WLED меняет цвет в ритме звука плеера. Для музыки в комнате доступен режим с микрофоном.");
        if(p!=null&&p.audio!=null){
            s.gap(lights,10);lightStatus=action(lightTitle(),v->music());
            lights.addView(lightStatus,MATCH_PARENT,WRAP_CONTENT);
        }else{
            s.gap(lights,6);note(lights,"Для синхронизации с плеером запустите трек и откройте «Аудиоцентр» из его меню.");
        }
        s.gap(lights,8);
        lights.addView(action("Ленты и микрофон   ›",v->s.startActivity(new Intent(s,LightActivity.class))),MATCH_PARENT,WRAP_CONTENT);
    }
    String lightTitle(){
        return p.audio.rhythm!=null?"Остановить WLED • "+p.audio.rhythm.ip:"Подключить WLED к плееру";
    }
    void music(){
        if(p.audio.rhythm!=null){p.audio.stopRhythm();refreshLight();return;}
        LightStore store=new LightStore(s);
        ArrayList<String> ips=new ArrayList<>(),names=new ArrayList<>();
        for(String ip:store.devices())if(LightStore.wled(ip)){ips.add(ip);names.add(store.label(ip)+" • "+ip);}
        if(ips.isEmpty()){s.hint("Сначала добавьте WLED в разделе «Ленты и микрофон»");return;}
        s.choose("Выберите WLED",names.toArray(new String[0]),i->{
            String ip=ips.get(i);
            new ru.tools.FieldDialog(s).setTitle("Подключить "+ip+"?")
                .setMessage("Возможны вспышки. В локальную сеть отправляются только команды цвета и яркости. Android требует разрешение на аудио для анализа спектра плеера. Микрофон не используется. При выходе из плеера синхронизация остановится, последний цвет останется.")
                .setNegativeButton("Отмена",null).setPositiveButton("Включить",(dialog,k)->allow(MUSIC,Manifest.permission.RECORD_AUDIO,()->{
                    if(p.audio.startRhythm(ip))refreshLight();
                })).show();
        });
    }
}
