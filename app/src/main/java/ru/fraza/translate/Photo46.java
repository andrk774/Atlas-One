package ru.fraza.translate;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import ru.atlas.one.OnePalette;
import ru.tools.FieldDialog;

/** A capture is never sent to a service. Only reviewed text enters the translator. */
public final class Photo46 extends Activity {
    private static final int IMAGE=4616,PDF=4617,CAMERA=4618,TRANSLATE=4619,PAGES=4620,IMPORT=4621;
    private static final String CAMERA_AUTH="ru.atlas.one.math.camera";
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private Future<?> job;
    private volatile int ticket;
    private LinearLayout body;
    private ScrollView scroll;
    private TextView status,stop,modelTitle,toggle,answer;
    private OnePalette c;
    private File root,pdf,shot;
    private EditText original,range;
    private PhotoCanvas46 photo;
    private OcrModel46 model,importing;
    private ArrayList<OcrPage46> pages=new ArrayList<>();
    private OcrPage46.Batch batch;
    private int count;
    private boolean dirty;

    public static void open(Activity a){a.startActivity(new Intent(a,Photo46.class));}
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    TextView label(String s,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setPadding(dp(5),dp(5),dp(5),dp(5));if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    LinearLayout row(LinearLayout parent){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));return row;
    }
    TextView action(LinearLayout line,String s,boolean main,Runnable task){
        TextView button=label(s,14,main?OnePalette.foreground(c.accent):c.accent,true);
        button.setGravity(Gravity.CENTER);button.setMinHeight(dp(48));button.setFocusable(true);
        GradientDrawable shape=new GradientDrawable();shape.setColor(main?c.accent:c.card);shape.setCornerRadius(dp(14));
        button.setBackground(shape);button.setOnClickListener(v->{if(job==null||button==stop)task.run();});
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
        params.setMargins(dp(3),dp(4),dp(3),dp(4));line.addView(button,params);return button;
    }
    EditText editor(String text,String hint){
        EditText v=new EditText(this);v.setTextColor(c.ink);v.setHintTextColor(c.muted);v.setTextSize(16);
        v.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        v.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);v.setSaveEnabled(false);v.setMaxLines(8);v.setMinHeight(dp(52));
        v.setText(text);v.setHint(hint);body.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;
    }
    void hint(String s){status.setText(s);}
    void note(String s){body.addView(label(s,14,c.muted,false));}
    void confirm(String title,String s,String yes,Runnable run){
        new FieldDialog(this).setTitle(title).setMessage(s).setNegativeButton("Отмена",null)
                .setPositiveButton(yes,(d,i)->run.run()).show();
    }
    private void replace(Runnable run){
        if(dirty)confirm("Открыть другой файл?","Текущие результаты хранятся в памяти и будут заменены.","Продолжить",run);
        else run.run();
    }
    private File cameraDir(){return new File(getCacheDir(),"math-camera");}
    private File tempDir(){return new File(getCacheDir(),"translation-input");}
    private void prune(File dir){
        File[] files=dir.listFiles((d,s)->s.startsWith("phrase-"));if(files==null)return;
        for(File f:files)if(!f.equals(shot)&&System.currentTimeMillis()-f.lastModified()>86400000L)f.delete();
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);c=new OnePalette(this);c.apply(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        root=new File(getNoBackupFilesDir(),"ocr46");
        model=OcrModel46.INDEX.get(getPreferences(0).getString("ocr","rus"));
        if(model==null)model=OcrModel46.INDEX.get("rus");
        if(saved!=null){
            String previous=saved.getString("camera","");
            if(previous.matches("phrase-[A-Za-z0-9_-]+\\.jpg"))shot=new File(cameraDir(),previous);
            importing=OcrModel46.INDEX.get(saved.getString("import",""));
        }
        prune(cameraDir());prune(tempDir());
        LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(c.window);
        if(Build.VERSION.SDK_INT>=35)shell.setOnApplyWindowInsetsListener((v,i)->{
            Rect b=ru.tools.SystemBars.edges(i);v.setPadding(b.left,b.top,b.right,b.bottom);return i;
        });
        LinearLayout head=row(shell);
        TextView back=label("‹",30,c.accent,true);back.setGravity(Gravity.CENTER);back.setContentDescription("Назад");
        back.setFocusable(true);back.setOnClickListener(v->finish());head.addView(back,dp(50),dp(54));
        head.addView(label("Фото и PDF",21,c.ink,true),new LinearLayout.LayoutParams(0,-2,2));
        stop=action(head,"Стоп",false,this::cancel);stop.setVisibility(View.GONE);
        shell.addView(status=label("",14,c.muted,false));
        status.setPadding(dp(16),dp(2),dp(16),dp(8));
        scroll=new ScrollView(this);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        FrameLayout frame=new FrameLayout(this);scroll.addView(frame);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(12),0,dp(12),dp(26));
        frame.addView(body,new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels,dp(750)),-2,Gravity.CENTER_HORIZONTAL));
        setContentView(shell);home();
        if(saved==null&&Intent.ACTION_SEND.equals(getIntent().getAction()))receive(getIntent());
    }
    private void tools(){
        photo=null;body.removeAllViews();scroll.scrollTo(0,0);
        LinearLayout buttons=row(body);
        action(buttons,"Снимок",false,()->replace(()->pick(IMAGE)));
        action(buttons,"Камера",false,()->replace(this::camera));
        action(buttons,"PDF",false,()->replace(()->pick(PDF)));
        modelTitle=action(row(body),"",false,this::models);modelText();
    }
    private void home(){
        tools();hint("Выберите скриншот, снимите вывеску или откройте документ.");
        body.addView(label("Распознавание на телефоне",18,c.ink,true));
        note("Выберите язык надписи и загрузите модель Tesseract. Выделите область пальцем, проверьте текст и отправьте его в переводчик.");
        note("Фото до 32 МиБ и PDF до 64 МиБ открываются локально. В переводчик передаётся только текст. Переводы и правки в этом окне не сохраняются при выходе.");
        action(row(body),"Выбрать язык распознавания",true,this::models);
    }
    private void modelText(){
        modelTitle.setText("OCR  ·  "+model.name+"  ·  "+(model.ready(root)?"на устройстве":"нужен пакет")+"  ⌄");
    }
    private void models(){
        ArrayList<OcrModel46> list=new ArrayList<>(OcrModel46.INDEX.values());
        java.text.Collator order=java.text.Collator.getInstance(Locale.forLanguageTag("ru"));
        list.sort((a,b)->order.compare(a.name,b.name));
        list.remove(model);list.add(0,model);
        String[] names=new String[list.size()];
        for(int i=0;i<list.size();i++){
            OcrModel46 m=list.get(i);names[i]=(m.ready(root)?"✓  ":"")+m.title();
        }
        new FieldDialog(this).setTitle("Язык на изображении").setItems(names,(d,i)->manage(list.get(i))).show();
    }
    private void manage(OcrModel46 m){
        if(m.ready(root)){
            new FieldDialog(this).setTitle(m.title()).setItems(new String[]{"Использовать","Удалить с устройства"},(d,i)->{
                if(i==0)choose(m);
                else confirm("Удалить модель?",m.title(),"Удалить",()->{
                    hint(m.file(root).delete()?"Модель удалена":"Не удалось удалить модель");modelText();
                });
            }).show();
        }else new FieldDialog(this).setTitle(m.title()).setItems(new String[]{"Скачать с GitHub","Открыть файл "+m.code+".traineddata"},(d,i)->{
            if(i==0)confirm("Скачать модель?",m.title()+"\n\nОфициальный проект Tesseract tessdata_fast на raw.githubusercontent.com. При загрузке фотографии и тексты не отправляются.","Скачать",()->install(m,null));
            else{importing=m;pick(IMPORT);}
        }).show();
    }
    private void choose(OcrModel46 m){
        model=m;getPreferences(0).edit().putString("ocr",m.code).apply();modelText();
        hint("Модель «"+m.name+"» готова. Запустите распознавание.");
    }
    private void install(OcrModel46 m,Uri file){
        run("Проверка модели…",id->{
            java.util.function.IntConsumer progress=n->progress(id,"Модель «"+m.name+"» · "+n+" %");
            if(file==null)m.download(root,progress);
            else try(InputStream in=read(file)){m.install(root,in,progress);}
            return m;
        },this::choose,"Не удалось установить модель. Проверьте сеть, соответствие пакета tessdata_fast и место.");
    }
    private interface Work<T>{T execute(int id)throws Exception;}
    private void progress(int id,String text){runOnUiThread(()->{if(ticket==id&&job!=null&&!isDestroyed())hint(text);});}
    private void lock(boolean busy){
        if(photo!=null)photo.setEnabled(!busy);
        for(int i=0;i<body.getChildCount();i++)if(body.getChildAt(i) instanceof EditText)body.getChildAt(i).setEnabled(!busy);
    }
    private void unlock(){
        job=null;stop.setVisibility(View.GONE);lock(false);
    }
    private void cancel(){
        ticket++;if(job!=null)job.cancel(true);unlock();hint("Задание отменено");
    }
    private <T>void run(String title,Work<T> operation,Consumer<T> ok,String failed){
        if(job!=null)return;
        final int id=++ticket;stop.setVisibility(View.VISIBLE);hint(title);
        lock(true);
        job=work.submit(()->{
            try{
                T data=operation.execute(id);
                runOnUiThread(()->{
                    if(ticket!=id||isDestroyed()||isFinishing()){
                        if(data instanceof Document)((Document)data).discard();
                        return;
                    }
                    unlock();ok.accept(data);
                });
            }catch(Exception|OutOfMemoryError|LinkageError ex){
                String message=ex instanceof OutOfMemoryError?"Не хватает памяти. Выберите меньший фрагмент.":
                    ex instanceof LinkageError?"Библиотека распознавания недоступна для этого процессора":failed;
                progress(id,message);
                runOnUiThread(()->{if(ticket==id&&!isDestroyed())unlock();});
            }
        });
    }
    private void camera(){
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA);return;
        }
        try{
            cameraDir().mkdirs();shot=File.createTempFile("phrase-",".jpg",cameraDir());
            Uri dest=FileProvider.getUriForFile(this,CAMERA_AUTH,shot);
            Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,dest);
            i.setClipData(ClipData.newRawUri("image",dest));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(i,CAMERA);
        }catch(Exception ex){discard();hint("Камера недоступна. Откройте снимок из галереи.");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] result){
        super.onRequestPermissionsResult(code,names,result);
        if(code==CAMERA){if(result.length>0&&result[0]==0)camera();else hint("Камера отключена. Можно выбрать снимок.");}
    }
    private void discard(){if(shot!=null)shot.delete();shot=null;}
    private void pick(int code){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(code==IMAGE?"image/*":code==PDF?"application/pdf":"*/*"),code);}
        catch(Exception err){hint("Проводник недоступен");}
    }
    static boolean validUri(Uri uri,String own){
        return uri!=null&&"content".equals(uri.getScheme())&&uri.getAuthority()!=null&&uri.getUserInfo()==null
            &&!uri.getAuthority().isEmpty()&&!uri.getAuthority().startsWith(own+".")&&!uri.getAuthority().equals(own);
    }
    private InputStream read(Uri uri)throws IOException{
        if(!validUri(uri,getPackageName()))throw new IOException();
        InputStream in=getContentResolver().openInputStream(uri);if(in==null)throw new IOException();return in;
    }
    @SuppressWarnings("deprecation")
    private void receive(Intent i){
        try{
            Object stream=i.getParcelableExtra(Intent.EXTRA_STREAM);
            Uri uri=stream instanceof Uri?(Uri)stream:null;
            if(uri==null&&i.getClipData()!=null&&i.getClipData().getItemCount()==1)uri=i.getClipData().getItemAt(0).getUri();
            boolean document="application/pdf".equals(i.getType());
            if(!validUri(uri,getPackageName())||
                    checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)!=PackageManager.PERMISSION_GRANTED||
                    (!document&&(i.getType()==null||!i.getType().startsWith("image/"))))
                throw new IllegalArgumentException();
            final Uri source=uri;
            confirm("Открыть "+(document?"PDF":"изображение")+"?","Файл передан другим приложением. Обработка выполняется на телефоне.","Открыть",()->load(source,null,document));
        }catch(RuntimeException invalid){hint("Выберите один снимок или PDF через системный проводник.");}
    }

    static final class Document {
        final File file;final int count;final Bitmap bitmap;
        Document(File f,int n,Bitmap b){file=f;count=n;bitmap=b;}
        void discard(){if(file!=null)file.delete();if(bitmap!=null)bitmap.recycle();}
    }
    private void load(Uri uri,File capture,boolean document){
        run("Открываю файл…",id->{
            tempDir().mkdirs();
            File f=File.createTempFile("phrase-",document?".pdf":".img",tempDir());
            boolean keep=false;
            try{
                try(InputStream src=capture!=null?new FileInputStream(capture):read(uri);OutputStream out=new FileOutputStream(f)){
                    OcrPage46.copy(src,out,(document?64:32)*1024*1024);
                }
                OcrModel46.check();
                if(document){
                    int n;
                    try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
                        PdfRenderer renderer=new PdfRenderer(fd)){n=renderer.getPageCount();}
                    if(n<1)throw new IOException();
                    keep=true;return new Document(f,n,null);
                }
                return new Document(null,0,OcrPage46.photo(f));
            }finally{if(capture!=null)capture.delete();if(!keep)f.delete();}
        },value->{
            if(pdf!=null)pdf.delete();
            pages.clear();pdf=value.file;count=value.count;range=null;dirty=false;
            if(pdf==null)showImage(value.bitmap,0);
            else document("1");
        },document?"Проверьте доступ, размер PDF до 64 МиБ и защиту паролем.":"Проверьте формат и размер снимка до 32 МиБ.");
    }
    private void showImage(Bitmap image,int page){
        tools();hint(page==0?"Выделите область по диагонали или используйте весь кадр.":"Страница "+page+" · выделите область по диагонали.");
        if(page>0){
            String selection=range.getText().toString();
            action(row(body),"‹ К очереди PDF",false,()->document(selection));
        }
        photo=new PhotoCanvas46(this,image,c.accent,()->{
            original.setText("");answer.setText("");toggle.setText("Показать перевод");
            hint("Область выбрана. Проверьте язык и нажмите «Распознать».");
        });
        body.addView(photo,new LinearLayout.LayoutParams(-1,dp(310)));
        LinearLayout actions=row(body);
        action(actions,"Весь кадр",false,photo::entire);
        action(actions,"Распознать",true,()->{
            if(!model.ready(root)){manage(model);return;}
            Rect rect=new Rect(photo.selected);OcrModel46 current=model;
            run("Читаю текст на устройстве…",id->OcrPage46.recognize(image,rect,root,current),s->{
                original.setText(s);answer.setText("");
                hint(s.isEmpty()?"Текст не найден. Попробуйте другой язык или область.":"Сверьте имена, знаки и числа перед переводом.");
            },"Ошибка распознавания. Проверьте язык, область и загруженную модель.");
        });
        original=editor("","Проверьте или введите текст");original.setMinLines(2);
        original.setFilters(new InputFilter[]{new InputFilter.LengthFilter(65536)});
        action(row(body),"Перевести выбранную область",true,()->{
            String text=original.getText().toString().trim();
            if(text.isEmpty()||text.length()>3500){hint("Нужно от 1 до 3500 знаков. Выделите фрагмент.");return;}
            TranslatorActivity.request(this,text,TRANSLATE);
        });
        toggle=action(row(body),"Оригинал",false,()->{
            if(photo.show)photo.original();else photo.show=true;photo.invalidate();toggle.setText(photo.show?"Оригинал":"Показать перевод");
            scroll.smoothScrollTo(0,0);
        });
        toggle.setVisibility(View.GONE);
        answer=label("",17,c.ink,false);answer.setTextIsSelectable(true);body.addView(answer);
        note("Можно подписать до 24 областей на одном кадре. Изображение на диске не изменится.");
    }
    private void document(String selection){
        tools();hint("PDF · "+count+" стр.  ·  до "+OcrPage46.MAX_PAGES+" страниц за раз");
        body.addView(label("Страницы по порядку",18,c.ink,true));
        range=editor(selection,"Например, 1, 3–5, 8");range.setSingleLine();range.setFilters(new InputFilter[]{new InputFilter.LengthFilter(256)});
        LinearLayout buttons=row(body);
        action(buttons,"В очередь",true,()->{
            try{
                List<Integer> ids=OcrPage46.parse(range.getText().toString(),count);
                String value=range.getText().toString();
                Runnable queue=()->extract(ids,value);
                if(dirty)confirm("Пересобрать очередь?","Исправления и переводы текущих страниц будут заменены.","Продолжить",queue);
                else queue.run();
            }catch(IOException bad){hint(bad.getMessage());}
        });
        action(buttons,"Открыть кадр",false,()->{
            try{preview(OcrPage46.parse(range.getText().toString(),count).get(0));}
            catch(IOException bad){hint(bad.getMessage());}
        });
        note(Build.VERSION.SDK_INT>=35?"Сначала извлекается текстовый слой. На страницах без текста используется модель OCR.":"На Android до 15 PDF читается как изображение. Для этого нужна загруженная модель OCR.");
        if(pages.isEmpty())return;
        body.addView(label("Обработано страниц · "+pages.size(),17,c.ink,true));
        action(row(body),"Перевести очередь",true,this::translatePages);
        for(OcrPage46 p:pages){
            body.addView(label("Страница "+p.number+"  ·  "+p.kind,15,c.muted,true));
            EditText view=editor(p.source,"Нет текста. Введите вручную или загрузите модель и повторите.");
            view.setFilters(new InputFilter[]{new InputFilter.LengthFilter(65536)});
            TextView translated=label(p.target,16,c.ink,false);
            translated.setTextIsSelectable(true);body.addView(translated);
            view.addTextChangedListener(new TextWatcher(){
                @Override public void onTextChanged(CharSequence text,int start,int before,int after){
                    dirty=true;p.source=text.toString();p.target="";translated.setText("");
                }
                @Override public void beforeTextChanged(CharSequence text,int start,int count,int after){}
                @Override public void afterTextChanged(Editable text){}
            });
            action(row(body),"Открыть страницу "+p.number+" как снимок",false,()->preview(p.number));
        }
    }
    private void preview(int number){
        File f=pdf;
        run("Страница "+number+"…",id->{
            try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
                PdfRenderer renderer=new PdfRenderer(fd);PdfRenderer.Page page=renderer.openPage(number-1)){
                return OcrPage46.render(page);
            }
        },image->showImage(image,number),"Не удалось отобразить страницу.");
    }
    private void extract(List<Integer> ids,String selection){
        final File f=pdf;String code=model.code;
        run("Готовлю очередь…",id->{
            ArrayList<OcrPage46> rows=new ArrayList<>();
            try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
                PdfRenderer renderer=new PdfRenderer(fd)){
                for(int page:ids){
                    OcrModel46.check();
                    progress(id,"Страница "+page+"  ·  "+(rows.size()+1)+" из "+ids.size());
                    try(PdfRenderer.Page sheet=renderer.openPage(page-1)){
                        rows.add(OcrPage46.extract(sheet,root,code));
                    }catch(InterruptedIOException e){throw e;}
                    catch(IOException|RuntimeException e){rows.add(new OcrPage46(page,"Не прочитана",""));}
                }
            }
            return rows;
        },rows->{
            dirty=false;pages=rows;document(selection);int empty=0;
            for(OcrPage46 page:rows)if(page.source.isEmpty())empty++;
            hint(empty==0?"Текст извлечён. Проверьте его перед переводом.":"Страниц без текста · "+empty+". Проверьте модель или откройте снимок.");
        },"Не удалось прочитать PDF. Выберите его ещё раз.");
    }
    private void translatePages(){
        try{
            batch=new OcrPage46.Batch(pages);
            TranslatorActivity.requestBatch(this,new ArrayList<>(batch.rows),PAGES);
        }catch(IOException bad){hint(bad.getMessage());}
    }
    @Override protected void onActivityResult(int code,int result,Intent i){
        super.onActivityResult(code,result,i);
        if(code==CAMERA){
            if(shot!=null&&result==RESULT_OK){
                File f=shot;shot=null;
                try{revokeUriPermission(FileProvider.getUriForFile(this,CAMERA_AUTH,f),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}
                catch(RuntimeException ignored){}
                load(null,f,false);
            }else discard();
            return;
        }
        if(code==PAGES){
            OcrPage46.Batch pending=batch;batch=null;
            if(result==RESULT_OK&&i!=null&&pending!=null)try{
                pending.apply(pages,i.getStringArrayListExtra("translations"));
                dirty=true;document(range.getText().toString());hint("Перевод готов. Текст показан под каждой страницей.");
            }catch(IOException bad){hint(bad.getMessage());}
            return;
        }
        if(result!=RESULT_OK||i==null)return;
        if(code==TRANSLATE&&photo!=null){
            String value=i.getStringExtra("translation");
            if(value!=null&&!value.trim().isEmpty()){
                dirty=true;photo.put(value);answer.setText(value);toggle.setVisibility(View.VISIBLE);toggle.setText("Оригинал");
                hint("Перевод на снимке. Выберите следующую область или откройте оригинал.");
                scroll.smoothScrollTo(0,0);
            }
        }else if(code==IMAGE||code==PDF||code==IMPORT){
            Uri uri=i.getData();if(!validUri(uri,getPackageName())){hint("Выберите документ через проводник.");return;}
            if(code==IMPORT){if(importing!=null)install(importing,uri);importing=null;}
            else load(uri,null,code==PDF);
        }
    }
    @Override protected void onSaveInstanceState(Bundle state){
        if(shot!=null)state.putString("camera",shot.getName());
        if(importing!=null)state.putString("import",importing.code);
        super.onSaveInstanceState(state);
    }
    @Override protected void onDestroy(){
        ticket++;work.shutdownNow();if(isFinishing())discard();
        if(pdf!=null)pdf.delete();super.onDestroy();
    }
}
