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
    private String name,tail,extra,pendingExport,room="";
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
        action("Найти сценарий по действию",this::searchByAction);
        action("Даты без автозапуска",this::excludeDays);
        action("История редакций",this::versions);
        action("Привязать комнату · Свет",this::chooseRoom);
        action("Подпись условия",this::conditionName);
        action("Наборы действий",this::groups);
        action("Прогноз на неделю",this::forecast);
        action("Подтверждение автозапуска",this::ask);
        action("Уведомления о свободном месте",this::storage);
        action("Ограничения фоновой работы",()->info("Состояние системы",LocalHealth.background(this)));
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
            edit.remove("versions."+slot).remove("exclude."+slot).remove("name"+slot).remove("tail"+slot).remove("resume"+slot).remove("extra"+slot).remove("any"+slot).apply();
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
        int request=getIntent().getIntExtra("approve",-1);
        if(request>=0&&request<Sequences.MAX){
            String nonce=getIntent().getStringExtra("nonce");
            if(!ScheduleTools.valid(prefs,request,nonce,false)){status.setText("Срок истёк или настройки изменились");return;}
            load(request);
            RuleFile asked=saved;
            new FieldDialog(this).setTitle("Разрешить запуск?").setMessage(saved.description())
              .setNegativeButton("Отклонить",(d,i)->ScheduleTools.valid(prefs,request,nonce,true))
              .setPositiveButton("Запустить",(d,i)->{
                if(slot==request&&asked.same(saved)&&ScheduleTools.valid(prefs,request,nonce,true)&&!BackgroundPage.paused(this,0))run();
                else status.setText("Подтверждение устарело или сценарии на паузе");
              }).show();
        }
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
        try{return new RuleFile(RuleFile.encode(when,parameter,condition,task,section),otherwise,name,tail,resume,extra,any,task==3&&section==Section.LIGHT.ordinal()?room:"");}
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
            if(n!=3){room="";task=n;render();return;}
            Section[] modules=Arrays.stream(Section.values()).filter(s->RuleJob.visible(this,s)).toArray(Section[]::new);
            if(modules.length==0){status.setText("Нет видимых разделов");return;}
            choose("Раздел",Arrays.stream(modules).map(s->s.label).toArray(String[]::new),
                j->{section=modules[j].ordinal();if(modules[j]!=Section.LIGHT)room="";task=3;render();});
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
        room=rule.room;name=rule.name;tail=rule.tail;resume=rule.resume;extra=rule.extra;any=rule.any;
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
        String note=prefs.getString("label."+slot,"");
        graph.set(RuleFile.trigger(when,parameter),(note.isEmpty()?"":note+" · ")+rule.conditionLabel(),rule.first()+Sequences.describe(tail),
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
    private boolean missingRoom(RuleFile rule){
        return !rule.room.isEmpty()&&!ru.volna.LightActivity.localRooms(this).contains(rule.room);
    }
    private void chooseRoom(){
        if(task!=3||section!=Section.LIGHT.ordinal()){
            info("Комнаты освещения","Выберите ручной запуск и действие «Открыть раздел» → «Свет». Команды лампам автоматически не отправляются.");return;
        }
        List<String> options=ru.volna.LightActivity.localRooms(this);
        options.add(0,"Без привязки");
        choose("Комната для открытия",options.toArray(new String[0]),i->{room=i==0?"":options.get(i);render();status.setText("Сохраните сценарий для применения");});
    }
    private void previewImport(RuleFile rule){
        confirm("Новый сценарий",rule.preview()+(missingRoom(rule)?"\nКомната отсутствует. Сохранится отключённый черновик. Выберите «Привязать комнату · Свет».":""),()->{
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
    private void searchByAction(){
        EditText entry=new EditText(Fields.light(this));
        entry.setSingleLine();entry.setHint("Например, сохранить настройки");
        new FieldDialog(this).setTitle("Поиск по названию и шагам").setView(entry).setNegativeButton("Отмена",null)
            .setPositiveButton("Найти",(d,k)->{
                List<Integer> matches=RuleArchive.find(prefs,entry.getText().toString());
                if(matches.isEmpty()){status.setText("Совпадений нет");return;}
                choose("Найдено • "+matches.size(),matches.stream().map(i->Sequences.name(prefs,i)).toArray(String[]::new),i->load(matches.get(i)));
            }).show();
    }
    private void excludeDays(){
        int id=slot;
        if(!prefs.contains("rule"+id)&&!prefs.contains("draft"+id)){info("Сохраните сценарий","Календарь доступен после первого сохранения.");return;}
        String key="exclude."+id;
        Set<String> original=new TreeSet<>(prefs.getStringSet(key,Collections.emptySet()));
        EditText value=new EditText(Fields.light(this));
        value.setText(String.join("\n",original));value.setHint("ГГГГ-ММ-ДД");
        new FieldDialog(this).setTitle("Даты без автозапуска").setMessage("Одна дата в строке по местному времени. Ручной запуск доступен. Очистите поле, чтобы убрать исключения.")
            .setView(value).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,n)->{
                Set<String> next=new TreeSet<>();
                try{
                    for(String line:value.getText().toString().split("\\s+"))if(!line.isEmpty())next.add(java.time.LocalDate.parse(line).toString());
                    if(next.size()>366)throw new IllegalArgumentException();
                }catch(Exception bad){status.setText("Используйте формат ГГГГ-ММ-ДД, до 366 дат. Настройки сохранены без изменений.");return;}
                prefs.edit().putStringSet(key,next).apply();
                status.setText("Дат без автозапуска • "+next.size());
            }).show();
    }
    void versions(){
        int id=slot;
        try{
            org.json.JSONArray history=new org.json.JSONArray(prefs.getString("versions."+id,"[]"));
            if(history.length()==0){info("Редакции","После изменения сохранённого сценария здесь останутся до десяти предыдущих редакций.");return;}
            String[] labels=new String[history.length()];
            for(int i=0;i<labels.length;i++)labels[i]=(i+1)+" · "+java.text.DateFormat.getDateTimeInstance().format(new Date(history.getJSONObject(i).getLong("time")));
            choose("Сохранённые редакции",labels,i->{
                try{
                    RuleFile previous=RuleFile.read(history.getJSONObject(i).getString("json"));
                    RuleFile original=RuleFile.load(prefs,id);
                    confirm("Восстановить выключенную копию?","Сейчас\n"+original.description()+"\n\nВыбранная редакция\n"+previous.description()+"\n\nТекущая редакция останется в истории. Несохранённые правки исчезнут.",()->{
                        try{
                            if(!original.same(RuleFile.load(prefs,id))){status.setText("Сценарий изменился. Повторите выбор.");return;}
                            SharedPreferences.Editor editor=prefs.edit();
                            RuleArchive.remember(prefs,editor,id,original);
                            RuleJob.clearState(editor,id);
                            previous.write(editor,id,true).apply();
                            getSystemService(JobScheduler.class).cancel(BASE+id);
                            edits.remove(id);load(id);status.setText("Восстановлено. Сценарий выключен до сохранения.");
                        }catch(Exception ex){status.setText("Не удалось восстановить редакцию");}
                    });
                }catch(Exception ex){status.setText("Редакция недоступна");}
            });
        }catch(Exception ex){status.setText("История недоступна");}
    }
    private void conditionName(){
        EditText box=new EditText(Fields.light(this));box.setSingleLine();box.setText(prefs.getString("label."+slot,""));
        new FieldDialog(this).setTitle("Подпись условия").setView(box).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,i)->{
            String text=box.getText().toString().trim();
            if(text.length()>48){status.setText("Подпись не должна превышать 48 символов");return;}
            prefs.edit().putString("label."+slot,text).apply();render();
        }).show();
    }
    private void groups(){
        choose("Наборы действий",new String[]{"Набор 1","Набор 2","Набор 3"},n->{
            String key="group."+n,steps=prefs.getString(key,"");
            if(!Sequences.valid("tail0",steps))return;
            StringBuilder b=new StringBuilder("Вставляется независимая копия. Изменение набора не меняет сохранённые сценарии.");
            for(char step:steps.toCharArray())b.append((char)10).append(THEN[step-48]);
            new FieldDialog(this).setTitle("Набор "+(n+1)).setMessage(b.toString()).setNegativeButton("Закрыть",null)
              .setPositiveButton("Добавить",(d,i)->{
                 if(steps.isEmpty()||!Sequences.valid("tail0",tail+steps)){status.setText("Пустой набор или больше 12 действий");return;}
                 tail+=steps;render();
              }).setNeutralButton("Записать текущие",(d,i)->{
                 if(!Sequences.valid("tail0",task+tail)){status.setText("Набор вмещает до 11 фоновых действий");return;}
                 prefs.edit().putString(key,task+tail).apply();status.setText("Набор сохранён");
              }).show();
        });
    }
    private void forecast(){
        choose("Тестовое событие на 7 дней",new String[]{"Wi-Fi включён, зарядка, 80 %","Нет сети, без зарядки, 10 %"},n->{
            RuleSignal hi=new RuleSignal(80,true,true,true,true),lo=new RuleSignal(10,false,false,false,false);
            info("Прогноз без запуска",ScheduleTools.week(prefs,java.time.LocalDate.now(),n==0?lo:hi,n==0?hi:lo,java.time.ZoneId.systemDefault()));
        });
    }
    private void notifications(){
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},774);
    }
    private void ask(){
        String key="ask."+slot;boolean now=prefs.getBoolean(key,false);
        new FieldDialog(this).setTitle(now?"Подтверждение включено":"Подтверждение выключено")
          .setMessage("Перед автоматическим выполнением всей цепочки запрашивать подтверждение на 5 минут. Без ответа действия пропускаются.")
          .setNegativeButton("Закрыть",null).setPositiveButton(now?"Выключить":"Включить",(d,i)->{
              prefs.edit().putBoolean(key,!now).remove("nonce."+slot).apply();if(!now)notifications();
          }).show();
    }
    private void storage(){
        choose("Место · до перезагрузки Android",new String[]{"Предупредить ниже 2 ГиБ, повтор после 3 ГиБ","Ниже 5 ГиБ, повтор после 7 ГиБ","Отключить"},k->{
            boolean ok=StorageWatch.schedule(this,k==0?2:k==1?5:0,k==0?3:7);
            if(k!=2&&ok)notifications();
            status.setText(ok?k==2?"Контроль места отключён":"Проверка примерно раз в 15 минут":"Система отклонила расписание");
        });
    }
    void save(){
        String collision=ScheduleTools.overlapping(prefs,slot,current());
        if(!collision.isEmpty()){
            new FieldDialog(this).setTitle("Расписания пересекаются").setMessage(collision+"Порядок запуска в Android не гарантирован. Разнесите задачи по времени.")
              .setNegativeButton("Изменить время",(d,i)->pickTrigger()).setPositiveButton("Сохранить",(d,i)->saveChecked()).show();return;
        }
        saveChecked();
    }
    private void saveChecked(){
        if(missingRoom(current())){info("Комната недоступна","Выберите существующую комнату или снимите привязку. Черновик сохранён.");return;}
        String warning=RuleArchive.conflict(current());
        if(!warning.isEmpty()){info("Несовместимые условия",warning);return;}
        if(!checkBluetooth())return;
        int code=current().code;
        SharedPreferences.Editor edit=prefs.edit();
        if(when==0){
            getSystemService(JobScheduler.class).cancel(BASE+slot);RuleJob.clearState(edit,slot);
        }else if(!RuleJob.schedule(this,slot,code,edit,current())){
            status.setText(BackgroundPage.paused(this,0)?"Возобновите сценарии в разделе «Фоновая работа»":"Android отклонил расписание");return;
        }
        if((prefs.contains("rule"+slot)||prefs.contains("draft"+slot))&&!current().same(saved))
            RuleArchive.remember(prefs,edit,slot,saved);
        saved=current();saved.write(edit,slot,false).apply();render();
        status.setText(when>=RuleFile.CLOCK?"Сохранено. Проверка примерно раз в 15 минут, короткие изменения можно пропустить.":"Сценарий сохранён");
    }
    void run(){
        if(edits.containsKey(slot)||prefs.contains("draft"+slot)||!prefs.contains("rule"+slot)){
            info("Сначала сохраните сценарий","Для проверки без действий выберите «Пошаговая проверка».");return;
        }
        if(!checkBluetooth())return;
        int id=slot;RuleFile rule=saved;
        if(missingRoom(rule)){info("Комната недоступна","Выберите «Привязать комнату · Свет» и сохраните изменения.");return;}
        work(()->RuleJob.evaluate(this,id,rule),result->{
            status.setText(result.message);
            Section target=result.open;
            if(target==null)return;
            if(!RuleJob.visible(this,target)){status.setText("Раздел «"+target.label+"» скрыт на рабочем столе");return;}
            try{
                Intent intent=new Intent(this,target.screen);
                if(target==Section.LIGHT&&!rule.room.isEmpty())intent.putExtra("atlas.local.room",rule.room);
                startActivity(intent);
            }
            catch(ActivityNotFoundException|SecurityException blocked){status.setText("Раздел недоступен • "+target.label);}
        });
    }
}
