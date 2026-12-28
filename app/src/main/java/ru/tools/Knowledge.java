package ru.tools;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.channels.FileChannel;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;
import ru.atlas.one.R;
import static ru.tools.AiMemory.*;
import static ru.tools.AiNet.require;
import static ru.tools.KnowledgeStore.*;

public final class Knowledge extends AiSurface {
    static final String[] LANG={"Русский","English","Deutsch","Español","Français"};
    static final String[] WIKI={"ru","en","de","es","fr"};
    List<Doc> docs=Collections.emptyList();
    Runnable previous;
    SharedPreferences settings;
    volatile KnowledgeLink link;
    volatile int generation;
    boolean preparing;
    final LocalModelSession localModel=new LocalModelSession();
    int localGeneration;
    boolean localRunning;
    TextView localStop;
    String question="",lastAnswer="";
    List<Hit> matched=Collections.emptyList();
    int lang;
    static final int PAGE_SIZE=12;
    int resultOffset;
    boolean searchCompleted;
    EditText noteTitle,noteBody;
    String draftId;
    interface DB<T>{T run(KnowledgeStore db)throws Exception;}
    interface FileTask<T>{T run(FileChannel in)throws Exception;}
    <T> void db(DB<T> job,Consumer<T> done){
        work(()->{try(KnowledgeStore store=new KnowledgeStore(this)){return job.run(store);}},done);
    }
    <T> T file(String uri,FileTask<T> job)throws Exception{
        ParcelFileDescriptor pfd=getContentResolver().openFileDescriptor(Uri.parse(uri),"r");
        require(pfd!=null,"Откройте файл заново");
        try(FileInputStream stream=new ParcelFileDescriptor.AutoCloseInputStream(pfd)){return job.run(stream.getChannel());}
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);settings=getSharedPreferences(KnowledgeJob.PREF,MODE_PRIVATE);
        start("Атлас Знания");
        reload(()->{
            String id=state==null?null:state.getString("draft.id");
            if(id==null){home();return;}
            // A commit may have finished while Android was rebuilding this activity.
            for(Doc doc:docs)if(id.equals(doc.id)){library("");return;}
            note(state.getString("draft.name",""),state.getString("draft.body",""),id);
        });
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(noteTitle!=null){
            out.putString("draft.id",draftId);
            out.putString("draft.name",noteTitle.getText().toString());
            out.putString("draft.body",noteBody.getText().toString());
        }
        super.onSaveInstanceState(out);
    }
    void reload(Runnable done){db(KnowledgeStore::list,rows->{docs=rows;done.run();});}
    @Override void back(){
        if(busy){toast("Дождитесь окончания операции");return;}
        if(noteTitle!=null&&(!val(noteTitle).isEmpty()||!val(noteBody).isEmpty())){
            confirm("Выйти без сохранения?","Название и текст этой заметки будут потеряны.","Не сохранять",()->library(""));
            return;
        }
        if(previous==null)finish();else previous.run();
    }
    @Override protected void onStop(){
        cancelLocal();
        if(preparing||link!=null){busy=false;network();message("Передача завершена при выходе с экрана");}
        super.onStop();
    }
    void cancelLocal(){localGeneration++;localModel.cancel();if(localStop!=null){localStop.setVisibility(View.GONE);localStop=null;}if(localRunning){localRunning=false;busy=false;message("Локальный запрос остановлен");}}
    void localTask(java.util.concurrent.Callable<String> job,Consumer<String> done){
        if(busy)return;
        int token=++localGeneration;busy=true;localRunning=true;message("Локальная модель: запрос выполняется…");
        TextView stop=button("Остановить запрос",false,()->{});
        localStop=stop;
        stop.setOnClickListener(v->cancelLocal());
        if(!StudioUI.submit(this,()->{
            String output;
            try{output=job.call();}catch(Exception e){output=e instanceof AiNet.Problem?e.getMessage():"Локальная модель недоступна или запрос прерван. Проверьте порт llama-server.";}
            String result=output;
            runOnUiThread(()->{if(token!=localGeneration||isDestroyed()||isFinishing())return;busy=false;localRunning=false;stop.setVisibility(View.GONE);message("");done.accept(result);});
        })){busy=false;localRunning=false;stop.setVisibility(View.GONE);}
    }
    synchronized void stopServer(){preparing=false;generation++;if(link!=null){link.close();link=null;}}
    void page(String title,Runnable back){
        if(localRunning)cancelLocal();
        stopServer();noteTitle=null;noteBody=null;draftId=null;previous=back;start(title);
    }
    void block(String text){
        TextView b=add(label(text,16,p.ink,false),12);b.setTextIsSelectable(true);
        b.setBackground(StudioUI.action(b,p.card,p.accent,dp(18)));b.setPadding(dp(16),dp(16),dp(16),dp(16));b.setLineSpacing(dp(4),1.07f);
    }
    static String size(long value){
        if(value<0)return "Размер неизвестен";
        if(value<1024)return value+" Б";
        return String.format(Locale.getDefault(),value>=1048576?"%.1f МиБ":"%.1f КиБ",value/(value>=1048576?1048576d:1024d));
    }
    String asset()throws Exception{
        try(InputStream in=getAssets().open("knowledge/field.json")){return AiDeveloper.utf8(AiNet.read(in,200000));}
    }
    void home(){
        page("Атлас Знания",null);
        LinearLayout top=stack(false);
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff163449,0xff17585c,0xff28715f});
        bg.setCornerRadius(dp(23));top.setBackground(bg);top.setPadding(dp(19),dp(19),dp(19),dp(18));
        TextView tag=label("МОЯ БИБЛИОТЕКА",12,0xffb6f6df,true);tag.setLetterSpacing(.12f);top.addView(tag);
        TextView title=label(docs.isEmpty()?"Начните с первого урока":"Сохранено · "+docs.size(),21,Color.WHITE,true);
        title.setPadding(0,dp(10),0,dp(7));top.addView(title);
        top.addView(label(docs.isEmpty()?"Карты без интернета   →":"Открыть библиотеку   →",15,0xffd2fbee,false));
        click(top,()->{if(docs.isEmpty())demo();else library("");});add(top,10);
        EditText input=field("Поиск по материалам",question,1);input.setHint("Введите слово или вопрос");
        button("Найти и спросить ИИ",true,()->{question=val(input);if(question.isEmpty()){clearSearch();search();}else runSearch();});
        group("Офлайн");
        tile(R.drawable.atlas_book,p.accent,"Библиотека","Заметки, учебники, EPUB и PDF",()->library(""));
        tile(R.drawable.atlas_box,tone(0xff6345ad,0xffbdacff),"Энциклопедии","Википедия и архивы ZIM",this::wiki);
        tile(R.drawable.atlas_map,tone(0xff2458a1,0xffa6ccff),"Карты","Просмотр регионов PMTiles",this::maps);
        tile(R.drawable.atlas_lab,p.accent,"Обучение","Уроки и проверка знаний",this::courses);
        tile(R.drawable.bt_add,tone(0xff993d45,0xffffa8a8),"Первая помощь","Памятки и медицинские архивы",this::medicine);
        group("Подключения");
        tile(R.drawable.atlas_files,p.accent,"Каталог загрузок","Издания Kiwix и обновления",()->catalog("wikipedia"));
        tile(R.drawable.bt_server,p.accent,"Домашняя сеть","Передача материалов, NOMAD и Kolibri",this::network);
        tile(R.drawable.atlas_ai,p.accent,"Локальный ИИ","Поиск по источникам и llama.cpp",this::search);
        tile(R.drawable.atlas_disk,p.accent,"Хранилище и скорость","Свободное место, очистка и тест",this::storage);
    }
    void show(Doc d,Runnable back){
        page(d.title,back);
        if(d.type.equals("zim")){zim(d,back);return;}
        if(d.type.equals("map")){map(d,-1,0,0,back);return;}
        if(d.type.equals("pdf")){pdf(d,d.position,back);return;}
        if(d.type.equals("course")){lesson(d,d.position,back);return;}
        if(d.type.equals("epub")){
            button("Скопировать текст для поиска",false,()->work(()->{
                try(InputStream stream=getContentResolver().openInputStream(Uri.parse(d.source))){
                    String t=ru.reader.Epub.read(getCacheDir(),stream);
                    require(!t.trim().isEmpty(),"В книге нет текста");return clip(t,MAX_TEXT);
                }
            },text->save(Doc.text("article",d.title,text,"EPUB · до 160 000 символов"),()->library(""))));
            hint("Книга откроется с закладками и заметками в разделе «Читатель».");
            button("Читать EPUB",true,()->startActivity(new Intent(this,ru.reader.Main.class).putExtra("book",d.source)));return;
        }
        if(d.type.equals("wiki"))hint("Википедия · отрывок · CC BY-SA 4.0\nhttps://"+d.source+".wikipedia.org/wiki/"+Uri.encode(d.title.replace(' ','_')));
        else if(!d.source.isEmpty())hint(d.source);
        button("Экспортировать текст",false,()->export("Atlas-note.txt",d.title+"\n\n"+d.body+"\n\n"+(d.type.equals("wiki")?wikiCredit(d):d.source)));
        button("Передать по Wi-Fi",false,()->offer(d));
        block(d.body);
    }
    static String wikiCredit(Doc d){return "https://"+d.source+".wikipedia.org/wiki/"+Uri.encode(d.title.replace(' ','_'))+" · Wikipedia, CC BY-SA 4.0";}
    void select(Doc item,Runnable back){
        db(db->{Doc d=db.get(item.id);require(d!=null,"Материал удалён");return d;},d->show(d,back));
    }
    void list(String kind,Runnable back){
        List<Doc> found=new ArrayList<>();
        for(Doc d:docs){
            if(kind.equals("course")&&"intro".equals(d.id))continue; // Already pinned on the training page.
            if(kind.isEmpty()||kind.equals(d.type))found.add(d);
        }
        if(kind.equals("course")&&found.isEmpty())return;
        group("На устройстве · "+found.size());
        if(found.isEmpty()){hint("Здесь появятся сохранённые материалы.");return;}
        if(found.size()>8)button("Найти по названию",false,()->StudioUI.menu(this,"Материалы",
            found.stream().map(d->d.title).toArray(String[]::new),i->select(found.get(i),back)));
        for(Doc d:found.subList(0,Math.min(8,found.size())))
            tile(R.drawable.atlas_book,p.accent,d.title,d.type.toUpperCase(Locale.ROOT)+"  ·  "+size(d.size),()->select(d,back));
    }
    void library(String kind){
        page("Библиотека",this::home);
        button("Открыть документ",true,()->choose(""));
        hint("Поддерживаются TXT, MD, EPUB, PDF, ZIM, PMTiles и курсы JSON. Крупные файлы остаются в выбранной папке.");
        button("Создать заметку",false,()->note("",""));
        list(kind,()->library(kind));
    }
    void save(Doc item,Runnable done){
        db(db->{db.put(item);return db.list();},rows->{docs=rows;clearSearch();done.run();});
    }
    void note(String title,String body){note(title,body,UUID.randomUUID().toString());}
    void note(String title,String body,String id){
        page("Новая заметка",()->library(""));
        draftId=id;
        noteTitle=field("Название",title,1);
        noteBody=field("Текст",body,7);
        hint("До 240 знаков в названии и 60 000 в тексте.");
        button("Сохранить",true,()->{
            String name=val(noteTitle),text=noteBody.getText().toString();
            if(name.isEmpty()||text.trim().isEmpty()){message("Нужны название и текст");return;}
            if(name.length()>240){noteTitle.setError("Сократите название до 240 знаков");return;}
            save(new Doc(id,"note",name,text,"",bytes(text).length),()->library(""));
        });
    }
    void choose(String expected){
        pick(uri->work(()->{
            String name=displayName(uri),type=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
            if(type.equals("pmtiles"))type="map";
            if(type.equals("json"))type="course";
            require(expected.isEmpty()||expected.equals(type),"Выберите подходящий файл");
            if(type.equals("txt")||type.equals("md")||type.equals("course")){
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    String body=AiDeveloper.utf8(AiNet.read(in,500000));
                    if(type.equals("course"))return Doc.text(type,new KnowledgeCourse(body).title,body,"");
                    require(!body.trim().isEmpty(),"Документ пуст");return Doc.text("note",name,body,"");
                }
            }
            require(Arrays.asList("epub","pdf","zim","map").contains(type),"Расширение не поддерживается");
            String kind=type;
            long size=file(uri.toString(),f->{
                if(kind.equals("zim"))new OfflineArchive.Zim(f);
                else if(kind.equals("map"))new AtlasTiles(f);
                else{
                    byte[] b=new OfflineArchive(f).read(0,4);
                    require(kind.equals("pdf")?new String(b,java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF"):b[0]==80&&b[1]==75,"Неверный заголовок документа");
                }
                return f.size();
            });
            return new Doc("file-"+AiDeveloper.hash(uri.toString()),kind,name,"",uri.toString(),size);
        },d->{
            try{
                if(d.source.startsWith("content:"))getContentResolver().takePersistableUriPermission(Uri.parse(d.source),Intent.FLAG_GRANT_READ_URI_PERMISSION);
                save(d,()->select(d,()->library("")));
            }catch(SecurityException e){message("Выберите файл у поставщика с постоянным доступом");}
        }));
    }
    @android.annotation.TargetApi(35)
    static String textLayer(PdfRenderer.Page page){
        StringBuilder s=new StringBuilder();
        for(android.graphics.pdf.content.PdfPageTextContent item:page.getTextContents()){
            s.append(item.getText()).append('\n');if(s.length()>MAX_TEXT)break;
        }
        return clip(s.toString().trim(),MAX_TEXT);
    }
    void pdf(Doc d,int number,Runnable back){
        page(d.title,back);
        db(db->{
            ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(Uri.parse(d.source),"r");require(fd!=null,"Нет доступа к PDF");
            try(ParcelFileDescriptor ignored=fd;PdfRenderer renderer=new PdfRenderer(fd)){
                int count=renderer.getPageCount();require(count>0,"В PDF нет страниц");
                int i=Math.max(0,Math.min(number,count-1));
                try(PdfRenderer.Page sheet=renderer.openPage(i)){
                    double scale=Math.min(1260d/sheet.getWidth(),1700d/sheet.getHeight());
                    Bitmap b=Bitmap.createBitmap(Math.max(1,(int)(sheet.getWidth()*scale)),Math.max(1,(int)(sheet.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                    b.eraseColor(Color.WHITE);sheet.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    String text="";
                    if(Build.VERSION.SDK_INT>=35)try{text=textLayer(sheet);}catch(RuntimeException|LinkageError ignoredText){}
                    db.mark(d.id,i);return new Object[]{i,count,b,text};
                }
            }
        },data->{
            int i=(int)data[0],count=(int)data[1];
            hint("Страница "+(i+1)+" из "+count+" · позиция сохранена");
            ImageView img=add(new ImageView(this),10);img.setAdjustViewBounds(true);img.setImageBitmap((Bitmap)data[2]);
            img.setContentDescription("Страница "+(i+1));
            if(!data[3].equals(""))button("Сохранить текст страницы для поиска",false,()->
                save(Doc.text("article",d.title+" · "+(i+1),(String)data[3],"PDF"),()->library("")));
            if(i+1<count)button("Далее",true,()->pdf(d,i+1,back));
            if(i>0)button("Назад на страницу",false,()->pdf(d,i-1,back));
            EditText n=field("Номер страницы","",1);n.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            button("Перейти",false,()->{try{int at=Integer.parseInt(val(n));if(at<1||at>count)throw new NumberFormatException();pdf(d,at-1,back);}catch(NumberFormatException e){message("Введите от 1 до "+count);}});
        });
    }
    void wiki(){
        page("Энциклопедии",this::home);
        button("Открыть ZIM",true,()->choose("zim"));
        button("Выбрать издание Kiwix",false,()->catalog("wikipedia"));
        list("zim",this::wiki);
        group("Сохранить введение из Википедии");
        picker("Язык статьи",LANG,lang,n->lang=n);
        EditText text=field("Название статьи","",1);text.setHint("Например, Байкал");
        button("Скачать отрывок",false,()->{
            String name=val(text),language=WIKI[lang];
            confirm("Обратиться к Википедии?",name+" · "+language+"\nБудет сохранено начало статьи, до 1 200 знаков.","Загрузить",()->
                work(()->{
                    String body=KnowledgeNet.download(name,language);
                    return new Doc("wiki-"+AiDeveloper.hash(language+"/"+name),"wiki",name,body,language,bytes(body).length);
                },d->save(d,()->show(d,this::wiki))));
        });
        list("wiki",this::wiki);
    }
    void zim(Doc d,Runnable back){
        hint("Поиск по началу пути статьи в архиве. Для чтения и поиска без архива сохраните текст статьи отдельно.");
        EditText prefix=field("Начало названия","",1);
        button("Найти в ZIM",true,()->{
            String q=val(prefix);
            work(()->file(d.source,f->new OfflineArchive.Zim(f).find(q)),items->{
                if(items.isEmpty()){message("Нет совпадений. Проверьте регистр и язык издания.");return;}
                List<Long> ids=new ArrayList<>(items.keySet());
                StudioUI.menu(this,"Статьи",items.values().toArray(new String[0]),idx->{
                    long key=ids.get(idx);String title=items.get(key);
                    work(()->file(d.source,f->new OfflineArchive.Zim(f).article(key)),body->{
                        page(title,()->show(d,back));hint(d.title+" · текст до 160 000 символов");
                        button("Сохранить для поиска и ИИ",true,()->{
                            Doc article=Doc.text("article",title,body,d.title);
                            save(article,()->show(article,()->show(d,back)));
                        });block(body);
                    });
                });
            });
        });
    }
    void maps(){
        page("Карты",this::home);button("Открыть PMTiles",true,()->choose("map"));
        hint("Карты версии 3. Поддерживаются растровые тайлы и базовые слои MVT. Для просмотра интернета не требуется.");
        button("Каталог Protomaps",false,()->browser("https://maps.protomaps.com/"));
        button("Маршрут и треки GPX",false,()->startActivity(new Intent(this,ru.marshrut.Main.class)));
        list("map",this::maps);
    }
    void map(Doc d,int target,int px,int py,Runnable back){
        page(d.title,back);
        work(()->file(d.source,f->{
            AtlasTiles map=new AtlasTiles(f);
            int z=target<0?map.zoom:target,n=1<<z;
            double lat=Math.toRadians(Math.max(-85.0511,Math.min(85.0511,map.lat)));
            int x=target<0?Math.min(n-1,(int)((map.lon+180d)*n/360)):px;
            int y=target<0?(int)((1-Math.log(Math.tan(lat)+1/Math.cos(lat))/Math.PI)*n/2):py;
            Object image;
            try{image=map.render(z,x,y);}catch(Exception e){image=e instanceof AiNet.Problem?e.getMessage():"Тайл недоступен";}
            return new Object[]{z,x,y,map.min,map.max,image};
        }),data->{
            int z=(int)data[0],x=(int)data[1],y=(int)data[2],n=1<<z;
            hint("Масштаб "+z+"   ·   X "+x+"   ·   Y "+y);
            if(data[5] instanceof Bitmap){
                ImageView img=add(new ImageView(this),10);img.setAdjustViewBounds(true);img.setImageBitmap((Bitmap)data[5]);
                img.setContentDescription("Участок карты");img.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if(z<(int)data[4]){
                    hint("Коснитесь нужной четверти карты, чтобы увеличить её.");
                    img.setOnTouchListener((v,event)->{
                        if(event.getAction()==MotionEvent.ACTION_UP&&!busy)
                            map(d,z+1,x*2+(event.getX()>=v.getWidth()/2?1:0),y*2+(event.getY()>=v.getHeight()/2?1:0),back);
                        return true;
                    });
                }
            }else block((String)data[5]);
            String[] moves={"Север","Восток","Юг","Запад"};
            button("Сдвинуть карту",false,()->StudioUI.menu(this,"Направление",moves,i->{
                int tx=x+new int[]{0,1,0,-1}[i],ty=y+new int[]{-1,0,1,0}[i];
                if(tx<0||ty<0||tx>=n||ty>=n){message("Край карты");return;}
                map(d,z,tx,ty,back);
            }));
            if(z>(int)data[3])button("Уменьшить",false,()->map(d,z-1,x/2,y/2,back));
            if(z<(int)data[4])button("Увеличить",false,()->StudioUI.menu(this,"Четверть карты",
                new String[]{"Северо-запад","Северо-восток","Юго-запад","Юго-восток"},i->map(d,z+1,x*2+i%2,y*2+i/2,back)));
            button("Вернуться в центр",false,()->map(d,-1,0,0,back));
        });
    }
    void courses(){
        page("Обучение",this::home);
        tile(R.drawable.atlas_map,p.accent,"Карты без интернета","Встроенный курс · три урока",this::demo);
        button("Добавить курс JSON",false,()->choose("course"));
        button("Сохранить пример курса",false,()->work(this::asset,text->export("course.json",text)));
        button("Подключиться к Kolibri",false,this::network);
        list("course",this::courses);
    }
    void demo(){
        db(db->{
            Doc d=db.get("intro");
            if(d==null){
                String raw=asset();KnowledgeCourse course=new KnowledgeCourse(raw);
                d=new Doc("intro","course",course.title,raw,"",bytes(raw).length);db.put(d);
            }
            return d;
        },d->{clearSearch();reload(()->show(d,this::courses));});
    }
    void lesson(Doc d,int index,Runnable back){
        page(d.title,back);
        try{
            KnowledgeCourse course=new KnowledgeCourse(d.body);
            if(index>=course.lessons.length()){
                group("Курс пройден");block("Завершено уроков · "+course.lessons.length());
                button("Пройти ещё раз",false,()->db(db->{db.mark(d.id,0);return true;},ok->lesson(d,0,back)));return;
            }
            JSONObject step=course.lessons.getJSONObject(index);
            hint("Урок "+(index+1)+" из "+course.lessons.length());
            group(step.getString("title"));block(step.getString("text"));group(step.getString("question"));
            JSONArray options=step.getJSONArray("options");int correct=step.getInt("correct");
            for(int i=0;i<options.length();i++){
                final int answer=i;
                button(options.getString(i),false,()->{
                    if(answer!=correct){message("Попробуйте ещё раз");return;}
                    db(db->{db.mark(d.id,index+1);return true;},ok->{lesson(d,index+1,back);message("Верно");});
                });
            }
        }catch(Exception e){message("Не удалось открыть урок");}
    }
    void medicine(){
        page("Первая помощь",this::home);
        hint("Краткие памятки для взрослых. При угрозе жизни звоните в местную экстренную службу. Следуйте указаниям диспетчера.");
        String[][] cards={
            {"Вызов помощи","Сначала убедитесь, что рядом безопасно. Сообщите диспетчеру точный адрес или координаты, что произошло, сколько пострадавших и реагируют ли они. Уточните, дышит ли человек нормально. Если он не реагирует и не дышит нормально, немедленно вызовите помощь и начните реанимацию по указаниям диспетчера.","https://www.nhs.uk/tests-and-treatments/first-aid/"},
            {"Признаки инсульта","Внезапная асимметрия лица, слабость руки или нарушение речи требуют немедленного вызова скорой помощи. Запомните время появления признаков. Не ждите, что они пройдут. Обратитесь за срочной помощью, даже если симптомы исчезли.","https://www.nhs.uk/conditions/stroke/symptoms/"},
            {"Термический ожог","Прекратите воздействие тепла, если это безопасно. Охлаждайте место ожога прохладной проточной водой 20 минут. Не используйте лёд и масло, не отрывайте прилипшую одежду. При обширных или глубоких ожогах и поражении дыхательных путей немедленно вызывайте скорую помощь.","https://www.nhs.uk/conditions/burns-and-scalds/treatment/"}
        };
        for(String[] c:cards)tile(R.drawable.bt_add,p.accent,c[0],"Открыть памятку",()->{
            page(c[0],this::medicine);block(c[1]);hint("Справочный материал · NHS\n"+c[2]);
            button("Добавить в библиотеку",true,()->save(new Doc("med-"+c[0],"med",c[0],c[1],c[2],bytes(c[1]).length),this::medicine));
            button("Открыть источник",false,()->browser(c[2]));
        });
        button("Медицинские издания Kiwix",false,()->catalog("medicine"));
        button("Подключить медицинский ZIM",false,()->choose("zim"));
    }
    void clearSearch(){
        matched=Collections.emptyList();lastAnswer="";resultOffset=0;searchCompleted=false;
    }
    void search(){
        page("Поиск и локальный ИИ",this::home);
        try {
            Class<?> probe=Class.forName("ru.tools.LocalModelProbe");
            button("Сравнить локальные runtime (эксперимент)",false,()->startActivity(new Intent(this,probe)));
        } catch(ClassNotFoundException ignored) { /* Only exists in the opt-in debug build. */ }
        EditText q=field("Ваш вопрос",question,2);
        hint("Поиск учитывает совпадение слов в заголовках и сохранённых текстах. Для PDF, EPUB, карт и ZIM учитываются названия. Текст EPUB и статей ZIM можно добавить отдельно. Для PDF с текстовым слоем доступно сохранение страницы с Android 15.");
        button("Искать на телефоне",true,()->{question=val(q);runSearch();});
        int firstResult=list.getChildCount();
        LinearLayout pageList=list;
        q.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){
                if(pageList!=list||val(q).equals(question))return;
                question=val(q);clearSearch();
                pageList.removeViews(firstResult,pageList.getChildCount()-firstResult);
                if(!busy)message("");
            }
        });
        if(!searchCompleted)return;
        if(matched.isEmpty()){
            hint("Совпадений нет. Попробуйте другие слова или добавьте материалы.");return;
        }
        int end=Math.min(resultOffset+PAGE_SIZE,matched.size());
        group("Найдено · "+matched.size()+(matched.size()>PAGE_SIZE?"    "+(resultOffset+1)+"–"+end:""));
        String evidence=KnowledgeStore.context(matched);
        if(evidence.isEmpty())hint("Совпали только названия файлов. Сохраните текст, чтобы задать вопрос по содержимому.");
        else{
            EditText port=field("Порт llama-server на телефоне",settings.getString("port","8080"),1);
            button("Проверить готовность модели",false,()->localTask(()->localModel.health(val(port)),this::block));
            hint("Генерация требует запущенного llama.cpp с моделью. До четырёх фрагментов передаются только на 127.0.0.1. Проверьте, какой сервис принимает запрос.");
            List<Hit> sources=matched;
            button("Подготовить ответ с источниками",false,()->{
                if(sources!=matched||!val(q).equals(question)){message("Сначала повторите поиск");return;}
                String prompt=KnowledgeNet.prompt(question,evidence),number=val(port);
                confirm("Передать локальной модели?",prompt,"Спросить",()->{
                    if(sources!=matched)return;
                    localTask(()->localModel.answer(number,prompt),s->{
                        if(sources!=matched)return;
                        settings.edit().putString("port",number).apply();lastAnswer=s;search();
                    });
                });
            });
            if(!lastAnswer.isEmpty()){group("Ответ модели · сверьте источники");block(lastAnswer);}
        }
        if(resultOffset>0)button("Предыдущие результаты",false,()->{resultOffset-=PAGE_SIZE;search();});
        Map<String,Integer> words=KnowledgeStore.vector(question);
        int i=resultOffset;
        for(Hit h:matched.subList(resultOffset,end)){
            tile(R.drawable.atlas_book,p.accent,"["+(++i)+"] "+h.title,h.preview(words),()->db(store->store.get(h.id),d->{
                if(d!=null)show(d,this::search);
                else runSearch();
            }));
        }
        if(end<matched.size())button("Следующие результаты",false,()->{resultOffset=end;search();});
    }
    void runSearch(){
        String submitted=question;
        clearSearch();search();
        db(store->store.search(submitted),found->{
            if(!submitted.equals(question))return;
            matched=found;searchCompleted=true;search();
        });
    }
    void catalog(String startQuery){
        page("Каталог загрузок",this::home);
        EditText q=field("Поиск в Kiwix",startQuery,1);
        picker("Язык издания",LANG,lang,n->lang=n);
        button("Запросить каталог",true,()->{
            String query=val(q);
            String url=KnowledgeNet.catalogUrl(query,new String[]{"rus","eng","deu","spa","fra"}[lang]);
            work(()->KnowledgeNet.catalog(AiNet.load(url,"").text),items->{
                if(items.isEmpty()){message("Изданий нет. Попробуйте другой язык или запрос.");return;}
                page("Издания Kiwix",()->catalog(query));
                hint("Выберите издание для загрузки через системный менеджер Android. После загрузки откройте ZIM в «Энциклопедиях».");
                for(KnowledgeNet.Edition item:items)tile(R.drawable.atlas_box,p.accent,item.title,item.size,()->download(item));
            });
        });
        button("Открыть скачанный ZIM",false,()->choose("zim"));
        group("Обновление Википедии");
        hint("Обновляются только сохранённые из сети отрывки, до 10 за один раз по очереди. Android выбирает время при доступной безлимитной сети, достаточном заряде и свободном месте. Архивы ZIM заменяются вручную.");
        int days=settings.getInt("days",0);
        picker("Периодичность",new String[]{"Выключено","Раз в сутки","Раз в неделю"},days==0?0:days==1?1:2,i->{
            int period=new int[]{0,1,7}[i];
            if(period==0){message(KnowledgeJob.schedule(this,0)?"Расписание отключено":"Не удалось отключить");return;}
            new FieldDialog(this).setTitle("Включить обновления?").setMessage("Википедия будет получать названия сохранённых статей.")
                .setNegativeButton("Отмена",(dialog,n)->catalog(val(q)))
                .setPositiveButton("Включить",(dialog,n)->{
                    boolean ok=KnowledgeJob.schedule(this,period);catalog(val(q));message(ok?"Расписание сохранено":"Планировщик недоступен");
                }).setOnCancelListener(dialog->catalog(val(q))).show();
        });
        button("Обновить сейчас",false,()->confirm("Проверить статьи?","Названия будут переданы Википедии.","Обновить",()->work(
            ()->KnowledgeJob.refresh(this,KnowledgeNet::download),summary->{
                clearSearch();reload(()->catalog(val(q)));
            })));
        hint(settings.getString("last","Обновления ещё не выполнялись"));
    }
    void download(KnowledgeNet.Edition item){
        confirm("Загрузить издание?",item.title+"\n"+item.size+"\n"+item.url+(Build.VERSION.SDK_INT>=29?"\nТолько по Wi-Fi. Проверьте место в папке загрузок.":"\nЗагрузка откроется в браузере. Проверьте Wi-Fi и свободное место."),"Загрузить",()->{
            try{
                DownloadManager.Request request=new DownloadManager.Request(Uri.parse(item.url)).setTitle(item.title)
                    .setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                if(Build.VERSION.SDK_INT>=29)request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,Uri.parse(item.url).getLastPathSegment());
                else{browser(item.url);return;}
                long id=getSystemService(DownloadManager.class).enqueue(request);
                message("Передано Android · задание "+id);
            }catch(Exception e){message("Системные загрузки недоступны. Проверьте настройки устройства.");}
        });
    }
    void browser(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}
        catch(Exception e){message("Браузер недоступен");}
    }
    void network(){
        page("Домашняя сеть",this::home);
        group("Между телефонами");
        hint("Оба телефона должны находиться в одной частной сети Wi-Fi. Выберите до 20 текстов для синхронизации. Получатель проверит и добавит новые версии. Для обмена в обе стороны повторите передачу со второго телефона.");
        button("Выбрать материалы",true,()->{
            List<Doc> items=new ArrayList<>();for(Doc d:docs)if(d.portable())items.add(d);
            if(items.isEmpty()){message("Сохраните статью или заметку");return;}
            boolean[] selected=new boolean[items.size()];
            new FieldDialog(this).setTitle("Выберите материалы")
                .setMultiChoiceItems(items.stream().map(d->d.title).toArray(String[]::new),selected,(dialog,i,on)->selected[i]=on)
                .setNegativeButton("Отмена",null).setPositiveButton("Далее",(dialog,n)->{
                    List<Doc> batch=new ArrayList<>();
                    for(int i=0;i<items.size();i++)if(selected[i])batch.add(items.get(i));
                    if(batch.isEmpty()||batch.size()>KnowledgeLink.MAX_ITEMS){message("Выберите от 1 до 20 записей");return;}
                    offer(batch);
                }).show();
        });
        EditText invite=secret("Код с другого телефона");
        button("Получить материалы",false,()->{
            String code=val(invite);invite.setText("");
            work(()->KnowledgeLink.receive(code,KnowledgeLink.wifi(this)),this::preview);
        });
        group("Серверы в браузере");
        hint("Укажите адрес своего сервера, например http://192.168.1.20:8080 для NOMAD. Для Kolibri часто используется порт 8080. HTTP подходит только для доверенной домашней сети.");
        for(String name:new String[]{"NOMAD","Kolibri"}){
            EditText address=field(name,settings.getString(name,""),1);
            button("Открыть "+name,false,()->{
                try{
                    String url=KnowledgeNet.home(val(address));settings.edit().putString(name,url).apply();browser(url);
                }catch(Exception e){message("Введите локальный адрес с http:// или https://");}
            });
        }
    }
    void preview(List<Doc> batch){
        page("Получено по Wi-Fi",this::network);
        hint("Получено записей · "+batch.size()+". При добавлении совпадающие копии пропускаются. Разные версии хранятся отдельно.");
        button("Добавить в библиотеку",true,()->db(store->store.merge(batch),n->{
            clearSearch();
            reload(()->{library("");message("Добавлено · "+n+"   Уже на устройстве · "+(batch.size()-n));});
        }));
        for(Doc d:batch)tile(R.drawable.atlas_book,p.accent,d.title,size(d.size),()->{
            page(d.title,()->preview(batch));if(!d.source.isEmpty())hint(d.source);block(d.body);
        });
    }
    void offer(Doc original){offer(Collections.singletonList(original));}
    void offer(List<Doc> selection){
        StringBuilder titles=new StringBuilder();
        for(Doc doc:selection)titles.append(doc.title).append("\n");
        confirm("Открыть разовую передачу?",titles+"\nШифрование AES-GCM. Код содержит ключ. Показывайте его только получателю.","Начать",()->{
            int token=++generation;
            busy=true;message("Подготовка…");
            if(!StudioUI.submit(this,()->{
                KnowledgeLink opened=null;
                String result="Не удалось открыть локальный порт";
                try{
                    List<Doc> batch=new ArrayList<>();
                    try(KnowledgeStore store=new KnowledgeStore(this)){
                        for(Doc item:selection){
                            Doc d=store.get(item.id);require(d!=null,"Материал удалён");
                            if(d.type.equals("wiki"))d=Doc.text("note",d.title,d.body+"\n\n"+wikiCredit(d),"");
                            batch.add(d);
                        }
                    }
                    byte[] payload=KnowledgeLink.encode(batch);
                    if(token!=generation)return;
                    KnowledgeLink session=new KnowledgeLink(KnowledgeLink.wifi(this));
                    opened=session;
                    synchronized(this){
                        if(token!=generation)return;
                        link=session;
                    }
                    runOnUiThread(()->{
                        if(token!=generation||isFinishing()||isDestroyed()){session.close();return;}
                        busy=false;previous=this::network;start("Передача по Wi-Fi");
                        group("Записей · "+batch.size()+"   "+size(payload.length));
                        hint("Скопируйте код на второй телефон. Приглашение действует две минуты до первого подключения. Оставьте экран открытым.");
                        block(session.invitation());button("Остановить передачу",true,this::network);
                        list.postDelayed(()->{if(link==session){network();message("Время передачи истекло");}},135000);
                    });
                    result="Соединение прервано или истекло время";
                    session.send(payload);result="Второй телефон принял материалы для просмотра";
                }catch(AiNet.Problem e){result=e.getMessage();}
                catch(Exception ignored){}
                finally{if(opened!=null)opened.close();}
                String summary=result;
                runOnUiThread(()->{if(token==generation&&!isDestroyed()&&!isFinishing()){
                    busy=false;network();message(summary);
                }});
            })){busy=false;message("Сейчас передача недоступна");}
            else preparing=true;
        });
    }
    void storage(){
        page("Хранилище и скорость",this::home);
        long local=0,external=0;
        for(Doc d:docs)if(d.source.startsWith("content:"))external+=Math.max(0,d.size);else local+=Math.max(0,d.size);
        block("Материалы · "+docs.size()+" из "+MAX_ROWS+"\nСохранённые тексты · "+size(local)+"\nПодключённые файлы · "+size(external)+"\nСвободно на разделе приложения · "+size(getFilesDir().getUsableSpace()));
        button("Проверить скорость",true,()->work(KnowledgeStore::benchmark,this::block));
        hint("Измеряется хеширование и поиск по пробным текстам. Результат зависит от загрузки телефона.");
        group("Управление библиотекой");
        hint("Удаление записи отключает файл от библиотеки. Оригиналы документов и загрузки остаются на устройстве.");
        if(!docs.isEmpty())button("Удалить запись",false,()->StudioUI.menu(this,"Материалы",docs.stream().map(d->d.title).toArray(String[]::new),i->{
            Doc d=docs.get(i);confirm("Удалить запись?",d.title+"\nЛокальный текст и прогресс урока будут потеряны.","Удалить",()->
                db(store->{store.delete(d.id);return store.list();},rows->{docs=rows;clearSearch();storage();}));
        }));
    }
}
