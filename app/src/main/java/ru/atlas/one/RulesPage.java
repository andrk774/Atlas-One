package ru.atlas.one;

import android.app.job.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import ru.tools.*;

public final class RulesPage extends SheetPage {
    static final int BASE=260100;
    static final String[] WHEN={"Вручную","Примерно каждые 30 минут","Примерно каждые 6 часов","Примерно раз в сутки",
        "Ежедневно в заданное время","Заряд снизился до","Заряд вырос до","Подключение к Wi-Fi","Отключение от Wi-Fi",
        "Bluetooth включён","Bluetooth выключен","Подключено аудио Bluetooth · A2DP","Отключено аудио Bluetooth · A2DP"};
    static final int[] MINUTES={0,30,360,1440,15,15,15,15,15,15,15,15,15};
    static final String[] IF={"Всегда","Подключён Wi-Fi","Идёт зарядка","Заряд не ниже 50%","Wi-Fi и зарядка",
        "Включён Bluetooth","Выключен Bluetooth","Подключено аудио Bluetooth · A2DP","Нет подключения к Wi-Fi","Заряд выше 50%"};
    static final String[] THEN={"Записать состояние телефона","Проверить версии файлов","Сохранить настройки рабочего стола","Открыть раздел"};
    static final String[] ELSE={"Пропустить",THEN[0],THEN[1],THEN[2]};
    private int slot,when,parameter,condition,task,section,otherwise;
    private RuleGraph graph;
    private SharedPreferences prefs;
    private TextView slotButton,swap;
    private String name,tail,extra,pendingExport;
    private boolean resume,any;
    private RuleFile saved;
    private final Map<Integer,RuleFile> edits=new HashMap<>();
    static boolean matches(int type,boolean wifi,boolean power,int battery){
        return Boolean.TRUE.equals(new RuleSignal(battery,power,wifi,null,null).condition(type));
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("atlas.rules",0);
        showPage("Мои сценарии","Нажмите на блок, чтобы изменить его. Android проверяет время и изменения состояния примерно раз в 15 минут. Возможны задержки.");
        slotButton=action("",()->choose("Сценарий",slots(),this::load));
        graph=new RuleGraph(this,this::pickTrigger,this::pickConditions,this::pickAction,
                ()->choose("Иначе",ELSE,i->{otherwise=i;render();}));
        page.addView(graph,-1,-2);
        action("Название и последовательность",this::sequence);
        action("Три ближайших запуска",()->info("Расписание",Sequences.next(current(),java.time.ZonedDateTime.now(),
            !prefs.contains("draft"+slot)&&prefs.getInt("rule"+slot,-1)==current().code?prefs.getLong("due"+slot,0):0)));
        action("Пошаговая проверка",()->{
            RuleFile rule=current();RuleSignal now=RuleSignal.read(this,rule.bluetooth());
            showDebug(rule,now,now,false);
        });
        action("Проверить на примере",this::example);
        swap=action("Поменять ветви местами",this::swapBranches);
        action("Предпросмотр без запуска",()->info("Обе ветви сценария",current().description()+"\n\nДействия не выполнялись."));
        action("▷   Выполнить сейчас",this::run);
        action("Сохранить сценарий",this::save);
        action("Отменить изменения",this::discard);
        action("Экспорт сценария",()->transfer(true));
        action("Импорт сценария",()->transfer(false));
        action("История запусков",()->new FieldDialog(this).setTitle("История").setMessage(prefs.getString("log","Пока нет записей")).show());
        action("Удалить сценарий",()->confirm("Удалить сценарий?",slotButton.getText().toString(),()->{
            getSystemService(JobScheduler.class).cancel(BASE+slot);
            SharedPreferences.Editor edit=prefs.edit().remove("draft"+slot).remove("rule"+slot).remove("else"+slot);
            RuleJob.clearState(edit,slot);
            edit.remove("name"+slot).remove("tail"+slot).remove("resume"+slot).remove("extra"+slot).remove("any"+slot).apply();
            edits.remove(slot);load(slot);
        }));
        action("Вернуть настройки рабочего стола",()->confirm("Восстановить настройки?","Будет применена последняя локальная копия.",()->{
            try{RuleJob.restore(this);status.setText("Откройте главный экран заново");}catch(java.io.IOException e){status.setText(e.getMessage());}
            catch(Exception e){status.setText("Нет доступной копии");}
        }));
        action("Зашифрованная копия настроек",()->startActivity(new Intent(this,SettingsTransfer.class)));
        if(state!=null){
            pendingExport=state.getString("export");
            for(int i=0;i<Sequences.MAX;i++)if(state.containsKey("edit"+i)){
                try{edits.put(i,RuleFile.read(state.getString("edit"+i)));}
                catch(IOException bad){status.setText("Не удалось восстановить правки");}
            }
        }
        load(state==null?0:state.getInt("slot"));
    }
    @Override protected void onResume(){
        super.onResume();
        // Settings may have been restored while this activity was paused.
        load(slot);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putInt("slot",slot);b.putString("export",pendingExport);
        for(Map.Entry<Integer,RuleFile> e:edits.entrySet())b.putString("edit"+e.getKey(),e.getValue().json());
    }
    void choose(String name,String[] choices,java.util.function.IntConsumer action){
        new FieldDialog(this).setTitle(name).setItems(choices,(d,i)->action.accept(i)).show();
    }
    RuleFile current(){
        try{return new RuleFile(RuleFile.encode(when,parameter,condition,task,section),otherwise,name,tail,resume,extra,any);}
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
    private void pickAction(){
        choose("Тогда",when==0?THEN:Arrays.copyOf(THEN,3),n->{
            if(n!=3){task=n;render();return;}
            Section[] modules=Arrays.stream(Section.values()).filter(s->RuleJob.visible(this,s)).toArray(Section[]::new);
            if(modules.length==0){status.setText("Нет видимых разделов");return;}
            choose("Раздел",Arrays.stream(modules).map(s->s.label).toArray(String[]::new),
                j->{section=modules[j].ordinal();task=3;render();});
        });
    }
    private void pickConditions(){
        String[] choices=Arrays.copyOf(IF,IF.length+1);
        choices[IF.length]="Несколько условий • Все / Любое";
        choose("Если",choices,n->{
            if(n==IF.length)choose("Как проверить условия",new String[]{"Все","Любое"},mode->group(mode==1));
            else{condition=n;any=false;extra="";render();}
        });
    }
    private void group(boolean useAny){
        String[] options=Arrays.copyOfRange(IF,1,IF.length);
        boolean[] checked=new boolean[options.length];
        for(char id:current().tests().toCharArray())if(id!='0')checked[id-'1']=true;
        new FieldDialog(this).setTitle(useAny?"Любое из условий":"Все условия")
            .setMultiChoiceItems(options,checked,(d,i,on)->checked[i]=on)
            .setPositiveButton("Выбрать",(d,i)->{
                StringBuilder ids=new StringBuilder();
                for(int j=0;j<checked.length;j++)if(checked[j])ids.append(j+1);
                if(ids.length()==0){status.setText("Выберите хотя бы одно условие");return;}
                condition=ids.charAt(0)-'0';extra=ids.substring(1);any=useAny&&!extra.isEmpty();render();
            }).setNegativeButton("Отмена",null).show();
    }
    void swapBranches(){
        if(!tail.isEmpty()||task==3||otherwise==0||condition==0){
            info("Обмен недоступен","В «Иначе» можно поместить только одно действие без открытия раздела. Все шаги оставлены на месте.");
            return;
        }
        int previous=task;task=otherwise-1;otherwise=previous+1;render();
    }
    String[] slots(){
        int size=7;
        for(int i=6;i<Sequences.MAX;i++)
            if(edits.containsKey(i)||prefs.contains("rule"+i)||prefs.contains("name"+i)||prefs.contains("draft"+i)||prefs.contains("tail"+i))
                size=Math.min(Sequences.MAX,i+2);
        String[] out=new String[size];
        for(int i=0;i<out.length;i++)out[i]=edits.containsKey(i)?edits.get(i).name+" • не сохранён":
            Sequences.name(prefs,i)+(prefs.contains("draft"+i)?" • черновик":prefs.contains("rule"+i)?" • активен":"");
        return out;
    }
    void info(String title,String text){new FieldDialog(this).setTitle(title).setMessage(text).setPositiveButton("Закрыть",null).show();}
    void sequence(){
        List<String> items=new ArrayList<>();
        items.add("Название • "+name);items.add(current().policy());items.add("1. "+current().first());
        for(int i=0;i<tail.length();i++)items.add((i+2)+". "+THEN[tail.charAt(i)-'0']);
        if(tail.length()<11)items.add("Добавить шаг");
        choose("Шаги «Тогда» • до 12",items.toArray(new String[0]),n->{
            if(n==0){
                EditText input=new EditText(this);Fields.label(input,"Имя сценария");input.setSingleLine();
                input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(48)});
                input.setText(name);input.setSelectAllOnFocus(true);
                new FieldDialog(this).setTitle("Имя сценария").setView(input).setPositiveButton("Готово",(d,i)->
                        editSequence(input.getText().toString().trim(),tail,resume)).setNegativeButton("Отмена",null).show();
            }else if(n==1)editSequence(name,tail,!resume);
            else if(n==2)pickAction();
            else{
                int at=n-3;
                boolean adding=at==tail.length();
                String[] options=Arrays.copyOf(THEN,adding?3:4);
                if(!adding)options[3]="Удалить шаг";
                choose("Шаг "+(at+2),options,j->{
                    String updated=tail.substring(0,at)+(j==3?"":String.valueOf(j))+tail.substring(adding?at:at+1);
                    editSequence(name,updated,resume);
                });
            }
        });
    }
    void editSequence(String value,String steps,boolean onError){
        if(!Sequences.valid("name"+slot,value)){status.setText("Введите название");return;}
        if(!Sequences.valid("tail"+slot,steps)){status.setText("Не более 12 действий");return;}
        name=value;tail=steps;resume=onError;render();
        status.setText(current().policy()+". Чтобы применить правки, сохраните сценарий.");
    }
    void load(int n){
        try{saved=RuleFile.load(prefs,n);}
        catch(IOException|ClassCastException bad){
            status.setText("Ошибка чтения сценария");
            if(saved!=null)return;
            // A corrupt first slot must not leak its fields into another rule.
            saved=RuleFile.blank(n);
        }
        slot=n;
        RuleFile rule=edits.getOrDefault(n,saved);
        when=rule.when;parameter=rule.parameter;condition=rule.condition;task=rule.task;
        section=rule.section;otherwise=rule.alternate;
        name=rule.name;tail=rule.tail;resume=rule.resume;extra=rule.extra;any=rule.any;
        render();
    }
    void discard(){
        edits.remove(slot);load(slot);status.setText("Изменения отменены");
    }
    void render(){
        RuleFile rule=current();
        if(rule.same(saved))edits.remove(slot);else edits.put(slot,rule);
        String state=edits.containsKey(slot)?"не сохранён":prefs.contains("draft"+slot)?"выключен":
            prefs.contains("rule"+slot)?"сохранён":"новый";
        slotButton.setText(name+"   •   "+state+"     ▾");
        graph.set(RuleFile.trigger(when,parameter),rule.conditionLabel(),rule.first()+Sequences.describe(tail),
            condition==0?null:ELSE[otherwise]);
        swap.setVisibility(condition!=0&&otherwise!=0?android.view.View.VISIBLE:android.view.View.GONE);
    }
    private void example(){
        choose("Входные данные",new String[]{"Заряд снизился до 15 %","Отключение Wi-Fi","Гарнитура подключена",
                "Гарнитура отключена","Заряд вырос до 95 %","Подключение Wi-Fi",
                "Wi-Fi и зарядка, заряд 75 %","Нет Wi-Fi, идёт зарядка, заряд 50 %","Сеть неизвестна, идёт зарядка, заряд 75 %"},i->{
            RuleSignal before=new RuleSignal(i==4?10:100,i==4,i!=5,i==3,i==3);
            RuleSignal after;
            if(i>=6)after=new RuleSignal(i==7?50:75,true,i==8?null:i==6,null,null);
            else after=new RuleSignal(i==0?15:i==4?95:100,i==4,i!=1,i==2,i==2);
            showDebug(current(),before,after,i<6);
        });
    }
    private void showDebug(RuleFile rule,RuleSignal before,RuleSignal after,boolean event){
        String trace=Sequences.debug(rule,before,after,event);
        if(rule.task==3&&Boolean.TRUE.equals(rule.matches(after))&&!RuleJob.visible(this,Section.values()[rule.section]))
            trace+="\nОткрытие будет пропущено • раздел скрыт на рабочем столе.";
        info("Пошаговая проверка",trace);
    }
    private static final int EXPORT=41,IMPORT=42;
    private void transfer(boolean out){
        choose(out?"Экспорт сценария":"Импорт сценария",new String[]{"Файл JSON","Текст JSON"},i->{
            if(i==0){
                Intent intent=new Intent(out?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
                    .setType(out?"application/json":"*/*").addCategory(Intent.CATEGORY_OPENABLE);
                if(out){
                    pendingExport=current().json();
                    intent.putExtra(Intent.EXTRA_TITLE,"Atlas-rule.json");
                }
                startActivityForResult(intent,out?EXPORT:IMPORT);
            }else{
                EditText input=new EditText(this);
                if(out){
                    input.setText(current().json());input.setSelectAllOnFocus(true);
                    new FieldDialog(this).setTitle("Скопируйте сценарий").setView(input).setNegativeButton("Закрыть",null).show();
                }else{
                    Fields.label(input,"Вставьте JSON сценария");
                    new FieldDialog(this).setTitle("Импорт сценария").setView(input).setNegativeButton("Отмена",null)
                        .setPositiveButton("Проверить",(d,j)->{
                            try{previewImport(RuleFile.read(input.getText().toString()));}
                            catch(IOException bad){status.setText(bad.getMessage());}
                        }).show();
                }
            }
        });
    }
    private void previewImport(RuleFile rule){
        confirm("Новый сценарий",rule.preview(),()->{
            try{load(rule.add(prefs,edits.keySet()));status.setText("Выключен до сохранения");}
            catch(IOException bad){status.setText(bad.getMessage());}
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT&&request!=IMPORT)return;
        String json=pendingExport;pendingExport=null;
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        android.net.Uri uri=data.getData();
        if(request==EXPORT)work(()->{
            if(json==null)throw new IOException("Повторите экспорт сценария");
            RestoreTrial.requireEmpty(getContentResolver(),uri);
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException("Не удалось создать файл");
                out.write(json.getBytes(StandardCharsets.UTF_8));
            }
            return "Сценарий сохранён в файл";
        },status::setText);
        else work(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Файл недоступен");
                return RuleFile.read(in);
            }
        },this::previewImport);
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
        }else if(!RuleJob.schedule(this,slot,code,edit)){
            status.setText(BackgroundPage.paused(this,0)?"Возобновите сценарии в разделе «Фоновая работа»":"Android отклонил расписание");return;
        }
        saved=current();saved.write(edit,slot,false).apply();render();
        status.setText(when>=RuleFile.CLOCK?"Сохранено. Проверка примерно раз в 15 минут, короткие изменения можно пропустить.":"Сценарий сохранён");
    }
    void run(){
        if(edits.containsKey(slot)||prefs.contains("draft"+slot)||!prefs.contains("rule"+slot)){
            info("Сначала сохраните сценарий","Для проверки без действий выберите «Пошаговая проверка».");return;
        }
        if(!checkBluetooth())return;
        int id=slot;RuleFile rule=saved;
        work(()->RuleJob.evaluate(this,id,rule),result->{
            status.setText(result.message);
            Section target=result.open;
            if(target==null)return;
            if(!RuleJob.visible(this,target)){status.setText("Раздел «"+target.label+"» скрыт на рабочем столе");return;}
            try{startActivity(new Intent(this,target.screen));}
            catch(ActivityNotFoundException|SecurityException blocked){status.setText("Раздел недоступен • "+target.label);}
        });
    }
}
