package ru.torrent;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.*;
import ru.atlas.one.R;

public final class Torrents extends Activity {
    private static final int BG=0xff0c1019,CARD=0xff191f2c,WHITE=0xfff3f6fc,DIM=0xffafbed4,
        MINT=0xff85e9d0,FULL=-1,FIT=-2,FILE=412;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Runnable tick=new Runnable(){public void run(){showJobs();ui.postDelayed(this,Transfer.any()?1000:3000);}};
    Jobs jobs;
    Policy policy;
    Tools tools;
    Nearby.Session host;
    boolean visible;
    @Override protected void onStart(){super.onStart();visible=true;}
    @Override protected void onStop(){visible=false;if(host!=null){host.close();host.dialog.dismiss();}super.onStop();}
    private String pendingAction;
    private volatile boolean cancelMeta;
    static final int TREE=413, MAKE=414, OUTPUT=415, COPY=416;
    private LinearLayout list;
    private boolean busy;
    private String rendered="",pending;
    private TextView caption;
    private TransferStyle style;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void gap(LinearLayout p,int n){p.addView(new Space(this),dp(n),dp(n));}
    GradientDrawable box(int c,int r){GradientDrawable b=new GradientDrawable();b.setCornerRadius(dp(r));b.setColor(c);return b;}
    TextView text(String label,int size,int color){
        TextView t=new TextView(this);t.setText(label);t.setTextColor(color);t.setTextSize(size);t.setIncludeFontPadding(false);
        t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
    }
    TextView button(String label,boolean main,Runnable task){
        TextView b=text(label,15,main?BG:WHITE);b.setMinHeight(dp(50));b.setMinWidth(dp(48));
        b.setGravity(Gravity.CENTER);b.setPadding(dp(8),dp(11),dp(8),dp(11));b.setFocusable(true);
        b.setBackground(box(main?MINT:0xff283347,15));b.setOnClickListener(v->task.run());
        b.setForeground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x334c90ac),null,box(0xffffffff,15)));
        b.setOnFocusChangeListener((v,on)->{GradientDrawable d=box(main?MINT:0xff283347,16);
            if(on)d.setStroke(dp(2),WHITE);v.setBackground(d);});
        return b;
    }
    void grow(LinearLayout row,View child){row.addView(child,new LinearLayout.LayoutParams(0,FIT,1));}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    boolean alive(){return !isFinishing()&&!isDestroyed();}
    static String size(long bytes){
        String[] units={"Б","КиБ","МиБ","ГиБ","ТиБ"};double value=Math.max(0,bytes);int i=0;
        while(value>=1024&&i<4){value/=1024;i++;}
        return String.format(Locale.getDefault(),i==0?"%.0f %s":"%.1f %s",value,units[i]);
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);jobs=new Jobs(this);policy=new Policy(this);tools=new Tools(this);
        ScrollView sc=new ScrollView(this);sc.setBackgroundColor(BG);sc.setFillViewport(true);
        if(Build.VERSION.SDK_INT>=35)sc.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Rect bounds=ru.tools.SystemBars.edges(i);v.setPadding(bounds.left,bounds.top,bounds.right,bounds.bottom);return i;});
        LinearLayout root=col();int pad=dp(17);root.setPadding(pad,pad,pad,pad);sc.addView(root,FULL,FIT);
        style=new TransferStyle(this);
        style.bar(root);gap(root,16);style.schedule(root);gap(root,14);style.actions(root);gap(root,15);
        LinearLayout heading=row();grow(heading,style.bold("Загрузки",21,WHITE));
        TextView shortcut=button("Лимиты",false,this::limits);shortcut.setTextColor(MINT);
        shortcut.setPadding(dp(16),dp(8),dp(16),dp(8));heading.addView(shortcut);
        root.addView(heading,FULL,FIT);
        gap(root,5);caption=text(summary(),13,DIM);root.addView(caption);gap(root,12);
        pair(root,"Порядок запуска",this::queueOrder,"Входящая папка",()->new TorrentFiles(this).inbox(),false);gap(root,8);
        root.addView(button("Месячный бюджет мобильной сети",false,tools::budget),FULL,FIT);gap(root,12);
        list=col();root.addView(list,FULL,FIT);
        gap(root,10);root.addView(text("Участникам раздачи виден ваш IP-адрес. При загрузке части файла также передаются другим участникам.",13,DIM));
        setContentView(sc);
        if(saved!=null){pending=saved.getString("pending");pendingAction=saved.getString("action");}
        if(saved==null)incoming(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);incoming(intent);}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("pending",pending);b.putString("action",pendingAction);}
    private void incoming(Intent i){
        if(i==null||!Intent.ACTION_VIEW.equals(i.getAction())||i.getData()==null)return;
        Uri u=i.getData();if("magnet".equals(u.getScheme()))inspect(u.toString(),null);
        else if("content".equals(u.getScheme()))inspect(null,u);
    }
    void pair(LinearLayout group,String a,Runnable first,String b,Runnable second,boolean mint){
        LinearLayout pair=row();grow(pair,button(a,mint,first));gap(pair,9);grow(pair,button(b,false,second));group.addView(pair,FULL,FIT);
    }
    void limits(){startActivity(new Intent(this,ru.atlas.one.LimitsActivity.class));}
    void explain(){
        new ru.tools.FieldDialog(this).setTitle("Торренты")
          .setMessage("Укажите число передач и условия сети в настройках. Ожидающие задания запускаются по очереди, пока работает служба Android. Для фонового возобновления включите расписание. После принудительной остановки откройте приложение вручную.\n\nФайлы сначала загружаются в память приложения. Для SD или USB выберите папку для проверенной копии. При удалении «Атласа» внутренняя копия пропадёт.\n\nПока идёт загрузка, вы отдаёте полученные части другим участникам. Для продолжения раздачи требуется ваш выбор. Участникам виден IP-адрес. Используйте материалы с разрешением на распространение.")
          .setPositiveButton("Закрыть",null).show();
    }
    void pick(){
        if(busy)return;
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),FILE);}
        catch(ActivityNotFoundException e){toast("Системный выбор файлов недоступен");}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==TorrentFiles.INPUT){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null&&"content".equals(data.getScheme()))new TorrentFiles(this).scan(data.getData());
            return;
        }
        if(code!=FILE){tools.activityResult(code,result,data);return;}
        if(code==FILE&&result==RESULT_OK&&data!=null&&data.getData()!=null&&"content".equals(data.getScheme()))inspect(null,data.getData());
    }
    void magnet(){
        if(busy)return;
        EditText field=new EditText(this);ru.tools.Fields.label(field,"Ссылка");field.setHint("magnet:?xt=urn:btih:…");field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(16385)});
        new ru.tools.FieldDialog(this).setTitle("Magnet-ссылка").setView(field)
            .setNegativeButton("Отмена",null).setPositiveButton("Проверить",(d,k)->inspect(field.getText().toString().trim(),null)).show();
    }
    interface Work<T>{T action()throws Exception;}
    <T> void task(Work<T> work,java.util.function.Consumer<T> done){
        if(busy){toast("Дождитесь завершения операции");return;}
        busy=true;caption.setText("Проверяем…");
        io.execute(()->{
            try{T result=work.action();ui.post(()->{if(alive()){reset();done.accept(result);}});}
            catch(Exception|LinkageError e){
                String reason=e instanceof LinkageError?"Нет подходящей библиотеки для этого устройства":
                    e.getClass()==IOException.class?e.getMessage():"Не удалось открыть данные. Проверьте доступ и формат.";
                ui.post(()->{if(alive()){reset();toast(reason);}});
            }
        });
    }
    void reset(){busy=false;caption.setText(summary());rendered="";showJobs();}
    void inspect(String link,Uri input){
        task(()->{
            byte[] b=null;
            if(input!=null){
                try(InputStream in=getContentResolver().openInputStream(input)){b=Jobs.read(in);}
            }
            Engine.Meta m=Engine.parse(link,b);
            final byte[] raw=b;
            Selection files=link==null?new Selection(m.params.getTorrentInfo()):null;return (Runnable)()->confirm(m,link,raw,files);
        },Runnable::run);
    }
    void queueOrder(){
        Map<String,String> plan=QueueForecast.current(policy,policy.blocked());
        List<Transfer.Live> jobs=new ArrayList<>();List<String> rows=new ArrayList<>();
        for(String id:plan.keySet()){
            Transfer.Live live=Transfer.active.get(id);if(live==null)continue;
            jobs.add(live);
            String why=plan.get(id);
            rows.add((rows.size()+1)+". "+live.name+" • ключ "+live.order+"\n"+(!why.isEmpty()?why:live.copying?"Идёт копирование":live.running?"Уже запущено":"Свободное место в очереди"));
        }
        if(rows.isEmpty()){toast("Активная очередь пуста");return;}
        new ru.tools.FieldDialog(this).setTitle("Сначала копирование и активные задачи, затем по ключу. Нажмите, чтобы поднять ожидающую задачу")
            .setItems(rows.toArray(new String[0]),(d,n)->{
                Transfer.Live target=jobs.get(n);
                if(!target.running)target.order=jobs.stream().mapToLong(x->x.order).min().orElse(1)-1;
                queueOrder();
            }).setNegativeButton("Закрыть",null).show();
    }
    void pause(String id){
        if(id.equals(pending)){pending=null;pendingAction=null;}
        policy.enqueue(id,false);Transfer.pause(id);
        if(!Transfer.owns(id)){
            Jobs.Item job=jobs.get(id);
            if(job!=null&&!job.done){job.note="Пауза";jobs.save(job);}
        }
        refresh();
    }
    void pauseAll(){
        pending=null;pendingAction=null;
        Transfer.pauseAll(policy);refresh();
    }
    void folder(String id){
        startActivity(new Intent(this,ru.atlas.FilesActivity.class).setAction("ru.atlas.one.TORRENTS")
            .putExtra("torrent",id));
    }
    void forget(Jobs.Item job){
        AlertDialog.Builder dialog=new ru.tools.FieldDialog(this).setTitle("Убрать из списка?")
            .setMessage(job.done?"Загруженные файлы останутся в «Атласе».":"Незавершённые части этой загрузки будут удалены.")
            .setNegativeButton("Отмена",null).setPositiveButton("Убрать",(d,k)->task(()->{policy.enqueue(job.id,false);jobs.forget(job.id);return true;},ok->showJobs()));
        if(job.done&&job.volume.isEmpty())dialog.setNeutralButton("С очисткой",(d,k)->new ru.tools.FieldDialog(this)
            .setTitle("Удалить локальные данные?")
            .setMessage(job.name+"\nБудут удалены файлы только из локальной папки Torrents/"+job.id+". Копии на выбранных носителях останутся.")
            .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(a,b)->task(()->{
                policy.enqueue(job.id,false);jobs.forget(job.id,true);return true;
            },ok->showJobs())).show());
        dialog.show();
    }
    void confirm(Engine.Meta m,String link,byte[] raw,Selection files){
        if(jobs.get(m.id)!=null){toast("Уже есть в списке загрузок");return;}
        if(files!=null){select(m,link,raw,files);return;}
        new ru.tools.FieldDialog(this).setTitle("Magnet • "+m.name)
            .setMessage("Чтобы выбрать файлы, получите описание у участников. Им виден ваш IP-адрес. Можно сразу перейти к загрузке всех файлов.\n\n"+m.id)
            .setPositiveButton("Выбрать файлы",(d,k)->describe(m,link))
            .setNeutralButton("Все файлы",(d,k)->options(m,link,null,"",0))
            .setNegativeButton("Отмена",null).show();
    }
    void describe(Engine.Meta m,String link){
        if(busy)return;
        cancelMeta=false;
        AlertDialog wait=new ru.tools.FieldDialog(this).setTitle("Получение описания").setMessage("Ожидание участников до 90 секунд…")
            .setNegativeButton("Стоп",(d,i)->cancelMeta=true).setOnCancelListener(d->cancelMeta=true).show();
        busy=true;io.execute(()->{
            Selection parsed=null;String why="Не удалось получить описание. Проверьте сеть и наличие участников.";
            File dir=null;
            try(Engine e=new Engine(policy)){
                dir=java.nio.file.Files.createTempDirectory(getCacheDir().toPath(),"bt-meta-").toFile();
                e.start(m,dir,policy.config());
                for(int i=0;i<300&&!cancelMeta;i++){
                    policy.allow();
                    if(e.snapshot().hasMetadata()){
                        parsed=new Selection(e.handle.torrentFile());break;
                    }
                    Thread.sleep(300);
                }
            }catch(Exception|LinkageError ex){if(ex.getClass()==IOException.class)why=ex.getMessage();}
            finally{if(dir!=null)try{Jobs.purge(dir);}catch(IOException ignored){}}
            final Selection result=parsed;final String error=why;
            ui.post(()->{
                if(!alive())return;
                wait.dismiss();reset();if(cancelMeta)return;
                if(result==null)toast(error);else select(m,link,null,result);
            });
        });
    }
    void select(Engine.Meta m,String link,byte[] raw,Selection files){
        boolean[] selected=new boolean[files.rows.size()];Arrays.fill(selected,true);
        String[] labels=new String[selected.length];
        for(int i=0;i<selected.length;i++){Selection.Part f=files.rows.get(i);labels[i]=f.name+"\n"+size(f.size);}
        final long[] sum={0};for(Selection.Part f:files.rows)sum[0]+=f.size;
        java.util.function.Supplier<String> title=()->"Выбрано • "+size(sum[0])+"\nСмежные части • ещё "+size(Selection.extra(files.rows,selected,files.total,files.block));
        AlertDialog d=new ru.tools.FieldDialog(this).setTitle(title.get())
           .setMultiChoiceItems(labels,selected,(dialog,i,on)->{
                selected[i]=on;sum[0]+=(on?1:-1)*files.rows.get(i).size;ru.tools.FieldDialog.updateTitle((AlertDialog)dialog,title.get());
           }).setNegativeButton("Отмена",null).setNeutralButton("Шаблон",null).setPositiveButton("Далее",null).create();
        d.show();
        d.getButton(-3).setOnClickListener(v->{
            EditText pattern=new EditText(this);pattern.setHint("*.mp3, *.txt, *.flac");
            pattern.setText(jobs.prefs.getString("extensions","*.mp3, *.flac, *.txt"));
            java.util.function.Consumer<String> apply=extensions->{
                sum[0]=0;
                for(int i=0;i<selected.length;i++){
                    Selection.Part part=files.rows.get(i);
                    selected[i]=extensions==null||Selection.template(part.name,extensions);
                    d.getListView().setItemChecked(i,selected[i]);if(selected[i])sum[0]+=part.size;
                }
                ru.tools.FieldDialog.updateTitle(d,title.get());
            };
            new ru.tools.FieldDialog(this).setTitle("Расширения через запятую").setView(pattern)
                .setNeutralButton("Снять все",(a,b)->apply.accept(""))
                .setNegativeButton("Все файлы",(a,b)->apply.accept(null))
                .setPositiveButton("Применить",(a,b)->{
                    String extensions=pattern.getText().toString().trim();
                    jobs.prefs.edit().putString("extensions",extensions).apply();apply.accept(extensions);
                }).show();
        });
        d.getButton(-1).setOnClickListener(v->{
            char[] mask=new char[files.count];Arrays.fill(mask,'0');boolean all=true;
            for(int i=0;i<selected.length;i++)if(selected[i])mask[files.rows.get(i).index]='1';else all=false;
            String selection=all?"":new String(mask);
            try{
                long total=files.sum(selection);d.dismiss();
                Map<String,String> names=policy.tree().isEmpty()?Collections.emptyMap():CopyPlan.conflicts(files.rows,selection);
                Runnable proceed=()->options(m,link,raw,selection,total,names);
                if(names.isEmpty())proceed.run();
                else{
                    StringBuilder list=new StringBuilder("На носителе регистр может не различаться. Сохранить обе версии под указанными именами?\n");
                    for(Map.Entry<String,String> e:names.entrySet())list.append("\n").append(e.getKey()).append(" → ").append(e.getValue());
                    new ru.tools.FieldDialog(this).setTitle("Имена для копий").setMessage(list)
                        .setNegativeButton("К выбору",(a,b)->select(m,link,raw,files))
                        .setPositiveButton("Принять имена",(a,b)->proceed.run()).show();
                }
            }
            catch(IOException e){toast(e.getMessage());}
        });
    }
    void options(Engine.Meta m,String link,byte[] raw,String mask,long bytes){
        options(m,link,raw,mask,bytes,Collections.emptyMap());
    }
    private void options(Engine.Meta m,String link,byte[] raw,String mask,long bytes,Map<String,String> renamed){
        long cap=policy.maxBytes();
        if(cap>0&&bytes>cap){toast("Выбрано больше лимита "+size(cap)+". Нажмите «Лимиты», чтобы изменить размер.");return;}
        LinearLayout group=tools.form();String tree=policy.tree();
        group.addView(text(m.name+"\n"+(bytes>0?size(bytes):"Все файлы • объём уточняется")+"\n\nХеш раздачи\n"+m.id,15,WHITE));
        gap(group,12);
        group.addView(text(tree.isEmpty()?"Папка • Мои файлы / Torrents":"Память приложения + копия в "+tools.treeName(tree),14,MINT));
        if(cap>0)group.addView(text("Лимит задания • "+size(cap),14,DIM));
        Switch seq=tools.check("Последовательно для видео",true),seed=tools.check("Раздавать после завершения",false);
        group.addView(seq);group.addView(seed);
        group.addView(text("Участникам виден ваш IP-адрес. При скачивании вы также отдаёте части файла. Возможен расход мобильного трафика.",13,DIM));
        new ru.tools.FieldDialog(this).setTitle("Проверка задания").setView(tools.scroll(group))
            .setNegativeButton("Отмена",null)
            .setNeutralButton("На паузе",(d,i)->add(m,link,raw,mask,bytes,seq.isChecked(),seed.isChecked(),tree,false,renamed))
            .setPositiveButton("В очередь",(d,i)->add(m,link,raw,mask,bytes,seq.isChecked(),seed.isChecked(),tree,true,renamed)).show();
    }
    private void add(Engine.Meta meta,String link,byte[] raw,String mask,long bytes,boolean seq,boolean seed,String tree,boolean run,Map<String,String> renamed){
        task(()->{
            Jobs.Item item=new Jobs.Item(meta);item.mask=mask;item.total=bytes;item.seed=seed;item.sequential=seq;item.destination=tree;item.renamed.putAll(renamed);
            jobs.add(meta,link,raw,item);return item.id;
        },id->{if(run)start(id,Transfer.START);});
    }
    void start(String id,String action){
        if(Transfer.owns(id))return;
        Jobs.Item current=jobs.get(id);
        if(current==null||!current.metadata||(current.done&&!current.needsCopy())!=Transfer.SEED.equals(action))return;
        if(action.equals(Transfer.START)&&policy.auto())policy.enqueue(id,true);
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!jobs.prefs.getBoolean("asked",false)){
            pending=id;pendingAction=action;jobs.prefs.edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},998);return;
        }
        try{startForegroundService(new Intent(this,Transfer.class).setAction(action).putExtra("id",id));rendered="";ui.postDelayed(this::showJobs,250);}
        catch(RuntimeException ex){toast("Не удалось запустить службу");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] grants){
        super.onRequestPermissionsResult(code,names,grants);
        if(code==998&&pending!=null){String id=pending;pending=null;start(id,pendingAction);}
    }
    String summary(){
        return "Одновременно до "+policy.parallel()+"   •   "+(policy.wifi()?"Только Wi-Fi":"Любая сеть")+
            (policy.tree().isEmpty()?"":"   •   Копия на носитель")+
            (MobileBudget.limit(policy.prefs)>0?"\n"+MobileBudget.summary(policy.prefs):"");
    }
    void refresh(){rendered="";showJobs();}
    void showJobs(){
        if(!alive())return;
        if(!busy)caption.setText(summary());
        if(style!=null)style.refresh();
        List<Jobs.Item> all=jobs.list();
        if(!Transfer.any()){
            StringBuilder state=new StringBuilder("idle");for(Jobs.Item job:all)state.append(job.id).append(job.note).append(job.have).append(policy.waiting(job.id));
            if(state.toString().equals(rendered))return;rendered=state.toString();
        }else rendered="";
        list.removeAllViews();
        if(all.isEmpty()){
            LinearLayout empty=col();empty.setGravity(Gravity.CENTER);empty.setBackground(box(CARD,20));int p=dp(20);empty.setPadding(p,p,p,p);
            ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.one_torrent);icon.setColorFilter(MINT);
            empty.addView(icon,dp(40),dp(40));gap(empty,12);TextView title=style.bold("Очередь пуста",17,WHITE);title.setGravity(Gravity.CENTER);empty.addView(title);gap(empty,8);
            TextView hint=text("Можно найти раздачу или открыть свою ссылку.",14,DIM);hint.setGravity(Gravity.CENTER);empty.addView(hint);
            list.addView(empty,FULL,FIT);gap(list,12);
        }
        for(Jobs.Item job:all){
            Transfer.Live live=Transfer.status(job.id);
            long total=live!=null?live.total:job.total,have=live!=null?live.have:job.have;
            LinearLayout card=col();int pad=dp(15);card.setPadding(pad,pad,pad,pad);card.setBackground(box(CARD,20));
            style.progress(card,job,live,have,total,live!=null?live.info:policy.waiting(job.id)?(policy.blocked().isEmpty()?"Условия выполнены • ожидается запуск Android":policy.blocked()):job.note);
            if(live!=null){
                card.addView(text("↓ "+size(live.rate)+"/с   ↑ "+size(live.up)+"/с   •   Пиры "+live.peers,13,DIM));
                if(total>have)card.addView(text("Осталось "+size(total-have)+"   ·   "+Rules.eta(total-have,live.average),14,WHITE));
            }
            gap(card,12);
            pair(card,job.done?"Открыть":live==null&&!policy.waiting(job.id)?"Продолжить":"Пауза",()->{
                if(job.done){if(job.volume.isEmpty())folder(job.id);else tools.detail(job);}else if(live==null&&!policy.waiting(job.id))start(job.id,Transfer.START);else pause(job.id);
            },"Подробнее",()->tools.detail(job),true);
            if(job.needsCopy()){
                gap(card,8);
                boolean waiting=live!=null||policy.waiting(job.id);
                card.addView(button(waiting?"Приостановить копирование":"Повторить копирование",false,()->{
                    if(waiting)pause(job.id);else start(job.id,Transfer.START);
                }),FULL,FIT);
            }else if(live!=null&&job.done){gap(card,6);card.addView(button("Остановить раздачу",false,()->Transfer.pause(job.id)),FULL,FIT);}
            list.addView(card,FULL,FIT);gap(list,12);
        }
    }
    @Override protected void onResume(){super.onResume();ui.removeCallbacks(tick);tick.run();}
    @Override protected void onPause(){ui.removeCallbacks(tick);super.onPause();}
    @Override protected void onDestroy(){cancelMeta=true;io.shutdownNow();ui.removeCallbacksAndMessages(null);super.onDestroy();}
}
