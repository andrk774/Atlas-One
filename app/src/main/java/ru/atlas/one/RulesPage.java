package ru.atlas.one;

import android.app.job.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.util.*;
import ru.tools.*;

public final class RulesPage extends SheetPage {
    static final int BASE=260100;
    static final String[] WHEN={"Вручную","Примерно каждые 30 минут","Примерно каждые 6 часов","Примерно раз в сутки",
        "Ежедневно в заданное время","Заряд снизился до","Заряд вырос до","Подключение к Wi-Fi","Отключение от Wi-Fi",
        "Bluetooth включён","Bluetooth выключен","Подключено аудио Bluetooth · A2DP","Отключено аудио Bluetooth · A2DP"};
    static final int[] MINUTES={0,30,360,1440,15,15,15,15,15,15,15,15,15};
    static final String[] IF={"Всегда","Подключён Wi-Fi","Идёт зарядка","Заряд не ниже 50%","Wi-Fi и зарядка",
        "Включён Bluetooth","Выключен Bluetooth","Подключено аудио Bluetooth · A2DP","Нет подключения к Wi-Fi"};
    static final String[] THEN={"Записать состояние телефона","Проверить версии файлов","Сохранить настройки рабочего стола","Открыть раздел"};
    static final String[] ELSE={"Пропустить",THEN[0],THEN[1],THEN[2]};
    private int slot,when,parameter,condition,task,section,otherwise;
    private RuleGraph graph;
    private SharedPreferences prefs;
    private TextView slotButton,swap;
    private final List<Section> modules=new ArrayList<>();
    static boolean matches(int type,boolean wifi,boolean power,int battery){
        switch(type){case 0:return true;case 1:return wifi;case 2:return power;case 3:return battery>=50;case 4:return wifi&&power;default:return false;}
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("atlas.rules",0);
        showPage("Мои сценарии","Нажмите на блок, чтобы изменить его. Android проверяет время и изменения состояния примерно раз в 15 минут. Возможны задержки.");
        for(Section s:Section.values())if(!getSharedPreferences("atlas.one.launcher",0).getBoolean("hide."+s.name(),false))modules.add(s);
        slotButton=action("",()->choose("Сценарий",slots(),this::load));
        graph=new RuleGraph(this,this::pickTrigger,
            ()->choose("Если",IF,n->{condition=n;render();}),
            ()->choose("Тогда",when==0?THEN:Arrays.copyOf(THEN,3),n->{
                if(n!=3){task=n;render();return;}
                if(modules.isEmpty()){status.setText("Нет видимых разделов");return;}
                choose("Раздел",modules.stream().map(s->s.label).toArray(String[]::new),j->{section=modules.get(j).ordinal();task=3;render();});
            }),()->choose("Иначе",ELSE,i->{otherwise=i;render();}));
        page.addView(graph,-1,-2);
        action("Название и последовательность",this::sequence);
        action("Три ближайших запуска",()->info("Расписание",Sequences.next(current(),java.time.ZonedDateTime.now(),
            !prefs.contains("draft"+slot)&&prefs.getInt("rule"+slot,-1)==current().code?prefs.getLong("due"+slot,0):0)));
        action("Проверить на примере",()->choose("Событие",new String[]{"Заряд снизился до 15 %","Отключение Wi-Fi","Гарнитура подключена","Гарнитура отключена","Заряд вырос до 95 %","Подключение Wi-Fi"},i->{
            RuleSignal before=new RuleSignal(i==4?10:100,i==4,i!=5,i==3,i==3);
            RuleSignal after=new RuleSignal(i==0?15:i==4?95:100,i==4,i!=1,i==2,i==2);
            info("Без запуска действий",Sequences.simulate(current(),before,after,prefs.getString("tail"+slot,"")));
        }));
        swap=action("Поменять ветви местами",()->{
            int previous=task;task=otherwise-1;otherwise=previous+1;render();
        });
        action("Предпросмотр без запуска",()->new FieldDialog(this).setTitle("Обе ветви сценария")
            .setMessage(current().description()+Sequences.describe(prefs.getString("tail"+slot,""))+"\n\nДействия не выполнялись.").show());
        action("▷   Выполнить сейчас",this::run);
        action("Сохранить сценарий",this::save);
        action("Экспорт сценария",()->{
            if(!prefs.getString("tail"+slot,"").isEmpty()){
                info("Цепочка шагов","Для переноса всех шагов используйте «Зашифрованная копия настроек». Формат одиночного сценария сохраняет одно действие.");return;
            }
            try{
                EditText out=new EditText(this);out.setText(current().json());
                out.setSelectAllOnFocus(true);
                new FieldDialog(this).setTitle("Скопируйте сценарий").setView(out).setNegativeButton("Закрыть",null).show();
            }catch(Exception e){status.setText("Не удалось подготовить сценарий");}
        });
        action("Импорт сценария",()->{
            EditText in=new EditText(this);in.setHint("Вставьте JSON сценария");
            new FieldDialog(this).setTitle("Импорт сценария").setView(in).setNegativeButton("Отмена",null)
                .setPositiveButton("Проверить",(d,i)->{
                    try{
                        RuleFile file=RuleFile.read(in.getText().toString());
                        confirm("Новый сценарий",file.preview(),()->{
                            try{load(file.add(prefs));status.setText("Выключен до сохранения");}
                            catch(java.io.IOException e){status.setText(e.getMessage());}
                        });
                    }catch(Exception e){status.setText("Проверьте формат и действия сценария");}
                }).show();
        });
        action("История запусков",()->new FieldDialog(this).setTitle("История").setMessage(prefs.getString("log","Пока нет записей")).show());
        action("Удалить сценарий",()->confirm("Удалить сценарий?",slotButton.getText().toString(),()->{
            getSystemService(JobScheduler.class).cancel(BASE+slot);
            SharedPreferences.Editor edit=prefs.edit().remove("draft"+slot).remove("rule"+slot).remove("else"+slot);
            RuleJob.clearState(edit,slot);edit.remove("name"+slot).remove("tail"+slot).remove("resume"+slot).apply();load(slot);
        }));
        action("Вернуть настройки рабочего стола",()->confirm("Восстановить настройки?","Будет применена последняя локальная копия.",()->{
            try{RuleJob.restore(this);status.setText("Откройте главный экран заново");}catch(java.io.IOException e){status.setText(e.getMessage());}
            catch(Exception e){status.setText("Нет доступной копии");}
        }));
        action("Зашифрованная копия настроек",()->startActivity(new Intent(this,SettingsTransfer.class)));
        load(state==null?0:state.getInt("slot"));
        if(state!=null){parameter=state.getInt("parameter");when=state.getInt("when");condition=state.getInt("condition");task=state.getInt("task");
            section=state.getInt("section");otherwise=state.getInt("otherwise");render();}
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putInt("slot",slot);b.putInt("parameter",parameter);b.putInt("when",when);b.putInt("condition",condition);
        b.putInt("task",task);b.putInt("section",section);b.putInt("otherwise",otherwise);
    }
    void choose(String name,String[] choices,java.util.function.IntConsumer action){
        new FieldDialog(this).setTitle(name).setItems(choices,(d,i)->action.accept(i)).show();
    }
    private RuleFile current(){
        try{return new RuleFile(RuleFile.encode(when,parameter,condition,task,section),otherwise);}
        catch(java.io.IOException invalid){throw new IllegalStateException(invalid);}
    }
    private void selectTrigger(int type,int value){
        when=type;parameter=value;
        if(type>0&&task==3){task=0;status.setText("В фоне нельзя открыть раздел. Выберите действие в блоке «Тогда».");}
        render();
    }
    private void pickTrigger(){
        choose("Когда",WHEN,n->{
            if(n==RuleFile.CLOCK){
                int initial=when==n?parameter:8*60;
                new android.app.TimePickerDialog(this,(v,h,m)->selectTrigger(n,h*60+m),initial/60,initial%60,true).show();
            }else if(n==RuleFile.LOW||n==RuleFile.HIGH){
                EditText level=new EditText(this);Fields.label(level,"Заряд, %");
                level.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                level.setText(String.valueOf(when==n?parameter:n==RuleFile.LOW?20:80));
                level.setSelectAllOnFocus(true);
                android.app.AlertDialog d=new FieldDialog(this).setTitle(WHEN[n]).setView(level)
                    .setPositiveButton("Выбрать",null).setNegativeButton("Отмена",null).show();
                d.getButton(-1).setOnClickListener(v->{
                    String text=level.getText().toString().trim();
                    if(!text.matches("0|[1-9][0-9]?|100")){level.setError("От 0 до 100");return;}
                    selectTrigger(n,Integer.parseInt(text));d.dismiss();
                });
            }else selectTrigger(n,0);
        });
    }
    String[] slots(){
        int size=7;
        for(int i=6;i<Sequences.MAX;i++)if(prefs.contains("rule"+i)||prefs.contains("name"+i)||prefs.contains("draft"+i)||prefs.contains("tail"+i))size=Math.min(Sequences.MAX,i+2);
        String[] out=new String[size];
        for(int i=0;i<out.length;i++)out[i]=Sequences.name(prefs,i)+(prefs.contains("draft"+i)?" • черновик":prefs.contains("rule"+i)?" • активен":"");
        return out;
    }
    void info(String title,String text){new FieldDialog(this).setTitle(title).setMessage(text).setPositiveButton("Закрыть",null).show();}
    void sequence(){
        EditText input=new EditText(this);Fields.label(input,"Имя сценария");input.setSingleLine();input.setText(Sequences.name(prefs,slot));
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(48)});
        String key="tail"+slot;String tail=prefs.getString(key,"");boolean resume=prefs.getBoolean("resume"+slot,false);
        new FieldDialog(this).setTitle("Название и шаги «Тогда»").setView(input).setPositiveButton("Сохранить",(d,n)->{
            String v=input.getText().toString().trim();
            if(Sequences.valid("name"+slot,v)){prefs.edit().putString("name"+slot,v).apply();render();}
            else status.setText("Введите название");
        }).setNeutralButton("Шаги",(d,n)->choose("1. "+THEN[task]+Sequences.describe(tail),new String[]{"Добавить шаг","Удалить последний","При ошибке • "+(resume?"продолжать":"остановиться")},i->{
            if(i==0){
                if(tail.length()>=11){status.setText("Не более 12 действий");return;}
                choose("Следующий шаг",Arrays.copyOf(THEN,3),j->{prefs.edit().putString(key,tail+j).apply();sequence();});
            }else{
                if(i==1&&!tail.isEmpty())prefs.edit().putString(key,tail.substring(0,tail.length()-1)).apply();
                if(i==2)prefs.edit().putBoolean("resume"+slot,!resume).apply();
                sequence();
            }
        })).setNegativeButton("Закрыть",null).show();
    }
    void load(int n){
        slot=n;int value=prefs.getInt("draft"+slot,prefs.getInt("rule"+slot,0));
        try{
            RuleFile rule=new RuleFile(value,prefs.getInt("else"+n,0));
            when=rule.when;parameter=rule.parameter;condition=rule.condition;task=rule.task;
            section=rule.section;otherwise=rule.alternate;
        }catch(java.io.IOException bad){
            when=parameter=condition=task=section=otherwise=0;
            status.setText("Ошибка чтения сценария");
        }
        render();
    }
    void render(){
        String state="новый";
        if(prefs.contains("draft"+slot))state="выключен";
        else if(prefs.contains("rule"+slot)){
            boolean saved=prefs.getInt("rule"+slot,-1)==current().code&&prefs.getInt("else"+slot,0)==otherwise;
            state=saved?"сохранён":"изменён";
        }
        slotButton.setText(Sequences.name(prefs,slot)+"   •   "+state+"     ▾");
        graph.set(RuleFile.trigger(when,parameter),IF[condition],task==3?Section.values()[section].label:THEN[task],
            condition==0?null:ELSE[otherwise]);
        swap.setVisibility(condition!=0&&otherwise!=0&&task!=3?android.view.View.VISIBLE:android.view.View.GONE);
    }
    private boolean checkBluetooth(){
        if(!current().bluetooth()||RuleSignal.permission(this))return true;
        status.setText("Для проверки Bluetooth разрешите доступ к устройствам поблизости и повторите действие.");
        requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT},34);return false;
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==34)status.setText(RuleSignal.permission(this)?"Доступ получен. Повторите действие.":"Нет доступа к Bluetooth. Сценарий не изменён.");
    }
    void save(){
        if(!checkBluetooth())return;
        int code=current().code;
        SharedPreferences.Editor edit=prefs.edit();
        if(when==0){
            getSystemService(JobScheduler.class).cancel(BASE+slot);RuleJob.clearState(edit,slot);
        }else if(!RuleJob.schedule(this,slot,code)){
            status.setText(BackgroundPage.paused(this,0)?"Возобновите сценарии в разделе «Фоновая работа»":"Android отклонил расписание");return;
        }
        edit.remove("draft"+slot).putInt("rule"+slot,code).putInt("else"+slot,otherwise).apply();render();
        status.setText(when>=RuleFile.CLOCK?"Сохранено. Проверка примерно раз в 15 минут, короткие изменения можно пропустить.":"Сценарий сохранён");
    }
    void run(){
        if(!checkBluetooth())return;
        int id=slot,c=condition,t=task,alt=otherwise;Section target=Section.values()[section];
        work(()->RuleJob.evaluate(this,id,c,t,alt),message->{
            status.setText(message);
            if(t==3&&(message.equals("Условие выполнено")||message.startsWith("1. Условие выполнено"))&&modules.contains(target))startActivity(new Intent(this,target.screen));
        });
    }
}
