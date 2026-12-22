package ru.lab;

import android.app.*;
import ru.atlas.one.Limits;
import ru.atlas.one.LimitsActivity;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.concurrent.*;

public final class LabActivity extends ru.tools.BackActivity {
    static final int BG=0xff0c1019,CARD=0xff192131,MINT=0xff85e9d0,WHITE=0xfff1f6ff,DIM=0xffb4c4d9,
        BLUE=0xff9dbdff,AMBER=0xffffcb8e,FULL=-1,FIT=-2;
    static final int OPEN=501,COMPARE=502,PROFILE=503,HASH=504,REPORT=505,SAVE=506,IMPORTS=507,CONTRACT=508;
    FrameLayout root,stage;
    LinearLayout content;
    TextView title,note;
    EditText editor;
    String original="",fileName="note.txt",mode="home",from="home",savedText;
    byte[] output;
    private volatile Thread worker;
    private ServiceConnection connection;
    private final Handler main=new Handler(Looper.getMainLooper());
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    LinearLayout layout(boolean vertical){
        LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?1:0);l.setGravity(vertical?Gravity.TOP:Gravity.CENTER_VERTICAL);return l;
    }
    GradientDrawable box(int color,int radius){
        GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(radius));return b;
    }
    TextView label(String s,int size,int color,boolean strong){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(strong)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    void tap(View t,int color,Runnable fn){
        ru.atlas.one.OnePalette palette=new ru.atlas.one.OnePalette(this);
        t.setFocusable(true);t.setBackground(ru.atlas.one.Design.action(this,color,palette.edge,palette.accent,18));
        t.setOnClickListener(v->{if(worker!=null||connection!=null){toast("Дождитесь завершения проверки");return;}fn.run();});
    }
    TextView button(String s,boolean primary,Runnable fn){
        TextView t=label(s,14,primary?BG:WHITE,true);tap(t,primary?MINT:0xff273249,fn);
        t.setPadding(dp(12),dp(8),dp(12),dp(8));t.setGravity(Gravity.CENTER);t.setMinWidth(dp(48));t.setMinHeight(dp(48));
        return t;
    }
    void gap(LinearLayout l,int n){l.addView(new Space(this),dp(n),dp(n));}
    void flex(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,FIT,1));}
    void fill(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(FULL,0,1));}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void alert(String s){if(!isDestroyed()&&!isFinishing())new ru.tools.FieldDialog(this).setTitle("Лаборатория").setMessage(s).setPositiveButton("Закрыть",null).show();}
    void header(String id,String name,boolean scrolling){
        mode=id;title.setText(name);stage.removeAllViews();
        content=layout(true);
        if(scrolling){
            ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.addView(content,FULL,FIT);stage.addView(scroll,FULL,FULL);
        }else stage.addView(content,FULL,FULL);
    }
    void intro(String s){
        TextView t=label(s,15,DIM,false);t.setLineSpacing(dp(2),1);t.setPadding(dp(2),0,0,dp(14));content.addView(t,FULL,FIT);
    }
    void card(String icon,String headline,String description,int accent,Runnable fn){
        LinearLayout row=layout(false);row.setPadding(dp(15),dp(16),dp(15),dp(16));tap(row,CARD,fn);
        TextView glyph=label(icon,14,accent,true);glyph.setGravity(Gravity.CENTER);glyph.setBackground(box(0x23000000|(accent&0xffffff),14));
        row.addView(glyph,dp(48),dp(48));gap(row,13);
        LinearLayout text=layout(true);text.addView(label(headline,17,WHITE,true),FULL,FIT);gap(text,3);
        TextView desc=label(description,13,DIM,false);desc.setLineSpacing(dp(1),1);text.addView(desc,FULL,FIT);flex(row,text);
        gap(row,7);row.addView(label("›",24,accent,true));
        content.addView(row,FULL,FIT);gap(content,9);
    }
    void pair(String a,Runnable action,String b,Runnable other){
        LinearLayout l=layout(false);flex(l,button(a,false,action));gap(l,8);flex(l,button(b,true,other));content.addView(l,FULL,FIT);gap(content,8);
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder().detectNetwork().penaltyDeathOnNetwork().build());
        root=new FrameLayout(this);root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Rect bounds=ru.tools.SystemBars.edges(i);v.setPadding(bounds.left,bounds.top,bounds.right,bounds.bottom);return i;
        });
        setContentView(root);
        LinearLayout page=layout(true);page.setPadding(dp(15),dp(11),dp(15),dp(9));
        root.addView(page,new FrameLayout.LayoutParams(Math.min(dp(800),getResources().getDisplayMetrics().widthPixels),FULL,Gravity.CENTER_HORIZONTAL));
        LinearLayout bar=layout(false);
        TextView back=button("‹",false,this::onBackPressed);back.setContentDescription("Назад");back.setTextSize(21);bar.addView(back);gap(bar,12);
        title=label("",22,WHITE,true);title.setMaxLines(2);flex(bar,title);
        page.addView(bar,FULL,FIT);gap(page,12);
        note=label("",14,MINT,true);note.setVisibility(View.GONE);page.addView(note,FULL,FIT);
        stage=new FrameLayout(this);fill(page,stage);
        home();
    }
    void home(){
        header("home","Лаборатория",true);
        intro("Чтение локальных файлов и проверка проектов");
        card("3D","Ресурсы Unity","Модели OBJ, звук WAV, текстуры, анимации и C#",MINT,()->tools("unity"));
        card("Py","Опись UnityPy","Скрипт для компьютера и просмотр отчёта",BLUE,()->tools("inventory"));
        card("AOT","Native AOT","Проверка .csproj и .pubxml без сборки",AMBER,()->editExample("example.csproj"));
        card("GPU","Диагностика","Android, CUDA, PyTorch, llama.cpp и .NET",MINT,()->tools("diag"));
        card("Aa","Локальный редактор","Текст UTF-8, сравнение файлов и SHA-256",BLUE,()->edit("note.txt",""));
        card("ZIP","Импорты Python","Модули и циклы в локальном ZIP до 8 МиБ",MINT,()->pick(IMPORTS));
        card("ƒx","Схемы Python","Ветвления, связи вызовов и экспорт DOT",AMBER,()->editExample("example.py"));
        TextView h=label("Файл не отправляется на сервер",13,DIM,false);h.setGravity(Gravity.CENTER);content.addView(h,FULL,FIT);
    }
    void tools(String id){
        if(id.equals("home")){home();return;}
        if(id.equals("unity")){
            header(id,"Ресурсы Unity",true);
            intro("В меню «3D и типы» выберите модель для сохранения в OBJ, звук для WAV или раздел «Код C#».");
            card("3D","Открыть ресурсы","APK, ZIP, UnityFS, .assets, DLL, PDB, .cs или папка",MINT,()->startActivity(new Intent(this,ru.unity.TextureActivity.class)));
            card("▶","Проверить на примере","Prism • 40 граней и клип Turn. На модели нажмите «Анимация» и выберите клип.",BLUE,()->startActivity(new Intent(this,ru.unity.TextureActivity.class).putExtra("sample",true)));
            card("▶","Скелетная анимация","Робот • пуск, перемотка, скорость и названия суставов",MINT,()->startActivity(new Intent(this,ru.unity.TextureActivity.class).putExtra("skeleton",true)));
            intro("В разделе «Код C#» можно проверить .cs по хешу PDB, извлечь вложенный исходник или декомпилировать Mono DLL локально через ILSpy. «Собрать C# в ZIP» сохраняет файлы и отчёт по всему выбранному набору. Для уточнения типов поместите DLL той же версии рядом с метаданными. Выберите global-metadata.dat → сборку → «Объявления».\n\n«3D и типы → Анимации» открывает схему суставов по явным ключам. На самой модели выбранная дорожка двигает всю геометрию. В разделе «Материалы» доступны цвет и локальные карты. «Пакетный экспорт» сохраняет выбранные типы ресурсов в ZIP с папками.");
            return;
        }
        boolean diag=id.equals("diag");String script=diag?"diagnose.py":"inventory.py";
        header(id,diag?"Диагностика":"Опись UnityPy",true);
        if(diag)card("GPU","Проверить это устройство","OpenGL ES, видеочип, память и ABI",MINT,()->run("Проверка EGL…",()->Diagnostics.device(this),s->result("Устройство",s,null)));
        intro(diag?"Для проверки компьютера сохраните скрипт и запустите его в нужной среде Python. Проверяются программы из PATH и пакет PyTorch.":"Скрипт составляет список ваших ресурсов, типов, размеров и SHA-256. Нужен Python с установленным UnityPy. Проверено с UnityPy 1.23.0.");
        TextView cmd=label(diag?"python -I diagnose.py machine.json":"python -I inventory.py UnityCache inventory.json",15,MINT,false);
        cmd.setTypeface(Typeface.MONOSPACE);cmd.setTextIsSelectable(true);cmd.setPadding(dp(12),dp(14),dp(12),dp(14));cmd.setBackground(box(CARD,14));
        content.addView(cmd,FULL,FIT);gap(content,14);
        card("↓","Сохранить "+script,"Выберите папку для копии скрипта",BLUE,()->{try{save(script,asset(script));}catch(Exception e){alert(e.getMessage());}});
        card("{}","Открыть отчёт JSON","Показать результат с компьютера",AMBER,()->pick(REPORT));
        intro("Скрипт создаёт новый JSON. Перед передачей проверьте имена файлов и сведения о системе.");
    }
    byte[] read(InputStream in)throws IOException{
        return read(in,true);
    }
    private byte[] read(InputStream in,boolean userText)throws IOException{
        if(in==null)throw new IOException("Файл недоступен");
        try(InputStream src=in;ByteArrayOutputStream data=new ByteArrayOutputStream()){
            int requested=userText?Limits.editorMb(this):4;
            Runtime vm=Runtime.getRuntime();
            long room=vm.maxMemory()-(vm.totalMemory()-vm.freeMemory());
            // UTF-8 conversion, editable spans, undo and the previous draft coexist when opening.
            long budget=Math.max(0,room-(12L<<20))/14;
            long limit=requested==0?budget:Math.min(budget,requested*1048576L);
            byte[] buf=new byte[16384];int n;
            while((n=src.read(buf))>=0){
                if(n==0)throw new IOException("Не удалось прочитать файл");
                if((long)data.size()+n>limit){
                    if(requested==0||limit<requested*1048576L)throw new IOException("Недостаточно свободной памяти для открытия файла. Текущий текст сохранён в редакторе.");
                    throw new IOException("Размер файла превышает "+requested+" МиБ."+
                        (userText?" Измените размер через «Лимиты».":"")+" Для SHA-256 выберите файл отдельно.");
                }
                data.write(buf,0,n);
            }
            return data.toByteArray();
        }
    }
    byte[] asset(String name)throws IOException{return read(getAssets().open("lab/"+name),false);}
    void editExample(String name){try{edit(name,LocalTools.utf8(asset(name)));}catch(IOException e){alert(e.getMessage());}}
    void edit(String name,String text){
        editor=new EditText(this);fileName=name;original=text;
        editor.setTypeface(Typeface.MONOSPACE);editor.setTextColor(WHITE);editor.setTextSize(15);
        editor.setHintTextColor(DIM);editor.setHint("Введите текст или откройте файл");
        editor.setPadding(dp(13),dp(12),dp(13),dp(12));editor.setGravity(Gravity.TOP|Gravity.START);
        editor.setBackground(box(CARD,16));editor.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        editor.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        ru.tools.Fields.paper(editor);editor.setSaveEnabled(false);editor.setText(text);
        showEditor();
    }
    void showEditor(){
        if(editor.getParent()!=null)((ViewGroup)editor.getParent()).removeView(editor);
        header("edit","Локальный редактор",false);
        pair("Открыть",()->discard(()->pick(OPEN)),"Сохранить копию",()->{savedText=text();save(fileName,savedText.getBytes(StandardCharsets.UTF_8));});
        TextView status=label(fileName+"   •   UTF-8   /   офлайн",13,MINT,false);
        status.setSingleLine();status.setEllipsize(TextUtils.TruncateAt.MIDDLE);LinearLayout meta=layout(false);flex(meta,status);gap(meta,8);
        meta.addView(button("Лимиты",false,()->startActivity(new Intent(this,LimitsActivity.class))));
        content.addView(meta,FULL,FIT);gap(content,8);
        fill(content,editor);gap(content,8);
        pair("Сравнить",()->pick(COMPARE),"SHA-256",this::hashMenu);
        pair("Сравнить API C#",()->pick(CONTRACT),"Карта импортов",()->pick(IMPORTS));
        pair("Схема Python",this::analyze,"Native AOT",this::aot);
    }
    String text(){return editor.getText().toString();}
    void discard(Runnable then){
        if(text().equals(original)){then.run();return;}
        new ru.tools.FieldDialog(this).setTitle("Есть несохранённый текст").setMessage("Сохраните копию перед выходом или открытием другого файла.")
            .setPositiveButton("Продолжить без сохранения",(d,i)->then.run()).setNegativeButton("Вернуться",null).show();
    }
    void hashMenu(){
        new ru.tools.FieldDialog(this).setTitle("Вычислить SHA-256").setItems(new String[]{"Текст в редакторе","Файл любого типа"},(d,i)->{
            if(i==1){pick(HASH);return;}
            String s=text();run("SHA-256…",()->LocalTools.hash(s),h->result("SHA-256",h,null));
        }).show();
    }
    void aot(){
        new ru.tools.FieldDialog(this).setTitle("Проверка Native AOT").setItems(new String[]{"Текущий XML","Проект и дополнительный .pubxml"},(d,i)->{
            if(i==1)pick(PROFILE);else inspectXml(null);
        }).show();
    }
    void inspectXml(String profile){
        String source=text();
        run("Проверка свойств…",()->{
            LocalTools.Profile p=new LocalTools.Profile();p.read(source);
            if(profile!=null){p.report.append("\nПрофиль публикации\n");p.read(profile);}
            return p.summary();
        },s->result("Native AOT",s,null));
    }
    void analyze(){
        byte[] source=text().getBytes(StandardCharsets.UTF_8);
        if(source.length>524288){alert("Выберите фрагмент Python до 512 КиБ.");return;}
        note.setVisibility(View.VISIBLE);note.setText("Запуск изолированного парсера…");
        ServiceConnection conn=new ServiceConnection(){
            public void onServiceConnected(ComponentName n,IBinder service){
                if(connection!=this||worker!=null)return;
                run("Разбор Python…",()->ParseService.analyze(service,source),LabActivity.this::diagram);
            }
            public void onServiceDisconnected(ComponentName n){release();}
            public void onNullBinding(ComponentName n){release();alert("Парсер недоступен");}
        };
        connection=conn;
        try{
            if(!bindService(new Intent(this,ParseService.class),conn,BIND_AUTO_CREATE))throw new IllegalStateException();
            main.postDelayed(()->{if(connection==conn&&worker==null){release();alert("Не удалось подключить парсер");}},10000);
        }catch(RuntimeException e){release();alert("Android не запустил изолированную службу");}
    }
    void release(){
        ServiceConnection c=connection;connection=null;
        if(c!=null)try{unbindService(c);}catch(IllegalArgumentException ignored){}
        note.setVisibility(View.GONE);
    }
    void diagram(Diagram data){result("Схема Python",data.text,data.dot);}
    void result(String headline,String value,String dot){
        from=mode;header("report",headline,false);
        ScrollView scroll=new ScrollView(this);
        TextView out=label(value,15,WHITE,false);out.setTypeface(Typeface.MONOSPACE);out.setTextIsSelectable(true);
        out.setLineSpacing(dp(3),1f);out.setBackground(box(CARD,17));out.setPadding(dp(14),dp(12),dp(14),dp(16));
        scroll.addView(out,FULL,FIT);fill(content,scroll);gap(content,9);
        if(dot!=null)pair("Сохранить текст",()->save("diagram.txt",value.getBytes(StandardCharsets.UTF_8)),"Граф DOT",()->save("calls.dot",dot.getBytes(StandardCharsets.UTF_8)));
        else content.addView(button("Сохранить отчёт",true,()->save("report.txt",value.getBytes(StandardCharsets.UTF_8))),FULL,FIT);
    }
    void save(String name,byte[] bytes){
        output=bytes;
        startPicker(new Intent(Intent.ACTION_CREATE_DOCUMENT).putExtra(Intent.EXTRA_TITLE,name).setType("text/plain"),SAVE);
    }
    void pick(int code){startPicker(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),code);}
    void startPicker(Intent intent,int code){
        try{startActivityForResult(intent.addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY,true),code);}
        catch(ActivityNotFoundException e){output=null;savedText=null;alert("Диалог выбора файлов недоступен");}
    }
    String name(Uri uri){
        try(android.database.Cursor c=getContentResolver().query(uri,new String[]{"_display_name"},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))return c.getString(0).replaceAll("[/\\\\]","_");
        }catch(RuntimeException ignored){}
        return "note.txt";
    }
    @Override public void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        Uri uri=data==null?null:data.getData();
        if(result!=RESULT_OK||uri==null||!"content".equals(uri.getScheme())){output=null;savedText=null;return;}
        ContentResolver resolver=getContentResolver();
        if(code==SAVE){
            byte[] buf=output;String pending=savedText;output=null;savedText=null;
            if(buf==null){alert("Повторите сохранение");return;}
            run("Запись…",()->{
                try(OutputStream stream=resolver.openOutputStream(uri,"wt")){
                    if(stream==null)throw new IOException("Не удалось открыть файл");
                    stream.write(buf);
                }
                return "Копия сохранена";
            },s->{if(pending!=null)original=pending;toast(s);});return;
        }
        if(code==IMPORTS){run("Разбор ZIP…",()->LocalMap.imports(resolver.openInputStream(uri)),s->result("Карта импортов",s,null));return;}
        if(code==CONTRACT){
            String current=text();
            run("Сравнение объявлений…",()->LocalMap.compare(current,LocalTools.utf8(read(resolver.openInputStream(uri),false))),s->result("Публичный API C#",s,null));return;
        }
        if(code==HASH){
            run("Чтение для SHA-256…",()->{
                try(InputStream in=resolver.openInputStream(uri)){if(in==null)throw new IOException("Файл недоступен");return name(uri)+"\n\n"+LocalTools.hash(in);}
            },h->result("SHA-256",h,null));return;
        }
        String left=code==COMPARE?text():"";
        run("Чтение…",()->{
            String right=LocalTools.utf8(read(resolver.openInputStream(uri),code==OPEN||code==COMPARE));
            return new String[]{name(uri),code==COMPARE?LocalTools.diff(left,right):code==REPORT?Diagnostics.report(right):right};
        },s->{
            if(code==REPORT)result("Отчёт с ПК",s[1],null);
            if(code==OPEN)edit(s[0],s[1]);
            if(code==COMPARE)result("Сравнение",s[1],null);
            if(code==PROFILE)inspectXml(s[1]);
        });
    }
    <T> void run(String message,Callable<T> job,Consumer<T> next){
        note.setText(message);note.setVisibility(View.VISIBLE);
        if(editor!=null&&mode.equals("edit"))editor.setEnabled(false);
        worker=new Thread(()->{
            StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder().detectNetwork().penaltyDeathOnNetwork().build());
            Thread task=Thread.currentThread();
            try{
                T value=job.call();
                main.post(()->{if(done(task))next.accept(value);});
            }catch(Exception|LinkageError|OutOfMemoryError ex){
                main.post(()->{if(done(task))alert(ex.getMessage()==null?"Операция прервана":ex.getMessage());});
            }
        },"atlas-local");worker.start();
    }
    boolean done(Thread task){
        if(task!=worker||isDestroyed()||isFinishing())return false;
        worker=null;release();if(editor!=null)editor.setEnabled(true);return true;
    }
    @Override public void navigateBack(){
        if(worker!=null||connection!=null){toast("Идёт обработка");return;}
        if(mode.equals("report")){if(from.equals("edit"))showEditor();else tools(from);return;}
        if(mode.equals("edit")){discard(()->{editor=null;original="";home();});return;}
        if(!mode.equals("home")){home();return;}
        super.navigateBack();
    }
    @Override protected void onDestroy(){
        if(worker!=null)worker.interrupt();
        main.removeCallbacksAndMessages(null);release();super.onDestroy();
    }
}
