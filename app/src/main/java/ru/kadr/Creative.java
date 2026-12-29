package ru.kadr;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.function.*;
import ru.atlas.one.OnePalette;
import ru.tools.FieldDialog;
import static ru.kadr.Folio.*;

/** Кадр → Творческая студия. Every project lives in private storage. */
public final class Creative extends Base {
    static final int PHOTO_OPEN=101,LAYER_OPEN=102,CLIP=103,PIP=104,AUDIO=105,REFERENCE=106,RESTORE=107,WRITE=110,STILLS=111,CAPTIONS=112,SOUND_VIDEO=113,STICKER=114;
    int cursor;
    static final int[] COLORS={0xffff8b69,0xff8ab6ff,0xff67daba,0xffc5a3ff,0xffffcd63,0xffef93cf,0xff8edbff};
    static final String[] NOTES={"Цвет и ретушь","Клипы, фото, звук и титры","Кисти и слои","Шаблоны","Кадры и GIF","Runway API","История и копии"};
    File root;
    OnePalette palette;
    Folio project;
    int page=-1;
    boolean busy;
    ScrollView scroll;
    TextView notice;
    File export;
    int savedScroll;
    int tool,ink=0xff126de5,brush=16,tolerance=46;
    String aiPrompt="",aiRef="";
    int aiMode;
    boolean portrait;
    ArtBoard art;
    interface Edit{void run()throws Exception;}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        palette=new OnePalette(this);palette.apply(this);
        white=palette.ink;dim=palette.muted;accent=palette.accent;bg=palette.window;card=palette.card;
        root=new File(getFilesDir(),"creative");root.mkdirs();
        if(state!=null){
            cursor=state.getInt("cursor");aiMode=state.getInt("model");portrait=state.getBoolean("portrait");
            aiRef=state.getString("ref","");tool=state.getInt("tool");ink=state.getInt("ink",ink);
            String file=state.getString("out","");
            if(file.matches("studio-[a-z0-9-]+\\.(jpg|png|gif|mp4|m4a|srt|zip)"))export=new File(getCacheDir(),file);
            String name=state.getString("project","");
            if(name.matches("[0-9a-f-]{36}")){
                try{project=Folio.load(new File(root,name));editor(null);return;}
                catch(Exception e){toast("Не удалось восстановить проект");}
            }
            if(state.getInt("page")==AI){cloud();return;}
            if(state.getInt("page")==PROJECTS){header(PROJECTS,"Мои проекты");body.post(()->{if(!busy&&page==PROJECTS)projects();});return;}
        }
        home();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putInt("cursor",cursor);state.putInt("page",page);state.putInt("model",aiMode);state.putBoolean("portrait",portrait);
        state.putString("ref",aiRef);state.putInt("tool",tool);state.putInt("ink",ink);
        if(project!=null)state.putString("project",project.dir.getName());
        if(export!=null)state.putString("out",export.getName());
    }
    @SuppressWarnings("deprecation") @Override public void onBackPressed(){back();}
    void back(){
        if(busy){toast("Операция ещё выполняется");return;}
        if(page<0)finish();else {if(page==AI)forgetRef();home();}
    }
    @Override protected void onDestroy(){
        if(isFinishing())forgetRef();
        super.onDestroy();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(art!=null)art.resize();
    }
    void header(int type,String subtitle){
        page=type;art=null;
        body=box(false);body.setPadding(dp(16),dp(14),dp(16),dp(30));
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(bg);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            Rect r=ru.tools.SystemBars.edges(i);v.setPadding(r.left,r.top,r.right,r.bottom);return i;
        });
        scroll.addView(body);setContentView(scroll);
        heading=box(true);
        heading.addView(ru.atlas.one.Design.back(this,palette,this::back));
        TextView title=label(type<0?"Творческая студия":TITLES[type],22,white);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
        flex(heading,title);body.addView(heading);
        notice=label(subtitle,14,dim);notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(notice);space(body,10);
    }
    TextView action(String title,boolean primary,Runnable fn){
        TextView v=button(title,primary,()->{if(!busy)fn.run();});
        v.setTextSize(14);
        if(primary)v.setTextColor(OnePalette.foreground(accent));
        return v;
    }
    void primary(String label,Runnable fn){body.addView(action(label,true,fn));space(body,8);}
    void line(String name,String value,Runnable fn){
        LinearLayout cardView=box(true);
        cardView.setPadding(dp(15),dp(8),dp(13),dp(8));cardView.setMinimumHeight(dp(60));
        cardView.setBackground(ru.tools.StudioUI.action(cardView,card,accent,dp(17)));
        LinearLayout words=box(false);
        TextView t=label(name,16,white);t.setTypeface(Typeface.DEFAULT_BOLD);words.addView(t);
        if(!value.isEmpty())words.addView(label(value,13,dim));
        flex(cardView,words);cardView.addView(label("  ›",24,accent));
        cardView.setOnClickListener(v->{if(!busy)fn.run();});cardView.setFocusable(true);
        body.addView(cardView);space(body,7);
    }
    void strip(String[] labels,IntConsumer onClick){
        HorizontalScrollView s=new HorizontalScrollView(this);s.setHorizontalScrollBarEnabled(false);
        LinearLayout row=box(true);s.addView(row);
        for(int i=0;i<labels.length;i++){int pos=i;
            row.addView(action(labels[i],false,()->onClick.accept(pos)));space(row,6);
        }
        body.addView(s);space(body,7);
    }
    void menu(String title,String[] names,IntConsumer choose){
        super.menu(title,names,i->{if(!busy)choose.accept(i);});
    }
    void ask(String name,String initial,Consumer<String> accept){
        EditText t=new EditText(this);t.setText(initial);t.setHint(name);t.setSelectAllOnFocus(true);
        t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(180)});t.setMaxLines(4);
        new FieldDialog(this).setTitle(name).setView(t).setNegativeButton("Отмена",null)
            .setPositiveButton("Готово",(d,i)->{
                String v=t.getText().toString().trim();
                if(!v.isEmpty())accept.accept(v);else toast("Введите текст");
            }).show();
    }
    void sliders(String title,String[] names,int[][] values,Consumer<int[]> accept){
        int[] result=new int[names.length];
        LinearLayout form=box(false);
        for(int i=0;i<names.length;i++){
            int pos=i,min=values[i][0],max=values[i][1];result[i]=Math.max(min,Math.min(max,values[i][2]));
            TextView label=label(names[i]+"   "+result[i],15,white);
            form.addView(label);
            SeekBar bar=new SeekBar(this);bar.setMax(max-min);bar.setProgress(result[i]-min);
            bar.setContentDescription(names[i]);bar.setMinimumHeight(dp(44));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar s,int v,boolean user){result[pos]=min+v;label.setText(names[pos]+"   "+result[pos]);}
                public void onStartTrackingTouch(SeekBar s){}
                public void onStopTrackingTouch(SeekBar s){}
            });
            form.addView(bar);
        }
        ScrollView area=new ScrollView(this);area.addView(form);
        new FieldDialog(this).setTitle(title).setView(area).setNegativeButton("Отмена",null)
            .setPositiveButton("Применить",(d,i)->accept.accept(result)).show();
    }
    void confirm(String label,String message,String ok,Runnable run){
        new FieldDialog(this).setTitle(label).setMessage(message).setNegativeButton("Отмена",null)
            .setPositiveButton(ok,(d,i)->{if(!busy)run.run();}).show();
    }
    void home(){
        project=null;savedScroll=0;
        header(-1,"КАДР    /    Новая работа");
        for(int j=0;j<6;j+=2){
            LinearLayout row=box(true);
            for(int i=j;i<j+2;i++){
                int id=i;
                LinearLayout panel=box(false);
                panel.setBackground(ru.tools.StudioUI.action(panel,card,accent,dp(21)));
                panel.setPadding(dp(12),dp(12),dp(12),dp(10));
                View icon=new View(this){
                    @Override protected void onDraw(Canvas c){
                        float w=getWidth(),h=getHeight();Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                        p.setColor(COLORS[id]);c.drawRoundRect(0,0,w,h,dp(14),dp(14),p);
                        c.save();c.translate(w*.5f,h*.5f);c.scale(h/100,h/100);
                        p.setColor(0x3316223c);c.drawCircle(42,-24,52,p);
                        p.setColor(0xff16223c);p.setStrokeWidth(6);p.setStrokeJoin(Paint.Join.ROUND);
                        p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);
                        if(id==0){c.drawRoundRect(-36,-27,36,27,8,8,p);c.drawCircle(13,-9,6,p);
                            c.drawLine(-32,17,-11,-5,p);c.drawLine(-11,-5,17,25,p);}
                        if(id==1){for(int k=-1;k<2;k++)c.drawLine(-36+k*10,20*k,35-k*7,20*k,p);
                            p.setColor(Color.WHITE);c.drawLine(-5,-32,-5,32,p);}
                        if(id==2){c.rotate(36);c.drawRoundRect(-10,-34,10,10,4,4,p);c.drawLine(-10,10,0,31,p);c.drawLine(0,31,10,10,p);}
                        if(id==3){c.drawRect(-32,-25,-7,25,p);c.drawRect(4,-25,32,-6,p);c.drawCircle(18,14,11,p);}
                        if(id==4){c.drawCircle(-21,0,21,p);p.setColor(Color.WHITE);c.drawCircle(0,0,21,p);p.setColor(0xff16223c);c.drawCircle(21,0,21,p);}
                        if(id==5){for(int k=0;k<4;k++){c.drawLine(0,-32,9,-9,p);c.drawLine(9,-9,32,0,p);c.rotate(90);}c.drawPoint(29,-26,p);}
                        c.restore();
                    }
                };
                panel.addView(icon,-1,dp(68));space(panel,7);
                TextView title=label(TITLES[i],15,white);title.setTypeface(Typeface.DEFAULT_BOLD);
                panel.addView(title);panel.addView(label(NOTES[i],13,dim));
                panel.setFocusable(true);panel.setOnClickListener(v->{if(!busy)open(id);});
                if(i!=j)space(row,10);
                row.addView(panel,new LinearLayout.LayoutParams(0,-2,1));
            }
            body.addView(row);space(body,10);
        }
        line("Мои проекты","Продолжить работу, восстановить версию",this::projects);
        if(ru.tools.StudioUI.motion(this))ru.tools.StudioUI.reveal(body);
    }
    void open(int type){
        if(type==AI){cloud();return;}
        if(type==PROJECTS){projects();return;}
        if(type==PHOTO){pick(PHOTO_OPEN);return;}
        if(type==DESIGN){menu("Выберите макет",CanvasLab.TEMPLATES,n->createNew(type,n));return;}
        if(type==ART||type==ANIM){
            menu("Размер холста",new String[]{"Квадрат · 960 × 960","Альбом · 1280 × 720","Портрет · 720 × 1280","Прозрачный · 960 × 960"},n->createNew(type,n));return;
        }
        createNew(type,0);
    }
    void createNew(int kind,int variant){
        work("Создание проекта",()->{
            Folio p=Folio.create(root,kind,TITLES[kind]+" · "+new java.text.SimpleDateFormat("dd.MM HH:mm",Locale.ROOT).format(new Date()));
            if(kind==DESIGN)CanvasLab.template(p,variant);
            else if(kind==ART||kind==ANIM){
                if(variant==1||variant==2){set(p.doc,"w",variant==1?1280:720);set(p.doc,"h",variant==1?720:1280);}
                if(variant==3)set(p.doc,"paper",0);
            }
            p.save(kind==DESIGN?CanvasLab.TEMPLATES[variant]:"Размер холста");
            return p;
        },this::enter);
    }
    void enter(Folio p){
        cursor=0;project=p;tool=p.kind()==DESIGN?5:p.kind()==PHOTO?6:0;savedScroll=0;refresh();
    }
    void projects(){
        project=null;header(PROJECTS,"На этом устройстве · до 25 версий работы");
        primary("Открыть проект из ZIP",()->pick(RESTORE));
        work("Читаю проекты",()->{
            File[] list=root.listFiles(f->f.isDirectory()&&f.getName().matches("[0-9a-f-]{36}"));
            if(list==null)list=new File[0];
            Arrays.sort(list,(a,b)->Long.compare(new File(b,"state.json").lastModified(),new File(a,"state.json").lastModified()));
            ArrayList<String[]> rows=new ArrayList<>();
            for(File file:list){
                try{
                    Folio f=Folio.load(file);
                    rows.add(new String[]{file.getName(),f.doc.optString("name"),TITLES[f.kind()]+"   ·   "+
                        android.text.format.DateFormat.format("dd.MM.yyyy HH:mm",f.index.getBaseFile().lastModified())});
                }catch(Exception invalid){rows.add(new String[]{file.getName(),"Не удалось открыть проект","Повреждён файл описания"});}
            }
            return rows;
        },rows->{
            if(rows.isEmpty())body.addView(label("Здесь появятся ваши работы. Первая правка сохранится автоматически.",16,white));
            for(String[] row:rows){
                File dir=new File(root,row[0]);
                line(row[1],row[2],()->menu(row[1],new String[]{"Открыть","Переименовать","Экспорт проекта в ZIP","Удалить с устройства"},i->{
                    if(i==0)work("Открываю",()->Folio.load(dir),this::enter);
                    if(i==1)ask("Название",row[1],name->work("Сохраняю",()->{
                        Folio f=Folio.load(dir);set(f.doc,"name",name);f.save("Название");return true;
                    },ok->projects()));
                    if(i==2)work("Упаковка проекта",()->pack(Folio.load(dir)),this::send);
                    if(i==3)confirm("Удалить проект?",row[1]+"\nВсе сохранённые версии будут удалены.","Удалить",()->work("Удаление",()->{
                        Folio.erase(dir);if(dir.exists())throw new IOException("Удаление не завершено");return true;
                    },ok->projects()));
                }));
            }
            primary("Новая работа",this::home);
        });
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){return busy||super.dispatchTouchEvent(e);}
    <T> void work(String message,Work<T> task,Consumer<T> done){
        if(busy)return;
        busy=true;
        final boolean intensive=message.startsWith("Экспорт")||message.equals("Упаковка проекта")||message.equals("Сохраняю копию")
            ||message.equals("Озвучка")||message.equals("Автомонтаж")||message.equals("Импорт дорожки")||message.equals("Восстановление")||message.equals("Проверяю результат");
        final AlertDialog progress=intensive?new FieldDialog(this).setTitle(message).setCancelable(false)
            .setView(new ProgressBar(this)).show():null;
        CharSequence status=notice.getText();notice.setText(message+"…");
        if(!ru.tools.StudioUI.submit(this,()->{
            try{
                T result=task.run();
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    if(progress!=null)progress.dismiss();busy=false;notice.setText(status);done.accept(result);
                });
            }catch(Exception|OutOfMemoryError err){
                String reason=err instanceof IOException&&err.getMessage()!=null&&!err.getMessage().contains("://")
                    ?err.getMessage():err instanceof OutOfMemoryError?"Недостаточно памяти":"Проверьте файл, доступ и свободное место";
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    if(progress!=null)progress.dismiss();busy=false;notice.setText(status);
                    // A rollback replaces the JSON tree. Rebind the controls before the next edit.
                    if(project!=null&&page==MOVIE&&project.kind()==MOVIE)editor(null);
                    toast(reason);
                });
            }
        })){if(progress!=null)progress.dismiss();busy=false;notice.setText(status);}
    }
    Bitmap render()throws Exception{return project.kind()==MOVIE?null:CanvasLab.render(project,project.doc.optInt("frame"));}
    void refresh(){
        if(project!=null&&page!=project.kind())header(project.kind(),"Загрузка");
        work("Открываю проект",this::render,this::editor);
    }
    void change(String label,Edit edit){
        savedScroll=scroll.getScrollY();
        work(label,()->{
            JSONObject before=Folio.copy(project.doc);
            int beforeTime=cursor;
            Set<String> existing=project.kind()==MOVIE?new HashSet<>(Arrays.asList(Objects.requireNonNull(project.dir.list()))):null;
            try{
                edit.run();
                Bitmap b=render();
                if(label!=null)project.save(label);
                return b;
            }catch(Exception|OutOfMemoryError err){
                project.doc=before;cursor=beforeTime;
                if(existing!=null){
                    File[] files=project.dir.listFiles();
                    if(files!=null)for(File file:files)if(!existing.contains(file.getName())&&file.getName().matches("[a-f0-9-]{36}[.](mp4|png|audio)"))file.delete();
                }
                throw err;
            }
        },this::editor);
    }
    void onStroke(List<float[]> path){
        ArtBoard board=art;
        JSONObject before=Folio.copy(project.doc);
        int selectedTool=tool;
        work(CanvasLab.BRUSHES[tool],()->{
            try{
                CanvasLab.paint(project,selectedTool,ink,brush,tolerance,path);
                Bitmap b=render();
                project.save(CanvasLab.BRUSHES[selectedTool]);
                return b;
            }catch(Exception|OutOfMemoryError e){project.doc=before;throw e;}
        },b->{board.bitmap=b;board.invalidate();});
    }
    void history(int pos){
        if(pos<0||pos>=project.entries().length){toast("Нет других версий");return;}
        savedScroll=scroll.getScrollY();
        work("Восстановление",()->{
            Folio next=Folio.load(project.dir);
            Bitmap b=next.kind()==MOVIE?null:next.renderAt(pos);
            next.seek(pos);project=next;return b;
        },this::editor);
    }
    void editor(Bitmap b){
        Folio f=project;
        header(f.kind(),f.doc.optString("name")+"   ·   "+(f.kind()==MOVIE?
            String.format(Locale.forLanguageTag("ru"),"%.2f с",Montage.duration(f)):f.w()+" × "+f.h())+"   ·   Сохранено");
        strip(new String[]{"Экспорт","Отменить","Вернуть","История","Название"},i->{
            if(i==0)formats();
            if(i==1)history(f.position()-1);
            if(i==2)history(f.position()+1);
            if(i==3)menu("Версии проекта",f.entries(),this::history);
            if(i==4)ask("Название",f.doc.optString("name"),s->change("Название",()->set(f.doc,"name",s)));
        });
        if(page==MOVIE)new MoviePanel(this).show();
        else{
            art=new ArtBoard(this,b);art.show();
            if(b==null)body.post(()->{if(!busy&&project==f)refresh();});
        }
        int y=savedScroll;
        ScrollView view=scroll;
        if(y>0)view.post(()->view.scrollTo(0,y));
    }
    void pick(int id){
        String type=id==CAPTIONS?"*/*":id==SOUND_VIDEO?"video/*":id==RESTORE?"application/zip":id==AUDIO?"audio/*":id==CLIP||id==PIP||id==REFERENCE&&aiMode==4?"video/*":"image/*";
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(type).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,id==CLIP||id==STILLS).putExtra(Intent.EXTRA_LOCAL_ONLY,false),id);}
        catch(ActivityNotFoundException e){toast("Нет приложения для выбора файлов");}
    }
    File incoming(Uri uri,File file,long limit)throws Exception{
        boolean ok=false;
        try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file)){
            if(in==null||Base.copy(in,out,Math.min(limit,file.getParentFile().getUsableSpace()-(32L<<20)))<=0)
                throw new IOException("Файл пуст или недоступен");
            ok=true;return file;
        }finally{if(!ok)file.delete();}
    }
    @Override protected void onActivityResult(int code,int result,Intent intent){
        super.onActivityResult(code,result,intent);
        if(result==RESULT_OK&&intent!=null&&project!=null&&page==MOVIE&&(code==CLIP||code==STILLS)){
            ArrayList<Uri> items=new ArrayList<>();
            ClipData clips=intent.getClipData();
            if(clips!=null){
                if(clips.getItemCount()>CutPlan.MAX){toast("Выберите до 24 файлов");return;}
                for(int i=0;i<clips.getItemCount();i++)items.add(clips.getItemAt(i).getUri());
            }else if(intent.getData()!=null)items.add(intent.getData());
            if(!items.isEmpty())importCuts(items,code==STILLS);
            return;
        }
        if(result!=RESULT_OK||intent==null||intent.getData()==null){
            if(code==WRITE&&export!=null){export.delete();export=null;}
            return;
        }
        Uri uri=intent.getData();
        if(!"content".equals(uri.getScheme())){toast("Выберите документ через системное окно");return;}
        if(code==WRITE&&export!=null){
            File source=export;
            work("Сохраняю копию",()->{
                try(InputStream in=new FileInputStream(source);OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null||Base.copy(in,out,Long.MAX_VALUE)!=source.length())throw new IOException("Не удалось записать файл");
                }
                source.delete();return true;
            },ok->{
                export=null;
                if(source.getName().endsWith(".zip")){toast("Копия сохранена");return;}
                new FieldDialog(this).setTitle("Копия сохранена").setMessage("Файл доступен в выбранной папке.")
                    .setNegativeButton("Готово",null).setPositiveButton("Поделиться",(dialog,index)->{
                        try{startActivity(Intent.createChooser(shareIntent(uri,contentType(source)),"Отправить копию"));}
                        catch(ActivityNotFoundException|SecurityException problem){toast("Откройте файл в выбранной папке, чтобы поделиться");}
                    }).show();
            });return;
        }
        if(code==RESTORE){
            work("Восстановление",()->{
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    return Restore.unzip(root,in);
                }
            },this::enter);return;
        }
        if(code==REFERENCE){reference(uri);return;}
        if(code==PHOTO_OPEN){
            work("Открываю фото",()->{
                File file=incoming(uri,File.createTempFile("pic-",".tmp",getCacheDir()),64L<<20);
                Folio f=null;
                try{
                    f=Folio.create(root,PHOTO,"Моё фото");
                    CanvasLab.importPhoto(f,file,true);f.save("Импорт фото");return f;
                }catch(Exception e){if(f!=null)Folio.erase(f.dir);throw e;}
                finally{file.delete();}
            },this::enter);return;
        }
        if(project==null)return;
        if(code==CAPTIONS&&page==MOVIE){
            change("Импорт SRT",()->{
                try(InputStream in=getContentResolver().openInputStream(uri)){CutPlan.importSrt(project,in);}
            });return;
        }
        if(code==STICKER&&page==MOVIE){
            change("Наклейка",()->{
                File file=incoming(uri,File.createTempFile("sticker-",".tmp",getCacheDir()),64L<<20);
                try{
                    Bitmap b=CanvasLab.decode(file);
                    try{
                        set(project.doc,"pip",CanvasLab.raster(project,b));
                        set(project.doc,"pipStill",true);set(project.doc,"pipAt",cursor);
                        int length=Math.max(100,Math.min(7200000,CutPlan.ms(project)-cursor));
                        set(project.doc,"pipDuration",Math.max(200,Math.min(7200000,CutPlan.ms(project))));
                        set(project.doc,"pipLength",length);set(project.doc,"key",0);
                    }finally{b.recycle();}
                }finally{file.delete();}
            });return;
        }
        if(code==SOUND_VIDEO)code=AUDIO;
        final int track=code;
        if(code==LAYER_OPEN)change("Добавлено фото",()->{
            File file=incoming(uri,File.createTempFile("pic-",".tmp",getCacheDir()),64L<<20);
            try{CanvasLab.importPhoto(project,file,false);}finally{file.delete();}
        });
        else if(code>=CLIP&&code<=AUDIO)change("Импорт дорожки",()->{
            File asset=incoming(uri,project.asset(track==AUDIO?"audio":"mp4"),2L<<30);
            try{Montage.add(project,asset,track-CLIP);}catch(Exception e){asset.delete();throw e;}
        });
    }
    void importCuts(List<Uri> items,boolean still){
        if(items.size()+project.clips().length()>CutPlan.MAX){toast("На шкале помещается до 24 клипов");return;}
        for(Uri u:items)if(u==null||!"content".equals(u.getScheme())){toast("Выберите файлы через системное окно");return;}
        change("Импорт дорожки",()->{
            int offset=project.clips().length();
            for(Uri u:items){
                if(still){
                    File tmp=incoming(u,File.createTempFile("picture-",".tmp",getCacheDir()),64L<<20);
                    try{
                        Bitmap b=CanvasLab.decode(tmp);
                        try{project.clips().put(CutPlan.photo(CanvasLab.raster(project,b),3000));}
                        finally{b.recycle();}
                    }finally{tmp.delete();}
                }else{
                    File asset=incoming(u,project.asset("mp4"),2L<<30);
                    Montage.add(project,asset,0);
                }
            }
            cursor=CutPlan.start(project,offset);
        });
    }
    void photoMovie(){
        Folio src=project;
        work("Создаю видео",()->{
            Bitmap b=CanvasLab.render(src,src.doc.optInt("frame"));
            Folio movie=null;
            try{
                movie=Folio.create(root,MOVIE,"История · "+src.doc.optString("name").substring(0,Math.min(140,src.doc.optString("name").length())));
                set(movie.doc,"ratio",b.getWidth()==b.getHeight()?2:b.getWidth()>b.getHeight()?0:1);
                movie.clips().put(CutPlan.photo(CanvasLab.raster(movie,b),3000));movie.save("Изображение из студии");return movie;
            }catch(Exception e){if(movie!=null)Folio.erase(movie.dir);throw e;}
            finally{b.recycle();}
        },this::enter);
    }
    File cache(String ext)throws IOException{return File.createTempFile("studio-","."+ext,getCacheDir());}
    File pack(Folio p)throws Exception{
        File file=cache("zip");try{p.archive(file);return file;}catch(Exception e){file.delete();throw e;}
    }
    void formats(){
        String[] types=page==MOVIE?new String[]{"mp4","m4a","srt","zip"}:page==ANIM?new String[]{"gif","mp4","png","zip"}:
            new String[]{"png","jpg","zip"};
        String[] labels=new String[types.length];
        for(int i=0;i<labels.length;i++)labels[i]=types[i].equals("zip")?"ZIP · проект с историей":types[i].toUpperCase(Locale.ROOT)
            +(types[i].equals("png")&&page==ANIM?" · текущий кадр":"");
        menu("Сохранить копию",labels,i->produce(types[i],false));
    }
    void produce(String ext,boolean preview){
        Folio f=project;
        work("Экспорт "+ext.toUpperCase(Locale.ROOT),()->{
            if("zip".equals(ext))return pack(f);
            File out=cache(ext);boolean done=false;
            try{
                if(f.kind()==MOVIE){
                    if("srt".equals(ext))CutPlan.writeSrt(f,out);
                    else MovieRender.run(f,out);
                }
                else if("mp4".equals(ext)||"gif".equals(ext))Montage.animate(f,out);
                else{
                    Bitmap b=CanvasLab.render(f,f.doc.optInt("frame"));
                    try{CanvasLab.save(b,out,"jpg".equals(ext));}finally{b.recycle();}
                }
                if(out.length()==0)throw new IOException("Кодировщик вернул пустой файл");
                done=true;return out;
            }finally{if(!done)out.delete();}
        },preview?this::play:this::send);
    }
    static Intent shareIntent(Uri uri,String type){
        Intent i=new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM,uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("Копия",uri));
        return i;
    }
    static String contentType(File file){
        String ext=file.getName().substring(file.getName().lastIndexOf('.')+1);
        return "m4a".equals(ext)?"audio/mp4":"srt".equals(ext)?"application/x-subrip":"mp4".equals(ext)?"video/mp4":"zip".equals(ext)?"application/zip":"jpg".equals(ext)?"image/jpeg":"image/"+ext;
    }
    void send(File file){
        export=file;
        String type=contentType(file),ext=file.getName().substring(file.getName().lastIndexOf('.')+1);
        try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(type).putExtra(Intent.EXTRA_TITLE,"Atlas-"+System.currentTimeMillis()+"."+ext),WRITE);}
        catch(ActivityNotFoundException bad){toast("Не найдено приложение для сохранения");file.delete();export=null;}
    }
    void play(File file){
        VideoView player=new VideoView(this);MediaController controls=new MediaController(this);
        FrameLayout wrap=new FrameLayout(this);wrap.setMinimumHeight(dp(240));wrap.setBackgroundColor(Color.BLACK);
        wrap.addView(player,new FrameLayout.LayoutParams(-1,Math.max(dp(200),getResources().getDisplayMetrics().heightPixels/2),Gravity.CENTER));
        AlertDialog d=new FieldDialog(this).setTitle("Просмотр").setView(wrap).setNegativeButton("Закрыть",null)
            .setPositiveButton("Сохранить MP4",(dialog,i)->send(file)).show();
        d.setOnDismissListener(v->{player.stopPlayback();if(export!=file)file.delete();});
        player.setMediaController(controls);player.setVideoPath(file.getPath());
        player.setOnPreparedListener(mp->{mp.setLooping(true);player.start();});
        player.setOnErrorListener((mp,a,b)->{toast("Этот телефон не может показать результат");return true;});
    }
    SharedPreferences tasks(){return getSharedPreferences("creative.tasks",MODE_PRIVATE);}
    void reference(Uri uri){
        work("Подготовка образца",()->{
            File ref=cache(aiMode==4?"mp4":"jpg");
            try{
                if(aiMode==4){
                    incoming(uri,ref,3600000);Montage.inspect(ref,false);
                    try(DataInputStream data=new DataInputStream(new FileInputStream(ref))){
                        data.readInt();if(data.readInt()!=0x66747970)throw new IOException("Выберите видео MP4");
                    }
                }else{
                    File original=incoming(uri,File.createTempFile("original-",".tmp",getCacheDir()),64L<<20);
                    try{
                        Bitmap b=CanvasLab.decode(original);CanvasLab.save(b,ref,true);b.recycle();
                    }finally{original.delete();}
                }
                if(ref.length()>3600000)throw new IOException("Нужен образец до 3,6 МБ");
                return ref;
            }catch(Exception bad){ref.delete();throw bad;}
        },ref->{forgetRef();aiRef=ref.getName();cloud();});
    }
    void forgetRef(){if(!aiRef.isEmpty())new File(getCacheDir(),aiRef).delete();aiRef="";}
    void credentials(String title,String detail,String action,Consumer<String> run){
        EditText key=new EditText(this);key.setHint("API-ключ Runway");
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);key.setSaveEnabled(false);
        AlertDialog d=new FieldDialog(this).setTitle(title).setMessage(detail).setView(key).setNegativeButton("Отмена",null)
            .setPositiveButton(action,(dialog,i)->{
                String secret=key.getText().toString().trim();key.setText("");run.accept(secret);
            }).create();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
    }
    void cloud(){
        project=null;header(AI,"Runway · подключение по HTTPS");
        line("Задача",RunwayDesk.LABELS[aiMode]+"  /  "+RunwayDesk.MODELS[aiMode],
            ()->menu("Режим",RunwayDesk.LABELS,n->{if(aiMode!=n)forgetRef();aiMode=n;cloud();}));
        EditText prompt=new EditText(this);prompt.setMinLines(3);prompt.setMaxLines(8);
        prompt.setTextColor(white);prompt.setHintTextColor(dim);prompt.setGravity(Gravity.TOP);
        prompt.setBackground(fill(card,18));prompt.setPadding(dp(16),dp(14),dp(16),dp(14));
        prompt.setHint("Опишите сцену, свет или нужные изменения");
        prompt.setFilters(new InputFilter[]{new InputFilter.LengthFilter(950)});
        prompt.setText(aiPrompt);
        prompt.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){aiPrompt=s.toString();}
            public void afterTextChanged(Editable e){}
        });
        body.addView(prompt);space(body,9);
        if(RunwayDesk.needsFile(aiMode))
            line(aiMode==4?"Видео MP4 до 3,6 МБ":"Фото-образец",aiRef.isEmpty()?"Выбрать на устройстве":
                "Выбрано · "+new File(getCacheDir(),aiRef).length()/1024+" КиБ · заменить",()->pick(REFERENCE));
        if(aiMode!=4)line("Ориентация",portrait?"Вертикальная 9 × 16":"Горизонтальная 16 × 9",()->{portrait=!portrait;cloud();});
        body.addView(label("Генерация расходует кредиты Runway. Для проверки статуса понадобится тот же ключ. На устройстве сохраняются только номер и вид задания.",14,dim));
        space(body,8);
        primary("Подготовить запрос",()->{
            if(aiPrompt.trim().isEmpty()){toast("Введите описание");return;}
            if(RunwayDesk.needsFile(aiMode)&&aiRef.isEmpty()){toast("Выберите образец");return;}
            String summary=RunwayDesk.LABELS[aiMode]+" · "+RunwayDesk.MODELS[aiMode]+(aiMode==2||aiMode==3?" · 5 с":"")+
                "\nRunway получит текст"+(aiMode==4?" и видео со звуком":RunwayDesk.needsFile(aiMode)?" и фото":"")+
                ". Возможна оплата по тарифу Runway. Ключ не сохраняется.\n\n"+aiPrompt;
            credentials("Отправить в Runway?",summary,"Отправить",key->work("Создаю задание",()->{
                String id=RunwayDesk.start(aiMode,aiPrompt,portrait,new File(getCacheDir(),aiRef),key);
                tasks().edit().putInt(id,aiMode).commit();return id;
            },id->{forgetRef();aiPrompt="";cloud();toast("Запрос принят. Проверьте статус в списке ниже.");}));
        });
        body.addView(label("Мои задания",18,white));
        for(Map.Entry<String,?> entry:tasks().getAll().entrySet()){
            String id=entry.getKey();int mode=(int)entry.getValue();
            line(RunwayDesk.LABELS[mode],id,()->menu("Задание Runway",new String[]{"Проверить и скачать","Убрать из списка"},i->{
                if(i==1){confirm("Убрать из списка?","Обработка в Runway продолжится. Сохраните номер задания для дальнейшей проверки.","Убрать",()->{
                    tasks().edit().remove(id).apply();cloud();
                });return;}
                credentials("Проверка задания","Готовый файл будет сохранён в «Моих проектах».","Проверить",key->
                    work("Проверяю результат",()->RunwayDesk.receive(mode,id,key,root),f->{
                        if(f==null){toast("Обработка продолжается");return;}
                        tasks().edit().remove(id).apply();enter(f);
                    }));
            }));
        }
    }
}
