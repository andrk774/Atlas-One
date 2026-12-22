package ru.atlas.one;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import ru.tools.StudioUI;

public final class WifiActivity extends Activity {
    private static final int BG=0xff0c1019,CARD=0xff192131,INK=0xfff2f6fc,MUTED=0xffaebdd0,
        TEAL=0xff87ead2,BLUE=0xff95c9ff,LILAC=0xffc5afff,AMBER=0xffffcd8b,FILL=-1,AUTO=-2;
    private static final int NAME=130,CAMERA=131,IMAGE=132,ADD=133;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newFixedThreadPool(2);
    private final Runnable refresh=new Runnable(){
        public void run(){if(started){readState();main.postDelayed(this,8000);}}
    };
    private boolean started,reading,importing;
    private WifiSurvey probe;
    private AlertDialog probeWindow;
    private Network observed;
    private long since;
    private long duration(){
        Network n=currentNetwork();
        if(n==null||!n.equals(observed)){observed=n;since=android.os.SystemClock.elapsedRealtime();}
        return (android.os.SystemClock.elapsedRealtime()-since)/1000;
    }
    void testAddress(){
        if(probe!=null){toast("Проверка уже идёт");return;}
        EditText target=new EditText(this);target.setSingleLine();target.setHint("https://example.org/");
        new ru.tools.FieldDialog(this).setTitle("Проверка доступа").setMessage("Только указанный адрес HTTPS, без параметров и переадресаций. Пять запросов HEAD. Возможен расход трафика.")
          .setView(target).setNegativeButton("Отмена",null).setPositiveButton("Проверить",(d,n)->{
             java.net.URL url;
             try{url=WifiSurvey.endpoint(target.getText().toString());}catch(Exception e){toast("Укажите корректный адрес HTTPS");return;}
             WifiSurvey job=new WifiSurvey(this);probe=job;
             Network net=currentNetwork();String status=state.status();
             AlertDialog wait=new ru.tools.FieldDialog(this).setTitle("Проверка соединения").setMessage("Проверяю DNS и HTTPS…")
               .setNegativeButton("Остановить",null).show();
             probeWindow=wait;
             wait.setOnDismissListener(x->{if(probeWindow==wait)probeWindow=null;if(probe==job){probe=null;job.cancel();}});
             worker.execute(()->{
                String report=job.check(net,url,status);
                main.post(()->{if(probe==job){probe=null;wait.dismiss();if(started)message("Проверка связи",Objects.equals(net,currentNetwork())?report:"Сеть изменилась, повторите замер");}});
             });
          }).show();
    }
    private WifiSpeed test;
    private ConnectivityManager.NetworkCallback transferObserver;
    private TextView signalSummary;
    private Network currentNetwork(){
        try{return getSystemService(ConnectivityManager.class).getActiveNetwork();}
        catch(RuntimeException err){return null;}
    }
    private void unwatch(){
        if(transferObserver==null)return;
        try{getSystemService(ConnectivityManager.class).unregisterNetworkCallback(transferObserver);}
        catch(RuntimeException ignored){}
        transferObserver=null;
    }
    static String describeSignal(int[] data,int count){
        int[] valid=java.util.Arrays.stream(data,Math.max(0,data.length-count),data.length).filter(v->v<0&&v>=-126).sorted().toArray();
        int n=valid.length;
        if(n==0)return "Пока нет замеров сигнала";
        return "Мин. "+valid[0]+" · медиана "+((valid[(n-1)/2]+valid[n/2])/2.0)+" · макс. "+valid[n-1]+" дБм\nЗамеров "+n+" · пропусков "+(count-n);
    }
    private WifiScanner scanner;
    private AlertDialog sensitive;
    private WifiJournal journal;
    private SignalGraph signalGraph;
    private final class SignalGraph extends View {
        private final int[] history=new int[45];
        private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int count;
        private long last=-8000;
        SignalGraph(){
            super(WifiActivity.this);ink.setStrokeCap(Paint.Cap.ROUND);
            setContentDescription("Уровень сигнала Wi-Fi за текущий сеанс");
        }
        void append(WifiState s){
            long now=SystemClock.elapsedRealtime();
            if(now-last<7500)return;
            if(now-last>16000)count=0;
            last=now;count=Math.min(history.length,count+1);
            System.arraycopy(history,1,history,0,history.length-1);
            history[history.length-1]=s.wifi?s.rssi:0;
            signalSummary.setText(describeSignal(history,count));
            setContentDescription("Уровень Wi-Fi • "+(s.rssi==0?"нет данных":s.rssi+" дБм"));
            invalidate();
        }
        @Override protected void onDraw(Canvas c){
            float dx=getWidth()/(float)history.length,base=getHeight()-dp(6);
            ink.setStrokeWidth(Math.max(1,dx*.55f));
            for(int i=0;i<history.length;i++){
                int rssi=history[i];
                float x=dx*(i+.5f);
                boolean valid=i>=history.length-count && rssi<0;
                ink.setColor(!valid?0xff636f88:rssi<-75?0xffffaa78:0xff73e0c5);
                float ratio=valid?Math.max(.1f,Math.min(1f,(100+rssi)/65f)):0;
                c.drawLine(x,base,x,base-(base-dp(4))*ratio,ink);
            }
        }
    }
    private WifiState state=new WifiState();
    private TextView title,subtitle,signal,frequency,rate,detailsTitle,ipValue,frequencyValue,gatewayValue,dnsValue,showName,
        diagnosticSub,speedSub,historySub,route;
    private LinearLayout column;
    
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private LinearLayout line(boolean horizontal){
        LinearLayout v=new LinearLayout(this);v.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        v.setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.START);return v;
    }
    private TextView label(String text,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return v;
    }
    private void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    private void gap(LinearLayout parent,int n){parent.addView(new Space(this),dp(n),dp(n));}
    private void grow(LinearLayout parent,View child){parent.addView(child,new LinearLayout.LayoutParams(0,AUTO,1));}
    private ImageView icon(int res,int color,int padding){
        ImageView v=new ImageView(this);v.setImageResource(res);v.setColorFilter(color);pad(v,padding,padding);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;
    }
    private void press(View v,String tag,int bg,Runnable callback){
        v.setTag(tag);v.setFocusable(true);v.setMinimumHeight(dp(48));v.setBackground(StudioUI.action(v,bg,TEAL,17));
        v.setOnClickListener(x->callback.run());
    }
    private ImageView nav(int image,String text,String tag,Runnable task){
        ImageView v=icon(image,INK,12);v.setContentDescription(text);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);press(v,tag,0,task);return v;
    }
    private TextView metric(LinearLayout row,String label){
        LinearLayout v=line(false);v.setGravity(Gravity.CENTER);
        TextView value=label("—",15,INK,true);value.setGravity(Gravity.CENTER);
        TextView name=label(label,12,MUTED,false);name.setGravity(Gravity.CENTER);
        v.addView(value);v.addView(name);grow(row,v);return value;
    }
    private void section(String text){
        gap(column,22);TextView v=label(text,18,INK,true);column.addView(v);gap(column,10);
        if(Build.VERSION.SDK_INT>=28)v.setAccessibilityHeading(true);
    }
    private TextView action(int res,int tint,String name,String note,String tag,Runnable callback){
        LinearLayout row=line(true);press(row,tag,CARD,callback);pad(row,14,13);
        ImageView icon=icon(res,tint,9);icon.setBackground(shape((tint&0xffffff)|0x19000000,13));
        row.addView(icon,dp(40),dp(40));gap(row,12);
        LinearLayout labels=line(false);labels.addView(label(name,16,INK,true));
        TextView sub=label(note,13,MUTED,false);labels.addView(sub);grow(row,labels);
        gap(row,4);row.addView(icon(R.drawable.bt_next,MUTED,0),dp(17),dp(17));
        column.addView(row,FILL,AUTO);return sub;
    }
    private void shortcut(LinearLayout row,int res,String name,String tag,Runnable task){
        LinearLayout item=line(false);item.setGravity(Gravity.CENTER);pad(item,4,13);
        press(item,tag,CARD,task);
        item.addView(icon(res,TEAL,0),dp(25),dp(25));gap(item,6);
        TextView text=label(name,14,INK,true);text.setGravity(Gravity.CENTER);
        item.addView(text,FILL,AUTO);grow(row,item);
    }
    private void hero(){
        LinearLayout card=line(false);pad(card,14,15);
        OnePalette palette=new OnePalette(this);
        card.setBackground(Design.banner(this,palette,palette.accent));
        LinearLayout top=line(true);
        ImageView wifi=icon(R.drawable.one_wifi,TEAL,10);wifi.setBackground(shape(0xff22504e,16));
        top.addView(wifi,dp(48),dp(48));gap(top,12);
        LinearLayout names=line(false);title=label("Wi-Fi",21,INK,true);title.setTag("ssid");
        title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(title,FILL,AUTO);subtitle=label("Получаем данные…",13,TEAL,false);names.addView(subtitle,FILL,AUTO);
        grow(top,names);card.addView(top,FILL,AUTO);gap(card,16);
        LinearLayout metrics=line(true);
        signal=metric(metrics,"Сигнал");frequency=metric(metrics,"Диапазон");rate=metric(metrics,"Канал, Мбит/с");
        card.addView(metrics,FILL,AUTO);gap(card,13);
        TextView share=label("Пароль и QR-код сети",15,0xff082522,true);
        share.setGravity(Gravity.CENTER);pad(share,8,8);press(share,"system",TEAL,this::systemHelp);
        card.addView(share,FILL,AUTO);column.addView(card,FILL,AUTO);
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);if(saved!=null)exportSurvey=saved.getString("signalReport");journal=WifiJournal.get(getApplication());
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Rect bounds=ru.tools.SystemBars.edges(i);v.setPadding(bounds.left,bounds.top,bounds.right,bounds.bottom);return i;
        });
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(true);
        root.addView(scroll,new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels,dp(680)),FILL,Gravity.CENTER_HORIZONTAL));
        column=line(false);column.setPadding(dp(16),dp(9),dp(16),dp(32));scroll.addView(column,FILL,AUTO);
        LinearLayout bar=line(true);bar.addView(nav(R.drawable.bt_back,"Назад","back",this::finish),dp(48),dp(48));
        grow(bar,label("Wi-Fi и сети",23,INK,true));
        bar.addView(nav(R.drawable.wifi_refresh,"Обновить данные","refresh",this::readState),dp(48),dp(48));
        column.addView(bar,FILL,AUTO);gap(column,11);hero();gap(column,10);
        LinearLayout qr=line(true);
        shortcut(qr,R.drawable.one_scan,"Сканировать","scan",this::scanOptions);gap(qr,10);
        shortcut(qr,R.drawable.wifi_qr,"Создать QR","create",this::create);
        column.addView(qr,FILL,AUTO);
        section("Проверка связи");
        speedSub=action(R.drawable.wifi_speed,BLUE,"Скорость интернета","Загрузка и время ответа","speed",this::speedPrompt);
        gap(column,8);
        diagnosticSub=action(R.drawable.wifi_health,TEAL,"Диагностика","Статус подключения","diagnostic",()->message("Диагностика",state.diagnostic()));
        gap(column,8);action(R.drawable.wifi_health,TEAL,"Доступ и задержка","Android, DNS и HTTPS","steps",this::testAddress);
        gap(column,8);action(R.drawable.wifi_history,LILAC,"Карта сигнала","Сравнение мест и экспорт CSV","points",()->new WifiSurvey(this).open(this::duration));
        gap(column,8);action(R.drawable.wifi_qr,BLUE,"Без интернета","Локальные устройства","offline",()->message("Локальная сеть","Если Android не подтвердил доступ в интернет, локальная сеть всё ещё может работать. Оставьте Wi-Fi включённым и откройте сохранённый адрес контроллера вручную в разделе «Свет». Автоматический поиск не нужен."));
        section("Подключение");
        LinearLayout details=ru.tools.Fields.section(this);
        detailsTitle=label("",16,ru.tools.Fields.INK,true);details.addView(detailsTitle);gap(details,6);
        route=ru.tools.Fields.detail(details,"Сеть","");
        frequencyValue=ru.tools.Fields.detail(details,"Частота","");
        ipValue=ru.tools.Fields.detail(details,"IP-адрес","");
        gatewayValue=ru.tools.Fields.detail(details,"Шлюз","");
        dnsValue=ru.tools.Fields.detail(details,"DNS","");
        showName=label("Показать имя сети",15,ru.tools.Fields.BLUE,true);
        press(showName,"permission",0,this::namePrompt);details.addView(showName,FILL,AUTO);column.addView(details,FILL,AUTO);
        gap(column,10);
        column.addView(label("Сигнал • последние 6 минут",15,INK,true));
        signalGraph=new SignalGraph();column.addView(signalGraph,FILL,dp(58));
        signalSummary=label("Ожидание сигнала",14,INK,false);column.addView(signalSummary,FILL,AUTO);
        column.addView(label("Каждые 8 секунд • серый цвет означает отсутствие замера",13,MUTED,false));
        gap(column,10);historySub=action(R.drawable.wifi_history,LILAC,"История подключений","Выключена","history",this::historyDialog);
        gap(column,15);
        column.addView(label("Скорость канала Wi-Fi показывает связь с точкой доступа. Для оценки интернета запустите отдельный замер.",13,MUTED,false));
        setContentView(root);StudioUI.reveal(column);
    }
    private void readState(){
        if(!started||reading)return;
        reading=true;
        worker.execute(()->{
            WifiState s=WifiState.read(getApplicationContext());
            main.post(()->{reading=false;if(started)render(s);});
        });
    }
    private String val(String s){return s.isEmpty()?"Нет данных":s;}
    void render(WifiState s){
        duration();
        state=s;
        if(signalGraph!=null)signalGraph.append(s);
        title.setText(s.wifi?(s.ssid.isEmpty()?"Wi-Fi подключён":s.ssid):!s.known?"Wi-Fi":s.on?"Нет подключения Wi-Fi":"Wi-Fi выключен");
        subtitle.setText((s.wifi&&!s.mobile&&!s.vpn?"":s.route()+"  ·  ")+s.status());
        subtitle.setTextColor(SectionAppearance.mode(this)==1?(s.online?0xff00695d:0xff8b4a05):(s.online?TEAL:AMBER));
        signal.setText(s.rssi!=0?s.rssi+" дБм":"—");frequency.setText(s.band());rate.setText(s.speed>0?String.valueOf(s.speed):"—");
        diagnosticSub.setText(s.wifi&&s.rssi!=0?"Сигнал · "+s.signal().toLowerCase(Locale.ROOT):s.status());
        detailsTitle.setText(s.wifi?"Параметры Wi-Fi":"Параметры основной сети");
        route.setText(s.route()+(s.transport.isEmpty()?"":" · "+s.transport)+(s.metered?"\nТарифицируемое подключение":""));
        frequencyValue.setVisibility(s.mhz>0?View.VISIBLE:View.GONE);
        frequencyValue.setText(s.mhz+" МГц");
        ipValue.setText(val(s.ip));gatewayValue.setText(val(s.gateway));dnsValue.setText(val(s.dns));
        showName.setText(WifiState.canName(this)?"Имя сети скрыто Android · Подробнее":"Имя сети скрыто · Нужен доступ к геопозиции");
        showName.setVisibility(s.wifi&&s.ssid.isEmpty()?View.VISIBLE:View.GONE);
        historyLabel();
    }
    private void historyLabel(){historySub.setText(journal.enabled()?"Записей · "+journal.entries().length():"Выключена");}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void message(String title,String text){
        new ru.tools.FieldDialog(this).setTitle(title).setMessage(text).setPositiveButton("Закрыть",null).show();
    }
    private void settings(){
        try{startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));}
        catch(RuntimeException noWifi){
            try{startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));}
            catch(RuntimeException unavailable){toast("Откройте параметры сети в настройках устройства.");}
        }
    }
    private void systemHelp(){
        new ru.tools.FieldDialog(this).setTitle("Пароль и QR-код сети")
            .setMessage("В настройках Android выберите свою сеть и нажмите «Поделиться» или значок QR. Если телефон попросит, подтвердите личность.\n\nAndroid решает, показывать ли пароль рядом с кодом. На Android 8–9 и некоторых устройствах эта функция может отсутствовать. «Атлас» не читает сохранённые пароли.")
            .setPositiveButton("Открыть Wi-Fi",(d,n)->settings()).setNegativeButton("Отмена",null).show();
    }
    private void namePrompt(){
        if(WifiState.canName(this)){
            new ru.tools.FieldDialog(this).setTitle("Имя сети скрыто")
                .setMessage("Проверьте, включена ли геолокация. Производитель устройства может ограничить показ имени сети.")
                .setPositiveButton("Геолокация",(d,n)->{
                    try{startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));}catch(RuntimeException e){settings();}
                }).setNegativeButton("Закрыть",null).show();
            return;
        }
        new ru.tools.FieldDialog(this).setTitle("Название сети Wi-Fi")
            .setMessage("Для чтения имени подключённой сети Android может требовать точную геопозицию и включённую геолокацию. Раздел не запрашивает координаты. Остальные функции доступны без разрешения. Разрешение действует для всего приложения.")
            .setNegativeButton("Отмена",null).setPositiveButton("Продолжить",(d,n)->requestPermissions(
                new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},NAME)).show();
    }
    private void historyDialog(){
        new ru.tools.FieldDialog(this).setTitle("История Wi-Fi").setItems(
            new String[]{"За час","За сутки","За 7 дней","Все записи и настройки","Срок хранения"},(d,k)->{
                if(k==4){
                    new ru.tools.FieldDialog(this).setTitle("Хранение истории").setItems(
                        new String[]{"1 день","7 дней","30 дней","Без ограничения по времени · до 30 записей","Отключить сбор"},
                        (dialog,index)->{
                            if(index==4)journal.enable(false);
                            else journal.retention(new int[]{1,7,30,0}[index]);
                            historyLabel();
                        }).show();return;
                }
                if(k==3){historyDetails();return;}
                long start=System.currentTimeMillis()-new long[]{1,24,168}[k]*3600000L;
                new ru.tools.FieldDialog(this).setTitle("Статистика Wi-Fi")
                    .setMessage(WifiJournal.summary(journal.entries(),start)+"\n\nТолько видимые приложению сеансы, до 30 записей.")
                    .setPositiveButton("Настройки",(dlg,i)->historyDetails()).setNegativeButton("Закрыть",null).show();
            }).show();
    }
    private void historyDetails(){
        JSONArray items=journal.entries();
        StringBuilder text=new StringBuilder("Только основные Wi-Fi подключения, замеченные при открытом «Атласе». До 30 записей на устройстве. Сохраняются время, доступное имя сети и диапазон. Пароли и адреса не записываются.\n");
        DateFormat time=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT);
        for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);if(row==null)continue;
            if(row.optBoolean("lost")){
                text.append("\nWi-Fi перестал быть основной сетью\n").append(time.format(new Date(row.optLong("at")))).append("\n");
                continue;
            }
            String name=row.optString("name","");
            text.append("\n").append(name.isEmpty()?"Wi-Fi":name).append("   ·   ").append(row.optString("band","—"))
                .append("\n").append(time.format(new Date(row.optLong("at")))).append("\n");
        }
        if(items.length()==0)text.append("\nПока нет записей.");
        AlertDialog.Builder b=new ru.tools.FieldDialog(this).setTitle("История подключений").setMessage(text)
            .setPositiveButton(journal.enabled()?"Выключить":"Включить",(d,i)->{
                boolean enable=!journal.enabled();
                if(journal.enable(enable)!=enable)toast("Android не разрешил отслеживать подключение.");
                historyLabel();
            }).setNegativeButton("Закрыть",null);
        if(items.length()>0)b.setNeutralButton("Очистить",(d,i)->new ru.tools.FieldDialog(this).setTitle("Удалить записи?")
            .setMessage("Будет очищена только история сетей в «Атласе».")
            .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(x,n)->{journal.clear();historyLabel();}).show());
        b.show();
    }
    private void speedPrompt(){
        if(test!=null){stopSpeed();return;}
        if(!state.active){message("Скорость интернета","Подключитесь к интернету и обновите данные.");return;}
        new ru.tools.FieldDialog(this).setTitle("Замер скорости")
            .setMessage("Через основное подключение ("+state.route()+") будет загружено 4 МиБ с speed.cloudflare.com. Возможны расходы на трафик. Сервер увидит ваш внешний IP-адрес.\n\nРезультат — приблизительная скорость загрузки одного файла и время до первого блока данных. При смене сети замер прервётся."+(state.metered?"\n\nAndroid пометил эту сеть как тарифицируемую. Учитывайте также служебный трафик.":""))
            .setPositiveButton("Начать",(d,i)->startSpeed()).setNegativeButton("Отмена",null).show();
    }
    private void startSpeed(){
        if(test!=null||!started)return;
        final Network start=currentNetwork();
        if(start==null){speedSub.setText("Нет активного подключения");return;}
        final WifiSpeed job=new WifiSpeed();test=job;
        transferObserver=new ConnectivityManager.NetworkCallback(){
            void changed(){if(test==job){stopSpeed();speedSub.setText("Сеть изменилась · повторите замер");}}
            @Override public void onAvailable(Network n){if(!n.equals(start))changed();}
            @Override public void onLost(Network n){if(n.equals(start))changed();}
        };
        try{getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(transferObserver,main);}
        catch(RuntimeException e){stopSpeed();speedSub.setText("Недоступна проверка сети");return;}
        speedSub.setText("Загрузка 4 МиБ · нажмите для отмены");
        worker.execute(()->{
            String value;
            try{
                WifiSpeed.Result result=job.measure();
                value=String.format(Locale.getDefault(),"%.1f Мбит/с · ответ %d мс",result.mbps,result.firstMillis);
            }catch(Exception err){value="Замер не удался · повторить";}
            final String report=value;
            main.post(()->{if(started&&test==job){unwatch();test=null;speedSub.setText(start.equals(currentNetwork())?report:"Сеть изменилась · повторите замер");}});
        });
    }
    private void stopSpeed(){
        unwatch();if(test!=null){test.cancel();test=null;speedSub.setText("Замер остановлен · повторить");}
    }
    private void scanOptions(){
        if(importing){toast("Идёт чтение изображения");return;}
        new ru.tools.FieldDialog(this).setTitle("Прочитать QR-код Wi-Fi").setItems(
            new String[]{"Камера","Изображение на устройстве"},(d,which)->{
                if(which==0){
                    if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)camera();
                    else requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA);
                }else try{
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                        .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY,true),IMAGE);
                }catch(RuntimeException unavailable){toast("Нет средства выбора изображений");}
            }).setNegativeButton("Отмена",null).show();
    }
    private void camera(){
        if(isFinishing()||isDestroyed())return;
        if(scanner!=null)scanner.close();
        scanner=new WifiScanner(this,this::offer);scanner.show();
    }
    private void offer(WifiCode code){
        boolean modern=Build.VERSION.SDK_INT>=30;
        new ru.tools.FieldDialog(this).setTitle("Сеть из QR-кода")
            .setMessage(WifiState.safeName(code.ssid)+"\n"+code.description()+(code.hidden?" · скрытая":"")+
                "\n\nПодключайтесь только к знакомой сети. "+(modern?
                "Android запросит подтверждение добавления сети.":"На этом устройстве подключение выполняется вручную через настройки Wi-Fi."))
            .setNegativeButton("Отмена",null).setPositiveButton(modern?"Добавить в Android":"Открыть Wi-Fi",(d,i)->{
                if(!modern){settings();return;}
                try{startActivityForResult(WifiCode.Android11.add(this,code),ADD);}
                catch(RuntimeException unavailable){
                    toast("Система не принимает этот тип подключения. Выберите сеть вручную.");settings();
                }
            }).show();
    }
    private void importImage(Uri uri){
        if(importing)return;importing=true;
        worker.execute(()->{
            WifiCode found=null;
            try{found=WifiCode.read(getContentResolver(),uri);}
            catch(Exception|OutOfMemoryError invalid){/* Never log the scanned data. */}
            final WifiCode code=found;
            main.post(()->{
                importing=false;
                if(!started||isFinishing())return;
                if(code==null)toast("QR-код Wi-Fi не распознан. Выберите чёткое изображение кода целиком.");
                else offer(code);
            });
        });
    }
    private EditText input(String hint,String tag,int type){
        EditText field=new EditText(this);field.setHint(hint);field.setTag(tag);field.setSingleLine();
        field.setInputType(type|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);field.setSaveEnabled(false);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setMinHeight(dp(52));return field;
    }
    private void create(){
        ScrollView scroll=new ScrollView(this);
        LinearLayout form=line(false);pad(form,20,4);scroll.addView(form);
        EditText name=input("Имя сети (SSID)","name",InputType.TYPE_CLASS_TEXT);
        if(!state.ssid.isEmpty())name.setText(state.ssid);
        EditText pass=input("Пароль сети","secret",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        String[] types={"WPA","SAE","nopass"};
        Spinner security=ru.tools.Fields.spinner(this);security.setTag("protection");security.setContentDescription("Тип защиты");
        ArrayAdapter<String> choices=new ArrayAdapter<>(security.getContext(),ru.atlas.one.R.layout.field_choice,
            new String[]{"WPA / WPA2 Personal","WPA3 Personal","Открытая сеть"});
        choices.setDropDownViewResource(ru.atlas.one.R.layout.field_choice);
        security.setAdapter(choices);
        security.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> parent){}
            public void onItemSelected(AdapterView<?> parent,View v,int i,long id){
                if(i==2)pass.setText("");pass.setVisibility(i==2?View.GONE:View.VISIBLE);
            }
        });
        CheckBox hidden=new CheckBox(this);hidden.setText("Скрытая сеть");hidden.setMinHeight(dp(48));
        form.addView(name,FILL,AUTO);ru.tools.Fields.label(security,"Защита");
        form.addView(security,FILL,AUTO);form.addView(pass,FILL,AUTO);form.addView(hidden);
        TextView note=label("Пароль вводится вручную. Показывайте код только тем, кому доверяете.",14,MUTED,false);
        form.addView(note);
        AlertDialog edit=new ru.tools.FieldDialog(this).setTitle("Создать QR-код Wi-Fi").setView(scroll)
            .setNegativeButton("Отмена",null).setPositiveButton("Создать",null).create();
        secure(edit);edit.setOnDismissListener(d->{pass.setText("");if(sensitive==edit)sensitive=null;});
        edit.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                WifiCode config=new WifiCode(name.getText().toString(),types[security.getSelectedItemPosition()],
                    pass.getText().toString(),hidden.isChecked());
                Bitmap image=config.bitmap();edit.dismiss();
                present(config.ssid,image);
            }catch(IllegalArgumentException bad){note.setTextColor(0xffb22928);note.setText(bad.getMessage());}
            catch(Exception|OutOfMemoryError err){toast("Не удалось создать QR-код");}
        });
    }
    private void secure(AlertDialog d){
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        sensitive=d;d.show();
    }
    private void present(String name,Bitmap bitmap){
        ImageView qr=new ImageView(this);qr.setTag("personalQR");
        qr.setContentDescription("QR-код подключения к сети");qr.setImageBitmap(bitmap);qr.setAdjustViewBounds(true);
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qr.setMaxHeight((int)(getResources().getDisplayMetrics().heightPixels*.59f));
        AlertDialog view=new ru.tools.FieldDialog(this).setTitle(name).setView(qr)
            .setPositiveButton("Закрыть",null).create();
        secure(view);view.setOnDismissListener(d->{qr.setImageDrawable(null);if(sensitive==view)sensitive=null;});
    }
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] grants){
        super.onRequestPermissionsResult(request,names,grants);
        if(request==NAME){
            if(!WifiState.canName(this))toast("Имя сети останется скрытым.");
            readState();
        }else if(request==CAMERA){
            if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)camera();
            else toast("Без камеры можно выбрать изображение.");
        }
    }
    private static final int STORE_SURVEY=4381;
    private String exportSurvey;
    void saveSurvey(String csv){
        exportSurvey=csv;
        try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/csv")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Atlas-signal.csv"),STORE_SURVEY);}
        catch(ActivityNotFoundException e){exportSurvey=null;toast("Нет приложения для записи CSV");}
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);if(exportSurvey!=null)out.putString("signalReport",exportSurvey);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==STORE_SURVEY){
            String csv=exportSurvey;exportSurvey=null;
            if(result!=RESULT_OK||data==null||data.getData()==null||csv==null)return;
            Uri uri=data.getData();if(!"content".equals(uri.getScheme()))return;
            worker.execute(()->{
                try{
                    RestoreTrial.requireEmpty(getContentResolver(),uri);
                    try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new java.io.IOException();out.write(csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    }
                    main.post(()->{if(started)toast("Сводка сохранена");});
                }catch(Exception e){main.post(()->{if(started)toast("Не удалось записать CSV. Выберите новый файл.");});}
            });return;
        }
        if(request==IMAGE&&result==RESULT_OK&&data!=null&&data.getData()!=null)importImage(data.getData());
        if(request==ADD){
            if(result!=RESULT_OK||data==null){toast("Добавление сети не подтверждено");return;}
            ArrayList<Integer> status=data.getIntegerArrayListExtra(Settings.EXTRA_WIFI_NETWORK_RESULT_LIST);
            if(status==null||status.isEmpty()){toast("Проверьте сеть в настройках Android");return;}
            int n=status.get(0);
            toast(n==Settings.ADD_WIFI_RESULT_SUCCESS?"Сеть сохранена в Android":
                n==Settings.ADD_WIFI_RESULT_ALREADY_EXISTS?"Сеть уже сохранена":"Android не добавил сеть");
        }
    }
    @Override protected void onStart(){super.onStart();started=true;refresh.run();}
    @Override protected void onPause(){
        if(scanner!=null){scanner.close();scanner=null;}
        if(sensitive!=null){sensitive.dismiss();sensitive=null;}
        super.onPause();
    }
    @Override protected void onStop(){
        if(probeWindow!=null)probeWindow.dismiss();
        observed=null;if(probe!=null){probe.cancel();probe=null;}
        started=false;main.removeCallbacks(refresh);stopSpeed();
        if(sensitive!=null){sensitive.dismiss();sensitive=null;}
        super.onStop();
    }
    @Override protected void onDestroy(){
        worker.shutdownNow();main.removeCallbacksAndMessages(null);super.onDestroy();
    }
}
