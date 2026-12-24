package ru.volna;

import android.Manifest;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import ru.tools.FieldDialog;
import ru.tools.SystemBars;
import java.util.*;
import java.util.regex.*;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import static ru.volna.JblProfile.*;
import static ru.volna.PortableProfile.CHANNEL;

/** Foreground only. No scans, connections, pairing or hardware changes on entry. */
public final class SpeakerDesk extends Screen {
    static final String PRO_PAGE="https://jblpro.com/en-US/products/jbl-pro-connect-app";
    static final String GUIDE="https://help.harmanpro.com/eon-series/pairing-speakers-for-true-wireless-stereo-via-jbl-pro-connect-app";
    static final String NOTES="https://jblpro.com/en-US/site_elements/pro-connect-app-v3-release-notes";
    static final String CONNECT="me.andreww7985.connectplus",PORTABLE="com.harman.ble.jbllink";
    static final String[] SECTIONS={"Рядом","Пульт","Группы","Версии"};
    static final int PERMS=9234;
    static final class Found {
        BluetoothDevice device;String label;int power;
        boolean bonded,pro,portable;
        String suggestion="";
        boolean consumer(){return portable||!suggestion.isEmpty()||!generation(label).isEmpty();}
        int rank(){return power==0?-200:power;}
        String hintModel(){return !suggestion.isEmpty()?suggestion:portable?"JBL Portable":"";}
        boolean matches(int index){
            if(index==1)return pro||model(label)!=0;
            if(index==2)return consumer();
            if(index==3)return bonded;
            return true;
        }
        Found(BluetoothDevice d,String name,int rssi){device=d;label=name;power=rssi;}
    }
    final Map<String,Found> found=new LinkedHashMap<>();
    final ArrayList<SpeakerLink> links=new ArrayList<>();
    final Handler ui=new Handler(Looper.getMainLooper());
    boolean refreshPending;
    final Runnable refresh=()->{refreshPending=false;draw(false);},endScan=()->stopScan("Поиск завершён");
    BluetoothAdapter adapter;
    BluetoothLeScanner scanner;
    ScanCallback scan;
    SpeakerLink picked;
    LinearLayout root,body,nav;
    ScrollView scroll;
    static final String[] FILTERS={"Все устройства","JBL Pro","Бытовые JBL","Сопряжённые"};
    int page,manual,filter;

