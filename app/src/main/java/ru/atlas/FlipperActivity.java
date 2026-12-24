package ru.atlas;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.usb.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import static ru.atlas.FlipperFiles.*;

@SuppressLint("MissingPermission")
public final class FlipperActivity extends CleanViews {
    static final int ORANGE=0xffffaf69,HOME=0,CARD_FILES=1,REMOTE=2,APPS=3,LOG=4;
    private static final String USB_PERMISSION="ru.atlas.action.FLIPPER_USB";
    private static final int PICK_FILE=6301,PICK_BACKUP=6302,PAIR=6303;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LinearLayout frame;
    private TextView progress;
    private File local;
    private String remote="/ext",connection="",notice;
    private volatile int epoch;
    private int screen;
    private boolean busy,installing,registered;
    private Future<?> running;
    private UsbDevice permissionDevice;
    private String permissionTicket;
    static boolean matchesTicket(String current,String received){
        return current!=null&&current.equals(received);
    }
    volatile FlipperRpc rpc;
    Map<String,String> info=new LinkedHashMap<>(),power=new LinkedHashMap<>();
    private long[] capacity;
    private long ping;
    private String protocol;
    private volatile Mirror mirror;
    private final ArrayDeque<String> journal=new ArrayDeque<>();
    private final AtomicReference<String> lastProgress=new AtomicReference<>();
    private final Runnable showProgress=()->{
        String value=lastProgress.getAndSet(null);
        if(value!=null&&busy&&progress!=null)progress.setText(value);
    };
    private final Runnable pollPower=new Runnable(){
        public void run(){
            final FlipperRpc target=rpc;
            if(!connected()||screen!=HOME||busy||isFinishing())return;
            worker.submit(()->{
                try{
                    Map<String,String> data=target.power();
                    runOnUiThread(()->{
                        if(target==rpc&&connected()&&!busy&&screen==HOME&&!isDestroyed()){
                            power=data;updatePower();schedulePower();
                        }
                    });
                }catch(IOException ignored){}
            });
        }
    };
    private TextView powerLabel;
    private boolean visible;
    private void schedulePower(){
        handler.removeCallbacks(pollPower);
        if(visible&&connected()&&screen==HOME&&!busy)handler.postDelayed(pollPower,60000);
    }
    private boolean connected(){return rpc!=null&&!rpc.closed;}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        ru.tools.SystemBars.colors(getWindow(),BG,BG);
        String folder=getIntent().getStringExtra("folder");
        local=folder==null?new File(getFilesDir(),"local"):new File(folder);
        frame=box(false);frame.setBackgroundColor(BG);padding();setContentView(frame);
        if(saved!=null)notice="Соединение сброшено. Проверьте результат предыдущей операции на карте.";
        home();
    }
    private void padding(){
        int side=dp(Math.max(16,(getResources().getConfiguration().screenWidthDp-640)/2));
        frame.setPadding(side,dp(5),side,dp(10));
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);padding();}
    @Override protected void onResume(){super.onResume();visible=true;schedulePower();}
    @Override protected void onPause(){visible=false;handler.removeCallbacks(pollPower);super.onPause();}
    @Override protected void onStop(){
        if(screen==REMOTE&&!busy&&!isFinishing())stopScreen();
        super.onStop();
    }
    @Override protected void onDestroy(){
        epoch++;handler.removeCallbacksAndMessages(null);unregisterUsb();mirror=null;
        if(!installing){if(running!=null)running.cancel(true);disconnect();worker.shutdownNow();}
        else worker.shutdown();
        super.onDestroy();
    }
    void log(String event){
        if(journal.size()>=80)journal.removeFirst();
        journal.addLast(android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis())+"   "+event);
    }
    private void issue(String reason){
        log(reason);notice=reason;home();
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void open(Intent intent){
        try{startActivity(intent);}catch(RuntimeException e){toast("Нет подходящего приложения");}
    }
    private void confirm(String title,String body,String yes,Runnable action){
        new ru.tools.FieldDialog(this).setTitle(title).setMessage(body).setNegativeButton("Отмена",null)
            .setPositiveButton(yes,(d,i)->action.run()).show();
    }
    private void message(String title,String text){
        new ru.tools.FieldDialog(this).setTitle(title).setMessage(text).setPositiveButton("Понятно",null).show();
    }
    private void field(String title,String initial,Consumer<String> done){
        EditText edit=new EditText(this);edit.setInputType(InputType.TYPE_CLASS_TEXT);edit.setSingleLine(true);
        edit.setText(initial);edit.setSelection(initial.length());edit.setPadding(dp(20),dp(12),dp(20),dp(12));
        new ru.tools.FieldDialog(this).setTitle(title).setView(edit).setNegativeButton("Отмена",null)
            .setPositiveButton("Продолжить",(d,i)->done.accept(edit.getText().toString().trim())).show();
    }
    private void menu(String title,String[] names,IntConsumer action){ru.tools.StudioUI.menu(this,title,names,action);}
    private void header(String title,int page){
        handler.removeCallbacks(pollPower);
        screen=page;frame.removeAllViews();LinearLayout row=box(true);
        TextView back=button("‹",false,this::onBackPressed);back.setPadding(0,0,0,dp(3));back.setTextSize(26);back.setContentDescription("Назад");
        row.addView(back,dp(48),dp(48));gap(row,12);
        TextView label=txt(title,23,INK,true);label.setMaxLines(2);
        label.setAutoSizeTextTypeUniformWithConfiguration(15,24,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        row.addView(label,new LinearLayout.LayoutParams(0,dp(56),1));
        if(page==HOME&&!busy){
            TextView logs=button("Журнал",false,this::logs);logs.setTextSize(14);logs.setTextColor(MINT);
            logs.setMinHeight(dp(48));row.addView(logs,-2,-2);
        }
        frame.addView(row,-1,-2);gap(frame,8);
    }
    private LinearLayout scroll(){
        ScrollView sc=new ScrollView(this);sc.setVerticalScrollBarEnabled(false);
        LinearLayout p=box(false);sc.addView(p,-1,-2);grow(frame,sc);return p;
    }
    private void row(LinearLayout p,int type,String title,String subtitle,Runnable open){
        p.addView(tile(type,title,subtitle,null,open),-1,-2);gap(p,8);
    }
    private void progress(String next){
        if(lastProgress.getAndSet(next)==null)handler.postDelayed(showProgress,100);
    }
    private <T>void task(String label,Callable<T> work,Consumer<T> done){
        if(busy)return;
        int token=++epoch;busy=true;notice=null;log(label);header(label,HOME);
        LinearLayout panel=box(false);panel.setGravity(Gravity.CENTER);
        panel.addView(new ProgressBar(this),dp(52),dp(52));gap(panel,12);
        progress=txt("Подождите…",15,MUTED,false);progress.setGravity(Gravity.CENTER);panel.addView(progress,-1,-2);grow(frame,panel);
        if(!installing)frame.addView(button("Отменить",false,this::onBackPressed),-1,-2);
        running=worker.submit(()->{
            try{
                T result=work.call();
                runOnUiThread(()->{
                    if(token!=epoch||isDestroyed())return;
                    endTask();log(label+" · готово");done.accept(result);
                });
            }catch(Exception error){
                runOnUiThread(()->{
                    if(token!=epoch||isDestroyed())return;
                    boolean flash=installing;endTask();
                    String why=error.getMessage();
                    if(why==null||why.isEmpty())why="Проверьте подключение и доступ к файлам";
                    if(why.length()>180)why=why.substring(0,180);
                    if(rpc!=null&&rpc.closed)disconnect();
                    issue((flash?"Проверьте состояние устройства. ":"")+label+" · "+why);
                });
            }
        });
    }
    private void endTask(){
        lastProgress.set(null);handler.removeCallbacks(showProgress);progress=null;busy=installing=false;
    }
    @Override public void navigateBack(){
        if(installing){toast("Дождитесь отправки команды обновления");return;}
        if(busy){
            int pending=epoch;
            confirm("Остановить операцию?","Связь с Flipper будет закрыта. На карте могут остаться частично записанные данные.","Остановить",()->{
                if(!busy||installing||pending!=epoch)return;
                epoch++;running.cancel(true);disconnect();endTask();issue("Операция остановлена. Проверьте содержимое карты.");
            });return;
        }
        if(screen==REMOTE){stopScreen();return;}
        if(screen==CARD_FILES&&!remote.equals("/ext")){browse(remote.substring(0,remote.lastIndexOf('/')));return;}
        if(screen!=HOME){home();return;}
        finish();
    }
    private void disconnect(){
        FlipperRpc old=rpc;rpc=null;mirror=null;if(old!=null)old.close();remote="/ext";capacity=null;
    }
    private void require(Runnable next){
        if(connected())next.run();else menu("Подключите Flipper Zero",new String[]{"Bluetooth","USB OTG"},i->{if(i==0)bluetooth();else usb();});
    }
    private void updatePower(){
        if(powerLabel==null)return;
        String level=power.get("charge_level");
        powerLabel.setText(level==null?"Заряд неизвестен":"Заряд  "+level+" %"+("charging".equals(power.get("charge_state"))?"  ·  зарядка":""));
    }
    void home(){
        header("Flipper Zero",HOME);LinearLayout p=scroll();
        LinearLayout panel=card(),row=box(true),text=box(false);
        GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff253b4c,0xff1a2c3f,0xff1d2838});
        shade.setCornerRadius(dp(22));panel.setBackground(shade);
        boolean online=connected();
        text.addView(txt(online?"●  "+connection:"●  Нет связи",13,online?MINT:ORANGE,true));
        gap(text,6);TextView title=txt(online?info.getOrDefault("hardware_name","Flipper Zero"):"Подключение",20,INK,true);max(title,2);text.addView(title);
        gap(text,4);powerLabel=txt(online?"":"Bluetooth LE или кабель USB OTG",14,MUTED,false);text.addView(powerLabel);
        if(online)updatePower();
        stretch(row,text);gap(row,4);row.addView(new DeviceIcon(),dp(102),dp(80));panel.addView(row,-1,-2);gap(panel,15);
        LinearLayout controls=box(true);
        if(online){
            stretch(controls,button("Обновить",true,this::refresh));gap(controls,9);
            stretch(controls,button("Отключить",false,()->{disconnect();log("Отключено");notice=null;home();}));
        }else{
            stretch(controls,button("Bluetooth",true,this::bluetooth));gap(controls,9);
            stretch(controls,button("USB OTG",false,this::usb));
        }
        panel.addView(controls,-1,-2);p.addView(panel,-1,-2);
        if(notice!=null)hint(p,notice);
        if(!online)hint(p,"Для Bluetooth сначала выполните сопряжение в настройках Android.");
        caption(p,"Устройство");
        row(p,6,"Экран и кнопки","Трансляция дисплея и управление",()->require(this::startScreen));
        row(p,9,"Карта microSD",online&&capacity!=null?"Свободно "+Ops.size(capacity[1])+" из "+Ops.size(capacity[0]):"Просмотр, приём и отправка файлов",()->require(()->browse("/ext")));
        row(p,4,"Резервные копии","Создать ZIP или восстановить в новую папку",()->require(()->backups("/ext")));
        if(online)row(p,10,"Паспорт устройства","Модель, прошивка, заряд и память без серийного номера",this::passport);
        row(p,10,"Сведения и диагностика",online?"Прошивка "+info.getOrDefault("firmware_version","—")+" · "+ping+" мс":"Заряд, память и состояние связи",()->require(this::diagnostics));
        caption(p,"Сервисы Flipper");
        row(p,8,"Каталог приложений","Поиск и описание приложений",()->catalog("",0));
        row(p,5,"Обновление прошивки","Официальный стабильный выпуск",this::firmware);
        row(p,1,"Как подключиться","Права Android и устранение неполадок",this::help);
        hint(p,"Папка на телефоне · "+local);gap(p,14);schedulePower();
    }
    private final class DeviceIcon extends View{
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        DeviceIcon(){super(FlipperActivity.this);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            c.scale(getWidth()/102f,getHeight()/80f);c.rotate(-12,51,40);
            paint.setColor(0x5507101a);c.drawRoundRect(3,20,100,68,14,14,paint);
            paint.setColor(0xff92a5b7);c.drawRoundRect(3,16,100,63,14,14,paint);
            paint.setColor(0xffeef3f5);c.drawRoundRect(3,13,100,59,14,14,paint);
            paint.setColor(0xff152635);c.drawRoundRect(10,20,64,52,6,6,paint);
            paint.setColor(ORANGE);c.drawRoundRect(13,23,61,49,3,3,paint);
            paint.setColor(0xff623816);paint.setStrokeWidth(2.4f);
            c.drawLines(new float[]{24,30,30,36,30,36,24,42,35,42,49,42},paint);
            paint.setColor(0xfffb8b32);c.drawCircle(80,33,11,paint);c.drawRoundRect(77,47,88,51,2,2,paint);
            paint.setColor(0xffffe5c8);c.drawCircle(80,33,4.5f,paint);
        }
    }
    private void logs(){
        header("Журнал связи",LOG);LinearLayout p=scroll();
        hint(p,"События текущего сеанса · до 80 записей");
        if(journal.isEmpty())hint(p,"Подключений пока не было");
        Iterator<String> it=journal.descendingIterator();
        while(it.hasNext()){
            gap(p,8);TextView event=txt(it.next(),14,INK,false);event.setBackground(bg(CARD,14));event.setPadding(dp(12),dp(12),dp(12),dp(12));p.addView(event,-1,-2);
        }
    }
    private void help(){
        confirm("Подключение Flipper Zero","Включите Bluetooth на Flipper. На телефоне выберите устройство и подтвердите код сопряжения. Закройте другие приложения, подключённые к Flipper.\n\nДля USB нужен кабель передачи данных и поддержка OTG. Разблокируйте Flipper и разрешите доступ на телефоне.\n\nОставляйте раздел открытым во время передачи. Если связь прервётся, проверьте файлы .part и незавершённые папки на карте.","Настройки Bluetooth",()->open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
    }
    private void bluetooth(){
        unregisterUsb();
        if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},PAIR);return;
        }
        try{
            BluetoothManager manager=getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
            if(adapter==null){issue("На телефоне нет Bluetooth");return;}
            if(!adapter.isEnabled()){help();return;}
            List<BluetoothDevice> devices=new ArrayList<>();
            for(BluetoothDevice d:adapter.getBondedDevices())if(d.getType()!=BluetoothDevice.DEVICE_TYPE_CLASSIC)devices.add(d);
            devices.sort(Comparator.comparing(d->!String.valueOf(d.getName()).toLowerCase(Locale.ROOT).contains("flipper")));
            if(devices.isEmpty()){help();return;}
            String[] labels=new String[devices.size()+1];
            for(int i=0;i<devices.size();i++){
                BluetoothDevice d=devices.get(i);String address=d.getAddress();
                labels[i]=(d.getName()==null?"Устройство BLE":d.getName())+" · "+address.substring(Math.max(0,address.length()-5));
            }
            labels[devices.size()]="Сопряжение в Android";
            menu("Выберите свой Flipper",labels,i->{
                if(i==devices.size()){open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));return;}
                connect("Bluetooth LE",()->new FlipperLinks.Ble(this,devices.get(i)));
            });
        }catch(RuntimeException e){issue("Не удалось получить список Bluetooth. Проверьте разрешение «Устройства поблизости».");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] result){
        super.onRequestPermissionsResult(code,names,result);
        if(code==PAIR){
            if(result.length>0&&result[0]==PackageManager.PERMISSION_GRANTED)bluetooth();
            else issue("Нет доступа к Bluetooth. Можно подключиться по USB.");
        }
    }
    private void usb(){
        UsbManager m=getSystemService(UsbManager.class);
        List<UsbDevice> devices=new ArrayList<>();
        if(m!=null)for(UsbDevice d:m.getDeviceList().values())if(FlipperLinks.compatible(d))devices.add(d);
        if(devices.isEmpty()){issue("Flipper не найден. Проверьте OTG, кабель передачи данных и режим USB.");return;}
        String[] labels=new String[devices.size()];
        for(int i=0;i<labels.length;i++)labels[i]="Flipper Zero · USB "+devices.get(i).getDeviceId();
        menu("Выберите Flipper USB",labels,i->{
            UsbDevice d=devices.get(i);
            if(m.hasPermission(d)){connect("USB OTG",()->new FlipperLinks.Usb(m,d));return;}
            try{
                unregisterUsb();permissionDevice=d;permissionTicket=java.util.UUID.randomUUID().toString();
                IntentFilter filter=new IntentFilter(USB_PERMISSION);
                if(Build.VERSION.SDK_INT>=33)registerReceiver(usbReply,filter,Context.RECEIVER_NOT_EXPORTED);
                else registerReceiver(usbReply,filter);
                registered=true;
                Intent allowed=new Intent(USB_PERMISSION).setPackage(getPackageName()).putExtra("ticket",permissionTicket);
                m.requestPermission(d,PendingIntent.getBroadcast(this,d.getDeviceId(),allowed,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_CANCEL_CURRENT));
            }catch(RuntimeException e){unregisterUsb();issue("Не удалось запросить разрешение USB");}
        });
    }
    private void unregisterUsb(){
        if(registered){registered=false;unregisterReceiver(usbReply);}permissionDevice=null;permissionTicket=null;
    }
    private final BroadcastReceiver usbReply=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent result){
            if(!USB_PERMISSION.equals(result.getAction())||!matchesTicket(permissionTicket,result.getStringExtra("ticket")))return;
            UsbDevice d=permissionDevice;unregisterUsb();
            if(d==null||busy||isFinishing()||connected())return;
            UsbManager m=getSystemService(UsbManager.class);
            if(m!=null&&m.hasPermission(d))connect("USB OTG",()->new FlipperLinks.Usb(m,d));
            else issue("Android не предоставил доступ к USB");
        }
    };
    private static class Snapshot {
        final long ping;
        final Map<String,String> info,power;
        String version="—";long[] space;
        Snapshot(FlipperRpc r)throws IOException{
            ping=r.ping();info=r.device();
            if(!info.containsKey("hardware_target"))throw new IOException("Не удалось определить устройство");
            Map<String,String> levels;
            try{levels=r.power();}catch(FlipperRpc.DeviceError e){levels=Collections.emptyMap();}
            power=levels;
            try{version=r.version();}catch(FlipperRpc.DeviceError ignored){}
            try{space=r.space();}catch(FlipperRpc.DeviceError ignored){}
        }
    }
    private void apply(Snapshot snap){
        if(!connected()){issue("Соединение прервано");return;}
        info=snap.info;power=snap.power;capacity=snap.space;ping=snap.ping;protocol=snap.version;home();
    }
    private void connect(String name,Callable<FlipperRpc.Link> link){
        if(busy||connected())return;
        String change=FlipperLinks.change(connection,name);
        if(!change.isEmpty()){
            confirm("Сменить способ подключения?",change,"Подключить",()->connectNow(name,link));return;
        }
        connectNow(name,link);
    }
    private void connectNow(String name,Callable<FlipperRpc.Link> link){
        if(busy||connected())return;
        unregisterUsb();disconnect();connection=name;
        int token=epoch+1;
        task("Подключение · "+name,()->{
            FlipperRpc.Link transport=link.call();
            if(token!=epoch){transport.close();throw new InterruptedIOException();}
            AtomicReference<FlipperRpc> session=new AtomicReference<>();
            FlipperRpc r=new FlipperRpc(transport,(data,orientation)->{
                Mirror view=mirror;if(view!=null&&rpc==session.get())view.show(data,orientation);
            },()->runOnUiThread(()->{
                if(!busy&&!isDestroyed()&&session.get()!=null&&rpc==session.get()){disconnect();issue("Связь с Flipper потеряна");}
            }));
            session.set(r);rpc=r;
            try{
                if(token!=epoch)throw new InterruptedIOException();
                return new Snapshot(r);
            }catch(Exception e){r.close();throw e;}
        },this::apply);
    }
    private void refresh(){
        FlipperRpc r=rpc;
        task("Обновление данных",()->new Snapshot(r),this::apply);
    }
    private void passport(){
        String note=passport(info,power,capacity);
        confirm("Паспорт Flipper",note+"\n\nИмя, адрес и серийный номер не включены.","Поделиться",()->open(Intent.createChooser(
            new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,note),"Паспорт Flipper")));
    }
    static String passport(Map<String,String> info,Map<String,String> power,long[] capacity){
        return "Модель • Flipper Zero "+info.getOrDefault("hardware_target","")+
            "\nПрошивка • "+info.getOrDefault("firmware_version","нет данных")+
            "\nЗаряд • "+(power.containsKey("charge_level")?power.get("charge_level")+" %":"нет данных")+
            "\nmicroSD • "+(capacity==null||capacity.length<2?"нет данных":"свободно "+capacity[1]+" из "+capacity[0]+" Б");
    }
    private void diagnostics(){
        FlipperRpc r=rpc;
        task("Диагностика",()->new Snapshot(r),snap->{
            apply(snap);if(!connected())return;
            StringBuilder b=new StringBuilder(connection+" · "+ping+" мс\nRPC "+protocol+"\n");
            b.append(capacity==null?"microSD недоступна":"microSD · свободно "+Ops.size(capacity[1])+" из "+Ops.size(capacity[0]));
            b.append("\n\nУстройство\n");
            for(Map.Entry<String,String> e:info.entrySet())b.append(e.getKey()).append(" · ").append(e.getValue()).append('\n');
            b.append("\nПитание\n");
            if(power.isEmpty())b.append("Нет данных");
            for(Map.Entry<String,String> e:power.entrySet())b.append(e.getKey()).append(" · ").append(e.getValue()).append('\n');
            message("Состояние Flipper",b.toString());
        });
    }
    private void browse(String dir){
        FlipperRpc r=rpc;task("Карта microSD",()->r.list(dir),items->{
            remote=dir;header("Карта microSD",CARD_FILES);
            TextView path=txt(dir,14,MINT,false);max(path,2);frame.addView(path);gap(frame,8);
            LinearLayout actions=box(true);
            stretch(actions,button("Отправить",true,()->pick(false)));gap(actions,8);
            stretch(actions,button("Действия",false,()->menu(dir,new String[]{"Создать папку","Резервная копия","Обновить список","В корень карты","Сравнить с папкой телефона"},i->{
                if(i==0)field("Имя новой папки","",n->{
                    if(!n.isEmpty())task("Создание папки",()->{String p=join(dir,writable(n));vacant(r,p);r.mkdir(p);return dir;},this::browse);
                });
                if(i==1)backups(dir);if(i==2)browse(dir);if(i==3)browse("/ext");if(i==4)compareFolders(r,dir);
            })));
            frame.addView(actions,-1,-2);gap(frame,9);
            if(items.isEmpty())hint(frame,"Папка пуста");
            ListView list=new ListView(this);list.setDivider(new ColorDrawable(BG));list.setDividerHeight(dp(6));
            list.setAdapter(new BaseAdapter(){
                public int getCount(){return items.size();}
                public FlipperStore.Entry getItem(int i){return items.get(i);}
                public long getItemId(int i){return i;}
                public View getView(int i,View previous,ViewGroup parent){
                    FlipperStore.Entry e=items.get(i);
                    return tile(e.dir?9:1,e.name,e.dir?"Папка":Ops.size(e.size),null,()->{
                        if(e.dir){browse(dir+"/"+e.name);return;}
                        confirm("Скопировать на телефон?",e.name+" · "+Ops.size(e.size)+"\n\n"+local,"Скопировать",()->
                            task("Копирование",()->download(r,dir,e,local),FlipperActivity.this::saved));
                    });
                }
            });
            grow(frame,list);
        });
    }
    private void saved(File file){
        setResult(RESULT_OK);notice="Сохранено в "+file;home();
    }
    private void backups(String dir){
        menu("Резервные копии",new String[]{"Создать ZIP · "+dir,"Восстановить ZIP Атласа"},i->{
            if(i==1){pick(true);return;}
            FlipperRpc r=rpc;
            confirm("Создать копию?",dir+" и все вложенные папки будут сохранены в "+local+". Архив без пароля. Не передавайте его посторонним. Внутренняя память Flipper не включена.","Создать",()->
                task("Резервная копия",()->backup(r,dir,local,this::progress),this::saved));
        });
    }
    private void pick(boolean archive){
        menu(archive?"Открыть архив":"Выбрать файл",new String[]{"Текущая папка Атласа · "+local.getName(),"Системный выбор Android"},i->{
            if(i==1){systemPicker(archive);return;}
            task("Файлы Атласа",()->{
                ArrayList<File> candidates=new ArrayList<>();
                for(File f:Ops.list(local)){
                    Ops.check();
                    if(f.getName().startsWith(".")||!f.isFile()||java.nio.file.Files.isSymbolicLink(f.toPath()))continue;
                    if(!archive||f.getName().toLowerCase(Locale.ROOT).endsWith(".zip"))candidates.add(f);
                }
                candidates.sort(Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));
                return candidates;
            },items->{
                home();
                if(items.isEmpty()){
                    confirm("В папке нет подходящих файлов",local.getPath(),"Выбрать в Android",()->systemPicker(archive));return;
                }
                menu(archive?"Архивы в этой папке":"Файлы в этой папке",items.stream().map(File::getName).toArray(String[]::new),n->{
                    try{
                        File f=items.get(n);
                        Ops.regular(f);
                        if(!f.isFile()||!f.getCanonicalFile().getParentFile().equals(local.getCanonicalFile()))throw new IOException();
                        selectedFile(Share.uri(f),archive);
                    }catch(IOException e){issue("Путь изменился. Повторите выбор файла");}
                });
            });
        });
    }
    private void systemPicker(boolean archive){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(archive?"application/zip":"*/*");
        try{startActivityForResult(i,archive?PICK_BACKUP:PICK_FILE);}
        catch(RuntimeException e){toast("Не удалось открыть выбор файла");}
    }
    private String displayName(Uri uri){
        try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cursor!=null&&cursor.moveToFirst()&&!cursor.isNull(0))return cursor.getString(0);
        }catch(RuntimeException ignored){}
        return "file.bin";
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if((code!=PICK_FILE&&code!=PICK_BACKUP)||result!=RESULT_OK||data==null)return;
        selectedFile(data.getData(),code==PICK_BACKUP);
    }
    private void selectedFile(Uri uri,boolean archive){
        if(uri==null||!"content".equals(uri.getScheme())||!connected()||busy){issue("Проверьте соединение и выбранный файл");return;}
        FlipperRpc r=rpc;String dir=remote;
        task("Проверка файла",()->displayName(uri),name->{
            home();
            if(archive){
                confirm("Восстановить копию?",name+"\n\nПосле проверки SHA-256 содержимое будет записано в новую папку Atlas на microSD. Выбирайте только собственные архивы.","Восстановить",()->send(uri,r,null));
            }else field("Имя на карте · "+dir,name,n->{
                try{
                    String dest=join(dir,writable(n));
                    confirm("Отправить на Flipper?",name+"\n→ "+dest+"\n"+(capacity==null?"Flipper не сообщил свободное место. Без проверки запись не начнётся.":"Последняя проверка • свободно "+Ops.size(capacity[1]))+"\n\nСуществующие файлы сохранятся.","Отправить",()->send(uri,r,dest));
                }catch(IOException e){toast(e.getMessage());}
            });
        });
    }
    private void send(Uri uri,FlipperRpc r,String dest){
        if(r!=rpc||!connected()){issue("Подключите Flipper повторно");return;}
        task(dest==null?"Восстановление":"Передача файла",()->{
            File file=File.createTempFile("atlas-send-",".part",getCacheDir());
            try{
                try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file)){
                    if(in==null)throw new IOException("Не удалось открыть файл");
                    Ops.pipe(in,out,Math.max(0,getCacheDir().getUsableSpace()-(8L<<20)));
                }
                if(dest==null)return restore(r,file,getCacheDir(),this::progress);
                progress("Передача и сверка файла");upload(r,file,dest);return dest;
            }finally{file.delete();}
        },path->{notice="Записано на карту · "+path;home();});
    }
    private void startScreen(){
        FlipperRpc r=rpc;
        Mirror display=new Mirror();mirror=display;
        task("Экран Flipper",()->{
            try{r.screen(true);return true;}catch(IOException e){mirror=null;throw e;}
        },ok->{
            if(!visible||!connected()){screen=REMOTE;stopScreen();return;}
            header("Экран Flipper",REMOTE);LinearLayout p=scroll();
            p.addView(display,-1,-2);
            hint(p,"Короткое нажатие или удержание. Управление передаётся на устройство.");
            gap(p,15);
            String[] symbols={"↑","↓","→","←","OK","↩"};
            String[] labels={"Вверх","Вниз","Вправо","Влево","ОК","Назад на Flipper"};
            for(int[] keys:new int[][]{{-1,0,-1},{3,4,2},{5,1,-1}}){
                LinearLayout row=box(true);
                for(int key:keys){
                    if(row.getChildCount()!=0)gap(row,9);
                    if(key<0){stretch(row,new Space(this));continue;}
                    TextView button=button(symbols[key],key==4,()->press(key,false));
                    button.setContentDescription(labels[key]);button.setTextSize(22);
                    button.setOnLongClickListener(v->{press(key,true);return true;});stretch(row,button);
                }
                p.addView(row,-1,-2);gap(p,9);
            }
            gap(p,10);p.addView(button("Завершить трансляцию",false,this::stopScreen),-1,-2);
        });
    }
    private boolean sendingKey;
    private void press(int key,boolean hold){
        if(sendingKey||busy||!connected()||screen!=REMOTE)return;
        FlipperRpc r=rpc;sendingKey=true;
        worker.submit(()->{
            try{r.press(key,hold);}
            catch(IOException e){runOnUiThread(()->{if(!isDestroyed()&&r==rpc){log("Ошибка кнопки");toast("Кнопка не сработала");}});}
            finally{runOnUiThread(()->sendingKey=false);}
        });
    }
    private void stopScreen(){
        FlipperRpc r=rpc;mirror=null;
        if(!connected()){home();return;}
        task("Остановка экрана",()->{
            try{r.screen(false);}catch(IOException e){r.close();throw e;}
            return true;
        },ok->home());
    }
    static int pixel(byte[] data,int x,int y){return (data[(y/8)*128+x]>>>(y&7))&1;}
    final class Mirror extends View {
        final Paint paint=new Paint();final Bitmap bitmap=Bitmap.createBitmap(128,64,Bitmap.Config.ARGB_8888);
        final int[] colors=new int[1024*8];
        volatile byte[] pixels;volatile int orientation;
        Mirror(){super(FlipperActivity.this);setBackground(bg(ORANGE,16));setContentDescription("Трансляция экрана Flipper Zero");}
        void show(byte[] data,int mode){
            if(mode!=orientation){orientation=mode;post(this::requestLayout);}
            pixels=data;postInvalidateOnAnimation();
        }
        @Override protected void onMeasure(int w,int h){
            int width=MeasureSpec.getSize(w);
            setMeasuredDimension(width,orientation>=2?Math.min(width*2,dp(450)):width/2);
        }
        @Override protected void onDraw(Canvas canvas){
            byte[] data=pixels;
            if(data==null){
                paint.setColor(DEEP);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(dp(15));
                canvas.drawText("Ожидание кадра…",getWidth()/2f,getHeight()/2f,paint);return;
            }
            for(int i=0;i<colors.length;i++)colors[i]=pixel(data,i%128,i/128)==1?0xff241b11:ORANGE;
            bitmap.setPixels(colors,0,128,0,0,128,64);
            int mode=orientation;
            float scale=mode>=2?Math.min(getWidth()/64f,getHeight()/128f):Math.min(getWidth()/128f,getHeight()/64f);
            canvas.save();canvas.translate(getWidth()/2f,getHeight()/2f);
            canvas.rotate(mode==1?180:mode==2?90:mode==3?270:0);canvas.scale(scale*.94f,scale*.94f);
            canvas.drawBitmap(bitmap,-64,-32,null);canvas.restore();
        }
    }
    private void catalog(String query,int page){
        task("Каталог Flipper",()->FlipperRelease.catalog(query,page),list->{
            header("Приложения",APPS);LinearLayout p=scroll();
            p.addView(button(query.isEmpty()?"Поиск по каталогу":"Поиск · "+query,true,()->field("Поиск в каталоге",query,s->catalog(s,0))),-1,-2);
            hint(p,"catalog.flipperzero.one · страница "+(page+1));gap(p,8);
            if(list.isEmpty())hint(p,"Ничего не найдено");
            for(FlipperRelease.App app:list){
                row(p,8,app.title+" · "+app.version,app.note,()->{
                    if(!app.alias.matches("[a-zA-Z0-9_-]+")){message(app.title,app.note);return;}
                    confirm(app.title,app.note+"\n\nОткрыть страницу в официальном каталоге?","Открыть",()->open(
                        new Intent(Intent.ACTION_VIEW,Uri.parse("https://lab.flipper.net/apps/"+app.alias))));
                });
            }
            LinearLayout actions=box(true);
            if(page>0)stretch(actions,button("Предыдущая",false,()->catalog(query,page-1)));
            if(list.size()==20){gap(actions,7);stretch(actions,button("Следующая",false,()->catalog(query,page+1)));}
            p.addView(actions,-1,-2);gap(p,8);
        });
    }
    private void firmware(){
        if(!connected()){
            confirm("Официальная прошивка","Подключите Flipper для проверки платформы и версии. Перед обновлением сохраните данные. Для просмотра инструкции можно открыть сайт производителя.","Инструкция",()->open(new Intent(Intent.ACTION_VIEW,Uri.parse("https://flipper.net/update"))));return;
        }
        FlipperRpc r=rpc;
        task("Проверка выпуска",()->FlipperRelease.find(FlipperRelease.json(FlipperRelease.CHANNEL,null),FlipperRelease.model(r.device())),release->{
            home();
            String current=info.get("firmware_version");
            try{
                if(!release.newer(current)){message("Обновление не требуется","На устройстве · "+current+"\nСтабильный выпуск · "+release.version);return;}
            }catch(IOException e){message("Версия",e.getMessage());return;}
            confirm("Подготовить обновление?",release.target.toUpperCase(Locale.ROOT)+" · "+current+" → "+release.version+
                "\n\nСохраните важные данные. При заряде от 50 % Атлас загрузит стабильный выпуск с update.flipperzero.one, проверит SHA-256 и скопирует пакет на microSD. Для установки потребуется отдельное подтверждение.\n\n"+release.sha,
                "Подготовить",()->{
                    if(r!=rpc||!connected()){issue("Устройство отключено");return;}
                    task("Подготовка выпуска",()->release.prepare(r,getCacheDir(),this::progress),prepared->{
                        home();
                        confirm("Установить "+release.version+"?","Пакет проверен. Flipper перезагрузится. Не отключайте питание и не извлекайте microSD. Прерывание установки может потребовать восстановления устройства.\n\n"+prepared.manifest,
                            "Установить",()->{
                                if(r!=rpc||!connected()){issue("Повторно проверьте подключение");return;}
                                installing=true;
                                task("Запуск обновления",()->{
                                    try{r.installVerified(prepared);return true;}
                                    finally{r.close();}
                                },ok->{
                                    disconnect();notice="Команда отправлена. Дождитесь перезагрузки и подключитесь заново для проверки версии.";home();
                                });
                            });
                    });
                });
        });
    }
    private void compareFolders(FlipperRpc r,String dir){
        task("Сравниваю файлы",()->FlipperFiles.compare(r,dir,local),items->{
            if(items.isEmpty()){toast("Обе папки пусты");return;}
            String[] labels=new String[items.size()];boolean[] selected=new boolean[items.size()];
            for(int i=0;i<items.size();i++){
                Difference row=items.get(i);labels[i]=row.label+" • "+row.name;
            }
            new ru.tools.FieldDialog(this).setTitle("Только файлы верхнего уровня\n"+local+" ↔ "+dir)
                .setMultiChoiceItems(labels,selected,(d,i,on)->{
                    if(!items.get(i).allowed){
                        selected[i]=false;((AlertDialog)d).getListView().setItemChecked(i,false);toast("Этот элемент пропускается");
                    }
                }).setNegativeButton("Отмена",null).setPositiveButton("Далее",(d,k)->{
                    List<Difference> plan=new ArrayList<>();
                    for(int i=0;i<items.size();i++)if(selected[i]&&items.get(i).allowed)plan.add(items.get(i));
                    if(plan.isEmpty()){toast("Выберите файлы");return;}
                    confirm("Скопировать выбранные файлы?","Всего • "+plan.size()+"\nБез удаления и перезаписи. При обрыве скопированные файлы сохранятся.","Копировать",()->{
                        if(r!=rpc){toast("Сеанс изменился");return;}
                        task("Сверка и копирование",()->{
                            int count=0;
                            for(Difference x:plan){progress(x.name);x.copyTo(r,dir,local);count++;}
                            return count;
                        },count->{toast("Готово • "+count);browse(dir);});
                    });
                }).show();
        });
    }
}
