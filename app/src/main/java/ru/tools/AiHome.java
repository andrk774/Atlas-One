package ru.tools;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import ru.atlas.one.Design;
import ru.atlas.one.R;
import static ru.tools.AiMemory.*;
import static ru.tools.AiNet.require;

public final class AiHome extends AiSurface {
    static final String[] NAMES={"ИИ-ассистент","Память","Интернет-исследователь","Аудит сайтов","ИИ-разработчик",
        "Автоматизация","Менеджер моделей","Менеджер навыков","MCP-серверы","История заданий","Настройки приватности"};
    static final String[] DESC={"","Заметки и поиск по проектам","Статьи, RSS и сравнение источников","SEO, GEO и доступность",
        "Обзор ZIP, правки и тесты","Сценарии с ручным запуском","Пять сервисов и выбор модели","Шаблоны для своих задач",
        "Каталог инструментов и ресурсов","Возврат к сохранённым результатам","История, сеть и срок хранения"};
    static final int[] ICONS={R.drawable.atlas_ai,R.drawable.atlas_book,R.drawable.atlas_map,R.drawable.atlas_scan,R.drawable.atlas_lab,
        R.drawable.atlas_light,R.drawable.bt_sliders,R.drawable.atlas_edit,R.drawable.bt_server,R.drawable.bt_clock,R.drawable.atlas_disk};
    static final String[] BUILTINS={"Краткая сводка","Сравнить аргументы","Найти ошибки","Подготовить тесты","Составить план"};
    static final String[] PROMPTS={"Составь краткую сводку по материалу.","Сравни аргументы и выдели неподтверждённые выводы.",
        "Проверь код на логические ошибки и предложи минимальные правки.","Составь исполняемые модульные тесты с проверками результата для кода.",
        "Составь план дальнейших действий по задаче."};
    static final int[] DAYS={1,7,30,90,0};
    static final String[] TERMS={"Сутки","7 дней","30 дней","90 дней","До ручной очистки"};
    static final String SKILL="Личный навык";
    int page=-1,source;
    String examples="",project="",draft="",query="",second="",markup="",url="",endpoint="",contents="",filename="Фрагмент";
    String previous,backupName,selection="",exportData;
    AiAudit last;
    AiDeveloper archive;
    final Map<String,String> edits=new HashMap<>();
    Runnable capture=()->{};
    Consumer<Uri> imported;
    EditText editor;
    int provider(){return prefs.getInt("provider",0);}
    String model(){return prefs.getString("model."+provider(),PanelAi.MODELS[provider()]);}
    int days(){return DAYS[prefs.getInt("term",2)];}
    boolean auto(){return prefs.getBoolean("auto",false);}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        open(-1);
        int ttl=days();
        StudioUI.submit(this,()->{
            try(AiMemory m=new AiMemory(this)){m.purge(ttl,System.currentTimeMillis());}
            catch(Exception ignored){runOnUiThread(()->{if(!isDestroyed())toast("Не удалось проверить срок хранения");});}
        });
    }
    @Override void back(){
        if(page<0){finish();return;}
        if(busy){toast("Завершается операция");return;}
        open(-1);
    }
    void open(int n){
        capture.run();capture=()->{};
        page=n;start(n<0?"Атлас AI":NAMES[n]);
        switch(n){
            case 0:assistant();break;
            case 1:memory(false);break;
            case 2:reader();break;
            case 3:audit();break;
            case 4:developer();break;
            case 5:automation();break;
            case 6:models();break;
            case 7:skills();break;
            case 8:servers();break;
            case 9:memory(true);break;
            case 10:privacy();break;
            default:home();
        }
    }
    void home(){
        hero(()->open(0));
        group("Рабочие инструменты");
        for(int i=1;i<NAMES.length;i++){
            if(i==6)group("Подключения и настройки");
            int index=i;
            int[] colors={p.accent,tone(0xff6a4bb0,0xffbca7ff),tone(0xff225fb5,0xff8abfff),
                tone(0xff006e60,0xff6ee0c2),tone(0xff984419,0xffffab84)};
            tile(ICONS[i],colors[i%5],NAMES[i],DESC[i],()->open(index));
        }
    }
    void output(String text){
        if(result==null){
            group("Результат");
            result=add(label("",15,p.ink,false),9);result.setTextIsSelectable(true);
            result.setLineSpacing(dp(3),1.05f);
            result.setBackground(Design.action(this,p.card,p.edge,p.accent,18));result.setPadding(dp(15),dp(15),dp(15),dp(15));
            button("Сохранить в памяти",false,()->save(project,NAMES[page],selection,result.getText().toString(),null));
            button("Экспортировать текст",false,()->export("Atlas-report.txt",result.getText().toString()));
            button("Продолжить с ассистентом",false,()->continueWith(result.getText().toString()));
        }
        result.setText(clip(text,60000));TextView target=result;
        scroll.post(()->scroll.smoothScrollTo(0,Math.max(0,target.getTop()-dp(55))));
    }
    void continueWith(String text){
        capture.run();capture=()->{};
        draft=clip(text,60000);open(0);
    }
    void save(String topic,String kind,String q,String answer,Runnable after){
        if((q+answer).trim().isEmpty()){toast("Введите текст");return;}
        if((topic.length()>100||q.length()>8000||answer.length()>18000)&&after==null){
            confirm("Сохранить фрагмент?","В памяти останутся начало запроса до 8 000 символов и ответ до 18 000 символов. Полный текст можно экспортировать.","Сохранить",
                ()->save(clip(topic,100),kind,clip(q,8000),clip(answer,18000),()->{}));return;
        }
        int ttl=days();
        work(()->{
            try(AiMemory mem=new AiMemory(this)){
                return mem.save(topic,kind,q,answer,System.currentTimeMillis(),ttl);
            }
        },id->{if(after!=null)after.run();toast("Сохранено в памяти");});
    }
    void task(String q,Callable<String> run,boolean remember){
        String topic=project,kind=NAMES[page];boolean history=auto()&&remember;
        int ttl=days();
        work(()->{
            String result=run.call();
            String note="";
            if(history){
                try(AiMemory m=new AiMemory(this)){
                    m.save(topic,kind,q,result,System.currentTimeMillis(),ttl);
                    note=q.length()>8000||result.length()>18000?"В истории сохранён фрагмент":"Добавлено в историю";
                }catch(Exception error){note="История недоступна. Сохраните результат в файл.";}
            }
            return new String[]{result,note};
        },response->{selection=q;output(response[0]);if(!response[1].isEmpty())toast(response[1]);});
    }
    void records(String q,String topic,boolean templates,Consumer<List<Note>> action){
        int ttl=days();
        work(()->{
            try(AiMemory mem=new AiMemory(this)){
                List<Note> all=mem.find(q,topic,ttl);all.removeIf(n->templates!=SKILL.equals(n.category));return all;
            }
        },action);
    }
    void assistant(){
        hint("Сводка и поиск работают на устройстве. Для ответа внешней модели нужно подтвердить отправку.");
        EditText topic=field("Проект",project,1);topic.setHint("Общий");
        EditText text=field("Задача или материал",draft,5);
        capture=()->{draft=text.getText().toString();project=val(topic);};
        button("Составить сводку",true,()->{
            capture.run();String q=val(text);
            task(q,()->{require(!q.isEmpty(),"Вставьте материал для сводки");return summary(q);},true);
        });
        button("Найти в памяти",false,()->{
            capture.run();String q=val(text);
            records(q,project,false,notes->{
                StringBuilder b=new StringBuilder();
                for(Note note:notes.subList(0,Math.min(5,notes.size())))b.append(note.category).append(" · ").append(stamp(note)).append("\n").append(summary(note.text())).append("\n\n");
                selection=q;output(b.length()>0?b.toString():"Подходящих записей нет");
            });
        });
        button("Выбрать навык",false,()->chooseSkill(val(text),text));
        button("Запомнить задачу",false,()->{capture.run();save(project,"Задача",draft,"",null);});
        int index=provider();String name=model();
        group(PanelAi.NAMES[index]);hint(name);
        EditText key=secret("Ключ сервиса · на один запрос");
        button("Проверить перед отправкой",false,()->{
            capture.run();String prompt=val(text),token=val(key);
            if(prompt.isEmpty()||token.isEmpty()){toast("Укажите задачу и ключ");return;}
            if(prompt.length()>16000){toast("Сократите запрос до 16 000 символов");return;}
            confirm("Отправить в "+PanelAi.NAMES[index]+"?",name+"\nВозможна оплата по тарифу сервиса.\n\n"+prompt,"Отправить",()->{
                key.setText("");task(prompt,()->AiNet.ask(index,name,token,prompt),true);
            });
        });
        button("Настроить модель",false,()->open(6));
    }
    void models(){
        hint("Ключ вводится в ассистенте. В памяти остаются только выбранный сервис и название модели.");
        int i=provider();
        picker("Сервис",PanelAi.NAMES,i,n->{prefs.edit().putInt("provider",n).apply();open(6);});
        EditText name=field("Идентификатор модели",model(),1);
        hint(PanelAi.BASES[i]);
        button("Сохранить и открыть ассистента",true,()->{
            if(val(name).isEmpty()){toast("Введите название модели");return;}
            prefs.edit().putString("model."+i,val(name)).apply();open(0);
        });
        button("Вернуть стандартное значение",false,()->name.setText(PanelAi.MODELS[i]));
    }
    String stamp(Note note){return DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(note.time));}
    void memory(boolean history){
        hint(history?(auto()?"Автосохранение включено":"Автосохранение выключено. Показаны записи, сохранённые вручную или ранее."):
            "Локальный поиск по словам и словарю близких понятий. Пустой запрос покажет все записи.");
        EditText topic=field("Проект",project,1);topic.setHint("Все проекты");
        EditText search=field("Поиск", "",1);
        LinearLayout entries=stack(false);
        Runnable refresh=()->records(val(search),val(topic),false,notes->fill(entries,notes,0));
        button("Показать записи",true,refresh);
        if(!history){
            EditText note=field("Новая заметка", "",3);
            button("Сохранить заметку",false,()->save(val(topic),"Заметка",val(note),"",()->{note.setText("");refresh.run();}));
        }
        button("Настройки приватности",false,()->open(10));
        capture=()->project=val(topic);
        add(entries,8);refresh.run();
    }
    void fill(LinearLayout entries,List<Note> notes,int offset){
        entries.removeAllViews();
        LinearLayout old=list;list=entries;
        int end=Math.min(notes.size(),offset+12);
        if(notes.isEmpty())hint("Здесь пока нет записей по запросу");
        else group("Записи "+(offset+1)+"–"+end+" из "+notes.size());
        for(int i=offset;i<end;i++){
            Note note=notes.get(i);
            tile(R.drawable.bt_paper,p.accent,note.category+" · "+stamp(note),
                (note.project.isEmpty()?"":note.project+"  /  ")+clip(summary(note.text()),105),()->detail(note));
        }
        if(offset>0)button("Предыдущие записи",false,()->fill(entries,notes,offset-12));
        if(end<notes.size())button("Дальше",false,()->fill(entries,notes,end));
        list=old;
        if(offset>0)scroll.post(()->scroll.smoothScrollTo(0,entries.getTop()));
    }
    void detail(Note note){
        int origin=page;
        capture.run();capture=()->{};
        start(note.category);hint(stamp(note)+"    "+note.project);
        TextView t=add(label(note.text(),15,p.ink,false),16);t.setTextIsSelectable(true);
        button("Продолжить задачу",true,()->{project=note.project;continueWith(note.text());});
        button("Экспортировать запись",false,()->export("Atlas-note.txt",note.text()));
        button("Удалить запись",false,()->erase(note.id,origin));
        button("Вернуться к записям",false,()->open(origin));
    }
    void erase(String id,int origin){
        confirm(id!=null?"Удалить запись?":"Очистить память?","Удаление без возможности отмены."+(id==null?" Включая личные навыки и историю.":""),"Удалить",()->work(()->{
            try(AiMemory m=new AiMemory(this)){m.forget(id);}return true;
        },ok->{open(origin);toast("Удалено");}));
    }
    void skills(){
        hint("Шаблоны добавляют инструкцию к тексту. Программы и команды не запускаются. Личные навыки хранятся в зашифрованной памяти с её сроком хранения.");
        picker("Встроенные шаблоны",BUILTINS,0,i->continueWith(PROMPTS[i]+"\n\n"+draft));
        EditText name=field("Имя навыка","",1),body=field("Инструкция с меткой {text}","",4);
        button("Сохранить шаблон",true,()->{
            if(val(name).isEmpty()||!val(body).contains("{text}")||val(body).length()>5000){toast("Нужны имя и инструкция до 5 000 знаков с меткой {text}");return;}
            save("",SKILL,val(name),val(body),()->open(7));
        });
        button("Мои шаблоны",false,()->records("","",true,notes->{
            String[] labels=new String[notes.size()];
            for(int i=0;i<labels.length;i++)labels[i]=notes.get(i).query;
            StudioUI.menu(this,"Мои шаблоны",labels,n->{
                Note saved=notes.get(n);
                StudioUI.menu(this,saved.query,new String[]{"Применить к задаче","Создать копию","Удалить"},k->{
                    if(k==0)continueWith(saved.result.replace("{text}",draft));
                    if(k==1){name.setText(saved.query);body.setText(saved.result);}
                    if(k==2)erase(saved.id,7);
                });
            });
        }));
    }
    void chooseSkill(String q,EditText text){
        records("","",true,notes->{
            List<String> labels=new ArrayList<>(Arrays.asList(BUILTINS));
            for(Note n:notes)labels.add(n.query);
            StudioUI.menu(this,"Выберите навык",labels.toArray(new String[0]),i->{
                String formatted=i<BUILTINS.length?PROMPTS[i]+"\n\n"+q:notes.get(i-BUILTINS.length).result.replace("{text}",q);
                if(formatted.length()>60000)toast("Слишком длинный запрос");else text.setText(formatted);
            });
        });
    }
    void privacy(){
        hint("Содержимое записей шифруется AES-GCM с ключом Android Keystore. Время и случайный ID остаются в базе. До 200 записей, включая навыки. Устаревшие удаляются при открытии и работе с памятью.");
        String[] toggle={"Выключено","Включено"};
        picker("Сохранять результаты автоматически",toggle,auto()?1:0,n->prefs.edit().putBoolean("auto",n==1).apply());
        hint("Автосохранение касается сводок, ответов моделей, исследований и сценариев. В них могут быть личные данные. Экспорт создаёт незашифрованный текстовый файл.");
        picker("Срок хранения",TERMS,prefs.getInt("term",2),n->{
            if(DAYS[n]!=0){
                new FieldDialog(this).setTitle("Изменить срок?").setMessage("Записи старше нового срока будут удалены.")
                    .setPositiveButton("Применить",(d,k)->work(()->{try(AiMemory m=new AiMemory(this)){m.purge(DAYS[n],System.currentTimeMillis());}return n;},
                        value->{prefs.edit().putInt("term",value).apply();open(10);}))
                    .setOnCancelListener(d->open(10)).setNegativeButton("Отмена",(d,k)->open(10)).show();
            }else prefs.edit().putInt("term",n).apply();
        });
        hint("Сетевые операции выполняются только по кнопке. Сервис получает ваш IP и переданные данные. Для очистки временных полей закройте раздел.");
        button("Очистить память",false,()->erase(null,10));
    }

    void reader(){
        picker("Источник",AiNet.SOURCES,source,i->{if(source!=i){source=i;capture=()->{};query="";second="";open(2);}});
        int kind=source;
        EditText q=field(kind==5?"ID видео YouTube":kind<2||kind==6?"Адрес HTTPS":"Что найти",query,1);
        EditText other=kind==6||kind==5?field(kind==6?"Вторая страница HTTPS":"Язык дорожки, например ru",second,1):null;
        EditText token=kind==5?secret("Временный OAuth-токен YouTube"):null;
        capture=()->{query=val(q);second=other==null?"":val(other);};
        hint(kind==5?"YouTube Data API требует права на скачивание субтитров. Вы также можете открыть собственный VTT или SRT.":
            kind==6?"Сравнение выделит общие слова и покажет фрагменты с обеих страниц.":
            "Будет отправлен запрос выбранному источнику. Страницы читаются без скриптов. Источник может ограничить доступ.");
        button(kind==6?"Сравнить страницы":"Получить материалы",true,()->{
            capture.run();String a=query,b=second,key=token==null?"":val(token);
            if(token!=null)token.setText("");
            task(a+"\n"+b,()->AiNet.research(kind,a,b,key),true);
        });
        button("Открыть VTT или SRT с устройства",false,()->pick(uri->work(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)){
                String s=AiDeveloper.utf8(AiNet.read(in,180000));
                require(s.contains("-->")||s.contains("WEBVTT"),"Выберите файл с таймкодами");
                return clip(s,60000);
            }
        },s->{selection="Субтитры";output(s);})));
    }
    void audit(){
        hint("Проверяйте свои страницы. Пустой адрес и вставленный HTML позволяют работать без сети.");
        EditText address=field("Адрес сайта HTTPS",url,1),html=field("Или исходный HTML",markup,4);
        capture=()->{url=val(address);markup=val(html);};
        CheckBox links=new CheckBox(this);links.setText("Проверить до 5 внутренних ссылок");links.setTextColor(p.ink);links.setMinHeight(dp(48));add(links,5);
        button("Проверить разметку офлайн",true,()->{capture.run();String raw=markup;work(()->AiAudit.inspect(raw,""),this::showReview);});
        button("Проверить сайт по сети",false,()->{
            capture.run();String target=url;boolean follow=links.isChecked();
            confirm("Проверить сайт?","Будут запрошены страница, robots.txt и sitemap.xml"+(follow?", а также заголовки внутренних ссылок.":".")+"\n\n"+target,"Проверить",
                ()->work(()->AiAudit.online(target,follow),this::showReview));
        });
        button("Подставить локальный пример",false,()->html.setText("<html lang=\"ru\"><body>\n<h1>Школа керамики</h1>\n<p>Занятия по лепке для начинающих.</p>\n<img src=\"studio.jpg\"></body></html>"));
        hint("Повторите проверку того же адреса или отредактированного HTML для сравнения в этом сеансе.");
    }
    void showReview(AiAudit review){
        selection=review.source;output(review.report(last));last=review;
    }
    void developer(){
        hint("Выберите текст UTF-8 или ZIP с исходниками. До 512 КиБ на файл и 6 МиБ суммарно. Код остаётся на устройстве.");
        button("Открыть проект или файл",false,()->pick(uri->{
            Runnable load=()->work(()->{
                String name=displayName(uri);
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    require(in!=null,"Не удалось открыть файл");return AiDeveloper.parse(in,name);
                }
            },data->{
                archive=data;edits.clear();previous=null;
                filename=data.files.keySet().iterator().next();contents=data.files.get(filename);
                capture=()->{};open(4);selection="Структура проекта";output(data.report());
            });
            if(editor.length()>0||previous!=null||!edits.isEmpty())confirm("Открыть новый файл?","Текущая рабочая копия и её резерв будут заменены.","Открыть",load);
            else load.run();
        }));
        if(archive!=null){
            String[] names=archive.files.keySet().toArray(new String[0]);
            button("Выбрать исходник · "+names.length,false,()->StudioUI.menu(this,"Файлы проекта",names,i->{
                capture.run();filename=names[i];contents=edits.getOrDefault(filename,archive.files.get(filename));capture=()->{};open(4);
            }));
            button("Обзор исходного проекта",false,()->{selection="Структура проекта";output(archive.report());});
        }
        boolean large=contents.length()>60000;
        editor=field(clip(filename,110),large?clip(contents,4000):contents,6);
        editor.setTypeface(android.graphics.Typeface.MONOSPACE);editor.setTextSize(14);
        if(large){editor.setEnabled(false);hint("Предпросмотр первых 4 000 символов. Анализ охватывает весь файл. Для правок выберите до 60 000 символов.");}
        capture=()->{
            if(!large){
                contents=editor.getText().toString();
                if(archive!=null)edits.put(filename,contents);
            }
        };
        button("Проверить код",true,()->{
            capture.run();String raw=contents,name=filename;
            task(name,()->{require(!raw.trim().isEmpty(),"Выберите или вставьте код");AiDeveloper a=new AiDeveloper();a.add(name,raw);return a.report();},false);
        });
        button("Память процесса «Атлас One»",false,()->task("Память приложения",()->{
            Runtime r=Runtime.getRuntime();
            return "Текущий процесс «Атлас One»\nPSS · "+Debug.getPss()+" КиБ\nJava heap · "+(r.totalMemory()-r.freeMemory())/1024+
                " КиБ\nЛимит Java heap · "+r.maxMemory()/1024+" КиБ\n\nПрофилирование открытого проекта требует его отдельного запуска.";
        },false));
        group("Тесты по примерам");
        hint("Первая функция Python в subject.py или первый public static метод Java. Укажите пары из входных данных и ожидаемого результата. Сверьте типы перед запуском.");
        EditText cases=field("Примеры в формате JSON",examples,2);
        Runnable keep=capture;
        capture=()->{keep.run();examples=val(cases);};
        cases.setHint("[[[2, 3], 5], [[0, 1], 1]]");
        button("Создать тесты по примерам",true,()->{
            capture.run();String code=contents,data=val(cases);
            task(filename,()->{
                require(!data.isEmpty()&&data.length()<=8000,"Укажите примеры до 8 000 знаков");
                try{return AiDeveloper.examples(code,data);}
                catch(org.json.JSONException e){throw new AiNet.Problem("Проверьте JSON. Пример для сложения двух чисел — [[[2, 3], 5]]");}
            },false);
        });
        button("Создать шаблон тестов",false,()->{
            capture.run();String s=contents;
            task(filename,()->{require(!s.trim().isEmpty(),"Вставьте код");return AiDeveloper.tests(s);},false);
        });
        if(!large){
            button("Подготовить запрос модели для тестов",false,()->continueWith(PROMPTS[3]+"\n\n"+editor.getText()));
            group("Рабочая копия");
            hint("Очистка убирает пробелы в конце строк и добавляет перевод строки. Проверьте строковые литералы. Оригинал на диске остаётся без изменений.");
            button("Предпросмотр правок",false,()->{
                String current=editor.getText().toString();
                if(current.isEmpty()){toast("Нет кода");return;}
                work(()->{
                    String fixed=AiDeveloper.tidy(current);
                    require(fixed.length()<=60000,"Предложение превышает лимит редактора");
                    return new String[]{fixed,AiDeveloper.diff(current,fixed)};
                },pair->{
                    if(pair[0].equals(current)){toast("Правки не требуются");return;}
                    confirm("Применить к копии?",pair[1]+"\nСохраним один резерв в памяти до закрытия раздела или следующей правки.","Применить",()->{
                        if(!current.equals(editor.getText().toString())){toast("Код изменился, повторите сравнение");return;}
                        previous=current;backupName=filename;editor.setText(pair[0]);toast("Копия обновлена");
                    });
                });
            });
            button("Откатить последнюю правку",false,()->{
                if(previous==null||!filename.equals(backupName)){toast("Нет резерва для текущего файла");return;}
                confirm("Восстановить копию?","Текущий текст будет заменён резервным.","Восстановить",()->{editor.setText(previous);previous=null;});
            });
            button("Сохранить копию как…",false,()->export("Atlas-"+filename.substring(filename.lastIndexOf('/')+1),editor.getText().toString()));
        }
    }
    void automation(){
        hint("Сценарии выполняются по вашему запуску. После выполнения можно сохранить текст или открыть его в ассистенте.");
        String[] flows={"Текст → сводка","HTML → аудит → рекомендации","Код → проверка → шаблон тестов","Две страницы → сравнение"};
        int[] selected={prefs.getInt("flow",0)};
        picker("Последовательность",flows,selected[0],n->{selected[0]=n;prefs.edit().putInt("flow",n).apply();});
        EditText body=field("Материал или два адреса с отдельных строк","",5);
        EditText condition=field("Только если материал содержит", "",1);condition.setHint("Без условия");
        button("Запустить сценарий",true,()->{
            String text=val(body),must=val(condition);int n=selected[0];
            Runnable action=()->task(flows[n],()->{
                require(!text.isEmpty(),"Добавьте материал");
                require(text.toLowerCase(Locale.ROOT).contains(must.toLowerCase(Locale.ROOT)),"Условие не выполнено");
                if(n==0)return summary(text);
                if(n==1)return AiAudit.inspect(text,"").report(null);
                if(n==2){
                    AiDeveloper dev=new AiDeveloper();dev.add("Фрагмент",text);
                    return dev.report()+"\n\n"+AiDeveloper.tests(text);
                }
                String[] urls=text.split("\\r?\\n");
                require(urls.length==2,"Укажите два адреса");
                AiNet.url(urls[0]);AiNet.url(urls[1]);
                return AiNet.research(6,urls[0],urls[1],"");
            },n!=2);
            if(n==3)confirm("Открыть две страницы?",text,"Сравнить",action);else action.run();
        });
    }
    void servers(){
        hint("Обнаружение по Streamable HTTP через HTTPS. Запрашивается первая страница каталога без входа и выполнения команд. Ответы сервера могут содержать недостоверный текст.");
        EditText address=field("Адрес MCP",endpoint,1);
        capture=()->endpoint=val(address);
        button("Прочитать каталог",true,()->{
            String host=val(address);
            task("Каталог MCP",()->new AiNet.Catalog().list(host),false);
        });
    }
    String displayName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))return clip(c.getString(0).replaceAll("[/\\\\\\p{Cntrl}]","_"),180);
        }catch(Exception ignored){}
        return "Фрагмент";
    }
    @SuppressWarnings("deprecation") void pick(Consumer<Uri> callback){
        imported=callback;
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),41);}
        catch(ActivityNotFoundException e){toast("Нет приложения для открытия файлов");imported=null;}
    }
    @SuppressWarnings("deprecation") void export(String name,String text){
        exportData=text;
        try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
            .putExtra(Intent.EXTRA_TITLE,name),42);}
        catch(ActivityNotFoundException e){toast("Нет приложения для сохранения");exportData=null;}
    }
    @SuppressWarnings("deprecation") @Override protected void onActivityResult(int code,int ok,Intent intent){
        super.onActivityResult(code,ok,intent);
        Consumer<Uri> callback=imported;String data=exportData;
        imported=null;exportData=null;
        if(ok!=RESULT_OK||intent==null||intent.getData()==null)return;
        Uri uri=intent.getData();
        if(!"content".equals(uri.getScheme())){toast("Нужен системный поставщик документов");return;}
        if(code==41&&callback!=null)callback.accept(uri);
        else if(code==42&&data!=null)work(()->{
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                require(out!=null,"Не удалось записать файл");out.write(bytes(data));
            }return true;
        },okWritten->toast("Файл сохранён"));
        else toast("Выберите файл заново");
    }
}
