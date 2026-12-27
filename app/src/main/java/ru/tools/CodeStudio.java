package ru.tools;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import ru.atlas.one.R;
import static ru.tools.AiMemory.*;
import static ru.tools.AiNet.require;
import static ru.tools.StudioProject.*;
import static ru.tools.StudioAgents.*;

public final class CodeStudio extends AiSurface {
    StudioProject project=example();
    Change pending;
    String check="",agentReport="",gitReport="",testState="";
    String repo="",branch="main",workflow="android.yml",path="";
    String[] toleranceLabels={"Точное сравнение","Пропустить небольшую разницу · 8","Пропустить сглаживание · 24"};
    int role=1,threshold,provider;
    boolean home;
    Uri first,second;
    StudioVisual diff;
    EditText task;
    String suggested="",planTitle="";
    final List<String> steps=new ArrayList<>();
    final BitSet completed=new BitSet();
    Runnable leave;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        provider=prefs.getInt("provider",0);
        dashboard();
    }
    @Override void back(){
        if(busy){toast("Дождитесь окончания операции");return;}
        if(leave!=null){leave.run();return;}
        if(!home){dashboard();return;}
        if(project.unsaved)confirm("Закрыть студию?","В копии есть несохранённые изменения. При закрытии они будут потеряны.","Закрыть",this::finish);
        else finish();
    }
    void screen(String title){
        home=false;leave=null;draftSave=null;start(title);
    }
    void panel(String text,boolean mono){
        TextView v=add(label(text,mono?14:15,p.ink,false),10);
        v.setPadding(dp(15),dp(15),dp(15),dp(15));
        v.setBackground(StudioUI.action(v,p.card,p.accent,dp(17)));
        v.setTextIsSelectable(true);v.setLineSpacing(dp(2),1.08f);
        if(mono)v.setTypeface(Typeface.MONOSPACE);
    }
    void banner(){
        LinearLayout block=stack(false);
        block.setPadding(dp(19),dp(18),dp(19),dp(19));
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff172442,0xff283973,0xff235b63});
        bg.setCornerRadius(dp(22));block.setBackground(bg);
        TextView top=label("ФАЙЛЫ   "+project.files.size()+"     /     ИЗМЕНЕНО   "+project.changed(),12,0xffa8eee4,true);
        top.setLetterSpacing(.08f);block.addView(top);
        TextView name=label(project.name.substring(project.name.lastIndexOf('/')+1),23,Color.WHITE,true);
        name.setPadding(0,dp(10),0,dp(7));block.addView(name);
        block.addView(label(testState.isEmpty()?"Рабочая копия на устройстве":testState,14,0xffd7e5ff,false));
        add(block,10);
    }
    void dashboard(){
        screen("Студия кода");home=true;banner();
        if(pending!=null)tile(R.drawable.bt_paper,p.accent,"Проверить предложение",pending.file,this::proposal);
        task=field("Задача",project.goal,2);task.setHint("Что изменить в этом файле?");
        button("Проверить и предложить правку",true,()->{capture();review();});
        button("Открыть файл или ZIP",false,()->{capture();load();});
        if(!steps.isEmpty())tile(R.drawable.bt_done,p.accent,"План задачи",completed.cardinality()+" из "+steps.size()+" выполнено",()->{capture();plan();});
        group("Рабочая область");
        tile(R.drawable.atlas_edit,p.accent,"Редактор и тесты","Файлы, код и примеры Java",()->{capture();editor();});
        tile(R.drawable.atlas_ai,tone(0xff6850b1,0xffbfa9ff),"ИИ-агенты","План, правка, ревью и тесты",()->{capture();agents();});
        tile(R.drawable.bt_clock,p.accent,"Изменения и журнал","Сравнение, откат и экспорт",()->{capture();history();});
        group("Проверка проекта");
        tile(R.drawable.atlas_scan,tone(0xff006d63,0xff89dccc),"Сравнение экранов","Два снимка и карта отличий",()->{capture();visual();});
        tile(R.drawable.bt_server,tone(0xff2661bf,0xff98c5ff),"GitHub Actions","Импорт, тесты, сборка APK и статус",()->{capture();github();});
        button("Проверить все файлы",false,()->{
            capture();work(()->{
                AiDeveloper check=new AiDeveloper();
                for(Map.Entry<String,String> e:project.files.entrySet())check.add(e.getKey(),e.getValue());
                return check.report();
            },report->{project.event(report);screen("Проверка проекта");panel(report,false);button("Сохранить отчёт",false,()->export("project.txt",report));});
        });
        button("Новый файл",false,()->{capture();replace(()->{
            screen("Новый файл");EditText n=field("Имя и расширение","Main.java",1);
            button("Создать",true,()->{
                String name=val(n);
                try{
                    require(AiDeveloper.SOURCE.matcher(name).matches()&&!name.contains("/"),"Нужно имя исходника с расширением");
                    set(new StudioProject(Collections.singletonMap(name,"")));editor();
                }catch(Exception e){message(e.getMessage());}
            });
        });});
        button("Загрузить пример с ошибкой",false,()->replace(()->set(example())));
        hint("Локальная проверка использует правила и примеры Java. Текст задачи предназначен для ИИ-агентов. При закрытии студии остаются только экспортированные файлы.");
    }
    void capture(){project.goal=val(task);}
    void replace(Runnable next){
        if(project.unsaved)confirm("Заменить проект?","Изменения ещё не экспортированы. При замене копия и журнал будут утрачены.","Заменить",next);
        else next.run();
    }
    void resetReview(){suggested="";check="";pending=null;testState="";agentReport="";}
    void set(StudioProject data){
        project=data;steps.clear();completed.clear();resetReview();dashboard();
    }
    void load(){
        replace(()->pick(uri->work(()->{
            String name=displayName(uri);
            try(InputStream in=getContentResolver().openInputStream(uri)){
                require(in!=null,"Не удалось прочитать файл");AiDeveloper data=AiDeveloper.parse(in,name);
                StudioProject opened=new StudioProject(data.files);
                opened.event("Открыто исходников · "+data.files.size()+"\nПропущено записей · "+data.skipped);
                return opened;
            }
        },opened->{set(opened);message(opened.log.get(0));})));
    }
    void editor(){
        screen("Редактор и тесты");
        String[] names=project.files.keySet().toArray(new String[0]);
        if(names.length>1)button("Выбрать файл · "+names.length,false,()->StudioUI.menu(this,"Исходники",names,n->{
            if(!names[n].equals(project.name))saveDraft(()->{project.select(names[n]);resetReview();editor();});
        }));
        boolean editable=project.code().length()<=60000;
        EditText src=field(project.name,editable?project.code():clip(project.code(),4000),9);
        src.setTypeface(Typeface.MONOSPACE);src.setTextSize(14);src.setEnabled(editable);
        if(!editable)hint("Предпросмотр 4 000 символов. Править можно файлы до 60 000 знаков.");
        EditText fn=field("Метод Java · необязательно",project.method,1);
        EditText examples=field("Примеры · аргументы и ответ",project.cases,3);
        examples.setHint("[[[2,3],5], [[0,0],0]]");
        hint("Код проверяется в изолированном процессе. Один класс Java 8, public static int, до 8 аргументов int. Оставьте оба поля пустыми для проверки по правилам.");
        draftSave=next->{
            String nextCode=editable?src.getText().toString():project.code();
            try{
                if(!nextCode.equals(project.code())){
                    project.apply(new Change(project.name,project.code(),nextCode,"Ручная правка"));resetReview();
                }
                if(!project.method.equals(val(fn))||!project.cases.equals(val(examples)))resetReview();
                project.method=val(fn);project.cases=val(examples);next.run();
            }catch(Exception e){message(e.getMessage());}
        };
        button("Проверить копию",true,()->saveDraft(this::review));
        button("Сохранить в рабочей копии",false,()->saveDraft(this::dashboard));
        button("Выгрузить текущий файл",false,()->saveDraft(()->export(baseName(),project.code())));
        leave=()->{
            if((editable&&!project.code().equals(src.getText().toString()))||!project.method.equals(val(fn))||!project.cases.equals(val(examples)))
                confirm("Выйти без сохранения?","Изменения редактора будут потеряны.","Выйти",this::dashboard);
            else dashboard();
        };
    }
    java.util.function.Consumer<Runnable> draftSave;
    void saveDraft(Runnable next){draftSave.accept(next);}
    String baseName(){return project.name.substring(project.name.lastIndexOf('/')+1);}
    void review(){
        work(()->project.method.isEmpty()&&project.cases.isEmpty()
                ?inspect(project.name,project.code(),"","")
                :StudioSandbox.check(this,project.name,project.code(),project.method,project.cases,true),r->{
            check=r.text;pending=r.change;
            testState=check.startsWith("Пройдено")?check.split("\n",2)[0]:"Выполнен статический обзор";
            project.event("Проверка · "+project.name+"\n"+check);
            screen("Результат проверки");
            if(pending!=null){
                group("Есть предложение");hint(pending.note);
                button("Посмотреть изменения",true,this::proposal);
            }else hint("Автоматической правки нет. При необходимости добавьте примеры или откройте ИИ-агентов.");
            panel(check,false);
            button("Сохранить отчёт",false,()->export("check.txt",check));
            button("Открыть редактор",false,this::editor);
        });
    }
    void renderDiff(Change change){
        String[] parts=change.preview().split("\n",2);
        hint(parts[0]);int mid=parts[1].indexOf("\n+ ");
        for(int n=0;n<2;n++){
            int color=n==0?tone(0xff9c2033,0xffffb2ac):tone(0xff006342,0xff81edd2);
            TextView line=add(label(n==0?parts[1].substring(0,mid):parts[1].substring(mid+1),14,color,false),6);
            line.setTypeface(Typeface.MONOSPACE);line.setTextIsSelectable(true);
            line.setBackground(StudioUI.action(line,blend(p.card,color,.08f),color,dp(12)));
            line.setPadding(dp(12),dp(13),dp(12),dp(13));
        }
    }
    void proposal(){
        Change c=pending;
        screen("Проверка правки");group(c.file);hint(c.note);
        renderDiff(c);
        hint("Принимается только эта правка в рабочей копии. Сверьте код перед применением.");
        if(!project.method.isEmpty()&&!project.cases.isEmpty())
            button("Прогнать тесты до применения",false,()->work(()->StudioSandbox.check(this,c.file,c.after,project.method,project.cases,false),r->{
                String msg=r.text;
                project.event(msg);confirm("Проверка предложения",msg,"Готово",()->{});
            }));
        button("Применить к копии",true,()->{
            try{project.apply(c);resetReview();dashboard();message("Правка применена. Запустите проверку копии.");}
            catch(Exception e){message(e.getMessage());}
        });
        button("Отклонить",false,()->{pending=null;project.event("Отклонено · "+c.file);dashboard();});
    }
    void history(){
        screen("Изменения и журнал");banner();
        if(!project.undo.isEmpty()){
            Change c=project.undo.peekLast();
            button("Отменить последнюю правку",false,()->confirm("Откатить изменение?",c.file+"\n"+c.note,"Откатить",()->{
                project.rollback();resetReview();history();
            }));
        }
        button("Сохранить файлы в ZIP",true,()->work(project::exportFiles,data->exportBytes("Atlas-sources.zip","application/zip",data,()->{
            project.unsaved=false;toast("Копия сохранена");
        })));
        hint("ZIP содержит только открытые текстовые исходники. Ресурсы и пропущенные файлы исходного архива в него не входят.");
        if(project.changed()>0){
            ArrayList<String> names=new ArrayList<>();
            for(String file:project.files.keySet())if(!project.files.get(file).equals(project.originals.get(file)))names.add(file);
            button("Сравнить с оригиналом",false,()->StudioUI.menu(this,"Изменённые файлы",names.toArray(new String[0]),n->{
                String file=names.get(n);
                screen("Сравнение");group(file);
                renderDiff(new Change(file,project.originals.get(file),project.files.get(file),""));
                leave=this::history;
            }));
        }
        if(!agentReport.isEmpty())button("Ответы агентов",false,this::agentResult);
        group("Последние действия");
        if(project.log.isEmpty())hint("Выполните проверку или измените код.");
        else{
            List<String> reversed=new ArrayList<>(project.log);Collections.reverse(reversed);
            button("Сохранить журнал",false,()->export("studio-log.txt",String.join("\n\n",reversed)));
            for(String item:reversed)panel(clip(item,540),false);
        }
    }
    void agents(){
        screen("ИИ-агенты");group(project.name);
        EditText goal=field("Задача",project.goal,3);
        picker("Участник",ROLES,role,n->role=n);
        String[] models=PanelAi.MODELS.clone();
        for(int n=0;n<models.length;n++)models[n]=prefs.getString("model."+n,models[n]);
        TextView model=label(models[provider],14,p.muted,false);
        picker("Сервис",PanelAi.NAMES,provider,n->{provider=n;model.setText(models[n]);});
        add(model,8);
        EditText credential=secret("Ключ · только на этот запуск");
        hint("Для команды будут отправлены четыре отдельных запроса с текущим файлом. Роли работают независимо, до двух запросов одновременно. Проверьте текст на секреты. Возможна оплата провайдеру.");
        button("Посмотреть запросы",true,()->{
            project.goal=val(goal);
            final int i=provider;String key=val(credential),engine=models[i];
            try{
                List<Job> jobs=prepare(role,project.name,project.code(),project.goal);
                StringBuilder request=new StringBuilder(PanelAi.NAMES[i]+" · "+engine+"\nЗапросов · "+jobs.size());
                for(Job job:jobs)request.append("\n\n").append(ROLES[job.role]).append("\n").append(job.prompt);
                if(key.isEmpty()){confirm("Запросы без отправки",request.toString(),"Закрыть",()->{});return;}
                confirm("Отправить на проверку?",request.toString(),"Отправить",()->{
                    credential.setText("");
                    work(()->StudioAgents.run(jobs,prompt->AiNet.ask(i,engine,key,prompt)),done->{
                        StringBuilder b=new StringBuilder();int errors=0;
                        for(Job job:done){
                            b.append(ROLES[job.role]).append(job.failed?" · ошибка":"").append("\n").append(job.answer).append("\n\n");
                            if(job.failed)errors++;
                            if(!job.failed)acceptJob(job);
                        }
                        agentReport=b.toString();
                        project.event(engine+" · завершено "+(done.size()-errors)+" из "+done.size()+"\n"+agentReport);
                        agentResult();
                    });
                });
            }catch(Exception e){message(e.getMessage());}
        });
        if(!agentReport.isEmpty())button("Последние ответы",false,this::agentResult);
        leave=()->{project.goal=val(goal);dashboard();};
    }
    void acceptJob(Job job){
        if(!project.name.equals(job.name)||!project.code().equals(job.code))return;
        if(job.role==0){
            planTitle=project.goal;steps.clear();completed.clear();
            for(String line:job.answer.split("\\r?\\n")){
                if(!line.trim().isEmpty())steps.add(clip(line.trim(),500));
                if(steps.size()==16)break;
            }
        }else if(job.change!=null)pending=job.change;
        else if(job.role==3){
            try{suggested=exampleData(job.answer);}catch(Exception invalid){suggested="";}
        }
    }
    void plan(){
        screen("План задачи");group(planTitle);
        hint("Отметьте проверенные пункты. План хранится в открытом проекте.");
        for(int i=0;i<steps.size();i++){
            final int index=i;
            CheckBox step=new CheckBox(this);step.setText(steps.get(index));step.setChecked(completed.get(index));
            step.setTextSize(16);step.setTextColor(p.ink);step.setMinHeight(dp(52));
            step.setPadding(dp(10),dp(10),dp(12),dp(10));
            step.setOnCheckedChangeListener((v,checked)->completed.set(index,checked));add(step,10);
        }
        button("Сохранить план",true,()->{
            StringBuilder md=new StringBuilder("# "+planTitle+"\n\n");
            for(int i=0;i<steps.size();i++)md.append(completed.get(i)?"- [x] ":"- [ ] ").append(steps.get(i)).append('\n');
            export("plan.md",md.toString());
        });
    }
    void agentResult(){
        screen("Ответы агентов");
        if(!steps.isEmpty())button("План задачи",false,this::plan);
        if(!suggested.isEmpty()){
            EditText fn=field("Метод для примеров ИИ",project.method,1);
            button("Проверить примеры ИИ",false,()->{
                String name=val(fn);
                if(name.isEmpty()){message("Введите имя метода");return;}
                confirm("Проверить на текущем коде?",suggested+"\nСверьте ожидаемые ответы самостоятельно. Примеры проекта сохранятся.","Проверить",()->
                    work(()->StudioSandbox.check(this,project.name,project.code(),name,suggested,false),r->{
                        String report=r.text.replace("Предложение ·","Тесты ИИ ·");
                        project.event(report);screen("Примеры ИИ");panel(report,true);
                        if(pending!=null)button("Сравнить с предложением",true,()->work(
                            ()->StudioSandbox.check(this,pending.file,pending.after,name,suggested,false),after->{
                                project.event(after.text);panel(after.text,true);
                                button("Перейти к правке",false,this::proposal);
                            }));
                    }));
            });
        }
        if(pending!=null)button("Проверить предложение",true,this::proposal);
        button("Сохранить ответы",false,()->export("review.txt",agentReport));
        hint("Проверьте выводы модели. Команды из ответов не запускаются.");panel(agentReport,false);
    }
    void visual(){
        screen("Сравнение экранов");hint("Выберите два снимка одного разрешения. Сравнение выполняется на устройстве.");
        button(first==null?"Выбрать исходный снимок":"Заменить исходный снимок",false,()->pick(uri->{first=uri;diff=null;visual();}));
        button(second==null?"Выбрать новый снимок":"Заменить новый снимок",false,()->pick(uri->{second=uri;diff=null;visual();}));
        picker("Чувствительность",toleranceLabels,threshold,n->{threshold=n;diff=null;visual();});
        button("Сравнить пиксели",true,()->{
            if(first==null||second==null){message("Выберите оба снимка");return;}
            work(()->{
                Bitmap a=null,b=null;
                try{
                    try(InputStream in=getContentResolver().openInputStream(first)){a=StudioVisual.decode(in);}
                    try(InputStream in=getContentResolver().openInputStream(second)){b=StudioVisual.decode(in);}
                    return StudioVisual.compare(a,b,new int[]{0,8,24}[threshold]);
                }finally{if(a!=null)a.recycle();if(b!=null)b.recycle();}
            },result->{diff=result;project.event("Снимки · "+diff.summary);visual();});
        });
        if(diff!=null){
            panel(diff.summary,false);hint("Оранжевым выделены области с изменившимися пикселями.");
            ImageView image=add(new ImageView(this),12);image.setAdjustViewBounds(true);
            image.setMaxHeight(dp(440));image.setImageBitmap(diff.map);image.setContentDescription("Карта изменений");
            button("Экспортировать карту",false,()->work(()->{
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                require(diff.map.compress(Bitmap.CompressFormat.PNG,100,out),"Ошибка сохранения PNG");return out.toByteArray();
            },png->exportBytes("difference.png","image/png",png,()->toast("Карта сохранена"))));
        }
    }
    void github(){
        screen("GitHub Actions");
        hint("Сборка и тесты выполняются на GitHub для выбранной ветки. Локальные правки и ключ модели не отправляются.");
        EditText slug=field("Репозиторий",repo,1);slug.setHint("владелец/проект");
        EditText ref=field("Ветка",branch,1);
        EditText file=field("Файл в .github/workflows",workflow,1);
        EditText token=secret("Токен · для запуска или закрытого проекта");
        EditText source=field("Путь для импорта файла",path,1);source.setHint("app/build.gradle");
        Runnable read=()->{repo=val(slug);branch=val(ref);workflow=val(file);path=val(source);};
        button("Импортировать исходник",false,()->replace(()->{read.run();remote(0,token);}));
        button("Обновить статус запусков",false,()->{read.run();remote(1,token);});
        button("Запустить workflow",true,()->{read.run();remote(2,token);});
        hint("Для запуска нужны workflow_dispatch и право Actions на запись. Проверяйте код выбранной ветки. Для чтения публичного проекта токен не нужен.");
        button("Сохранить шаблон для Android",false,()->work(()->{
            try(InputStream in=getAssets().open("code-studio/atlas-check.yml")){return AiDeveloper.utf8(AiNet.read(in,16000));}
        },yaml->export("atlas-check.yml",yaml)));
        hint("Шаблон для Gradle Wrapper, модуля app и JDK 17. После проверки добавьте его в .github/workflows основной ветки и укажите имя atlas-check.yml.");
        if(!gitReport.isEmpty())panel(gitReport,false);
        leave=()->{read.run();dashboard();};
    }
    void remote(int action,EditText token){
        try{
            String key=val(token),src=path;
            StudioGit g=new StudioGit(AiNet.client,repo,branch,workflow);
            if(action==2)require(!key.isEmpty(),"Нужен токен GitHub с правом Actions на запись");
            String message=repo+" · "+branch+"\n"+(action==0?src:workflow);
            String warning=action==2?"\nКоманды из удалённого workflow будут выполняться с его правами. Может расходоваться лимит Actions.":"";
            confirm(action==2?"Запустить на GitHub?":"Запросить у GitHub?",message+warning,action==2?"Запустить":"Запросить",()->{
                token.setText("");
                if(action==0)work(()->new StudioProject(Collections.singletonMap(src,g.readFile(src,key))),this::set);
                else work(()->action==1?g.runs(key):g.dispatch(key),report->{
                    gitReport=message+"\n"+report;project.event(gitReport);screen("GitHub Actions");panel(gitReport,false);
                    button("К настройкам запуска",false,this::github);
                });
            });
        }catch(Exception e){message(e.getMessage());}
    }
}
