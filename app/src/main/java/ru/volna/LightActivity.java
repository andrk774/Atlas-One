package ru.volna;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.speech.RecognizerIntent;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import org.json.*;
import ru.atlas.Lights;
import ru.atlas.one.R;

public final class LightActivity extends Screen {
    public static java.util.List<String> localRooms(android.content.Context context){
        LightStore store=new LightStore(context);
        java.util.List<String> result=new java.util.ArrayList<>();
        for(String id:store.rooms())result.add(store.label(id));
        return result;
    }
    static final int BT=2181,MIC=2182,VOICE=2183,PAIR=2184;
    final ExecutorService io=Executors.newSingleThreadExecutor(),reader=Executors.newSingleThreadExecutor();
    final Handler ui=new Handler(Looper.getMainLooper());
    final AtomicBoolean sending=new AtomicBoolean();
    AtomicBoolean live=new AtomicBoolean();
    LightStore store;
    LightDevices devices;
    LightTools tools;
    String selected;
    LightScene scene;
    LightDial dial;
    TextView target,caption,percent,kelvin,fx,rate,report,apply,music,remote,presets,clock,status,mode;
    SeekBar brightness,temperature,speed;
    View speedLine,swatches;
    TextView capabilities,gentleSwitch;
    LightBatch undo;
    boolean gentle(){return store.db.getBoolean("gentle/"+selected,false);}
    boolean dimOnly(){return "DIM".equals(store.db.getString("features/"+selected,""));}
    void features(){
        if(!devices.single())return;
        String id=selected;
        choose("Возможности WLED • настройка вручную",new String[]{"Только яркость","RGB","RGBW • задать белый канал","Неизвестный профиль"},n->{
            if(n==2){
                ask("Белый канал • 0–255","Например, 120",s->{
                    try{
                        int value=Integer.parseInt(s);
                        if(value<0||value>255)throw new NumberFormatException();
                        store.db.edit().putString("features/"+id,"RGBW").putInt("white/"+id,value).apply();sync();
                    }catch(NumberFormatException bad){hint("Введите число от 0 до 255");}
                });return;
            }
            store.db.edit().putString("features/"+id,new String[]{"DIM","RGB","RGBW",""}[n]).apply();sync();
        });
    }
    void toggleGentle(){
        boolean enabled=!gentle();
        store.db.edit().putBoolean("gentle/"+selected,enabled).apply();
        stopMusic();latest=null;
        if(enabled)scene=scene.effect(0);
        sync();
        if(enabled)info("Плавный свет","Для этого выбора доступны только ровный свет и изменение яркости до 10 процентных пунктов за раз. Передача на WLED требует чтения текущего уровня. Включение и выключение питания выполняется отдельно.");
    }
    void restore(){
        LightBatch previous=undo;
        if(previous==null||!previous.source.equals(selected)||gentle()){
            hint("Нет данных для возврата или включён плавный режим");return;
        }
        confirm("Вернуть свет?","Вернём только считанные параметры WLED. Устройства без обратной связи пропускаются.","Вернуть",()->{
            stopMusic();
            run("Возврат света…",()->previous.restore(store,Lights::exchange),result->{
                undo=null;mode.setText("Предпросмотр");hint(result);
            });
        });
    }
    LinearLayout list;
    boolean visible,power=true,updating;
    LightBatch latest;
    boolean batchRunning;
    int generation;
    Runnable allowed;
    static final int PANEL=0xff192334,SOFT=0xff243044,ACCENT=0xff87ead5,TXT=0xfff6f7fc,NOTE=0xffb5c3d7;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        store=new LightStore(this);devices=new LightDevices(this);tools=new LightTools(this);
        String requested=getIntent().getStringExtra("atlas.local.room");
        selected=requested!=null&&store.rooms().contains(LightStore.ROOM+requested)?LightStore.ROOM+requested:store.saved();
        if(requested!=null&&!selected.equals(LightStore.ROOM+requested)){finish();return;}
        scene=LightScene.restore(store.db.getString("preview",""));
        if(state!=null){
            power=state.getBoolean("power",true);devices.kind=state.getString("kind",LedBle.ELK);
        }
        BG=0xff0c111b;WHITE=TXT;CARD=PANEL;MINT=ACCENT;DIM=NOTE;style=2;
        ru.tools.SystemBars.colors(getWindow(),BG,BG);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Rect bounds=ru.tools.SystemBars.edges(i);v.setPadding(bounds.left,bounds.top,bounds.right,bounds.bottom);return i;});
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(true);
        root.addView(scroll,new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels,dp(600)),FULL,Gravity.CENTER_HORIZONTAL));
        list=box(false);list.setPadding(dp(16),dp(8),dp(16),dp(36));scroll.addView(list,FULL,AUTO);
        LinearLayout header=box(true);
        header.addView(icon(R.drawable.bt_back,"Назад",this::finish),dp(48),dp(48));
        flex(header,strong("Свет",25,TXT));
        header.addView(chip("＋ Лента","add",devices::add));
        list.addView(header,FULL,AUTO);gap(list,12);
        target=tool("","target",devices::select);list.addView(target,FULL,AUTO);
        gap(list,12);
        LinearLayout card=box(false);pad(card,14,14);
        ru.atlas.one.OnePalette palette=new ru.atlas.one.OnePalette(this);
        card.setBackground(ru.atlas.one.Design.banner(this,palette,palette.accent));
        LinearLayout line=box(true);
        caption=strong("",16,TXT);flex(line,caption);
        caption.setTag("hex");caption.setContentDescription("Ввести цвет RGB");caption.setFocusable(true);
        caption.setOnClickListener(v->tools.rgb());
        mode=label("Предпросмотр",12,ACCENT);line.addView(mode);
        card.addView(line,FULL,AUTO);gap(card,6);
        dial=new LightDial(this,c->preview(scene.color(c)));dial.setTag("dial");
        card.addView(dial,FULL,dp(245));
        LinearLayout quick=box(true);quick.setGravity(Gravity.CENTER);
        int[] colors={0xff5a60,0xffb358,0xffedbd,0x52e7ad,0x53aeff,0x9b7cff,0xf87fc0};
        String[] names={"Коралловый","Янтарный","Ванильный","Мятный","Голубой","Лиловый","Розовый"};
        for(int i=0;i<colors.length;i++){
            int c=colors[i];FrameLayout area=new FrameLayout(this);View dot=new View(this);
            GradientDrawable fill=new GradientDrawable();fill.setShape(GradientDrawable.OVAL);fill.setColor(0xff000000|c);
            dot.setBackground(fill);area.addView(dot,new FrameLayout.LayoutParams(dp(26),dp(26),Gravity.CENTER));
            area.setContentDescription(names[i]);area.setFocusable(true);area.setOnClickListener(v->preview(scene.color(c).effect(0)));
            focus(area);area.setTag("swatch"+i);quick.addView(area,new LinearLayout.LayoutParams(0,dp(48),1));
        }
        swatches=quick;card.addView(quick,FULL,AUTO);
        percent=metric(card,"Яркость");brightness=slider(card,1,100,n->preview(scene.brightness(n)));
        kelvin=metric(card,"Белый свет");temperature=slider(card,1900,10000,n->preview(scene.warmth(n)));
        kelvin.setOnClickListener(v->preview(scene.warmth(temperature.getProgress())));
        list.addView(card,FULL,AUTO);gap(list,12);
        LinearLayout controls=box(true);
        apply=button("Применить",true,v->send(LedBle.APPLY));apply.setTag("apply");flex(controls,apply);
        gap(controls,7);controls.addView(chip("Вкл.","on",()->send(LedBle.ON)));
        gap(controls,7);controls.addView(chip("Выкл.","off",()->send(LedBle.OFF)));
        list.addView(controls,FULL,AUTO);
        report=label("",14,NOTE);report.setTag("report");pad(report,4,10);report.setTextIsSelectable(true);
        list.addView(report,FULL,AUTO);
        section("Атмосфера");
        fx=tool("","effect",()->Drop.show(this,fx,"Эффект",LightScene.FX,scene.fx,i->preview(scene.effect(i))));
        list.addView(fx,FULL,AUTO);
        LinearLayout tempo=box(false);pad(tempo,12,6);rate=metric(tempo,"Скорость");speed=slider(tempo,1,100,n->preview(scene.rate(n)));
        speedLine=tempo;list.addView(tempo,FULL,AUTO);
        row("Умный дом  ·  Home Assistant и MQTT","home",()->startActivity(new android.content.Intent(this,ru.atlas.one.Hub.class).putExtra("home",true)));
        row("Зоны ленты WLED","zones",()->new LightZones(this).open());
        row("Мои сцены","saved",tools::favorites);
        row("Вернуть считанное состояние WLED","undo",this::restore);
        gentleSwitch=row("Плавный свет","gentle",this::toggleGentle);
        capabilities=row("Возможности лампы","features",this::features);
        music=row("Светомузыка","music",this::music);
        row("Голос и ИИ","voice",tools::speech);
        section("Устройства");
        row("Ленты и комнаты","rooms",devices::manage);
        row("Переименовать комнату","renameRoom",tools::renameRoom);
        row("Найти ленту WLED по яркости","identify",tools::identify);
        row("Потребление ленты","watts",tools::power);
        remote=row("ИК-пульт  ·  RGB 24","ir",tools::infrared);
        status=row("Состояние WLED","status",devices::state);
        presets=row("Сцены WLED и «Волна»","presets",devices::presets);
        clock=row("Таймер и расписание","clock",tools::timers);
        gap(list,14);list.addView(label("Демо-лента работает на экране. Для управления своим светом добавьте контроллер. Используйте WLED только в доверенной сети.",13,NOTE));
        setContentView(root);boolean savedPower=power;sync();power=savedPower;dial.update(scene,power);reveal(list);
    }
    private TextView strong(String s,int size,int color){
        TextView t=label(s,size,color);t.setTypeface(Typeface.create("sans-serif-medium",0));return t;
    }
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    private ImageView icon(int src,String desc,Runnable run){
        ImageView v=new ImageView(this);v.setImageResource(src);v.setColorFilter(TXT);v.setContentDescription(desc);pad(v,12,12);
        v.setFocusable(true);focus(v);v.setOnClickListener(x->run.run());return v;
    }
    TextView chip(String name,String id,Runnable run){
        TextView t=button(name,false,v->run.run());t.setTag(id);t.setTextColor(MINT);
        t.setBackground(ru.tools.StudioUI.action(t,SOFT,ACCENT,17));return t;
    }
    private TextView tool(String name,String tag,Runnable action){
        TextView b=strong(name,16,TXT);b.setMinHeight(dp(54));pad(b,17,11);b.setTag(tag);
        b.setBackground(ru.tools.StudioUI.action(b,PANEL,ACCENT,17));
        b.setFocusable(true);focus(b);b.setOnClickListener(x->action.run());return b;
    }
    private TextView row(String name,String id,Runnable action){
        gap(list,8);TextView t=tool(name+"   ›",id,action);list.addView(t,FULL,AUTO);return t;
    }
    private void section(String name){gap(list,12);list.addView(strong(name,19,TXT));gap(list,6);}
    private TextView metric(LinearLayout parent,String name){
        LinearLayout line=box(true);
        flex(line,label(name,14,TXT));TextView t=strong("",14,MINT);line.addView(t);parent.addView(line,FULL,AUTO);return t;
    }
    private SeekBar slider(LinearLayout parent,int min,int max,IntConsumer set){
        SeekBar b=new SeekBar(this);b.setMin(min);b.setMax(max);b.setProgress(min);
        ru.atlas.one.OnePalette palette=new ru.atlas.one.OnePalette(this);
        // A framework track can retain a translucent shape even with an opaque background tint.
        LayerDrawable line=new LayerDrawable(new Drawable[]{
                new ColorDrawable(palette.track()),
                new ClipDrawable(new ColorDrawable(palette.accent),Gravity.START,ClipDrawable.HORIZONTAL)});
        line.setId(0,android.R.id.background);
        line.setId(1,android.R.id.progress);
        for(int i=0;i<2;i++){
            line.setLayerHeight(i,dp(3));
            line.setLayerGravity(i,Gravity.FILL_HORIZONTAL|Gravity.CENTER_VERTICAL);
        }
        b.setProgressDrawable(line);
        b.setThumbTintList(android.content.res.ColorStateList.valueOf(palette.accent));
        b.setProgressTintList(android.content.res.ColorStateList.valueOf(palette.accent));
        b.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(palette.track()));
        b.setContentDescription(min==1900?"Температура белого":parent==list?"Регулировка":"Параметр сцены");
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int n,boolean user){if(user&&!updating)set.accept(n);}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });parent.addView(b,FULL,dp(48));return b;
    }
    void sync(){
        List<String> group=store.targets(selected);
        if(group.isEmpty())selected="";
        boolean bt=false;for(String d:group)if(LedBle.valid(d))bt=true;
        String sub=selected.isEmpty()?"Без подключения":LightStore.wled(selected)?"WLED  ·  "+selected:
            LedBle.valid(selected)?LedBle.profile(selected):"Устройств  ·  "+group.size();
        target.setText(store.label(selected)+"   ⌄\n"+sub);
        String profile=store.db.getString("features/"+selected,"");
        capabilities.setText(LightStore.wled(selected)?"Возможности • "+(dimOnly()?"только яркость":
            profile.isEmpty()?"указать вручную":profile.equals("RGBW")?"RGBW • белый "+store.db.getInt("white/"+selected,0):profile):
            LedBle.valid(selected)?"Bluetooth • RGB и яркость":"Настроить возможности отдельной WLED");
        boolean color=!dimOnly();
        for(View v:new View[]{dial,caption,swatches,temperature,kelvin})v.setVisibility(color?View.VISIBLE:View.GONE);
        fx.setEnabled(color&&!gentle());
        if(!color||gentle())scene=scene.effect(0);
        gentleSwitch.setText("Плавный свет • "+(gentle()?"вкл":"выкл"));
        preview(scene);
        report.setText(selected.isEmpty()?"Предпросмотр на телефоне. Чтобы подключить ленту, нажмите «＋ Лента».":bt?"Bluetooth поддерживает ровный цвет. Белый передаётся как RGB.":"Проверьте цвет на экране и нажмите «Применить».");
    }
    void preview(LightScene next){
        if(live.get())stopMusic();
        if(gentle()){
            if(next.fx!=0){hint("Для эффектов сначала отключите плавный свет");return;}
            next=next.brightness(Math.max(scene.level-10,Math.min(scene.level+10,next.level)));
        }
        if(dimOnly())next=next.effect(0);
        if(scene!=next&&report!=null&&!sending.get())report.setText(selected.isEmpty()?"Демо  ·  "+next.title():"Предпросмотр  ·  "+next.title());
        scene=next;power=true;updating=true;
        dial.update(scene,true);caption.setText(scene.kelvin==0?scene.hex():scene.kelvin+" К");
        brightness.setProgress(scene.level);percent.setText(scene.level+" %");
        brightness.setContentDescription("Яркость");speed.setContentDescription("Скорость эффекта");
        temperature.setProgress(scene.kelvin==0?4200:scene.kelvin);kelvin.setText(scene.kelvin==0?"RGB":scene.kelvin+" К");
        fx.setText("Эффект  ·  "+LightScene.FX[scene.fx]+"   ⌄");
        speedLine.setVisibility(scene.fx==0?View.GONE:View.VISIBLE);
        speed.setProgress(scene.speed);rate.setText(scene.speed+" %");
        caption.setContentDescription("Ввести цвет RGB, сейчас "+scene.hex());
        mode.setText("Предпросмотр");updating=false;
    }
    void select(String id){
        stopMusic();generation++;latest=null;selected=id;store.db.edit().putString("selected",id).apply();sync();
    }
    void confirm(String title,String text,String positive,Runnable yes){
        new ru.tools.FieldDialog(this).setTitle(title).setMessage(text).setNegativeButton("Отмена",null)
            .setPositiveButton(positive,(d,n)->yes.run()).show();
    }
    void info(String title,String text){
        new ru.tools.FieldDialog(this).setTitle(title).setMessage(text).setPositiveButton("Закрыть",null).show();
    }
    void run(String activity,Callable<String> action,Consumer<String> success){
        if(!sending.compareAndSet(false,true)){hint("Дождитесь завершения команды");return;}
        int seq=generation;report.setText(activity);apply.setEnabled(batchRunning);
        io.execute(()->{
            String response=null;
            try{response=action.call();}catch(Exception ignored){}
            final String result=response;
            ui.post(()->{
                sending.set(false);batchRunning=false;
                if(isDestroyed()||isFinishing())return;
                LightBatch pending=latest;latest=null;
                if(visible&&pending!=null&&pending.source.equals(selected)&&pending.scene==scene){
                    sendBatch(pending);return;
                }
                apply.setEnabled(true);
                if(seq!=generation||!visible)return;
                if(result==null){report.setText("Нет результата. Проверьте подключение и параметры.");hint("Не удалось выполнить команду");}
                else{report.setText(result);success.accept(result);}
            });
        });
    }
    void requestBlue(Runnable then){
        if(Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==0){then.run();return;}
        allowed=then;requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},BT);
    }
    void send(int action){
        stopMusic();
        if(selected.isEmpty()){
            power=action!=LedBle.OFF;dial.update(scene,power);mode.setText("Демо");
            report.setText(power?"Демо  ·  "+scene.title():"Демо-лента выключена");return;
        }
        List<String> group=store.targets(selected);LightScene snapshot=scene;String source=selected;
        if(group.isEmpty()){sync();return;}
        boolean ble=false;
        for(String d:group)if(LedBle.valid(d))ble=true;
        if(ble&&action==LedBle.APPLY&&scene.fx!=0){
            info("В группе есть Bluetooth","Выберите «Ровный свет» или переключитесь на ленту WLED. Команда не отправлена.");return;
        }
        LightBatch batch=new LightBatch(source,group,action,snapshot);
        int epoch=generation;
        batch.progress=message->ui.post(()->{if(epoch==generation&&visible&&batchRunning&&latest==null)report.setText(message);});
        if(ble)requestBlue(()->sendBatch(batch));else sendBatch(batch);
    }
    private void sendBatch(LightBatch batch){
        if(!selected.equals(batch.source)||scene!=batch.scene){
            hint("Получатель или сцена изменились. Проверьте предпросмотр.");return;
        }
        if(batchRunning){latest=batch;report.setText("Далее • "+batch.scene.title());return;}
        if(sending.get()){hint("Дождитесь завершения команды");return;}
        batchRunning=true;
        run("Отправляем и проверяем состояние…",()->batch.run(getApplicationContext(),store,Lights::exchange),text->{
            if(batch.action==LedBle.APPLY)undo=batch;
            if(scene==batch.scene){
                if(batch.confirmed()){power=batch.action!=LedBle.OFF;dial.update(scene,power);}
                mode.setText(batch.confirmed()?"Подтверждено":"Предпросмотр");
            }
            ru.tools.FieldDialog dialog=new ru.tools.FieldDialog(this).setTitle("Результат отправки").setMessage(text);
            if(batch.canRetry())dialog.setPositiveButton("Повторить неподтверждённые",(d,n)->sendBatch(batch));
            dialog.setNegativeButton("Закрыть",null).show();
        });
    }
    void music(){
        if(live.get()){stopMusic();return;}
        if(gentle()||dimOnly()){hint("Светомузыка недоступна в этом профиле");return;}
        if(!selected.isEmpty()&&!LightStore.wled(selected)){info("Светомузыка","Выберите одну ленту WLED или демо-ленту.");return;}
        confirm("Светомузыка","Микрофон определяет удары музыки, пока экран открыт. Звук не сохраняется и не отправляется. Цвет будет меняться в такт. Возможны вспышки. После остановки останется последний цвет.","Начать",()->{
            if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)startMusic();
            else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
        });
    }
    private void startMusic(){
        if(!visible||isDestroyed()||isFinishing())return;
        if(live.get()||sending.get()){hint("Дождитесь завершения команды");return;}
        String endpoint=selected;
        AtomicBoolean active=new AtomicBoolean(true);live=active;
        music.setText("■  Остановить микрофон");hint("Первая секунда • настройка по фоновому шуму");
        ((ScrollView)list.getParent()).smoothScrollTo(0,0);
        mode.setText("■ Стоп");mode.setOnClickListener(v->stopMusic());
        reader.execute(()->{
            try{
                BeatMeter detector=new BeatMeter();
                detector.listen(active,()->ui.post(()->{
                    if(!active.get()||!visible)return;
                    float hue=(SystemClock.elapsedRealtime()%4900L)*360/4900f;
                    int level=scene.level;
                    if(detector.alternate)level=Math.max(1,level*2/3);
                    detector.alternate=!detector.alternate;
                    LightScene color=scene.color(Color.HSVToColor(new float[]{hue,.85f,1})).effect(0).brightness(level);
                    dial.update(color,true);dial.pulse();mode.setText("■ Стоп");
                    if(endpoint.isEmpty()||!sending.compareAndSet(false,true))return;
                    io.execute(()->{
                        try{
                            if(store.devices().contains(endpoint)&&active.get())Lights.exchange(endpoint,color.wled());
                            else active.set(false);
                        }catch(Exception error){
                            ui.post(()->{if(live==active&&active.get()){stopMusic();hint("Связь с WLED потеряна");}});
                        }finally{sending.set(false);}
                    });
                }));
            }catch(RuntimeException error){ui.post(()->{if(active.get())hint("Микрофон недоступен");});}
            finally{ui.post(()->{if(live==active&&!isDestroyed())stopMusic();});}
        });
    }
    void stopMusic(){
        live.set(false);
        if(music!=null){music.setText("Светомузыка   ›");dial.update(scene,power);mode.setText("Предпросмотр");mode.setOnClickListener(null);}
    }
    @Override public void onRequestPermissionsResult(int id,String[] names,int[] grants){
        super.onRequestPermissionsResult(id,names,grants);
        boolean ok=grants.length>0&&grants[0]==0;
        if(id==BT){Runnable todo=allowed;allowed=null;if(ok&&todo!=null)todo.run();else hint("Нет доступа к Bluetooth");}
        if(id==MIC){if(ok)startMusic();else hint("Для анализа звука нужен микрофон");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null)return;
        if(request==PAIR)devices.paired(data);
        if(request==VOICE){
            ArrayList<String> lines=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(lines!=null&&!lines.isEmpty())tools.text(lines.get(0));
        }
    }
    @Override protected void onSaveInstanceState(Bundle b){
        b.putBoolean("power",power);b.putString("kind",devices.kind);super.onSaveInstanceState(b);
    }
    @Override protected void onStart(){super.onStart();visible=true;}
    @Override protected void onPause(){stopMusic();super.onPause();}
    @Override protected void onStop(){
        visible=false;stopMusic();generation++;latest=null;
        try{store.db.edit().putString("preview",scene.json().toString()).apply();}catch(JSONException ignored){}
        super.onStop();
    }
    @Override protected void onDestroy(){
        visible=false;stopMusic();io.shutdownNow();reader.shutdownNow();ui.removeCallbacksAndMessages(null);super.onDestroy();
    }
}