    final int[] pairModels={0,0};
    final String[] pairVersions={"",""};
    final String[] pairSides={"Первая","Вторая"};
    String typed="",search="Поиск колонок",online="";
    Call checking;
    boolean shown;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(kids()){finish();return;}
        BluetoothManager service=getSystemService(BluetoothManager.class);
        if(service!=null)adapter=service.getAdapter();
        boolean light=style==11||Color.luminance(BG)>.5;
        if(light){BG=0xffeef4f6;WHITE=0xff112d3a;DIM=0xff47606f;CARD=Color.WHITE;MINT=0xff00695c;}
        else{CARD=0xff182635;MINT=0xff68e8cc;DIM=0xffaec3d4;WHITE=0xfff4faff;}
        SystemBars.colors(getWindow(),BG,BG);SystemBars.lightIconsOnDark(getWindow(),!light,!light);
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        root=box(false);root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,in)->{
            Rect e=SystemBars.edges(in);v.setPadding(e.left,e.top,e.right,e.bottom);return in;
        });
        LinearLayout content=box(false);root.addView(content,FULL,FULL);
        content.setPadding(dp(12),dp(8),dp(12),0);
        content.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int x=Math.max(dp(12),(r-l-dp(690))/2);
            if(v.getPaddingLeft()!=x)v.setPadding(x,dp(8),x,0);
        });
        LinearLayout top=box(true);content.addView(top,FULL,AUTO);
        TextView back=key("‹",false,this::finish);back.setContentDescription("Назад");back.setTextSize(24);top.addView(back,dp(48),dp(48));
        gap(top,12);TextView title=bold("Акустика JBL",23,WHITE);fit(title,15,23);flex(top,title);
        nav=box(true);gap(content,10);content.addView(nav,FULL,AUTO);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);body=box(false);
        body.setPadding(0,dp(12),0,dp(20));scroll.addView(body,FULL,AUTO);
        content.addView(scroll,new LinearLayout.LayoutParams(FULL,0,1));
        setContentView(root);
    }
    @Override protected void onStart(){
        super.onStart();if(root==null)return;
        if(kids()||profile!=getSharedPreferences("account",0).getInt("profile",0)){finish();return;}
        shown=true;draw(true);
    }
    @Override protected void onStop(){
        shown=false;stopScan("Поиск остановлен");
        for(SpeakerLink l:links)l.close();
        if(checking!=null){checking.cancel();checking=null;online="Запрос отменён";}
        ui.removeCallbacksAndMessages(null);refreshPending=false;super.onStop();
    }
    void notifyUi(){if(shown&&!refreshPending){refreshPending=true;ui.postDelayed(refresh,240);}}
    void go(int i){page=i;draw(true);}
    void draw(boolean top){
        if(!shown||isFinishing())return;
        int y=top?0:scroll.getScrollY();
        nav.removeAllViews();body.removeAllViews();
        for(int i=0;i<4;i++){
            int j=i;if(i>0)gap(nav,4);
            TextView v=key(SECTIONS[i],page==i,()->go(j));v.setTag("section"+i);fit(v,10,14);
            nav.addView(v,new LinearLayout.LayoutParams(0,dp(48),1));
        }
        if(page==0)nearby();else if(page==1)control();else if(page==2)groups();else versions();
        scroll.post(()->scroll.scrollTo(0,y));
    }
    TextView bold(String s,int size,int color){TextView t=label(s,size,color);t.setTypeface(Typeface.DEFAULT_BOLD);return t;}
    void fit(TextView v,int lo,int hi){
        v.setSingleLine();v.setHorizontallyScrolling(false);v.setAutoSizeTextTypeUniformWithConfiguration(lo,hi,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        v.setEllipsize(TextUtils.TruncateAt.END);
    }
    TextView key(String title,boolean on,Runnable fn){
        TextView v=button(title,on,b->fn.run());v.setSelected(on);
        v.setPadding(dp(6),dp(5),dp(6),dp(5));
        if(!on){v.setBackground(bg(AudioCenter.mix(MINT,CARD,.095f)));v.setTextColor(WHITE);}
        return v;
    }
    void button(LinearLayout l,String title,Runnable fn){gap(l,7);l.addView(key(title,false,fn),FULL,AUTO);}
    LinearLayout card(String eyebrow,String title){
        LinearLayout l=box(false);l.setBackground(bg(CARD));l.setPadding(dp(15),dp(15),dp(15),dp(15));
        TextView meta=bold(eyebrow,11,MINT);meta.setLetterSpacing(.09f);l.addView(meta);
        gap(l,5);l.addView(bold(title,19,WHITE));body.addView(l,FULL,AUTO);gap(body,12);return l;
    }
    void note(LinearLayout l,String str){
        TextView t=label(str,14,DIM);t.setLineSpacing(dp(2),1);gap(l,6);l.addView(t,FULL,AUTO);
    }
    void confirm(String name,String prompt,Runnable run){
        new FieldDialog(this).setTitle(name).setMessage(prompt).setPositiveButton("Подтвердить",(d,v)->{
            if(shown&&!kids())run.run();
        }).setNegativeButton("Отмена",null).show();
    }
    void open(String pkg,String url){
        try{
            Intent launch=pkg==null?null:getPackageManager().getLaunchIntentForPackage(pkg);
            startActivity(launch==null?new Intent(Intent.ACTION_VIEW,Uri.parse(url)):launch);
        }catch(RuntimeException e){hint("Не удалось открыть приложение или сайт");}
    }
    void nearby(){
        LinearLayout l=card("BLUETOOTH  /  LE",adapter==null?"Bluetooth недоступен":search);
        note(l,"Поиск длится 12 секунд. Отображаются известные имена JBL, устройства с сервисом управления и сопряжённая акустика.");
        if(adapter!=null){
            gap(l,10);l.addView(key(scan==null?"Найти колонки":"Остановить поиск",true,()->{
                if(scan!=null)stopScan("Поиск остановлен");else startScan();
            }),FULL,AUTO);
            button(l,"Настройки Bluetooth",()->{
                try{startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));}catch(RuntimeException e){hint("Настройки недоступны");}
            });
        }
        if(Build.VERSION.SDK_INT<31)note(l,"До Android 12 для поиска необходим доступ к местоположению и включённая геолокация.");
        note(l,"При уходе из пульта сеансы закрываются. Перед подключением включите BT Control Pairing на колонке, если этого требует модель.");
        ArrayList<Map.Entry<String,Found>> rows=new ArrayList<>(found.entrySet());
        rows.removeIf(x->!x.getValue().matches(filter));
        rows.sort((a,b)->Integer.compare(b.getValue().rank(),a.getValue().rank()));
        if(!found.isEmpty()||filter!=0)button(l,FILTERS[filter]+"    "+rows.size()+" / "+found.size()+"   ▾",()->
            Drop.show(this,null,"Показать",FILTERS,filter,i->{filter=i;draw(true);}));
        for(Map.Entry<String,Found> entry:rows){
            Found f=entry.getValue();String address=entry.getKey();
            String gen=generation(f.suggestion.isEmpty()?f.label:f.suggestion);
            String signal=f.power==0?"":f.power+" дБм";
            LinearLayout row=card((f.bonded?"СОПРЯЖЕНО   ":"")+signal+"    /    …"+address.substring(Math.max(0,address.length()-5)),f.label);
            if(!f.suggestion.isEmpty())note(row,"По объявлению BLE • "+f.suggestion);
            note(row,gen.isEmpty()?(model(f.label)!=0?"Предположительно JBL Pro":"Модель проверится при чтении"):"Бытовая серия • "+gen);
            button(row,"Подключить и прочитать",()->connect(f));
        }
        LinearLayout help=card("JBL PORTABLE","Бытовая серия");
        note(help,"Connect, Connect+ и PartyBoost — разные поколения. У Charge 3 режим зависит от прошивки. Для создания пары используйте JBL Portable.");
        button(help,"Проверить модель",()->ask("Модель JBL","Например, Charge 4",name->{
            String gen=generation(name);hint(gen.isEmpty()?"Нет данных для этой модели":name+" • "+gen);
        }));
        button(help,"Открыть JBL Portable",()->open(PORTABLE,"https://play.google.com/store/apps/details?id="+PORTABLE));
        button(help,"ConnectPlus • приложение или GitHub",()->open(CONNECT,"https://github.com/pembem22/connect-plus"));
    }
    String[] permissions(){
        return Build.VERSION.SDK_INT>=31?new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT}:
            new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }
    boolean allowed(){for(String name:permissions())if(checkSelfPermission(name)!=0)return false;return true;}
    @Override public void onRequestPermissionsResult(int id,String[] names,int[] result){
        super.onRequestPermissionsResult(id,names,result);
        if(id==PERMS&&shown){
            if(result.length>0&&allowed())startScan();else{search="Нет доступа к Bluetooth";draw(false);}
        }
    }
    void startScan(){
        if(!shown||adapter==null)return;
        if(!allowed()){requestPermissions(permissions(),PERMS);return;}
        try{
            if(!adapter.isEnabled()){search="Включите Bluetooth";draw(false);return;}
            found.clear();
            for(BluetoothDevice d:adapter.getBondedDevices())add(d,d.getName(),0,false);
            scanner=adapter.getBluetoothLeScanner();
            if(scanner==null){stopScan("Поиск BLE недоступен");return;}
            scan=new ScanCallback(){
                @Override public void onScanResult(int type,ScanResult result){
                    ui.post(()->{
                        if(scan!=this||!shown)return;
                        try{
                            ScanRecord r=result.getScanRecord();
                            boolean match=r!=null&&r.getServiceUuids()!=null&&r.getServiceUuids().contains(new ParcelUuid(PRO));
                            boolean consumer=r!=null&&r.getServiceUuids()!=null&&r.getServiceUuids().contains(new ParcelUuid(PortableProfile.SERVICE));
                            String name=r==null?null:r.getDeviceName();
                            byte[] bytes=r==null?null:r.getManufacturerSpecificData(PortableProfile.COMPANY);
                            add(result.getDevice(),name==null?result.getDevice().getName():name,result.getRssi(),match,consumer,
                                PortableProfile.advertised(bytes,match));
                        }catch(SecurityException e){stopScan("Проверьте доступ к Bluetooth");}
                    });
                }
                @Override public void onScanFailed(int err){ui.post(()->{if(scan==this)stopScan("Ошибка BLE • "+err);});}
            };
            scanner.startScan(scan);search="Идёт поиск…";ui.postDelayed(endScan,12000);draw(false);
        }catch(RuntimeException e){stopScan("Не удалось начать поиск");}
    }
    void add(BluetoothDevice d,String name,int signal,boolean pro){
        add(d,name,signal,pro,false,"");
    }
    void add(BluetoothDevice d,String name,int signal,boolean pro,boolean consumer,String suggestion){
        String addr=d.getAddress();if(addr==null)return;
        Found entry=found.get(addr);
        if(entry==null&&!pro&&!consumer&&suggestion.isEmpty()&&model(name)==0&&generation(name).isEmpty()
                &&(name==null||!name.toUpperCase(Locale.ROOT).contains("JBL")))return;
        String label=name==null?"":MixState.clean(name);
        if(entry==null){
            if(found.size()>=64)return;
            entry=new Found(d,label.isEmpty()?"Устройство BLE":label,0);
            found.put(addr,entry);
        }
        String old=entry.label,prev=entry.suggestion;
        int power=entry.power;
        boolean flags=!entry.bonded&&signal==0||!entry.pro&&pro||!entry.portable&&consumer;
        if(!label.isEmpty()&&(model(label)>0||!generation(label).isEmpty()||old.equals("Устройство BLE")))entry.label=label;
        if(signal==0)entry.bonded=true;
        else if(signal<0&&signal>=-127)entry.power=signal;
        entry.pro|=pro;entry.portable|=consumer;
        if(!suggestion.isEmpty())entry.suggestion=suggestion;
        if(page==0&&(flags||!old.equals(entry.label)||!prev.equals(entry.suggestion)||Math.abs(entry.power-power)>=3))notifyUi();
    }
    void stopScan(String text){
        ScanCallback old=scan;scan=null;ui.removeCallbacks(endScan);
        if(old!=null&&scanner!=null)try{scanner.stopScan(old);}catch(RuntimeException ignored){}
        scanner=null;search=text;notifyUi();
    }
    void connect(Found item){
        if(!allowed()){hint("Повторите поиск с доступом к Bluetooth");return;}
        stopScan("Поиск завершён");
        for(SpeakerLink link:links)if(item.device.equals(link.device)){
            picked=link;if(!link.wanted){link.hintModel=item.hintModel();link.start();}go(1);return;
        }
        if(links.size()>=10){hint("Уберите одну из десяти систем на вкладке «Пульт»");return;}
        picked=new SpeakerLink(this,item.device,item.label,this::notifyUi);picked.hintModel=item.hintModel();links.add(picked);picked.start();go(1);
    }
    String labelOf(SpeakerLink l){
        return (links.indexOf(l)+1)+"   /   "+(l.model>0?MixState.MODELS[l.model]:l.info!=null?l.info.type:l.advertised);
    }
    void control(){
        if(picked==null){
            LinearLayout box=card("СЕАНС BLUETOOTH","Выберите колонку");
            note(box,"Показания и доступные настройки появятся после чтения параметров с устройства.");
            button(box,"Найти колонки",()->go(0));return;
        }
        SpeakerLink link=picked;
        LinearLayout l=card("СИСТЕМЫ   "+links.size()+" / 10",link.message);
        button(l,labelOf(link)+"   ▾",()->{
            String[] names=new String[links.size()];for(int i=0;i<names.length;i++)names[i]=labelOf(links.get(i));
            Drop.show(this,null,"Активная система",names,links.indexOf(link),j->{picked=links.get(j);go(1);});
        });
        if(!link.notice.isEmpty())note(l,link.notice);
        if(!link.lastWrite.isEmpty()&&!link.lastWrite.equals(link.notice))note(l,"Последняя команда • "+link.lastWrite);
        if(link.ready){
            String identity=(link.brand+" "+link.number).trim();
            if(identity.isEmpty())identity="Имя Bluetooth • "+link.advertised;
            note(l,identity+(link.battery<0?"":"   •   "+link.battery+" %")+"\nПрошивка   "+(link.firmware.isEmpty()?"нет данных":link.firmware));
            if(!link.hardware.isEmpty())note(l,"Ревизия платы   "+link.hardware);
            if(!link.software.isEmpty())note(l,"ПО   "+link.software);
            if(link.info!=null){
                PortableProfile.Info p=link.info;
                note(l,"JBL "+p.type+"  ·  "+generation(p.type)+(p.charging?"   •   Зарядка":""));
                if(!p.name.isEmpty()&&!p.name.equals(link.advertised))note(l,"Имя на колонке   "+p.name);
                if(p.linked>=0)note(l,"Связанных устройств   "+p.linked);
                if(p.source>=0)note(l,p.source==1?"Источник звука активен":"Нет активного источника");
            }
            button(l,"Обновить показания",link::refresh);
        }
        if(!link.ready)linkTools(l,link);
        if(!link.ready)return;
        if(!link.values.isEmpty()||!link.details.isEmpty()){
            LinearLayout panel=card(link.portable?"JBL PORTABLE  /  ЭКСПЕРИМЕНТАЛЬНО":"DSP  /  ЭКСПЕРИМЕНТАЛЬНО","Настройки колонки");
            if(link.portable)note(panel,"Выбор канала меняет сторону воспроизведения для поддерживаемых моделей. Для создания пары используйте фирменное приложение.");
            note(panel,"Снизьте громкость перед изменением. Запись выполняется после подтверждения, затем значение читается заново.");
            for(String line:link.details.values())note(panel,line);
            for(int k:new int[]{STATUS,PROGRAM,-1,LED,BOOST,POWER,GAIN,QUIET,POLARITY,DELAY,CHANNEL}){
                Integer val=link.values.get(k);if(val==null)continue;
                String name=parameter(k)+"    "+display(link.model,k,val);
                if(link.writable(k))button(panel,name+"   ▾",()->edit(link,k,val));
                else note(panel,name);
            }
        }else note(l,"Читаемых параметров DSP нет. Устройство может требовать фирменного сопряжения.");
        if(link.model!=0){
            button(body,"Сравнить прошивку",()->{manual=0;typed="";go(3);});
        }
        String gen=generation(link.info==null?link.advertised:link.info.type);
        if(!link.portable&&gen.isEmpty())button(body,"Открыть JBL Pro Connect",()->open(ProMixer.JBL,PRO_PAGE));
        else button(body,(gen.isEmpty()?"Открыть":gen+"  • ")+" JBL Portable",()->open(PORTABLE,"https://play.google.com/store/apps/details?id="+PORTABLE));
        linkTools(card("СЕАНС  /  BLUETOOTH","Связь с колонкой"),link);
    }
    void linkTools(LinearLayout l,SpeakerLink link){
        button(l,"Переподключение   ·   "+(link.retry?link.reconnectLimit+" из 5":"Выкл")+"   ▾",()->
            Drop.show(this,null,"Максимум попыток",new String[]{"Выкл","1","2","3","4","5"},link.retry?link.reconnectLimit:0,i->{
                link.retry=i!=0;if(i!=0)link.reconnectLimit=i;
                if(link.live==null&&(!link.retry||link.attempt>i))link.close();draw(false);
            }));
        if(!link.history.isEmpty())button(l,"История связи",()->new FieldDialog(this).setTitle("Последние события")
            .setMessage(String.join("\n",link.history)).setPositiveButton("Закрыть",null).show());
        button(l,link.wanted?"Отключить":"Подключить",()->{if(link.wanted)link.close();else link.start();draw(false);});
        button(l,"Убрать из списка",()->{link.close();links.remove(link);picked=links.isEmpty()?null:links.get(0);go(1);});
    }
    static String parameter(int k){
        if(k==STATUS)return "Эквалайзер";if(k==PROGRAM)return "Пресет EQ";if(k==LED)return "Индикатор";
        if(k==POWER)return "Энергосбережение";if(k==POLARITY)return "Инверсия полярности";
        if(k==CHANNEL)return "Аудиоканал";if(k==DELAY)return "Задержка";
        if(k==GAIN)return "Мастер";if(k==QUIET)return "Mute";return "Bass Boost";
    }
    static String display(int m,int key,int n){
        if(key==CHANNEL)return PortableProfile.MODES[n];
        if(key==DELAY)return n+" мс";
        if(key==GAIN)return db(m,0,n)+" дБ   ·   "+n+"/53";
        return key==PROGRAM?presets(m)[n]:n==1?"Вкл":"Выкл";
    }
    static String[] choices(int model,int k){
        if(k==CHANNEL)return PortableProfile.MODES;
        if(k==PROGRAM)return presets(model);
        if(k==DELAY){String[] items=new String[51];for(int i=0;i<items.length;i++)items[i]=display(model,k,i);return items;}
        return new String[]{"Выкл","Вкл"};
    }
    void edit(SpeakerLink l,int key,int old){
        int model=l.model;BluetoothGatt session=l.live;
        long revision=l.generationId;
        String[] names=choices(model,key);
        Drop.show(this,null,parameter(key),names,old,n->{
            if(n==old)return;
            confirm(labelOf(l),parameter(key)+"   "+names[old]+" → "+names[n]+"\nГромкость может измениться.",()->{
                if(l.live!=session||revision!=l.generationId||l.model!=model||!l.writable(key)||!Objects.equals(old,l.values.get(key))){hint("Обновите показания");return;}
                l.set(key,n);
            });
        });
    }
    void groups(){
        LinearLayout l=card("УПРАВЛЕНИЕ   /   "+links.size()+" ИЗ 10","Группы колонок");
        note(l,"Назначения действуют в текущем пульте. Группа позволяет вместе обновлять показания и переключать EQ. Число одновременных подключений зависит от Android.");
        if(links.isEmpty())button(l,"Добавить колонки",()->go(0));
        for(SpeakerLink link:links){
            button(l,labelOf(link)+"   •   "+ProMixer.GROUPS[link.group]+"   ▾",()->Drop.show(this,null,
                "Группа системы",ProMixer.GROUPS,link.group,i->{link.group=i;draw(false);}));
        }
        for(int g=1;g<=4;g++){
            ArrayList<SpeakerLink> members=new ArrayList<>();
            for(SpeakerLink link:links)if(link.group==g)members.add(link);
            if(members.isEmpty())continue;
            LinearLayout c=card("СИСТЕМ   /   "+members.size(),ProMixer.GROUPS[g]);
            for(SpeakerLink link:members){
                Integer eq=link.values.get(STATUS);
                note(c,labelOf(link)+" • "+link.message+(eq==null?"":" • EQ "+display(link.model,STATUS,eq))+
                        (link.notice.isEmpty()?"":"\n"+link.notice));
            }
            if(members.size()==2){
                SpeakerLink a=members.get(0),b=members.get(1);
                if(a.model>0&&b.model>0)note(c,"TWS • "+pair(a.model,a.firmware,b.model,b.firmware));
                if(a.info!=null&&b.info!=null)note(c,portablePair(a.info,b.info));
            }
            button(c,"Перечитать параметры",()->{for(SpeakerLink link:members)if(link.ready)link.refresh();});
            for(SpeakerLink member:members)if(member.writable(STATUS)){button(c,"Переключить EQ группы",()->groupEq(members));break;}
        }
        LinearLayout checker=card("TWS  /  ПРОВЕРКА ДО ПОДКЛЮЧЕНИЯ","Проверить две колонки");
        for(int slot=0;slot<2;slot++){
            int j=slot,m=pairModels[j];
            button(checker,pairSides[j]+"   ·   "+(m==0?"Выбрать модель":MixState.MODELS[m])+"   ▾",()->{
                String[] items=MixState.MODELS.clone();items[0]="Сбросить";
                Drop.show(this,null,pairSides[j]+" колонка",items,pairModels[j],i->{pairModels[j]=i;pairVersions[j]="";draw(false);});
            });
            if(m>0)button(checker,"Прошивка   ·   "+(pairVersions[j].isEmpty()?"Ввести":pairVersions[j]),()->
                ask("Версия • "+MixState.MODELS[m],"Например, 6.2.9.0",s->{
                    if(version(s)==null){hint("Введите три или четыре числа через точку");return;}
                    pairVersions[j]=s;draw(false);
                }));
        }
        if(pairModels[0]*pairModels[1]!=0)note(checker,pair(pairModels[0],pairVersions[0],pairModels[1],pairVersions[1]));
        l=card("TWS  /  JBL PRO CONNECT","Стереопара");
        for(SpeakerLink a:links){
            String message=labelOf(a)+"   •   "+tws(a.model,a.firmware);
            String family=generation(a.info!=null?a.info.type:a.advertised);
            if(!family.isEmpty())message=labelOf(a)+"   •   "+family+"   /   JBL Portable";
            note(l,message);
        }
        note(l,"Проверьте версию прошивки обеих колонок. Даже если она подходит для TWS, совместимость конкретной пары зависит от моделей.");
        note(l,"Для поддерживаемых моделей включите BT Control Pairing на колонках. В JBL Pro Connect подтвердите каждую систему. В Setup → TWS назначьте Host и Remote, подтвердите пару и выберите левый и правый каналы. Источник звука подключается к Host.");
        button(l,"Инструкция HARMAN",()->open(null,GUIDE));
        button(l,"Перейти в JBL Pro Connect",()->open(ProMixer.JBL,PRO_PAGE));
    }
    static String portablePair(PortableProfile.Info a,PortableProfile.Info b){
        if(!generation(a.type).equals(generation(b.type)))return "Разные поколения. Общий режим не подтверждён.";
        if(a.channel<0||b.channel<0)return "Нет данных о распределении каналов";
        boolean split=a.channel+b.channel==3;
        return (split?"Каналы разделены на левый и правый":"Каналы не разделены на левый и правый")+
            ". Фактическое соединение пары проверьте в JBL Portable.";
    }
    void groupEq(List<SpeakerLink> members){
        ArrayList<SpeakerLink> usable=new ArrayList<>();
        ArrayList<BluetoothGatt> sessions=new ArrayList<>();
        ArrayList<Long> revisions=new ArrayList<>();
        StringJoiner labels=new StringJoiner("\n");
        for(SpeakerLink link:members)if(link.writable(STATUS)){
            usable.add(link);sessions.add(link.live);revisions.add(link.generationId);labels.add(labelOf(link));
        }
        if(usable.isEmpty()){hint("Нет систем, допускающих запись EQ");return;}
        choose("Эквалайзер группы",new String[]{"Выключить","Включить"},i->
            confirm("Изменить EQ • "+usable.size()+" из "+members.size(),labels+"\nГромкость может измениться. Проверьте ответ каждой системы.",()->{
                for(int n=0;n<usable.size();n++){
                    SpeakerLink link=usable.get(n);
                    if(link.live==sessions.get(n)&&link.generationId==revisions.get(n)&&link.writable(STATUS)&&!Objects.equals(link.values.get(STATUS),i))link.set(STATUS,i);
                }
            }));
    }
    void versions(){
        int m=manual>0?manual:picked==null?0:picked.model;
        String fw=manual>0?typed:picked==null?"":picked.firmware;
        LinearLayout l=card("СОВМЕСТИМОСТЬ  /  JBL PRO","Версия прошивки");
        button(l,(m==0?"Выбрать модель":MixState.MODELS[m])+"   ▾",()->{
            String[] names=MixState.MODELS.clone();names[0]="Из подключённой системы";
            Drop.show(this,null,"Модель",names,manual,j->{manual=j;typed="";draw(false);});
        });
        if(m>0){
            note(l,(manual>0?"Введено вручную":"С устройства")+"   •   "+(fw.isEmpty()?"нет данных":fw));
            button(l,"Ввести версию вручную",()->ask("Прошивка "+MixState.MODELS[m],"Например, 5.3.2.0",v->{
                if(version(v)==null){hint("Нужно три или четыре числа через точку");return;}
                manual=m;typed=v;draw(false);
            }));
            note(l,check(m,fw));note(l,tws(m,fw));
        }
        LinearLayout ref=card("ДОКУМЕНТАЦИЯ  /  ИЮЛЬ 2026","Проверка обновлений");
        note(ref,"Сравнение использует таблицу совместимости из примечаний к выпуску 3.0. На сайте проверяется наличие более свежих публикаций. Доступность установки для вашего устройства определяет JBL Pro Connect.");
        if(!online.isEmpty())note(ref,online);
        String saved=prefs().getString("speaker.notes","");
        long time=prefs().getLong("speaker.notes.time",0L);
        if(time>0&&validCode(saved)){
            String dt=new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm",Locale.ROOT).format(new Date(time));
            note(ref,"Последняя успешная проверка • "+dt);
            button(ref,"Открыть примечания JBL "+formatCode(saved),()->open(null,docLink(saved)));
        }
        if(checking==null)button(ref,"Проверить публикации JBL",this::lookup);
        button(ref,"Сайт JBL Pro Connect",()->open(null,PRO_PAGE));
        button(ref,"Таблица версий JBL",()->open(null,NOTES));
        button(ref,"Обновления в JBL Pro Connect",()->open(ProMixer.JBL,PRO_PAGE));
    }
    static boolean validCode(String code){return code!=null&&code.matches("[1-9][0-9]{0,2}(?:-[0-9]{1,3}){0,2}");}
    static int codeValue(String code){
        if(!validCode(code))return -1;
        String[] a=code.split("-");int value=0;
        for(int i=0;i<3;i++)value=value*1000+(i<a.length?Integer.parseInt(a[i]):0);
        return value;
    }
    static String formatCode(String code){return code.contains("-")?code.replace('-','.'):code+".0";}
    static String docLink(String code){
        if(!validCode(code))throw new IllegalArgumentException();
        return "https://jblpro.com/en-US/site_elements/pro-connect-app-v"+code+"-release-notes";
    }
    static String latestCode(String html){
        Matcher m=Pattern.compile("(?i)/site_elements/pro-connect-app-v([1-9][0-9]{0,2}(?:-[0-9]{1,3}){0,2})-release-notes(?![a-z0-9_-])").matcher(html);
        String latest="";
        while(m.find())if(codeValue(m.group(1))>codeValue(latest))latest=m.group(1);
        return latest;
    }
    static String publication(String html){
        String code=latestCode(html);
        if(code.isEmpty())return "Версию документа определить не удалось. Проверьте сайт JBL.";
        if(codeValue(code)>codeValue("3"))return "Найден более новый документ JBL • "+formatCode(code)+". Сравнение основано на сохранённой таблице 3.0.";
        return "На странице найдены примечания к версии "+formatCode(code)+". Доступность прошивки проверьте в JBL Pro Connect.";
    }
    void lookup(){
        if(checking!=null)return;
        OkHttpClient http=new OkHttpClient.Builder().callTimeout(14,TimeUnit.SECONDS).followSslRedirects(false).build();
        checking=http.newCall(new Request.Builder().url(PRO_PAGE).header("Cache-Control","no-cache").build());
        online="Проверяем сайт JBL…";draw(false);
        checking.enqueue(new Callback(){
            public void onFailure(Call call,java.io.IOException e){done(call,"Сайт JBL недоступен. Используется сохранённая таблица.","");}
            public void onResponse(Call call,Response response){
                try(Response r=response){
                    if(!r.isSuccessful()||r.body()==null)throw new java.io.IOException();
                    String html=MixScenes.read(r.body().byteStream(),2<<20);
                    done(call,publication(html),latestCode(html));
                }catch(java.io.IOException e){onFailure(call,e);}
            }
            void done(Call call,String msg,String code){ui.post(()->{
                if(call!=checking||!shown)return;
                if(validCode(code)){
                    String old=prefs().getString("speaker.notes","");
                    if(!validCode(old)||codeValue(code)>=codeValue(old)){
                        prefs().edit().putString("speaker.notes",code).putLong("speaker.notes.time",System.currentTimeMillis()).apply();
                    }
                }
                online=msg;checking=null;draw(false);
            });}
        });
    }
}
