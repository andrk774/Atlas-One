package ru.atlas.one;

import android.app.*;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.hardware.usb.*;
import android.net.*;
import android.net.wifi.*;
import android.os.*;
import android.provider.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import ru.tools.FieldDialog;
import ru.tools.Fields;

public final class Hub extends Activity {
    private LinearLayout list;
    final ExecutorService pool=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private int fg,mid,bg,card,accent;
    private TextView note;
    private HomeLink home;
    private String selected;
    private UsbConsole console;
    private final Vault vault=new Vault(this);
    private Workbench workbench;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        OnePalette colors=new OnePalette(this);
        colors.apply(this);
        fg=colors.ink;mid=colors.muted;bg=colors.window;card=colors.card;accent=colors.accent;
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(bg);
        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new FrameLayout.LayoutParams(Math.min(dp(760),getResources().getDisplayMetrics().widthPixels),-1,Gravity.CENTER_HORIZONTAL));
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Rect bounds=ru.tools.SystemBars.edges(i);v.setPadding(bounds.left,bounds.top,bounds.right,bounds.bottom);return i;});
        list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);list.setPadding(dp(16),dp(10),dp(16),dp(38));scroll.addView(list);
        setContentView(root);
        home=new HomeLink(this);workbench=new Workbench(this);
        TextView top=text("‹    Назад",16,accent,true);top.setMinHeight(dp(48));top.setGravity(Gravity.CENTER_VERTICAL);
        top.setFocusable(true);top.setOnClickListener(v->finish());list.addView(top);
        list.addView(text("Инструменты",28,fg,true));
        note=text("Выберите действие",14,mid,false);note.setPadding(0,dp(4),0,dp(4));list.addView(note);
        title("Устройства и дом");
        console=new UsbConsole(this);
        row(R.drawable.bt_server,"USB-терминал","Arduino и ESP • CDC ACM, 8N1",console::open);
        row(R.drawable.bt_clock,"Сценарии","Если → Тогда → Иначе",()->open(RulesPage.class));
        row(R.drawable.drop_layers,"Фоновая работа","Управление заданиями модулей",()->open(BackgroundPage.class));
        row(R.drawable.atlas_transfer,"Перенос настроек","Копия с паролем · оформление и сценарии",()->open(SettingsTransfer.class));
        row(R.drawable.atlas_devices,"Управление без ПК","Два телефона в одной сети Wi-Fi",()->open(Peer.class));
        row(R.drawable.bt_server,"Умный дом","Home Assistant, Matter, Aqara и MQTT",home::connect);
        row(R.drawable.atlas_light,"Освещение","WLED, комнаты, музыка и эффекты",()->open(ru.volna.LightActivity.class));
        title("Локальные инструменты");
        row(R.drawable.math_symbol,"Математика","Задача по фото, решение по шагам и графики",()->open(MathActivity.class));
        row(R.drawable.drop_code,"Java-центр","Игры J2ME, JAR, CLASS и редактор Java",()->open(JavaCenter.class));
        row(R.drawable.drop_download,"Все загрузки","Релизы, серверы и торренты",()->open(ru.torrent.DownloadPage.class));
        row(R.drawable.atlas_scan,"Объекты на фото","Камера или файл • распознавание без сети",this::vision);
        row(R.drawable.atlas_map,"Карта OpenStreetMap","Открыть растровую карту MBTiles",workbench::map);
        row(R.drawable.atlas_disk,"Редактор SQLite","Изменить копию базы и сохранить отдельно",workbench::edit);
        row(R.drawable.wifi_key,"Мои пароли","Шифрование на устройстве • Android Keystore",vault::unlock);
        row(R.drawable.atlas_files,"Файлы и SSH","Вкладки, зашифрованные копии, дубликаты и журнал",()->open(ru.atlas.FilesActivity.class));
        title("Сеть и диагностика");
        row(R.drawable.wifi_history,"Сетевой анализатор","Трафик, правила и файлы PCAP",()->open(ru.atlas.one.net.Analyzer.class));
        row(R.drawable.wifi_health,"Отчёт диагностики","Сначала показать данные",()->PrivateReport.preview(this));
        row(R.drawable.wifi_history,"Расход трафика","Приложения за последние 24 часа",this::traffic);
        row(R.drawable.atlas_wifi,"Wi-Fi и DNS","Сигнал, диапазон и системный DNS",this::network);
        row(R.drawable.drop_shield,"Профили VPN","Добавить или изменить в Android",()->settings(Settings.ACTION_VPN_SETTINGS));
        row(R.drawable.atlas_devices,"Bluetooth и USB","Сопряжённые и подключённые устройства",this::ports);
        row(R.drawable.drop_user,"Разрешения","Проверить разрешения приложения",this::packages);
        title("Рабочее пространство");
        row(R.drawable.one_controls,"Настроить главный экран","Темы, плитки, папки, цвета и виджеты",()->{
            startActivity(new Intent(this,Dashboard.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("customize",true));finish();
        });
        if(state==null&&getIntent().hasExtra("action")){
            String name=getIntent().getStringExtra("action");
            for(QuickAction a:QuickAction.values())if(a.name().equals(name)){
                switch(a){
                    case PAIR:startActivity(new Intent(this,ru.paket.Main.class).putExtra("pair",true));finish();break;
                    case RECORD:open(ru.kadr.Main.class);finish();break;
                    case ROOMS:new RoomPanel(home).show();break;
                    case MATH:open(MathActivity.class);finish();break;
                    case JAVA:open(JavaCenter.class);finish();break;
                    case RULES:open(RulesPage.class);finish();break;
                    case VERSIONS:case HASH:case SYNC:
                        startActivity(new Intent(this,DocumentsPage.class).putExtra("task",a.name().toLowerCase(Locale.ROOT)));finish();break;
                    case NAV:open(ru.marshrut.Navigator.class);finish();break;
                    case MAP:workbench.map();break;
                    case HOME:home.connect();break;
                    case WIFI:network();break;
                    case TRAFFIC:traffic();break;
                    case CAMERA:vision();break;
                    case USB:ports();break;
                    case RIGHTS:packages();break;
                    case PEER:open(Peer.class);finish();break;
                    case LIMITS:open(LimitsActivity.class);finish();break;
                }
            }
        }
        if(state==null&&getIntent().getBooleanExtra("home",false))home.connect();
        if(state==null&&getIntent().getBooleanExtra("map",false))workbench.map();
    }
    TextView text(String t,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(t);v.setTextColor(color);v.setTextSize(size);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);return v;
    }
    private void title(String t){
        TextView v=text(t,15,accent,true);v.setPadding(dp(2),dp(22),0,dp(5));
        if(Build.VERSION.SDK_INT>=28)v.setAccessibilityHeading(true);
        list.addView(v);
    }
    private void row(int icon,String n,String desc,Runnable r){
        LinearLayout block=new LinearLayout(this);block.setGravity(Gravity.CENTER_VERTICAL);
        block.setPadding(dp(18),dp(14),dp(14),dp(14));
        block.setBackground(Design.action(this,card,new OnePalette(this).edge,accent,18));
        ImageView mark=new ImageView(this);
        mark.setImageDrawable(Design.glyph(this,icon,accent,22));
        mark.setBackground(Design.panel(this,Design.mix(card,accent,.10f),0,14));
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconLayout=new LinearLayout.LayoutParams(dp(40),dp(40));
        iconLayout.setMarginEnd(dp(12));
        if(getResources().getConfiguration().screenWidthDp/getResources().getConfiguration().fontScale>=300)block.addView(mark,iconLayout);
        LinearLayout labels=new LinearLayout(this);labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(n,17,fg,true));
        TextView summary=text(desc,14,mid,false);summary.setPadding(0,dp(3),0,0);labels.addView(summary);
        block.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        ImageView next=new ImageView(this);next.setImageDrawable(ru.tools.StudioUI.arrow(mid,false));
        next.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        block.addView(next,dp(21),dp(21));
        block.setOnClickListener(v->r.run());block.setFocusable(true);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);list.addView(block,lp);
    }
    void message(String t){if(!isDestroyed()){note.setText(t);Toast.makeText(this,t,Toast.LENGTH_LONG).show();}}
    void report(String title,String body){new FieldDialog(this).setTitle(title).setMessage(body).setPositiveButton("Закрыть",null).show();}
    void open(Class<?> c){startActivity(new Intent(this,c));}
    void settings(String name){
        try{startActivity(new Intent(name));}catch(ActivityNotFoundException e){message("Экран недоступен на этом устройстве");}
    }
    EditText entry(LinearLayout box,String title,String hint,boolean secret){
        EditText e=new EditText(Fields.light(this));e.setSingleLine();e.setHint(hint);Fields.label(e,title);e.setSaveEnabled(false);
        if(secret){e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);}
        box.addView(e);return e;
    }
    <T> void run(Callable<T> work,java.util.function.Consumer<T> ok){
        note.setText("Выполняется…");
        pool.submit(()->{
            try{T value=work.call();main.post(()->{if(!isFinishing()&&!isDestroyed()){note.setText("Готово");ok.accept(value);}});}
            catch(Exception|LinkageError|OutOfMemoryError e){main.post(()->message(e instanceof UserError?e.getMessage():"Не удалось выполнить операцию • "+e.getClass().getSimpleName()));}
        });
    }
    static final class UserError extends IOException {UserError(String t){super(t);}}
    private void network(){
        StringBuilder s=new StringBuilder();
        try{
            WifiState wifi=WifiState.read(this);
            if(wifi.wifi&&wifi.rssi<0){
                int level=Math.max(1,Math.min(5,1+(wifi.rssi+100)*4/45));
                s.append("Wi-Fi  ").append(wifi.rssi).append(" дБм • ").append(wifi.mhz).append(" МГц • уровень ").append(level).append("/5\n");
            }
            ConnectivityManager cm=getSystemService(ConnectivityManager.class);
            LinkProperties p=cm.getLinkProperties(cm.getActiveNetwork());
            if(p!=null){
                for(InetAddress a:p.getDnsServers())s.append("DNS  ").append(a.getHostAddress()).append('\n');
                if(Build.VERSION.SDK_INT>=28)s.append("Частный DNS  ").append(p.isPrivateDnsActive()?"включён":"отключён");
            }
        }catch(RuntimeException ignored){}
        new FieldDialog(this).setTitle("Wi-Fi и DNS").setMessage(s.length()==0?"Нет доступной информации":s.toString())
            .setPositiveButton("Wi-Fi", (d,i)->open(WifiActivity.class)).setNeutralButton("Настройки DNS",(d,i)->{
                Intent a=new Intent("android.settings.PRIVATE_DNS_SETTINGS");
                if(a.resolveActivity(getPackageManager())==null)settings(Settings.ACTION_WIRELESS_SETTINGS);else startActivity(a);
            }).setNegativeButton("Закрыть",null).show();
    }
    private void ports(){
        if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)!=0){requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT},91);return;}
        showPorts();
    }
    private void showPorts(){
        StringBuilder s=new StringBuilder("USB\n");
        UsbManager usb=getSystemService(UsbManager.class);
        if(usb==null||usb.getDeviceList().isEmpty())s.append("Нет подключённых устройств\n");
        else for(UsbDevice d:usb.getDeviceList().values())s.append(d.getProductName()).append(" • VID ").append(d.getVendorId()).append(" • PID ").append(d.getProductId()).append(" • интерфейсов ").append(d.getInterfaceCount()).append('\n');
        s.append("\nBluetooth\n");
        try{BluetoothAdapter a=getSystemService(BluetoothManager.class).getAdapter();
            if(a==null||!a.isEnabled())s.append("Недоступен");
            else if(a.getBondedDevices().isEmpty())s.append("Нет сопряжённых устройств");
            else for(BluetoothDevice d:a.getBondedDevices())s.append(d.getName()).append('\n');
        }catch(RuntimeException ex){s.append("Нет доступа");}
        new FieldDialog(this).setTitle("Подключения").setMessage(s.toString()).setPositiveButton("Настроить Bluetooth",(d,i)->settings(Settings.ACTION_BLUETOOTH_SETTINGS)).setNegativeButton("Закрыть",null).show();
    }
    private void packages(){
        PackageManager pm=getPackageManager();
        run(()->{List<PackageInfo> a=pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
            a.sort(Comparator.comparing(v->v.packageName));return a;},a->{
            String[] names=new String[a.size()];for(int i=0;i<names.length;i++)names[i]=a.get(i).packageName;
            new FieldDialog(this).setTitle("Доступные приложения").setItems(names,(d,n)->{
                PackageInfo item=a.get(n);StringBuilder s=new StringBuilder();
                if(item.requestedPermissions!=null)for(int j=0;j<item.requestedPermissions.length;j++)
                    s.append(item.requestedPermissionsFlags!=null&&(item.requestedPermissionsFlags[j]&PackageInfo.REQUESTED_PERMISSION_GRANTED)!=0?"✓  ":"–  ").append(item.requestedPermissions[j].replace("android.permission.","")).append('\n');
                new FieldDialog(this).setTitle(item.packageName).setMessage(s.length()==0?"Разрешений не заявлено":s.toString()).setPositiveButton("В Android",(x,k)->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+item.packageName)))).setNegativeButton("Закрыть",null).show();
            }).show();
        });
    }
    void traffic(){
        if(!ru.tools.Platform.usage(this)){
            new FieldDialog(this).setTitle("Доступ к статистике").setMessage("Для отчёта по приложениям разрешите «Атлас One» доступ к статистике использования, затем снова откройте этот пункт.")
                .setPositiveButton("Настройки",(d,i)->settings(Settings.ACTION_USAGE_ACCESS_SETTINGS)).setNegativeButton("Отмена",null).show();return;
        }
        run(()->{
            long now=System.currentTimeMillis();Map<Integer,Long> usage=new HashMap<>();StringBuilder s=new StringBuilder();
            for(int kind:usageTransports()){
                try(NetworkStats stats=getSystemService(NetworkStatsManager.class).querySummary(kind,null,now-86400000L,now)){
                    NetworkStats.Bucket item=new NetworkStats.Bucket();
                    while(stats.hasNextBucket()&&stats.getNextBucket(item))usage.merge(item.getUid(),item.getRxBytes()+item.getTxBytes(),Long::sum);
                }catch(Exception denied){s.append(kind==1?"Wi-Fi":"Мобильная сеть").append(" • нет данных\n");}
            }
            ArrayList<Integer> uids=new ArrayList<>(usage.keySet());uids.sort((a,b)->Long.compare(usage.get(b),usage.get(a)));
            for(int uid:uids){
                String name=getPackageManager().getNameForUid(uid);
                s.append(name==null?"UID "+uid:name).append("   ").append(android.text.format.Formatter.formatFileSize(this,usage.get(uid))).append('\n');
            }
            return s.length()==0?"Нет данных":s.toString();
        },v->report("Трафик за 24 часа • по UID",v));
    }
    private void vision(){
        new FieldDialog(this).setTitle("Распознать объекты").setItems(new String[]{"Сделать снимок","Открыть фото"},(d,i)->{
            if(i==1)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*"),92);
            else if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0)requestPermissions(new String[]{android.Manifest.permission.CAMERA},93);
            else camera();
        }).show();
    }
    private void camera(){try{startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE),94);}catch(ActivityNotFoundException e){message("Камера недоступна. Выберите файл.");}}
    public void onRequestPermissionsResult(int r,String[] a,int[] b){
        super.onRequestPermissionsResult(r,a,b);if(r==91)showPorts();
        if(r==93&&b.length>0&&b[0]==0)camera();
    }
    protected void onActivityResult(int r,int result,Intent data){
        super.onActivityResult(r,result,data);
        if(r==95){if(result==RESULT_OK)vault.list();return;}
        if(result!=RESULT_OK||data==null)return;
        if(r==92||r==94)run(()->Vision.analyze(this,r==94?androidx.core.content.IntentCompat.getParcelableExtra(data,"data",Bitmap.class):null,data.getData()),v->Vision.show(this,v));
        else if(data.getData()!=null)workbench.result(r,data.getData());
    }
    protected void onStop(){if(console!=null)console.stop();vault.hide();super.onStop();}
    protected void onDestroy(){pool.shutdownNow();main.removeCallbacksAndMessages(null);if(workbench!=null)workbench.close();super.onDestroy();}

    // querySummary(int, ...) still requires these ConnectivityManager identifiers.
    @SuppressWarnings("deprecation")
    private static int[] usageTransports(){
        return new int[]{ConnectivityManager.TYPE_WIFI,ConnectivityManager.TYPE_MOBILE};
    }
}
