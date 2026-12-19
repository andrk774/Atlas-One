package ru.atlas.one;

import android.app.job.*;
import android.content.*;
import android.net.*;
import android.os.*;
import android.widget.*;
import java.util.*;
import ru.tools.*;

public final class RulesPage extends SheetPage {
    static final int BASE=260100;
    static final String[] WHEN={"Вручную","Примерно каждые 30 минут","Примерно каждые 6 часов","Примерно раз в сутки"};
    static final int[] MINUTES={0,30,360,1440};
    static final String[] IF={"Всегда","Подключён Wi-Fi","Идёт зарядка","Заряд не ниже 50%","Wi-Fi и зарядка"};
    static final String[] THEN={"Записать состояние телефона","Проверить версии файлов","Сохранить настройки рабочего стола","Открыть раздел"};
    static final String[] ELSE={"Пропустить",THEN[0],THEN[1],THEN[2]};
    private int slot,when,condition,task,section,otherwise;
    private TextView alternate;
    private SharedPreferences prefs;
    private TextView slotButton,trigger,test,operation;
    private final List<Section> modules=new ArrayList<>();
    static boolean matches(int type,boolean wifi,boolean power,int battery){
        switch(type){case 0:return true;case 1:return wifi;case 2:return power;case 3:return battery>=50;case 4:return wifi&&power;default:return false;}
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("atlas.rules",0);
        showPage("Мои сценарии","Выберите условие и действие. Android может отложить запуск для экономии заряда. Расписание сохраняется при перезагрузке.");
        for(Section s:Section.values())if(!getSharedPreferences("atlas.one.launcher",0).getBoolean("hide."+s.name(),false))modules.add(s);
        slotButton=action("",()->choose("Сценарий",new String[]{"1","2","3","4","5","6"},this::load));
        trigger=choiceRow("Когда",()->choose("Когда",WHEN,n->{when=n;if(n>0&&task==3)task=0;render();}));
        test=choiceRow("Если",()->choose("Если",IF,n->{condition=n;render();}));
        operation=choiceRow("Тогда",()->choose("Тогда",when==0?THEN:Arrays.copyOf(THEN,3),n->{
            if(n!=3){task=n;render();return;}
            choose("Раздел",modules.stream().map(s->s.label).toArray(String[]::new),j->{section=modules.get(j).ordinal();task=3;render();});
        }));
        alternate=choiceRow("Иначе",()->choose("Иначе",ELSE,i->{otherwise=i;render();}));
        action("Предпросмотр без запуска",()->new FieldDialog(this).setTitle("Обе ветви сценария")
            .setMessage("Если · "+IF[condition]+"\n\nТогда · "+(task==3?Section.values()[section].label:THEN[task])+
                "\n\nИначе · "+(condition==0?"Не используется":ELSE[otherwise])+"\n\nДействия не выполнялись.").show());
        action("▷   Выполнить сейчас",this::run);
        action("Сохранить сценарий",this::save);
        action("Экспорт сценария",()->{
            try{
                EditText out=new EditText(this);out.setText(new RuleFile(when*10000+condition*1000+task*100+section,otherwise).json());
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
            prefs.edit().remove("draft"+slot).remove("rule"+slot).remove("else"+slot).apply();load(slot);
        }));
        action("Вернуть настройки рабочего стола",()->confirm("Восстановить настройки?","Будет применена последняя локальная копия.",()->{
            try{RuleJob.restore(this);status.setText("Откройте главный экран заново");}catch(Exception e){status.setText("Нет доступной копии");}
        }));
        action("Зашифрованная копия настроек",()->startActivity(new Intent(this,SettingsTransfer.class)));
        load(state==null?0:state.getInt("slot"));
        if(state!=null){when=state.getInt("when");condition=state.getInt("condition");task=state.getInt("task");
            section=state.getInt("section");otherwise=state.getInt("otherwise");render();}
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putInt("slot",slot);b.putInt("when",when);b.putInt("condition",condition);
        b.putInt("task",task);b.putInt("section",section);b.putInt("otherwise",otherwise);
    }
    void choose(String name,String[] choices,java.util.function.IntConsumer action){
        new FieldDialog(this).setTitle(name).setItems(choices,(d,i)->action.accept(i)).show();
    }
    void load(int n){
        slot=n;otherwise=prefs.getInt("else"+n,0);int value=prefs.getInt("rule"+slot,prefs.getInt("draft"+slot,0));
        when=value/10000;condition=value/1000%10;task=value/100%10;section=value%100;render();
    }
    void render(){
        slotButton.setText("Сценарий "+(slot+1)+(prefs.contains("draft"+slot)?"   •   выключен":prefs.contains("rule"+slot)?"   •   сохранён":"   •   новый")+"     ▾");
        trigger.setText(WHEN[when]);
        test.setText(IF[condition]);
        ((android.view.View)alternate.getParent().getParent()).setVisibility(condition==0?android.view.View.GONE:android.view.View.VISIBLE);
        alternate.setText(ELSE[otherwise]);
        operation.setText(task==3?Section.values()[section].label:THEN[task]);
    }
    void save(){
        int code=when*10000+condition*1000+task*100+section;
        JobScheduler scheduler=getSystemService(JobScheduler.class);
        if(when==0)scheduler.cancel(BASE+slot);
        else if(!RuleJob.schedule(this,slot,code)){status.setText("Android отклонил расписание");return;}
        prefs.edit().remove("draft"+slot).putInt("rule"+slot,code).putInt("else"+slot,otherwise).apply();render();status.setText("Сценарий сохранён");
    }
    void run(){
        int id=slot,c=condition,t=task;Section target=Section.values()[section];
        work(()->RuleJob.evaluate(this,id,c,t,otherwise),message->{
            status.setText(message);
            if(t==3&&message.equals("Условие выполнено")&&modules.contains(target))startActivity(new Intent(this,target.screen));
        });
    }
}
