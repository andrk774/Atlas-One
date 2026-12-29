package ru.atlas.one.net;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import ru.atlas.one.OnePalette;
import ru.tools.FieldDialog;

public final class Analyzer extends Activity {
    private static final int VPN=451,NOTICE=452,OPEN=453,PCAP=454,NG=455;
    private static final String[] PAGES={"Обзор","Журнал","Приложения","Правила","Файлы"};
    private static final String[] FILTERS={"Связи","Пакеты","DNS","TLS","Сигналы","Блокировки","TCP","UDP"};
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clock=new SimpleDateFormat("HH:mm:ss.SSS",Locale.ROOT);
    private final long[][] system=new long[3][60];
    private long prevRx=-1,prevTx=-1,prevTime,observed=-1;
    private int page,filter,shown=35;
    private String query="",pkg="";
    private LinearLayout body,tabs,journal;
    private ScrollView scroll;
    private OnePalette c;
    private SharedPreferences prefs;
    private TrafficGraph graph;
    private TextView recv,sent,status,summary;
    private Trace imported,displayed,exportTarget;
    private boolean fileMode,active,loading,wasRunning,background;
    private Usage usage;
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        c=new OnePalette(this);c.apply(this);
        prefs=getSharedPreferences("atlas.net45",MODE_PRIVATE);pkg=prefs.getString("package","");
        if(saved!=null){
            page=saved.getInt("page");filter=saved.getInt("filter");query=saved.getString("query","");
            if(saved.getBoolean("exportLive"))exportTarget=MonitorService.live;
        }
        LinearLayout root=box(false);root.setBackgroundColor(c.window);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{
            Rect r=ru.tools.SystemBars.edges(in);v.setPadding(r.left,r.top,r.right,r.bottom);return in;});
        LinearLayout header=box(true);header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8),dp(6),dp(12),dp(2));root.addView(header);
        TextView back=link("‹",this::finish);back.setContentDescription("Назад");back.setTextSize(30);header.addView(back);
        weight(header,text("Сетевой анализатор",19,c.ink,true));
        TextView help=link("?",this::help);help.setContentDescription("Как пользоваться");header.addView(help);
        tabs=strip(root);
        scroll=new ScrollView(this);scroll.setFillViewport(false);
        FrameLayout frame=new FrameLayout(this);
        body=box(false);body.setPadding(dp(16),dp(10),dp(16),dp(36));
        frame.addView(body,new FrameLayout.LayoutParams(Math.min(dp(760),getResources().getDisplayMetrics().widthPixels),-2,Gravity.CENTER_HORIZONTAL));
        scroll.addView(frame);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);render();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("page",page);b.putInt("filter",filter);b.putString("query",query);
        b.putBoolean("exportLive",exportTarget!=null&&exportTarget==MonitorService.live);
    }
    @Override protected void onResume(){
        super.onResume();active=true;resetSystem();
        if(page==2){usage=null;render();}
        ui.removeCallbacks(refresh);refresh.run();
    }
    @Override protected void onPause(){active=false;ui.removeCallbacks(refresh);super.onPause();}
    @Override protected void onDestroy(){ui.removeCallbacksAndMessages(null);io.shutdownNow();super.onDestroy();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);fileMode=false;go(0);}
    private Trace current(){return fileMode?imported:MonitorService.live;}
    private final Runnable refresh=new Runnable(){
        public void run(){
            if(!active)return;
            if(page!=3&&(displayed!=current()||wasRunning!=MonitorService.running))render();
            if(page==0)update();
            else if(page==1&&current()!=null&&scroll.getScrollY()==0){
                Trace t=current();long count;
                synchronized(t){count=t.total;}
                if(observed!=count&&shown==35)rows();
            }
            ui.postDelayed(this,1000);
        }
    };
    private LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(this);l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);return l;
    }
    private LinearLayout strip(LinearLayout parent){
        HorizontalScrollView s=new HorizontalScrollView(this);s.setHorizontalScrollBarEnabled(false);
        LinearLayout row=box(true);row.setPadding(dp(8),dp(4),dp(8),dp(4));s.addView(row);parent.addView(s);return row;
    }
    private GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(radius));d.setColor(color);return d;
    }
    private LinearLayout card(LinearLayout host){
        LinearLayout item=box(false);item.setBackground(round(c.card,20));item.setPadding(dp(16),dp(13),dp(16),dp(14));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(12);host.addView(item,lp);return item;
    }
    private TextView text(String s,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setTextSize(size);v.setTextColor(color);v.setText(s);
        v.setPadding(0,dp(3),0,dp(3));v.setLineSpacing(0,1.06f);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);return v;
    }
    private void weight(LinearLayout row,View v){row.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    private TextView link(String s,Runnable run){
        TextView v=text(s,14,c.accent,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(48));v.setMinWidth(dp(48));
        v.setPadding(dp(12),dp(7),dp(12),dp(7));v.setFocusable(true);v.setOnClickListener(x->run.run());
        TypedValueCompat.ripple(this,v);return v;
    }
    private static final class TypedValueCompat {
        static void ripple(Activity a,View v){
            android.util.TypedValue t=new android.util.TypedValue();
            if(a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground,t,true)&&t.resourceId!=0)v.setForeground(a.getDrawable(t.resourceId));
        }
    }
    private void action(LinearLayout l,String label,boolean fill,Runnable run){
        TextView v=link(label,run);
        v.setBackground(round(fill?c.accent:c.edge,15));v.setTextColor(fill?OnePalette.foreground(c.accent):c.ink);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(9);l.addView(v,p);
    }
    private void chip(LinearLayout l,String name,boolean selected,Runnable run){
        TextView v=link(name,run);v.setTextColor(selected?c.accent:c.muted);
        v.setPadding(dp(7),dp(7),dp(7),dp(7));
        if(selected)v.setBackground(round(c.edge,16));v.setSelected(selected);l.addView(v);
    }
    private void sub(LinearLayout l,String s){l.addView(text(s,14,c.muted,false));}
    private void heading(LinearLayout l,String s){l.addView(text(s,17,c.ink,true));}
    private void tip(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void message(String title,String s){new FieldDialog(this).setTitle(title).setMessage(s).setPositiveButton("Закрыть",null).show();}
    private void confirm(String title,String note,String yes,Runnable run){
        new FieldDialog(this).setTitle(title).setMessage(note).setNegativeButton("Отмена",null)
                .setPositiveButton(yes,(d,i)->run.run()).show();
    }
    private void help(){
        message("Как это работает","Обзор показывает скорость сети всего устройства по системным счётчикам. Для журнала выберите одно приложение и подтвердите локальный VPN. Зашифрованное содержимое не читается.\n\n"+
                "Сеанс до 30 минут. Остановить его можно здесь или в уведомлении. Лимит учитывает IP-пакеты в обе стороны, в том числе попытки до блокировки. Это не счёт оператора.\n\n"+
                "Храним в памяти последние 3 000 пакетов, до 6 МиБ данных. Захват удаляется через 30 минут после остановки, при замене или завершении процесса. Импорт действует до закрытия экрана. Сохраните нужное через «Файлы».\n\n"+
                "Доступны обычные TCP и UDP. Фрагментация, ICMP и большие UDP-ответы не поддерживаются. При смене сети завершите сеанс. Не используйте для критичных подключений.");
    }
    private void go(int index){if(index==0&&page!=0)resetSystem();page=index;shown=35;render();scroll.scrollTo(0,0);}
    private void render(){
        tabs.removeAllViews();body.removeAllViews();displayed=current();wasRunning=MonitorService.running;
        for(int i=0;i<PAGES.length;i++){
            final int index=i;chip(tabs,PAGES[i],page==i,()->go(index));
        }
        View selected=tabs.getChildAt(page);
        tabs.post(()->((HorizontalScrollView)tabs.getParent()).smoothScrollTo(Math.max(0,selected.getLeft()-dp(78)),0));
        if(MonitorService.running&&(page!=0||fileMode))body.addView(link("Остановить VPN",this::stop));
        if(imported!=null&&(page==0||page==1||page==4)){
            LinearLayout row=box(true);body.addView(row);
            chip(row,"Устройство",!fileMode,()->switchSource(false));chip(row,"Из файла",fileMode,()->switchSource(true));
        }
        if(page==0)overview();if(page==1)history();if(page==2)apps();if(page==3)rules();if(page==4)files();
    }
    private void resetSystem(){
        prevRx=-1;prevTx=-1;for(long[] data:system)Arrays.fill(data,0);
    }
    private void switchSource(boolean file){resetSystem();fileMode=file;query="";filter=0;shown=35;render();}
    private void overview(){
        Trace t=current();LinearLayout stats=card(body);
        status=text("",13,c.accent,true);stats.addView(status);
        graph=new TrafficGraph(this,c);
        LinearLayout numbers=box(true);stats.addView(numbers);
        LinearLayout a=box(false),b=box(false);weight(numbers,a);weight(numbers,b);
        a.addView(text("↓  Входящие",14,graph.down,true));b.addView(text("↑  Исходящие",14,graph.up,true));
        recv=text("—",21,c.ink,true);sent=text("—",21,c.ink,true);a.addView(recv);b.addView(sent);
        stats.addView(graph,new LinearLayout.LayoutParams(-1,dp(145)));
        summary=text("",13,c.muted,false);stats.addView(summary);
        if(t!=null){
            if(!fileMode)stats.addView(text(t.label,14,c.ink,true));
            action(stats,"Посмотреть журнал",false,()->go(1));
        }
        LinearLayout start=card(body);
        if(fileMode){
            heading(start,"Открыт локальный файл");
            sub(start,t.unknown>0?"Серая линия показывает пакеты без метки направления. В обычном PCAP такая метка отсутствует.":"График показывает последнюю минуту записи. Для разбора отдельных пакетов откройте журнал.");
            action(start,"Вернуться к устройству",true,()->switchSource(false));
        }else if(MonitorService.running){
            heading(start,"Локальный VPN включён");
            sub(start,t!=null&&t.headers?"Сохраняются заголовки и видимые имена":"Сохраняются пакеты целиком");
            action(start,"Остановить захват",true,this::stop);
        }else{
            heading(start,"Захват без Root");
            sub(start,"Для одного приложения через локальный VPN. До 30 минут.");
            action(start,pkg.isEmpty()?"Выбрать приложение":pkg,false,this::choose);
            if(!pkg.isEmpty())action(start,"Начать захват",true,this::ask);
            start.addView(link("Настроить правила и лимит",()->go(3)));
        }
        if(t!=null&&!fileMode&&!MonitorService.running){
            start.addView(link("Очистить журнал и вернуться к скорости сети",()->confirm("Очистить журнал?","Данные текущего сеанса будут удалены из памяти.","Очистить",()->{MonitorService.clear();resetSystem();go(0);})));
        }
        if(t==null){
            LinearLayout more=card(body);heading(more,"Разбор файла");
            sub(more,"Импорт PCAP и PCAPNG работает без VPN.");
            action(more,"Открыть файл",false,this::open);
        }
        update();
    }
    static String size(long value){
        if(value<0)return "—";
        if(value<1024)return value+" Б";
        double n=value;int i=0;
        while(n>=1024&&i<4){n/=1024;i++;}
        return String.format(Locale.forLanguageTag("ru"),n>=100?"%.0f %s":"%.1f %s",n,new String[]{"Б","КиБ","МиБ","ГиБ","ТиБ"}[i]);
    }
    private void update(){
        Trace t=current();
        if(t==null){
            status.setText("●   Всё устройство  ·  сейчас");
            long rx=TrafficStats.getTotalRxBytes(),tx=TrafficStats.getTotalTxBytes(),now=SystemClock.elapsedRealtime();
            if(prevRx>=0&&prevTx>=0&&now-prevTime>=500&&rx>=prevRx&&tx>=prevTx){
                for(int k=1;k<=2;k++){
                    System.arraycopy(system[k],1,system[k],0,59);
                    system[k][59]=((k==1?rx-prevRx:tx-prevTx)*1000)/(now-prevTime);
                }
                recv.setText(size(system[1][59])+"/с");sent.setText(size(system[2][59])+"/с");graph.set(system);
            }
            prevRx=rx;prevTx=tx;prevTime=now;
            summary.setText(rx<0||tx<0?"Счётчики недоступны":"Скорость за последнюю минуту · все сети");
        }else{
            boolean live=!fileMode&&MonitorService.running;
            status.setText((live?"●   ":"")+t.state);
            long[][] data=t.chart(live);graph.set(data);
            synchronized(t){
                boolean onlyUnknown=t.unknown>0&&t.sent==0&&t.received==0;
                recv.setText(onlyUnknown?"—":size(t.received));sent.setText(onlyUnknown?"—":size(t.sent));
                summary.setText(t.total+" пак.  ·  "+t.blocked+" блок.  ·  "+t.warnings+" сигналов"+
                        (live?"\n↓ "+size(data[1][58])+"/с     ↑ "+size(data[2][58])+"/с":"")+
                        (t.unknown>0?"\nБез направления  "+size(t.unknown):"")+
                        (t.limit>0?"\nЛимит "+size(t.limit)+(t.notified?" достигнут":""):"")+
                        (t.skipped+t.discarded+t.errors==0?"":"\nПропуски "+t.skipped+" · вытеснено "+t.discarded+" · ошибок "+t.errors));
            }
        }
    }
    private void history(){
        Trace t=current();
        if(t==null){
            LinearLayout l=card(body);heading(l,"Пока нет пакетов");sub(l,"Выберите приложение на экране обзора или откройте файл.");
            action(l,"К обзору",true,()->go(0));action(l,"Открыть файл",false,this::open);return;
        }
        sub(body,t.label);
        LinearLayout f=strip(body);
        for(int i=0;i<FILTERS.length;i++){
            int j=i;chip(f,FILTERS[i],filter==i,()->{filter=j;shown=35;render();});
        }
        f.post(()->((HorizontalScrollView)f.getParent()).scrollTo(Math.max(0,f.getChildAt(filter).getLeft()-dp(62)),0));
        body.addView(link(query.isEmpty()?"Поиск по IP, имени или порту":"Фильтр  ·  "+query,()->{
            EditText input=editor("IP, домен, протокол, порт",query);
            new FieldDialog(this).setTitle("Поиск в журнале").setView(input)
                .setPositiveButton("Применить",(d,k)->{query=input.getText().toString().trim().toLowerCase(Locale.ROOT);shown=35;render();})
                .setNegativeButton("Сбросить",(d,k)->{query="";shown=35;render();}).show();
        }));
        if(filter==4)sub(body,"Подсказки по портам, именам и ответам DNS. Они не доказывают наличие угрозы.");
        if(filter==2)sub(body,"Видимые вопросы и ответы DNS на порту 53. DoH и DoT не раскрываются.");
        journal=box(false);body.addView(journal);rows();
    }
    private void rows(){
        Trace t=current();if(t==null)return;
        journal.removeAllViews();List<Trace.Entry> all;
        synchronized(t){observed=t.total;all=t.snapshot();}
        int count=0;
        if(filter==0){
            for(Trace.Flow f:Trace.flows(all)){
                if(!query.isEmpty()&&!(f.path+" "+f.host+" "+f.type+" "+f.alert).toLowerCase(Locale.ROOT).contains(query))continue;
                if(++count>shown)break;
                if(count<=shown-35)continue;
                LinearLayout r=card(journal);
                r.addView(text(f.type+"   ·   "+time(f.us)+"   ·   "+size(f.bytes),13,c.accent,true));
                if(!f.host.isEmpty())heading(r,f.host);
                sub(r,f.path+"\n"+f.count+" пак.");
                if(!f.alert.isEmpty())r.addView(text(f.alert,13,c.ink,true));
                r.setFocusable(true);
                r.setOnClickListener(v->{filter=1;query=f.path.split(" → ")[1].toLowerCase(Locale.ROOT);go(1);});
            }
        }else{
            Collections.reverse(all);
            for(Trace.Entry e:all){
                Packet p=e.info;
                if(filter==2&&!p.dns||filter==3&&!p.tls||filter==4&&p.risk().isEmpty()||
                        filter==5&&e.deny.isEmpty()||filter==6&&p.protocol!=6||filter==7&&p.protocol!=17||!e.matches(query))continue;
                if(++count>shown)break;
                if(count<=shown-35)continue;
                LinearLayout r=card(journal);
                r.addView(text(p.type()+"   ·   "+time(e.us)+"   ·   "+size(e.original),13,c.accent,true));
                heading(r,p.name.isEmpty()?e.peer():p.name);
                sub(r,(e.direction==Trace.IN?"↓  ":e.direction==Trace.OUT?"↑  ":"")+p.detail+
                        (e.alert().isEmpty()?"":"\n"+e.alert()));
                r.setFocusable(true);r.setOnClickListener(v->details(e));
            }
        }
        if(count==0)sub(journal,"По этому фильтру записей нет");
        if(shown>35)action(journal,"К началу",false,()->{shown=35;rows();scroll.scrollTo(0,0);});
        if(count>shown)action(journal,"Следующие записи",false,()->{shown+=35;rows();scroll.scrollTo(0,0);});
    }
    private String time(long us){return us==0?"время неизвестно":clock.format(new Date(us/1000));}
    private void details(Trace.Entry e){
        Packet p=e.info;
        message("Структура пакета","IPv"+(p.src.getAddress().length==4?4:6)+" · "+p.transportName()+"\n"+
                p.from()+"\n→ "+p.to()+"\n\nВремя  "+time(e.us)+"\nРазмер IP  "+e.original+" Б\nСохранено  "+e.ip.length+
                " Б\nIP и расширения  "+p.transport+" Б\nТранспорт  "+(p.body-p.transport)+" Б"+
                (p.protocol==6&&!p.fragment?"\nФлаги  "+Packet.tcpFlags(p.flags)+"\nSEQ  "+p.seq+"   ACK  "+p.ack+"\nОкно  "+p.window:"")+
                "\n"+p.detail+(p.name.isEmpty()?"":"\n"+p.name)+"\n"+e.alert());
    }
    private void choose(){
        try{
            PackageManager pm=getPackageManager();
            List<ResolveInfo> visible=pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0);
            TreeMap<String,String> choices=new TreeMap<>();
            for(ResolveInfo r:visible){
                String name=r.activityInfo.packageName;
                if(!name.equals(getPackageName()))choices.put(r.loadLabel(pm)+"\n"+name,name);
            }
            String[] names=choices.keySet().toArray(new String[0]);
            if(names.length==0){tip("Нет доступных приложений с ярлыком");return;}
            new FieldDialog(this).setTitle("Одно приложение").setItems(names,(d,i)->{
                String name=choices.get(names[i]);
                if(!MonitorService.singleApp(this,name)){tip("Нужен отдельный UID и ярлык запуска");return;}
                pkg=name;prefs.edit().putString("package",pkg).apply();go(page==2?2:0);
            }).setNegativeButton("Отмена",null).show();
        }catch(Exception bad){tip("Список приложений недоступен");}
    }
    private void apps(){
        LinearLayout top=card(body);heading(top,"Последние 24 часа");
        sub(top,"Wi-Fi и мобильная сеть по UID Android. Счётчики могут обновляться с задержкой.");
        if(!ru.tools.Platform.usage(this)){
            sub(top,"Для разбивки по приложениям нужен доступ к статистике использования.");
            action(top,"Открыть настройки доступа",true,()->settings(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));return;
        }
        if(usage==null){
            sub(top,"Читаем системную статистику…");
            if(!loading){
                loading=true;io.execute(()->{
                    Usage result=new Usage(getApplicationContext());
                    ui.post(()->{if(isDestroyed())return;loading=false;usage=result;if(page==2&&active&&ru.tools.Platform.usage(this))render();});
                });
            }
            return;
        }
        if(!usage.note.isEmpty())sub(top,usage.note);
        LinearLayout filters=strip(top);
        chip(filters,"Все",pkg.isEmpty(),()->{pkg="";prefs.edit().remove("package").apply();render();});
        chip(filters,pkg.isEmpty()?"Приложение":pkg,!pkg.isEmpty(),this::choose);
        action(top,background?"По общему расходу":"По фоновому расходу",false,()->{background=!background;render();});
        List<Usage.Row> list=new ArrayList<>(usage.rows);
        if(background)list.sort((a,b)->Long.compare(b.bg,a.bg));
        int uid=-1;
        if(!pkg.isEmpty())try{uid=getPackageManager().getApplicationInfo(pkg,0).uid;}catch(Exception ignored){}
        int count=0;
        for(Usage.Row row:list){
            if(!pkg.isEmpty()&&row.uid!=uid)continue;
            if(++count>shown)break;
            LinearLayout l=card(body);l.addView(text(row.name,14,c.ink,true));
            sub(l,"↓  "+size(row.rx)+"      ↑  "+size(row.tx));
            l.addView(text("В фоне   "+(row.state?size(row.bg):"нет разбивки"),14,c.accent,true));
            String app=row.app;
            if(app!=null)action(l,"Ограничения Android",false,()->settings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package",app,null))));
        }
        if(count==0)sub(body,"Нет данных для выбранных приложений");
        if(count>shown)action(body,"Показать ещё",false,()->{shown+=35;render();});
    }
    
    private EditText editor(String hint,String value){
        EditText e=new EditText(this);e.setHint(hint);e.setText(value);e.setTextColor(c.ink);e.setHintTextColor(c.muted);
        e.setMinHeight(dp(52));e.setTextSize(15);return e;
    }
    private Rules savedRules(){return new Rules(prefs.getString("hosts",""),prefs.getString("ports",""),
            prefs.getBoolean("offline",false),prefs.getString("limit","0"));}
    private void rules(){
        LinearLayout l=card(body);heading(l,"Сетевой экран");
        sub(l,"Общие правила для следующего сеанса выбранного приложения. Работают только при активном захвате.");
        CheckBox off=new CheckBox(this);off.setText("Заблокировать весь трафик");off.setTextColor(c.ink);
        off.setChecked(prefs.getBoolean("offline",false));l.addView(off);
        sub(l,"Домены и поддомены");
        EditText hosts=editor("example.org, example.net",prefs.getString("hosts",""));l.addView(hosts);
        sub(l,"Только видимые имена в DNS и TLS ClientHello. Зашифрованный DNS, ECH, QUIC, разбитые сообщения и прямой IP могут не совпасть с правилом.");
        sub(l,"Порты назначения TCP и UDP");
        EditText ports=editor("Например, 23, 80",prefs.getString("ports",""));l.addView(ports);
        sub(l,"Уведомить один раз за сеанс, МиБ · 0 выключает");
        EditText limit=editor("0",prefs.getString("limit","0"));limit.setInputType(InputType.TYPE_CLASS_NUMBER);l.addView(limit);
        action(l,"Сохранить правила",true,()->{
            String h=hosts.getText().toString().trim(),p=ports.getText().toString().trim(),n=limit.getText().toString().trim();
            try{
                new Rules(h,p,off.isChecked(),n);
                prefs.edit().putString("hosts",h).putString("ports",p).putString("limit",n).putBoolean("offline",off.isChecked()).apply();
                tip("Правила сохранены для следующего сеанса");go(0);
            }catch(IllegalArgumentException e){tip("Проверьте домены, порты (1–65535) и лимит (0–1048576)");}
        });
    }
    private boolean full;
    private void ask(){
        if(MonitorService.running)return;
        Rules r=savedRules();
        LinearLayout l=box(false);
        sub(l,pkg+"\n\nAndroid направит трафик этого приложения через локальный VPN до 30 минут. Другой VPN может отключиться. Возможны разрывы соединений. Данные остаются на устройстве.");
        sub(l,(r.offline?"Вся сеть будет заблокирована":"Правила · доменов "+r.hosts.size()+", портов "+r.ports.size())+
                (r.threshold==0?"":"\nУведомление при "+size(r.threshold)));
        sub(l,"Предыдущий захват будет заменён. Обычно сохраняются только заголовки и видимые имена.");
        CheckBox payload=new CheckBox(this);payload.setText("Сохранить полные пакеты в памяти");payload.setTextColor(c.ink);l.addView(payload);
        sub(l,"Полные пакеты могут содержать сообщения и другие личные данные. Включайте только для собственного трафика.");
        new FieldDialog(this).setTitle("Разрешить захват?").setView(l).setNegativeButton("Отмена",null)
                .setPositiveButton("Продолжить",(d,i)->{full=payload.isChecked();prepare();}).show();
    }
    private void prepare(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},NOTICE);return;
        }
        try{
            MonitorService.channels(this);
            if(!MonitorService.enabled(this,MonitorService.ACTIVE)||savedRules().threshold>0&&!MonitorService.enabled(this,MonitorService.LIMIT)){
                confirm("Включите уведомления","Нужны кнопка остановки и оповещения о лимите.","Настройки",
                        ()->settings(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));return;
            }
            Intent prompt=VpnService.prepare(this);
            if(prompt==null)begin();else startActivityForResult(prompt,VPN);
        }catch(Exception unavailable){tip("VPN недоступен на устройстве");}
    }
    private void begin(){
        try{MonitorService.begin(this,pkg,savedRules(),!full);fileMode=false;filter=0;query="";go(0);}
        catch(Exception e){tip("Не удалось запустить сеанс. Повторите выбор приложения.");}
        full=false;
    }
    private void stop(){
        try{startService(MonitorService.stopIntent(this));}catch(Exception e){tip("Остановите VPN в системных настройках");}
    }
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] grant){
        super.onRequestPermissionsResult(request,names,grant);
        if(request==NOTICE){if(grant.length>0&&grant[0]==0)prepare();else tip("Без уведомления захват отключён");}
    }
    private void settings(Intent i){try{startActivity(i);}catch(Exception unavailable){tip("Настройки недоступны");}}
    private void files(){
        LinearLayout l=card(body);heading(l,"Открыть в анализаторе");
        sub(l,"PCAP или PCAPNG · до 32 МиБ. Поддерживаются RAW IP, Ethernet, VLAN, Linux SLL и SLL2. Читается до 100 000 записей.");
        action(l,"Выбрать файл",true,this::open);
        Trace t=current();if(t==null)return;
        LinearLayout save=card(body);heading(save,"Для Wireshark");
        sub(save,t.label+"\nЭкспортируются оставшиеся в памяти IP-пакеты. Адреса и порты видны. PCAPNG также сохраняет известное направление.");
        sub(save,t.headers?"Только заголовки. Имена из DNS и TLS не записываются в файл.":"Возможны личные данные внутри пакетов. Метаданные исходного файла не копируются.");
        action(save,"Сохранить PCAPNG",true,()->export(t,true));
        action(save,"Сохранить PCAP",false,()->export(t,false));
        LinearLayout privacy=card(body);heading(privacy,"Без адресов и имён");
        sub(privacy,"Только итоговые числа. Без приложения, времени, пакетов, IP-адресов, портов и доменов.");
        action(privacy,"Просмотреть сводку",false,()->{
            String report=t.report();
            confirm("Обезличенная сводка",report,"Поделиться",()->settings(Intent.createChooser(
                    new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report),"Поделиться сводкой")));
        });
        if(fileMode||!MonitorService.running)action(privacy,"Очистить данные в памяти",false,()->confirm(
                "Очистить журнал?","Уже сохранённые файлы останутся на месте.","Очистить",()->{
                    if(fileMode){imported=null;fileMode=false;}else MonitorService.clear();
                    exportTarget=null;go(0);
                }));
    }
    private void open(){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),OPEN);}
        catch(Exception e){tip("Системный выбор файла недоступен");}
    }
    private void export(Trace t,boolean ng){
        if(t.snapshot().isEmpty()){tip("Нет пакетов");return;}
        confirm("Экспорт IP-пакетов","Файл не обезличен. Выберите доверенную папку. Облачный провайдер может синхронизировать данные.","Выбрать папку",()->{
            exportTarget=t;
            try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,ng?"atlas.pcapng":"atlas.pcap"),ng?NG:PCAP);}
            catch(Exception e){exportTarget=null;tip("Сохранение недоступно");}
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        if(request==VPN){if(result==RESULT_OK)begin();else{full=false;tip("Захват отменён");}return;}
        if(request!=OPEN&&request!=PCAP&&request!=NG)return;
        Trace target=exportTarget;exportTarget=null;
        if(result!=RESULT_OK||intent==null)return;
        Uri uri=intent.getData();
        if(uri==null||!"content".equals(uri.getScheme())){tip("Выберите документ через системный проводник");return;}
        io.execute(()->{
            try{
                if(request==OPEN){
                    Trace read;
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        if(in==null)throw new IOException();
                        read=Pcap.read(in);
                    }
                    ui.post(()->{if(isDestroyed())return;imported=read;fileMode=true;query="";filter=0;go(0);});
                }else{
                    if(target==null)throw new IOException();
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException();
                        Pcap.write(out,target.snapshot(),request==NG);
                    }
                    ui.post(()->{if(!isDestroyed())tip("Файл сохранён");});
                }
            }catch(Exception bad){
                ui.post(()->{if(!isDestroyed())tip(request==OPEN?"Не удалось прочитать файл. Проверьте формат, размер и наличие IP-пакетов.":"Ошибка экспорта. Проверьте место и доступ к документу.");});
            }
        });
    }
}
