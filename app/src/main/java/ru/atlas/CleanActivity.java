package ru.atlas;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import static ru.atlas.CleanScan.*;

public final class CleanActivity extends CleanViews {
    CleanDevice device;
    File folder,origin;
    CleanScan report;
    final Set<Item> selected=new LinkedHashSet<>();
    final Map<Item,File> moved=new LinkedHashMap<>();
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private Future<?> task;
    private int generation;
    private boolean busy,writing,waiting;
    private int category=-1;
    private LinearLayout frame;
    private TextView progress,footer;
    private long lastUpdate;
    private String note;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        device=new CleanDevice(this);
        ru.tools.SystemBars.colors(getWindow(),BG,BG);
        String path=getIntent().getStringExtra("folder");
        origin=path==null?new File(getFilesDir(),"local"):new File(path);
        folder=saved!=null?new File(saved.getString("scope",origin.getPath())):origin;
        frame=box(false);frame.setBackgroundColor(BG);
        int width=getResources().getConfiguration().screenWidthDp;
        int pad=dp(Math.max(16,(width-640)/2));
        frame.setPadding(pad,dp(5),pad,dp(8));setContentView(frame);
        if(saved==null&&getIntent().getBooleanExtra("photoSearch",false))startScan(true);
        else home();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c){
        super.onConfigurationChanged(c);int pad=dp(Math.max(16,(c.screenWidthDp-640)/2));frame.setPadding(pad,dp(5),pad,dp(8));
    }
    @Override protected void onSaveInstanceState(Bundle b){b.putString("scope",folder.getPath());super.onSaveInstanceState(b);}
    @Override protected void onDestroy(){
        generation++;
        if(task!=null&&!writing)task.cancel(true);
        executor.shutdown();super.onDestroy();
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void confirm(String title,String message,String button,Runnable action){
        new ru.tools.FieldDialog(this).setTitle(title).setMessage(message).setNegativeButton("Отмена",null)
            .setPositiveButton(button,(d,i)->action.run()).show();
    }
    private void menu(String title,String[] list,IntConsumer click){ru.tools.StudioUI.menu(this,title,list,click);}
    private void open(Intent i){
        try{startActivity(i);}catch(RuntimeException e){toast("Android не смог открыть этот экран");}
    }
    @Override public void navigateBack(){
        if(writing){toast("Подождите завершения операции");return;}
        if(busy){generation++;task.cancel(true);busy=false;home();return;}
        if(category!=-1){home();return;}
        if(!selected.isEmpty())confirm("Выйти из очистки?","Выделение будет сброшено. Файлы останутся на месте.","Выйти",this::finish);
        else finish();
    }
    private void header(String title){
        frame.removeAllViews();
        LinearLayout top=box(true);
        TextView back=button("‹",false,this::onBackPressed);back.setTextSize(26);back.setPadding(0,0,0,dp(3));
        back.setContentDescription("Назад");top.addView(back,dp(48),dp(48));gap(top,12);
        TextView name=txt(title,23,INK,true);name.setMaxLines(2);name.setAutoSizeTextTypeUniformWithConfiguration(15,24,1,android.util.TypedValue.COMPLEX_UNIT_DIP);
        top.addView(name,new LinearLayout.LayoutParams(0,dp(56),1));
        if(!busy){
            gap(top,5);TextView more=button("•••",false,this::options);more.setPadding(0,0,0,0);
            more.setContentDescription("Параметры очистки");top.addView(more,dp(48),dp(48));
        }
        frame.addView(top,-1,-2);gap(frame,7);
    }
    private LinearLayout page(){
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content=box(false);scroll.addView(content,-1,-2);grow(frame,scroll);return content;
    }
    private String scope(){
        if(folder.equals(getCacheDir()))return "Кэш Атласа";
        if(folder.equals(new File(getFilesDir(),"local")))return "Мои файлы";
        if(folder.equals(Environment.getExternalStorageDirectory()))return "Память устройства";
        return folder.getName();
    }
    private LinearLayout usage(){
        LinearLayout card=card();
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff204554,0xff192e41,0xff1b293e});
        g.setCornerRadius(dp(24));card.setBackground(g);
        LinearLayout row=box(true);
        long total=folder.getTotalSpace(),free=folder.getUsableSpace(),used=Math.max(0,total-free);
        boolean done=report!=null;
        String center=done?String.valueOf(report.items.size()):total>0?Math.round(used*100d/total)+"%":"—";
        Ring ring=new Ring(done?report.slices:new long[]{used},done?report.review:total,center,done?fileWord(report.items.size()):"занято");
        row.addView(ring,dp(104),dp(104));gap(row,15);
        LinearLayout summary=box(false);
        summary.addView(txt(done?"На проверку":"Свободно",14,0xffbccfdf,false));gap(summary,3);
        TextView main=txt(done?Ops.size(report.review):Ops.size(total>0?free:-1),28,INK,true);
        main.setMaxLines(1);main.setAutoSizeTextTypeUniformWithConfiguration(14,29,1,android.util.TypedValue.COMPLEX_UNIT_DIP);
        summary.addView(main,-1,dp(39));
        summary.addView(txt(done?"Проверено файлов • "+report.scanned:"из "+Ops.size(total>0?total:-1),13,MUTED,false));
        stretch(row,summary);card.addView(row,-1,-2);
        gap(card,12);
        TextView choice=button(scope()+"   ▾",false,this::scopeMenu);choice.setMinHeight(dp(48));
        choice.setTextColor(MINT);choice.setContentDescription("Область проверки • "+folder.getPath());max(choice,2);
        card.addView(choice,-1,-2);
        return card;
    }
    void home(){
        category=-1;header("Умная очистка");
        LinearLayout p=page();
        p.addView(usage(),-1,-2);gap(p,10);
        p.addView(button(report==null?"Проверить файлы":"Проверить снова",report==null,this::startScan),-1,-2);
        if(note!=null)hint(p,note);
        if(!moved.isEmpty()){
            gap(p,10);p.addView(tile(1,"Корзина очистки","Восстановить или удалить",String.valueOf(moved.size()),this::receipt),-1,-2);
        }
        if(folder.equals(getCacheDir()))hint(p,"Корзина кэша хранится в кэше Атласа. Android может очистить её автоматически.");
        if(report==null){
            hint(p,"Проверка ничего не удаляет. Вы сами выбираете файлы.");
            caption(p,"Что проверим");
            p.addView(tile(0,"Кэш и временные файлы","Старые файлы в доступных папках",null,this::startScan),-1,-2);gap(p,7);
            p.addView(tile(3,"Копии и похожие фото","Только изображения · SHA-256 и визуальное сходство",null,()->startScan(true)),-1,-2);gap(p,7);
            p.addView(tile(5,"Загрузки и приложения","Установщики, крупные и старые файлы",null,this::startScan),-1,-2);
        }else{
            if(report.imagesOnly)hint(p,"Поиск среди фото. Точные копии совпадают по SHA-256. Похожие снимки определены по цветам, пропорциям и яркости. Сравните их перед удалением.");
            if(report.partial)hint(p,"Частичная проверка. Выберите меньшую папку.");
            if(report.skipped>0)hint(p,"Недоступно или пропущено объектов • "+report.skipped);
            if(report.unreadablePhotos>0)hint(p,"Не удалось сравнить фото • "+report.unreadablePhotos);
            if(report.excludedCount>0)hint(p,"Исключено объектов и папок • "+report.excludedCount);
            if(report.imagesOnly)p.addView(button("Проверить все типы файлов",false,()->startScan(false)),-1,-2);
            if(report.items.isEmpty())hint(p,"В этой папке не найдено файлов для очистки.");
            else{
                hint(p,"Каждый файл учтён один раз. При точном совпадении одна копия защищена.");
                gap(p,10);
                p.addView(tile(12,"Спросить ИИ","Отправить только сводку после подтверждения",null,this::ai),-1,-2);
                caption(p,"Выберите категорию");
                for(int i:new int[]{DUP,PHOTO,CACHE,TEMP,APK,DOWNLOAD,LARGE,OLD,LEFT}){
                    if(report.counts[i]==0)continue;
                    int type=i;
                    p.addView(tile(i,TITLES[i]+" · "+report.counts[i],NOTES[i],Ops.size(report.sizes[i]),()->list(type)),-1,-2);gap(p,7);
                }
            }
        }
        caption(p,"Управление");
        int days=device.prefs.getInt("clean.days",0);
        String scheduled=device.prefs.getString("clean.folder","");
        p.addView(tile(10,"Расписание",days==0?"Отключено":(days==1?"Ежедневно на зарядке":"Еженедельно на зарядке")+" · "+scheduled,null,this::schedule),-1,-2);
        String last=device.prefs.getString("clean.last",null);if(last!=null)hint(p,last);
        gap(p,7);p.addView(tile(11,"Исключения","Не проверять файлы и папки",String.valueOf(device.excluded().size()),this::exceptions),-1,-2);
        gap(p,7);p.addView(tile(8,"Кэш приложений","Настройки Android и анализ с root",null,this::appCache),-1,-2);
        gap(p,12);
        if(!selected.isEmpty())bottom();
    }
    private void ai(){
        String request=report.prompt();
        confirm("Рекомендации ИИ","В запросе будут только категории, количество и объёмы. Пути, имена и сами файлы не добавляются. Текст можно проверить перед отправкой.","Выбрать сервис",()->
            new ru.tools.Hub(this,"Память","Storage",()->{}).ask(request,answer->confirm("Советы по очистке",answer,"Понятно",()->{})));
    }
    private void options(){
        menu("Умная очистка",new String[]{"Выбрать папку","Расписание","Исключения","Кэш приложений","Как работает проверка"},i->{
            if(i==0)scopeMenu();
            if(i==1)schedule();
            if(i==2)exceptions();
            if(i==3)appCache();
            if(i==4)new ru.tools.FieldDialog(this).setTitle("Правила проверки").setMessage(
                "Проверяется выбранная папка со вложенными файлами. Для очистки другой папки откройте её в Атласе.\n\n"+
                String.join("\n\n",NOTES)+"\n\nДаты относятся к изменениям, а не к просмотрам. Совпадения фотографий и следы приложений требуют ручной проверки.").setPositiveButton("Понятно",null).show();
        });
    }
    private void reset(File next){
        folder=next;report=null;selected.clear();note=null;home();
    }
    private void scopeMenu(){
        menu("Область проверки",new String[]{"Открытая папка · "+origin.getName(),"Память устройства","Загрузки","Кэш Атласа","Мои файлы"},i->{
            if(i==0)reset(origin);
            if(i==1||i==2)external(i==2);
            if(i==3)reset(getCacheDir());
            if(i==4)reset(new File(getFilesDir(),"local"));
        });
    }
    private boolean downloads;
    private boolean granted(){
        return Build.VERSION.SDK_INT>=30?Environment.isExternalStorageManager():checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;
    }
    private void external(boolean download){
        downloads=download;
        if(granted()){
            File root=Environment.getExternalStorageDirectory();
            reset(download?new File(root,Environment.DIRECTORY_DOWNLOADS):root);return;
        }
        confirm("Доступ к хранилищу","Для проверки общей памяти разрешите Атласу управлять файлами. Можно продолжить без разрешения в папке приложения.","Продолжить",()->{
            if(Build.VERSION.SDK_INT>=30){
                waiting=true;open(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())));
            }else requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,Manifest.permission.WRITE_EXTERNAL_STORAGE},910);
        });
    }
    @Override protected void onResume(){
        super.onResume();
        if(waiting){waiting=false;if(granted())external(downloads);else toast("Доступ не предоставлен");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==910){if(granted())external(downloads);else toast("Доступ не предоставлен");}
    }
    private void schedule(){
        String current=device.prefs.getString("clean.folder",null);
        menu("Проверка на зарядке",new String[]{"Каждый день · "+scope(),"Каждую неделю · "+scope(),"Отключить расписание"},i->{
            int days=i==0?1:i==1?7:0;
            Runnable change=()->{
                try{if(!CleanJob.schedule(this,folder,days))throw new IllegalStateException();home();}
                catch(RuntimeException e){toast("Android не принял расписание");}
            };
            if(days==0)change.run();
            else confirm("Включить проверку?",folder+"\n\nСводка появится здесь. Точное время определяет Android. Файлы останутся на месте."+
                (current!=null?"\n\nЭто заменит задание для "+current:""),"Включить",change);
        });
    }
    private void exceptions(){
        ArrayList<String> paths=new ArrayList<>(device.excluded());Collections.sort(paths);
        paths.add(0,"Исключить текущую папку");
        menu("Исключения",paths.toArray(new String[0]),i->{
            if(i==0)exclude(folder);else confirm("Вернуть в проверку?",paths.get(i),"Вернуть",()->{
                Set<String> keep=device.excluded();keep.remove(paths.get(i));saveExceptions(keep);
            });
        });
    }
    private void saveExceptions(Set<String> keep){
        device.prefs.edit().putStringSet("clean.exclude",keep).apply();report=null;selected.clear();note="Исключения обновлены. Повторите проверку.";home();
    }
    private void exclude(File f){
        confirm("Пропускать при проверке?",f.getPath(),"Исключить",()->{
            Set<String> keep=device.excluded();keep.add(f.getPath());saveExceptions(keep);
        });
    }
    private void appCache(){
        menu("Кэш приложений",new String[]{"Проверить кэш Атласа","Все приложения в настройках Android","Root · объём внешнего кэша"},i->{
            if(i==0){reset(getCacheDir());startScan();}
            if(i==1)open(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
            if(i==2)confirm("Запросить root?","Атлас прочтёт размеры внешнего кэша в Android/data. Для очистки выбранного приложения откроются настройки Android. Выберите «Очистить кэш», чтобы сохранить данные приложения.","Проверить",()->
                work("Анализ кэша",false,CleanDevice::cacheSizes,rows->{
                    home();
                    if(rows.isEmpty()){toast("Доступного внешнего кэша не найдено");return;}
                    String[] names=new String[rows.size()];
                    for(int n=0;n<names.length;n++)names[n]=rows.get(n).id+" · "+Ops.size(rows.get(n).bytes);
                    menu("Внешний кэш · открыть настройки",names,n->open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+rows.get(n).id))));
                }));
        });
    }
    private <T> void work(String title,boolean changes,Callable<T> flow,Consumer<T> done){
        if(busy)return;
        busy=true;writing=changes;note=null;category=-1;
        int token=++generation;
        header(title);
        LinearLayout panel=box(false);panel.setGravity(Gravity.CENTER);
        ProgressBar spinner=new ProgressBar(this);panel.addView(spinner,dp(52),dp(52));gap(panel,16);
        progress=txt(changes?"Не закрывайте приложение":"Подготовка…",16,MUTED,false);progress.setGravity(Gravity.CENTER);
        panel.addView(progress,-1,-2);grow(frame,panel);
        if(!changes)frame.addView(button("Отменить",false,this::onBackPressed),-1,-2);
        task=executor.submit(()->{
            try{
                T value=flow.call();
                runOnUiThread(()->{
                    if(token!=generation||isFinishing()||isDestroyed())return;
                    busy=writing=false;done.accept(value);
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(token!=generation||isFinishing()||isDestroyed())return;
                    busy=writing=false;
                    note=title+" · "+(e.getMessage()==null?"Проверьте доступ":e.getMessage());
                    home();
                });
            }
        });
    }
    void startScan(){startScan(report!=null&&report.imagesOnly);}
    private void startScan(boolean imagesOnly){
        if(busy)return;
        report=null;selected.clear();lastUpdate=0;
        File target=folder;
        int token=generation+1;
        work("Проверка памяти",false,()->device.scan(target,new Platform(){
            public boolean packageUnknown(String id){return device.packageUnknown(id);}
            public Photo photo(File f)throws IOException{return device.photo(f);}
            public void progress(int count,String stage)throws IOException{
                Ops.check();
                long now=SystemClock.elapsedRealtime();
                if(now-lastUpdate<160)return;
                lastUpdate=now;
                runOnUiThread(()->{if(token==generation&&busy)progress.setText(stage+" · "+count);});
            }
        },imagesOnly),result->{report=result;home();});
    }
    private long bytes(Collection<Item> items){
        long sum=0;for(Item x:items)sum+=x.bytes;return sum;
    }
    private void refresh(){
        footer.setEnabled(!selected.isEmpty());footer.setAlpha(selected.isEmpty()?.58f:1);
        footer.setText(selected.isEmpty()?"Выберите файлы":(category==-2?"В корзину":"Проверить выбор")+" · "+selected.size()+" · "+Ops.size(bytes(selected)));
    }
    private void bottom(){
        gap(frame,8);
        footer=button("",true,()->{
            if(selected.isEmpty())return;
            if(category!=-2)list(-2);
            else confirm("Переместить в корзину?","Выбрано файлов · "+selected.size()+"\nОбъём · "+Ops.size(bytes(selected))+
                "\n\nМесто освободится после окончательного удаления из корзины.","В корзину",this::moveSelected);
        });
        frame.addView(footer,-1,-2);refresh();
    }
    void list(int type){
        category=type;
        header(type==-2?"Проверка выбора":TITLES[type]);
        hint(frame,(type==-2?"Снимите отметки с нужных файлов.":NOTES[type]+".")+" Нажмите на имя для просмотра.");
        ArrayList<Item> rows=new ArrayList<>();
        if(type==-2)rows.addAll(selected);
        else for(Item x:report.items)if(x.has(type))rows.add(x);
        ListView view=new ListView(this);view.setDivider(new ColorDrawable(BG));view.setDividerHeight(dp(7));
        view.setPadding(0,dp(8),0,dp(6));view.setClipToPadding(false);view.setVerticalScrollBarEnabled(false);
        view.setAdapter(new BaseAdapter(){
            public int getCount(){return rows.size();}
            public Item getItem(int i){return rows.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                Item x=rows.get(i);
                LinearLayout row=(LinearLayout)recycled;
                if(row==null){
                    row=box(true);row.setBackground(bg(CARD,16));
                    LinearLayout info=box(false);info.setPadding(dp(14),dp(12),dp(4),dp(12));
                    TextView name=txt("",16,INK,true);max(name,2);
                    TextView p=txt("",12,MUTED,false);max(p,2);p.setEllipsize(android.text.TextUtils.TruncateAt.START);
                    info.addView(name);info.addView(p);info.addView(txt("",13,MINT,false));
                    stretch(row,info);
                    CheckBox check=new CheckBox(CleanActivity.this);
                    check.setButtonTintList(android.content.res.ColorStateList.valueOf(MINT));
                    row.addView(check,dp(48),dp(60));
                }
                LinearLayout info=(LinearLayout)row.getChildAt(0);
                ((TextView)info.getChildAt(0)).setText(x.file.getName());
                ((TextView)info.getChildAt(1)).setText(x.file.getParent());
                ((TextView)info.getChildAt(2)).setText(Ops.size(x.bytes)+"  ·  "+date(x));
                CheckBox check=(CheckBox)row.getChildAt(1);
                check.setTag(x);
                check.setContentDescription("Выбрать "+x.file.getName());
                check.setOnCheckedChangeListener(null);
                check.setChecked(selected.contains(x));
                check.setOnCheckedChangeListener((v,on)->{if(on)selected.add(x);else selected.remove(x);refresh();});
                info.setFocusable(true);info.setOnClickListener(v->preview(x,check));
                return row;
            }
        });
        grow(frame,view);bottom();
    }
    private String date(Item x){return x.time<=0?"Дата неизвестна":DateFormat.format("dd.MM.yyyy",x.time).toString();}
    private void picture(LinearLayout row,Item x){
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(x.file.getName());image.setBackgroundColor(BG);
        row.addView(image,new LinearLayout.LayoutParams(0,dp(152),1));
        executor.submit(()->{
            try{
                if(!x.stable())return;
                Bitmap bitmap=CleanDevice.thumb(x.file,300);
                if(bitmap!=null)runOnUiThread(()->{if(!isDestroyed())image.setImageBitmap(bitmap);});
            }catch(IOException|RuntimeException ignored){}
        });
    }
    private void preview(Item x,CheckBox check){
        LinearLayout p=card();ScrollView view=new ScrollView(this);view.addView(p,-1,-2);
        Item other=x.same!=null?x.same:x.like;
        if(image(x.file.getName())){
            LinearLayout photos=box(true);picture(photos,x);
            if(other!=null){gap(photos,6);picture(photos,other);}
            p.addView(photos,-1,-2);gap(p,10);
        }
        p.addView(txt(x.file.getPath(),15,INK,true));hint(p,Ops.size(x.bytes)+"  ·  "+date(x));
        hint(p,"Причины отбора\n"+x.reasons());
        if(other!=null){
            gap(p,12);
            p.addView(txt(x.same!=null?"Защищённая копия":"Похожий снимок • сравните вручную",14,MINT,true));hint(p,other.file.getPath());
        }
        if(x.like!=null)hint(p,"Различия отпечатков · "+Long.bitCount(x.photo.hash^x.like.photo.hash)+" из 64 бит. Сходство не гарантирует совпадение содержимого.");
        if(x.has(LEFT))hint(p,"Android может скрывать установленные приложения. Проверьте, нужны ли вам эти данные.");
        AlertDialog dialog=new ru.tools.FieldDialog(this).setTitle("Просмотр файла").setView(view)
            .setPositiveButton(selected.contains(x)?"Снять отметку":"Выбрать",(d,i)->{
                if(x==check.getTag())check.toggle();
                else{if(!selected.remove(x))selected.add(x);list(category);}
            }).setNegativeButton("Закрыть",null).create();
        gap(p,12);
        if(!folder.equals(getCacheDir()))p.addView(button("Открыть в приложении",false,()->{
            try{
                if(!x.stable())throw new IOException();
                Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(Share.uri(x.file),Share.type(x.file));
                open(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            }catch(IOException|SecurityException e){toast("Файл недоступен или изменился");}
        }),-1,-2);
        gap(p,6);p.addView(button("Исключить из проверок",false,()->{
            dialog.dismiss();menu("Исключить",new String[]{x.file.getName(),"Папку · "+x.file.getParent()},i->exclude(i==0?x.file:x.file.getParentFile()));
        }),-1,-2);dialog.show();
    }
    private void moveSelected(){
        List<Item> batch=new ArrayList<>(selected);
        work("Перенос в корзину",true,()->{
            Map<Item,File> ok=new LinkedHashMap<>();
            for(Item x:batch){
                try{ok.put(x,device.trash(x));}
                catch(IOException|SecurityException e){/* report failures below */}
            }
            return ok;
        },ok->{
            moved.putAll(ok);report=null;selected.clear();
            if(!ok.isEmpty())setResult(RESULT_OK);
            note="В корзине · "+ok.size()+" из "+batch.size()+". "+(ok.isEmpty()?"":"Место пока занято. ")+
                (ok.size()<batch.size()?"Часть файлов изменилась или недоступна. Повторите проверку.":"Восстановление доступно также в меню «Корзина».");
            home();if(!ok.isEmpty()&&ok.size()==batch.size())receipt();
        });
    }
    private void receipt(){
        StringBuilder lines=new StringBuilder();
        int count=0;
        for(Item item:moved.keySet()){
            if(count++==5){lines.append("\n… и ещё ").append(moved.size()-5);break;}
            lines.append("\n").append(item.file.getName());
        }
        String summary="Файлов · "+moved.size()+"\nОбъём · "+Ops.size(bytes(moved.keySet()))+"\n"+lines;
        new ru.tools.FieldDialog(this).setTitle("Корзина очистки").setMessage(summary+"\n\nЗдесь собраны файлы текущего сеанса. Для отдельных файлов откройте «Корзину» в меню Атласа.")
            .setPositiveButton("Восстановить",(d,i)->resolve(true))
            .setNegativeButton("Позже",null)
            .setNeutralButton("Удалить навсегда",(d,i)->confirm("Удалить безвозвратно?",summary+"\n\nВосстановить эти файлы будет невозможно. Остальные записи корзины сохранятся.","Удалить",()->resolve(false))).show();
    }
    void resolve(boolean restore){
        Map<Item,File> batch=new LinkedHashMap<>(moved);
        work(restore?"Восстановление":"Удаление",true,()->{
            List<Item> ok=new ArrayList<>();
            for(Map.Entry<Item,File> entry:batch.entrySet()){
                try{device.resolve(entry.getKey(),entry.getValue(),restore);ok.add(entry.getKey());}
                catch(IOException|SecurityException e){/* preserve conflicting entries */}
            }
            return ok;
        },ok->{
            for(Item x:ok)moved.remove(x);
            selected.clear();report=null;
            note=(restore?"Восстановлено":"Удалено")+" · "+ok.size()+" из "+batch.size()+" · "+Ops.size(bytes(ok))+
                 (ok.size()==batch.size()?"":"\nПроверьте доступ и совпадения имён в корзине.");
            if(!ok.isEmpty())setResult(RESULT_OK);
            home();
        });
    }
}
