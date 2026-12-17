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
    View speedLine;
    LinearLayout list;
    boolean visible,power=true,updating;
    int generation;
    Runnable allowed;
    static final int PANEL=0xff192334,SOFT=0xff243044,ACCENT=0xff87ead5,TXT=0xfff6f7fc,NOTE=0xffb5c3d7;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        store=new LightStore(this);devices=new LightDevices(this);tools=new LightTools(this);
        selected=store.saved();scene=LightScene.restore(store.db.getString("preview",""));
        if(state!=null){
            power=state.getBoolean("power",true);devices.kind=state.getString("kind",LedBle.ELK);
        }
        BG=0xff0c111b;WHITE=TXT;CARD=PANEL;MINT=ACCENT;DIM=NOTE;style=2;
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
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
        GradientDrawable surface=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff1b303d,0xff1b2034});
        surface.setCornerRadius(dp(25));surface.setStroke(dp(1),0xff2c4556);card.setBackground(surface);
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
        card.addView(quick,FULL,AUTO);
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
        row("Мои сцены","saved",tools::favorites);
        music=row("Светомузыка","music",this::music);
        row("Голос и ИИ","voice",tools::speech);
        section("Устройства");
        row("Ленты и комнаты","rooms",devices::manage);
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
        b.setThumbTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        b.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        b.setContentDescription(min==1900?"Температура белого":parent==list?"Регулировка":"Параметр сцены");
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int n,boolean user){if(user&&!updating)set.accept(n);}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });parent.addView(b,FULL,dp(43));return b;
    }
    void sync(){
        List<String> group=store.targets(selected);
        if(group.isEmpty())selected="";
        boolean bt=false;for(String d:group)if(LedBle.valid(d))bt=true;
        String sub=selected.isEmpty()?"Без подключения":LightStore.wled(selected)?"WLED  ·  "+selected:
            LedBle.valid(selected)?LedBle.profile(selected):"Устройств  ·  "+group.size();
        target.setText(store.label(selected)+"   ⌄\n"+sub);
        preview(scene);
        report.setText(selected.isEmpty()?"Предпросмотр на телефоне. Чтобы подключить ленту, нажмите «＋ Лента».":bt?"Bluetooth поддерживает ровный цвет. Белый передаётся как RGB.":"Проверьте цвет на экране и нажмите «Применить».");
    }
    void preview(LightScene next){
        if(live.get())stopMusic();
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
        stopMusic();generation++;selected=id;store.db.edit().putString("selected",id).apply();sync();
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
        int seq=generation;report.setText(activity);apply.setEnabled(false);
        io.execute(()->{
            String response=null;
            try{response=action.call();}catch(Exception ignored){}
            final String result=response;
            ui.post(()->{
                sending.set(false);if(isDestroyed()||isFinishing())return;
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
        Runnable start=()->{
            if(!source.equals(selected))return;
            run("Отправляем…",()->{
                StringBuilder lines=new StringBuilder();
                for(String d:group){
                    if(Thread.currentThread().isInterrupted())break;
                    lines.append(store.label(d)).append(" · ");
                    try{
                        if(!store.targets(source).contains(d))throw new IllegalStateException();
                        if(LedBle.valid(d)){
                            LedBle.send(getApplicationContext(),d,action,snapshot);lines.append("передано по BLE");
                        }else{
                            JSONObject sent=action==LedBle.APPLY?snapshot.wled():new JSONObject().put("on",action==LedBle.ON);
                            JSONObject reply=Lights.exchange(d,sent);
                            boolean on=reply.getBoolean("on");
                            if(on!=(action!=LedBle.OFF)||action==LedBle.APPLY&&reply.optInt("bri")!=sent.optInt("bri"))
                                lines.append("состояние отличается от запроса");
                            else lines.append(on?"включено, "+Math.round(reply.getInt("bri")*100f/255)+"%":"выключено");
                        }
                    }catch(Exception failed){lines.append("нет подтверждения");}
                    lines.append('\n');
                }
                return lines.toString().trim();
            },s->{if(scene==snapshot){power=action!=LedBle.OFF;dial.update(scene,power);}info("Результат отправки",s);});
        };
        if(ble)requestBlue(start);else start.run();
    }
    void music(){
        if(live.get()){stopMusic();return;}
        if(!selected.isEmpty()&&!LightStore.wled(selected)){info("Светомузыка","Выберите одну ленту WLED или демо-ленту.");return;}
        confirm("Светомузыка","Микрофон определяет удары музыки, пока экран открыт. Звук не сохраняется и не отправляется. Цвет будет меняться в такт. Возможны вспышки. После остановки останется последний цвет.","Начать",()->{
            if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)startMusic();
            else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
        });
    }
    private void startMusic(){
        if(isDestroyed()||isFinishing())return;
        if(live.get()||sending.get()){hint("Дождитесь завершения команды");return;}
        String endpoint=selected;
        AtomicBoolean active=new AtomicBoolean(true);live=active;
        music.setText("■  Остановить микрофон");hint("Светомузыка включена");
        ((ScrollView)list.getParent()).smoothScrollTo(0,0);
        mode.setText("■ Стоп");mode.setOnClickListener(v->stopMusic());
        reader.execute(()->{
            try{
                BeatMeter detector=new BeatMeter();
                detector.listen(active,()->ui.post(()->{
                    if(!active.get()||!visible)return;
                    float hue=(SystemClock.elapsedRealtime()%4900L)*360/4900f;
                    LightScene color=scene.color(Color.HSVToColor(new float[]{hue,.85f,1})).effect(0);
                    dial.update(color,true);dial.pulse();mode.setText("■ Стоп");
                    if(endpoint.isEmpty()||!sending.compareAndSet(false,true))return;
                    io.execute(()->{
                        try{
                            if(active.get()&&store.devices().contains(endpoint))Lights.exchange(endpoint,color.wled());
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
        visible=false;generation++;
        try{store.db.edit().putString("preview",scene.json().toString()).apply();}catch(JSONException ignored){}
        super.onStop();
    }
    @Override protected void onDestroy(){
        io.shutdownNow();reader.shutdownNow();ui.removeCallbacksAndMessages(null);super.onDestroy();
    }
}
