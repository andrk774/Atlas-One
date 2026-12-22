package ru.kadr;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.projection.*;
import android.os.*;
import android.net.Uri;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
public class Main extends Base {
    SharedPreferences settings;
    LinearLayout library,actions;
    TextView time,status,record,pause;
    Switch mic,bubble,internal,front;Studio studio;Timeline timeline;Switch clean,hevc;
    File exporting;
    boolean lastRun;int generation;
    final Handler tick=new Handler(Looper.getMainLooper());
    boolean visible;
    // Coalesce transitions such as preparation followed immediately by countdown.
    final Runnable onCaptureChanged=()->{
        tick.removeCallbacks(this.render);
        tick.post(this.render);
    };
    final Runnable updateClock=new Runnable(){
        public void run(){
            if(!visible||!Capture.running||!Capture.started||Capture.paused)return;
            String clock=Capture.clock();
            if(!clock.contentEquals(time.getText()))time.setText(clock);
            long elapsed=Capture.elapsed+SystemClock.elapsedRealtime()-Capture.since;
            tick.postDelayed(this,1000-Math.max(0,elapsed)%1000);
        }
    };
    final Runnable render=new Runnable(){
        public void run(){
            if(!visible)return;
            tick.removeCallbacks(updateClock);
            boolean active=Capture.running;
            if(!active&&Capture.interrupted!=null){
                File f=Capture.interrupted;Capture.interrupted=null;
                if(draft(f))inspectDraft(f,Capture.state);
                else if(f.isFile())new ru.tools.FieldDialog(Main.this).setTitle("Запись прервана")
                    .setMessage(Capture.state).setPositiveButton("Смотреть",(d,n)->open(f,0))
                    .setNegativeButton("Закрыть",null).show();
            }
            if(!active&&Capture.trial!=null){
                File f=Capture.trial;Capture.trial=null;
                if(f.exists())new ru.tools.FieldDialog(Main.this).setTitle("Пробная запись").setMessage(Capture.trialDetails+"\n"+Capture.state).setPositiveButton("Смотреть",(d,n)->open(f,0)).setNegativeButton("Закрыть",null).show();
            }
            if(active!=lastRun){lastRun=active;if(!active)refresh();}
            time.setText(active?Capture.clock():"00:00:00");status.setText(Capture.state);
            record.setText(active?"■  Стоп":"●  Начать запись");
            pause.setText(Capture.paused?"Продолжить":"Пауза");pause.setVisibility(Capture.started?View.VISIBLE:View.GONE);
            mic.setEnabled(!active);bubble.setEnabled(!active);front.setEnabled(!active);clean.setEnabled(!active);
            internal.setEnabled(!active&&Build.VERSION.SDK_INT>=29);hevc.setEnabled(!active);
            if(active&&Capture.started&&!Capture.paused)updateClock.run();
        }
    };
    void option(String key,String[] labels,int defaultValue){
        TextView b=button(labels[optionIndex(settings,key,defaultValue,labels.length)],false,()->{});
        b.setOnClickListener(v->{
            if(Capture.running){toast("Настройки доступны до начала записи");return;}
            menu("Выберите параметр",labels,i->{settings.edit().putInt(key,i).apply();b.setText(labels[i]);});
        });
        if(actions.getChildCount()>0)space(actions,6);flex(actions,b);
    }
    protected void onCreate(Bundle state){
        super.onCreate(state);screen("Кадр","Запись экрана   /   MP4",0xffff9985,true);
        if(state!=null&&state.getString("export")!=null)exporting=new File(Video.dir(this),state.getString("export"));
        settings=getSharedPreferences("capture",0);studio=new Studio(this);timeline=new Timeline(this,studio);heading.addView(studio.hub.key());
        LinearLayout panel=box(false);ru.atlas.one.OnePalette palette=new ru.atlas.one.OnePalette(this);
        panel.setBackground(ru.atlas.one.Design.banner(this,palette,accent));panel.setPadding(dp(16),dp(14),dp(16),dp(17));
        time=label("00:00:00",38,white);time.setTypeface(Typeface.MONOSPACE);time.setSingleLine();time.setAutoSizeTextTypeUniformWithConfiguration(16,38,1,android.util.TypedValue.COMPLEX_UNIT_SP);time.setGravity(Gravity.CENTER);panel.addView(time);
        status=label(Capture.state,14,dim);status.setGravity(Gravity.CENTER);panel.addView(status);
        space(panel,10);LinearLayout buttons=box(true);
        pause=button("Пауза",false,()->command("pause"));flex(buttons,pause);
        record=button("●  Начать запись",true,()->{if(Capture.running)command("stop");else ask();});
        flex(buttons,record);panel.addView(buttons);body.addView(panel);space(body,16);
        TextView quality=label("Качество видео",19,white);quality.setTypeface(Typeface.DEFAULT_BOLD);
        body.addView(quality);space(body,6);actions=box(true);body.addView(actions);
        option("size",new String[]{"480p","720p","1080p","1440p","2160p"},1);option("fps",new String[]{"24 кадр/с","30 кадр/с","60 кадр/с"},1);option("bits",new String[]{"2 Мбит/с","4 Мбит/с","8 Мбит/с","12 Мбит/с"},1);
        space(body,6);actions=box(true);body.addView(actions);
        toggle("Автоподбор по кодеку и пробной записи","autoQuality");
        space(body,6);body.addView(button("Черновики прерванных записей",false,this::drafts));
        space(body,7);body.addView(button("Сбросить результат пробы",false,()->{
            settings.edit().remove("pressure").apply();toast("Для новой пробы прокручивайте экран");
        }));
        option("delay",new String[]{"Без отсчёта","Старт через 3 с","Старт через 5 с","Старт через 10 с"},1);
        option("limit",new String[]{"Без таймера","Стоп через 1 мин","Стоп через 5 мин","Стоп через 15 мин","Стоп через 30 мин"},0);
        space(body,7);body.addView(button("В уведомлении • перо или момент",false,()->menu("Если доступно рисование поверх экрана",new String[]{"Перо","Момент"},n->{
            settings.edit().putBoolean("momentAction",n==1).apply();
            if(Capture.started)command("refreshNotice");toast(n==1?"Кнопка метки":"Перо при доступном рисовании");
        })));
        space(body,7);body.addView(button("Момент • метка при записи",false,()->{
            if(Capture.started)command("moment");else toast("Начните запись. Метку можно поставить и в уведомлении.");
        }));
        space(body,10);body.addView(button("Студия • монтаж и проба",false,timeline::menu));clean=toggle("Чистая запись","clean");hevc=toggle("HEVC / H.265","hevc");front=toggle("Фронтальная камера","front");internal=toggle("Внутренний звук • Android 10+","internal");if(Build.VERSION.SDK_INT<29)internal.setChecked(false);internal.setEnabled(Build.VERSION.SDK_INT>=29);mic=toggle("Звук микрофона","mic");bubble=toggle("Плавающая кнопка","bubble");
        bubble.setOnClickListener(v->{if(bubble.isChecked()&&!Settings.canDrawOverlays(this)){
            try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}
            catch(Exception e){bubble.setChecked(false);}
        }});
        body.addView(label("На плавающей кнопке нажмите для паузы или удерживайте для остановки. Кнопка может попасть в кадр.",13,dim));
        space(body,14);body.addView(label("Мои записи",21,white));
        body.addView(label("Перед удалением приложения экспортируйте нужные видео.",13,dim));library=box(false);body.addView(library);
    }
    Switch toggle(String name,String key){
        Switch s=new Switch(this);s.setText(name);s.setTextColor(white);s.setTextSize(16);s.setChecked(settings.getBoolean(key,false));
        s.setOnCheckedChangeListener((v,b)->settings.edit().putBoolean(key,b).apply());s.setMinHeight(dp(48));s.setPadding(0,dp(7),0,dp(7));body.addView(s,-1,-2);return s;
    }
    void command(String s){startService(new Intent(this,Capture.class).setAction(s));}
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(exporting!=null)b.putString("export",exporting.getName());}
    protected void onResume(){
        super.onResume();if(bubble.isChecked()&&!Settings.canDrawOverlays(this))bubble.setChecked(false);
        visible=true;Capture.observe(onCaptureChanged);
        lastRun=Capture.running;
        refresh();render.run();
    }
    protected void onStop(){timeline.stop(false);super.onStop();}
    protected void onPause(){
        visible=false;Capture.unobserve(onCaptureChanged);
        tick.removeCallbacks(render);tick.removeCallbacks(updateClock);
        super.onPause();
    }
    void ask(){
        if(clean.isChecked()&&(!getSystemService(NotificationManager.class).areNotificationsEnabled()||getSystemService(NotificationManager.class).getNotificationChannel("screen")!=null&&getSystemService(NotificationManager.class).getNotificationChannel("screen").getImportance()==0)){
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},78);
            toast("Включите уведомления и повторите запуск");return;}
        if(!clean.isChecked()&&front.isChecked()&&studio.stream==null){
            if(!Settings.canDrawOverlays(this)){toast("Разрешите показ поверх окон через пункт плавающей кнопки");return;}
            if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0){requestPermissions(new String[]{android.Manifest.permission.CAMERA},3);return;}
        }
        if(studio.stream==null&&(mic.isChecked()||internal.isChecked())&&checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},1);return;
        }
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0&&!settings.getBoolean("asked",false)){
            settings.edit().putBoolean("asked",true).apply();requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},2);return;
        }
        try{startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),5);}
        catch(Exception ex){toast("На этом устройстве недоступна запись экрана");}
    }
    public void onRequestPermissionsResult(int code,String[] perms,int[] results){
        super.onRequestPermissionsResult(code,perms,results);
        if(code==3){if(results.length>0&&results[0]==0)ask();else front.setChecked(false);return;}if(code==1&&(results.length==0||results[0]!=0)){internal.setChecked(false);mic.setChecked(false);toast("Микрофон отключён. Нажмите старт для записи без звука.");return;}
        if(code==1||code==2)ask();
    }
    static int optionIndex(android.content.SharedPreferences store,String key,int def,int count){
        int value;
        try{value=store.getInt(key,def);}catch(ClassCastException oldFormat){return def;}
        return value>=0&&value<count?value:def;
    }
    int choice(String key,int def,int... values){return values[optionIndex(settings,key,def,values.length)];}
    // A projection can include the whole display even when the picker was opened in a split window.
    private Point projectionSize(){
        if(Build.VERSION.SDK_INT>=30){
            Rect bounds=getWindowManager().getMaximumWindowMetrics().getBounds();
            return new Point(bounds.width(),bounds.height());
        }
        return legacyDisplaySize();
    }
    @SuppressWarnings("deprecation")
    private Point legacyDisplaySize(){
        Point p=new Point();getWindowManager().getDefaultDisplay().getRealSize(p);return p;
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);if(studio.hub.result(code,result,data))return;if(code==5&&(result!=RESULT_OK||data==null)){studio.stream=null;timeline.test=false;}
        if(result!=RESULT_OK||data==null)return;
        if(code==5&&!Capture.running){
            Point p=projectionSize();
            double scale=Math.min(1,Math.min(choice("size",1,480,720,1080,1440,2160)/(double)Math.min(p.x,p.y),choice("size",1,854,1280,1920,2560,3840)/(double)Math.max(p.x,p.y)));
            int w=Math.max(16,(int)(p.x*scale)/16*16),h=Math.max(16,(int)(p.y*scale)/16*16);
            Intent service=new Intent(this,Capture.class).setAction("start").putExtra("grant",data)
                .putExtra("width",w).putExtra("height",h).putExtra("mic",studio.stream==null&&mic.isChecked()).putExtra("stream",studio.stream).putExtra("test",timeline.test).putExtra("clean",clean.isChecked()).putExtra("front",!clean.isChecked()&&studio.stream==null&&front.isChecked()).putExtra("internal",studio.stream==null&&internal.isChecked()).putExtra("bubble",!clean.isChecked()&&bubble.isChecked())
                .putExtra("fps",choice("fps",1,24,30,60)).putExtra("bits",1000000*choice("bits",1,2,4,8,12))
                .putExtra("delay",choice("delay",1,0,3,5,10)).putExtra("limit",choice("limit",0,0,1,5,15,30));
            timeline.test=false;studio.stream=null;try{startForegroundService(service);moveTaskToBack(true);}catch(Exception e){toast("Android не разрешил запустить запись");}
        }
        if(code==9&&exporting!=null&&data.getData()!=null){
            File src=exporting;exporting=null;
            job(()->{
                ru.atlas.one.RestoreTrial.requireEmpty(getContentResolver(),data.getData());
                try(InputStream in=new FileInputStream(src);OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                    if(out==null)throw new IOException("Нет доступа");copy(in,out,Long.MAX_VALUE);
                }return true;
            },ok->toast("Файл экспортирован"));
        }
    }
    static boolean draft(File f){
        return f.isFile()&&f.length()>0&&f.getName().matches("capture-[0-9]+[.]part")&&!java.nio.file.Files.isSymbolicLink(f.toPath());
    }
    void drafts(){
        if(Capture.running){toast("Сначала завершите запись");return;}
        job(()->{
            File[] files=Video.dir(this).listFiles(Main::draft);
            if(files==null)return new File[0];
            Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
            return files;
        },files->{
            if(files.length==0){toast("Нет незавершённых записей");return;}
            String[] labels=Arrays.stream(files).map(f->android.text.format.DateFormat.format("dd.MM.yyyy HH:mm:ss",f.lastModified())+" · "+f.length()/1024+" КиБ").toArray(String[]::new);
            menu("Черновики",labels,i->inspectDraft(files[i],labels[i]));
        });
    }
    void inspectDraft(File f,String description){
        job(()->RecordingCheck.inspect(f,false),issue->{
            if(!draft(f)||Capture.running)return;
            ru.tools.FieldDialog dialog=new ru.tools.FieldDialog(this).setTitle("Проверка фрагмента");
            dialog.setMessage(description+"\n"+(issue.isEmpty()?"Кадры проверены. Оригинал останется в черновиках.":issue));
            if(RecordingCheck.verified(issue))dialog.setPositiveButton("Восстановить MP4",(d,k)->{
                exporting=f;startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("video/mp4")
                    .putExtra(Intent.EXTRA_TITLE,"Восстановлено-"+f.lastModified()+".mp4"),9);
            });
            dialog.setNeutralButton("Удалить…",(d,k)->new ru.tools.FieldDialog(this).setTitle("Удалить черновик?")
                .setMessage(description).setNegativeButton("Отмена",null).setPositiveButton("Удалить",(x,n)->toast(f.delete()?"Удалён":"Не удалён")).show());
            dialog.setNegativeButton("Закрыть",null).show();
        });
    }
    void refresh(){
        int current=++generation;
        job(()->{
            File[] clips=Video.dir(this).listFiles(f->f.getName().startsWith("Kadr-")&&f.getName().endsWith(".mp4"));
            if(clips==null)return new File[0];
            Arrays.sort(clips,Comparator.comparing(File::getName).reversed());return clips;
        },clips->{if(current!=generation)return;library.removeAllViews();
            if(clips.length==0)library.addView(label("Здесь появится первое видео",15,dim));
            else page(clips,0);
        });
    }
    void page(File[] clips,int offset){
        library.removeAllViews();
        for(int i=offset;i<Math.min(offset+20,clips.length);i++){
            File f=clips[i];String name=android.text.format.DateFormat.format("dd.MM.yyyy  HH:mm:ss",f.lastModified())+String.format(Locale.getDefault(),"    %.1f МБ",f.length()/1048576.0);
            space(library,6);library.addView(button("▶   "+name,false,()->menu(name,new String[]{"Смотреть","Экспорт MP4","Поделиться","Удалить","Моменты • вырезать клип","Проверить видео и синхронизацию"},n->open(f,n))));
        }
        if(offset>0)library.addView(button("Новее",false,()->page(clips,offset-20)));
        if(offset+20<clips.length)library.addView(button("Старее",false,()->page(clips,offset+20)));
    }
    void open(File f,int n){
        Uri uri=Video.uri(f);
        try{
            if(n==0)startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            if(n==1){exporting=f;startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("video/mp4").putExtra(Intent.EXTRA_TITLE,f.getName()),9);}
            if(n==2)startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Поделиться"));
            if(n==4)moments(f);
            if(n==5)job(()->RecordingCheck.report(f),report->new ru.tools.FieldDialog(this)
                .setTitle("Видео и звук").setMessage(report).setNegativeButton("Закрыть",null)
                .setPositiveButton("Смотреть",(dialog,index)->open(f,0)).show());
            if(n==3)new ru.tools.FieldDialog(this).setTitle("Удалить видео?").setMessage(f.getName()).setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,i)->{if(!f.delete())toast("Не удалось удалить");else getSharedPreferences("moments",0).edit().remove(f.getName()).apply();refresh();}).show();
        }catch(Exception ex){toast("Нет приложения для этого действия");}
    }
    static long[] window(long mark,long length){
        mark=Math.max(0,Math.min(mark,length));
        return new long[]{Math.max(0,mark-10000),Math.min(length,mark+10000)};
    }
    void moments(File f){
        ArrayList<Long> list=new ArrayList<>();
        for(String s:getSharedPreferences("moments",0).getStringSet(f.getName(),Collections.emptySet()))list.add(Long.parseLong(s));
        Collections.sort(list);if(list.isEmpty()){toast("Нет меток для этой записи");return;}
        menu("Выберите момент",list.stream().map(Studio::stamp).toArray(String[]::new),n->job(()->{
            android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
            try{
                r.setDataSource(f.getPath());
                long length=Long.parseLong(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
                if(length<=0)throw new IOException("Нет длительности");
                long mark=Math.min(list.get(n),length-1);
                Bitmap img=Build.VERSION.SDK_INT>=27?r.getScaledFrameAtTime(mark*1000,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,480,320):r.getFrameAtTime(mark*1000,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                return new Object[]{img,window(mark,length),length};
            }finally{r.release();}
        },data->{
            long[] range=(long[])data[1];long total=(Long)data[2];
            LinearLayout pane=new LinearLayout(this);pane.setOrientation(LinearLayout.VERTICAL);
            if(data[0]!=null){ImageView image=new ImageView(this);image.setImageBitmap((Bitmap)data[0]);pane.addView(image,-1,dp(145));}
            EditText input=new EditText(this);
            input.setText(String.format(Locale.ROOT,"%.3f %.3f",range[0]/1000d,range[1]/1000d));ru.tools.Fields.label(input,"Интервал");pane.addView(input);
            new ru.tools.FieldDialog(this).setTitle("Начало и конец • секунды").setView(pane)
                .setNegativeButton("Отмена",null).setPositiveButton("Сохранить копию",(d,k)->{
                    try{
                        String[] values=input.getText().toString().trim().replace(',','.').split("\\s+");
                        if(values.length!=2)throw new Exception();
                        double a=Double.parseDouble(values[0]),b=Double.parseDouble(values[1]);
                        if(!(a>=0&&b>a&&b<=total/1000d))throw new Exception();
                        studio.edit(f,0,String.format(Locale.ROOT,"%.3f %.3f",a,b-a),null);
                    }catch(Exception ex){toast("Проверьте границы клипа");}
                }).show();
        }));
    }
}
