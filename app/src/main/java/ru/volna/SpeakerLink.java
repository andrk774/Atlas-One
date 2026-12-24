package ru.volna;

import android.bluetooth.*;
import android.content.Context;
import android.os.*;
import java.util.*;
import static ru.volna.JblProfile.*;
import static ru.volna.PortableProfile.*;

/** A single GATT connection, one outstanding operation, no writes replayed across sessions. */
final class SpeakerLink {
    final Context context;
    final Handler main=new Handler(Looper.getMainLooper());
    final BluetoothDevice device;
    final Runnable changed;
    final String advertised;
    final Map<Integer,Integer> values=new HashMap<>();
    final Map<UUID,String> details=new LinkedHashMap<>();
    final ArrayDeque<Step> operations=new ArrayDeque<>();
    static final int READ=1,SUBSCRIBE=2,REQUEST=3,SET=4,IDENTIFY=5;
    static final class Step {
        final int kind,key,value;
        final UUID service,id;
        Step(int kind,UUID service,UUID id,int key,int value){
            this.kind=kind;this.service=service;this.id=id;this.key=key;this.value=value;
        }
    }
    BluetoothGatt live;
    BluetoothGattCharacteristic activeChar;
    Step current;
    String message="Отключено",brand="",number="",firmware="",notice="";
    String hardware="",software="",hintModel="",lastWrite="";
    PortableProfile.Info info;
    int reconnectLimit=3;
    final ArrayDeque<String> history=new ArrayDeque<>();
    boolean portable,waitingMtu,invalidIdentity;
    long generationId;
    void record(String event){
        if(history.size()>=8)history.removeFirst();
        history.addLast(new java.text.SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date())+"   "+event);
    }
    int battery=-1,model,attempt,group,verifyKey,verifyValue;
    boolean retry=true,wanted,ready,subscribed,awaitingNotice,writeDone;
    byte[] pending;
    SpeakerLink(Context ctx,BluetoothDevice device,String label,Runnable changed){
        this.context=ctx.getApplicationContext();this.device=device;this.advertised=label;this.changed=changed;
        model=JblProfile.model(label);
    }
    final Runnable timeout=()->{
        if(waitingMtu){discover();return;}
        if(current!=null&&current.kind==REQUEST&&writeDone){
            notice="Нет подтверждения запроса • "+current.key;
            if(current.key==verifyKey){lastWrite="Значение не подтверждено";verifyKey=0;}
            finishStep();
        }else fail("Нет ответа Bluetooth");
    };
    final Runnable resume=()->{if(wanted&&retry)connect();};
    void start(){attempt=0;wanted=true;connect();}
    void discover(){
        waitingMtu=false;main.removeCallbacks(timeout);
        try{
            if(live==null||!live.discoverServices()){fail("Сервисы недоступны");return;}
            main.postDelayed(timeout,12000);
        }catch(RuntimeException e){fail("Ошибка чтения сервисов");}
    }
    void connect(){
        discard();message=attempt==0?"Подключение…":"Повторное подключение "+attempt+"/"+reconnectLimit;
        record(message);
        try{
            live=device.connectGatt(context,false,new Callback(),BluetoothDevice.TRANSPORT_LE);
            if(live==null){fail("Нет подключения");return;}
            main.postDelayed(timeout,15000);changed.run();
        }catch(RuntimeException e){fail("Проверьте разрешения Bluetooth");}
    }
    void discard(){
        main.removeCallbacks(timeout);main.removeCallbacks(resume);
        generationId++;waitingMtu=portable=invalidIdentity=false;
        hardware=software="";info=null;
        BluetoothGatt old=live;live=null;ready=subscribed=false;
        operations.clear();values.clear();details.clear();current=null;activeChar=null;verifyKey=0;pending=null;
        model=JblProfile.model(advertised);brand=number=firmware=notice="";battery=-1;
        if(old!=null){
            try{old.disconnect();}catch(RuntimeException ignored){}
            try{old.close();}catch(RuntimeException ignored){}
        }
    }
    void close(){
        if(verifyKey!=0)lastWrite="Сеанс закрыт до подтверждения записи";
        if(wanted)record("Отключено");
        wanted=false;discard();message="Отключено";
    }
    void fail(String cause){
        boolean mayHaveWritten=verifyKey!=0;
        discard();message=cause;
        if(mayHaveWritten)lastWrite="Результат записи неизвестен. Прочитайте заново.";
        record(cause);
        if(wanted&&retry&&attempt<reconnectLimit&&attempt<5){
            int sec=Math.min(20,2<<attempt++);message+=" • повтор через "+sec+" с";main.postDelayed(resume,sec*1000L);
        }else wanted=false;
        changed.run();
    }
    void refresh(){
        if(!ready||current!=null||live==null)return;
        generationId++;ready=false;values.clear();details.clear();notice=brand=number=firmware=hardware=software="";battery=-1;
        invalidIdentity=false;info=null;
        message="Чтение параметров…";
        operations.add(new Step(READ,DIS,BRAND,0,0));
        operations.add(new Step(READ,DIS,MODEL,0,0));
        operations.add(new Step(READ,DIS,FW,0,0));
        operations.add(new Step(READ,DIS,HARDWARE,0,0));
        operations.add(new Step(READ,DIS,SOFTWARE,0,0));
        operations.add(new Step(READ,BATTERY,LEVEL,0,0));
        operations.add(new Step(IDENTIFY,PRO,null,0,0));next();changed.run();
    }
    static int match(String name,String number,String brand){
        int alias=model(name),reported=model(number);
        if(!brand.isEmpty()&&!brand.toUpperCase(Locale.ROOT).matches("^(JBL|HARMAN)([ ,.-].*)?$"))return 0;
        if(!number.isEmpty()&&reported==0)return 0;
        if(alias!=0&&reported!=0&&alias!=reported||!generation(name).isEmpty())return 0;
        return reported!=0?reported:alias;
    }
    void identify(){
        model=match(advertised,number,brand);
        boolean hasPro=live.getService(PRO)!=null;
        portable=live.getService(SERVICE)!=null;
        if(invalidIdentity||hasPro&&portable){
            notice="Противоречивые сведения об устройстве. Управление отключено.";model=0;return;
        }
        if(portable){
            model=0;
            if(JblProfile.model(advertised)>0||JblProfile.model(number)>0||
                (!brand.isEmpty()&&!brand.toUpperCase(Locale.ROOT).matches("^(JBL|HARMAN)([ ,.-].*)?$"))){
                notice="Не удалось подтвердить серию колонки";return;
            }
            if(!subscribed)operations.add(new Step(SUBSCRIBE,SERVICE,RX,0,0));
            operations.add(new Step(REQUEST,SERVICE,TX,INFO,0));
            return;
        }
        if(!hintModel.isEmpty()&&!generation(hintModel).isEmpty())model=0;
        if(model==0||!hasPro){notice="Доступны только стандартные данные Bluetooth";return;}
        if(direct(model)){
            if(model==2||model==3)operations.add(new Step(READ,PRO,SUPPLY,0,0));
            for(UUID id:new UUID[]{EQ,PRESET,VOLUME,AFS,LIMIT,DUCK,TWS,BASS})
                if(!BASS.equals(id)||model>=4)operations.add(new Step(READ,PRO,id,code(id),0));
        }else if(bus(model)){
            if(!subscribed)operations.add(new Step(SUBSCRIBE,PRO,BUS,0,0));
            if(firmware.isEmpty())queryStep(FIRMWARE);
            queryStep(STATUS);queryStep(PROGRAM);
            if(model<=11){queryStep(LED);queryStep(BOOST);queryStep(POWER);}
            else{queryStep(GAIN);queryStep(QUIET);queryStep(POLARITY);if(model==12)queryStep(DELAY);}
        }
    }
    void queryStep(int key){operations.add(new Step(REQUEST,PRO,BUS,key,0));}
    static UUID field(int key){return key==STATUS?EQ:key==PROGRAM?PRESET:key==-1?BASS:null;}
    boolean writable(int key){
        if(live==null||!ready||!values.containsKey(key)||current!=null||invalidIdentity)return false;
        if(portable){
            if(key!=CHANNEL||info==null||info.channel<0||!subscribed)return false;
            try{
                BluetoothGattService s=live.getService(SERVICE);
                BluetoothGattCharacteristic c=s==null?null:s.getCharacteristic(TX);
                return c!=null&&(c.getProperties()&(BluetoothGattCharacteristic.PROPERTY_WRITE|
                    BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))!=0;
            }catch(RuntimeException e){return false;}
        }
        if(model==0)return false;
        if(key!=STATUS&&key!=PROGRAM&&key!=LED&&key!=BOOST&&key!=POWER&&key!=-1&&key!=QUIET&&key!=DELAY)return false;
        try{
            BluetoothGattService s=live.getService(PRO);
            BluetoothGattCharacteristic c=s==null?null:s.getCharacteristic(bus(model)?BUS:field(key));
            return c!=null&&(c.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE)!=0&&
                (bus(model)?subscribed:(c.getProperties()&BluetoothGattCharacteristic.PROPERTY_READ)!=0);
        }catch(RuntimeException e){return false;}
    }
    void set(int key,int value){
        if(!writable(key))return;
        if(portable)channel(info.index,value);else setting(model,key,value);
        generationId++;lastWrite="";
        verifyKey=key;verifyValue=value;values.remove(key);notice="";ready=false;message="Запись с проверкой…";
        if(portable){
            operations.add(new Step(SET,SERVICE,TX,CHANNEL,value));
            operations.add(new Step(REQUEST,SERVICE,TX,CHANNEL,0));
        }else{
            operations.add(new Step(SET,PRO,direct(model)?field(key):BUS,key,value));
            if(direct(model))operations.add(new Step(READ,PRO,field(key),key,0));
            else queryStep(key);
        }
        next();changed.run();
    }
    void accept(Step op,byte[] data){
        if(op.service.equals(SERVICE)){
            if(op.key==VERSION){String fw=revision(data);if(!fw.isEmpty())firmware=fw;return;}
            Info received=parse(data);
            if(!agrees(received,advertised,number,hintModel)||info!=null&&
                (info.index!=received.index||!info.type.equals(received.type))){
                info=null;values.remove(CHANNEL);notice="Модель не подтверждена. Настройка каналов отключена.";
                if(verifyKey!=0)lastWrite="Канал не подтверждён";
                verifyKey=0;return;
            }
            info=received;
            if(info.battery>=0)battery=info.battery;
            if(info.channel>=0)values.put(CHANNEL,info.channel);
            confirmValue(CHANNEL,info.channel);
            if(op.key==INFO&&firmware.isEmpty())operations.add(new Step(REQUEST,SERVICE,TX,VERSION,0));
            return;
        }
        if(op.id.equals(HARDWARE)){hardware=text(data);return;}
        if(op.id.equals(SOFTWARE)){software=text(data);return;}
        if((op.id.equals(BRAND)||op.id.equals(MODEL))&&data.length>0&&text(data).isEmpty())invalidIdentity=true;
        if(op.id.equals(BRAND)){brand=text(data);return;}
        if(op.id.equals(MODEL)){number=text(data);return;}
        if(op.id.equals(FW)||op.key==FIRMWARE){firmware=text(data);return;}
        if(op.id.equals(LEVEL)){battery=BatteryRead.parse(data);return;}
        if(op.key==0){String s=describe(model,op.id,data);if(!s.isEmpty())details.put(op.id,s);return;}
        int value=scalar(model,op.key,data);
        if(value>=0)values.put(op.key,value);
        confirmValue(op.key,value);
    }
    void confirmValue(int key,int value){
        if(key==verifyKey){
            notice=value==verifyValue?"Колонка подтвердила настройку":"Не совпало при повторном чтении";
            lastWrite=notice;record(notice);verifyKey=0;
        }
    }
    void finishStep(){main.removeCallbacks(timeout);current=null;activeChar=null;next();}
    void next(){
        try{
            while(live!=null&&!operations.isEmpty()){
                Step op=operations.remove();
                if(op.kind==IDENTIFY){identify();continue;}
                BluetoothGattService service=live.getService(op.service);
                BluetoothGattCharacteristic c=service==null?null:service.getCharacteristic(op.id);
                if(c==null)continue;
                current=op;activeChar=c;pending=null;writeDone=awaitingNotice=false;
                boolean ok=false;
                if(op.kind==READ){
                    if((c.getProperties()&BluetoothGattCharacteristic.PROPERTY_READ)!=0)ok=live.readCharacteristic(c);
                }else if(op.kind==SUBSCRIBE){
                    BluetoothGattDescriptor d=c.getDescriptor(CCC);
                    if(d!=null&&(c.getProperties()&(BluetoothGattCharacteristic.PROPERTY_NOTIFY|BluetoothGattCharacteristic.PROPERTY_INDICATE))!=0&&live.setCharacteristicNotification(c,true))
                        ok=subscribe(live,d);
                }else if(op.kind==SET||subscribed){
                    awaitingNotice=op.kind==REQUEST;
                    byte[] data;
                    if(SERVICE.equals(op.service)){
                        data=op.kind==SET?channel(info.index,op.value):request(op.key);
                    }else data=op.kind==SET?setting(model,op.key,op.value):query(model,op.key);
                    ok=write(live,c,data,op.kind==REQUEST||SERVICE.equals(op.service));
                }
                if(ok){main.postDelayed(timeout,op.kind==REQUEST?3200:6500);return;}
                current=null;activeChar=null;
                if(op.kind==REQUEST)notice="Система не приняла запрос";
                if(op.kind==SUBSCRIBE)notice="Уведомления DSP недоступны";
                if(op.kind==SET){operations.clear();lastWrite=notice="Команда не принята Android";verifyKey=0;}
            }
            if(live!=null){
                if(verifyKey!=0){lastWrite=notice="Ответ не подтверждён";verifyKey=0;}
                ready=true;message="Подключено";record(values.size()+" настроек • "+details.size()+" показаний");changed.run();
                BluetoothGatt session=live;
                main.postDelayed(()->{if(live==session&&ready)attempt=0;},30000);
            }
        }catch(RuntimeException e){fail("Bluetooth недоступен");}
    }
    @SuppressWarnings("deprecation")
    static boolean subscribe(BluetoothGatt g,BluetoothGattDescriptor d){
        byte[] v=(d.getCharacteristic().getProperties()&BluetoothGattCharacteristic.PROPERTY_NOTIFY)!=0?
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE:BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
        if(Build.VERSION.SDK_INT>=33)return g.writeDescriptor(d,v)==BluetoothStatusCodes.SUCCESS;
        return d.setValue(v)&&g.writeDescriptor(d);
    }
    @SuppressWarnings("deprecation")
    static boolean write(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data,boolean allowNoResponse){
        int type=BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
        if((c.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE)==0){
            if(!allowNoResponse||(c.getProperties()&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)==0)return false;
            type=BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        }
        if(Build.VERSION.SDK_INT>=33)return g.writeCharacteristic(c,data,type)==BluetoothStatusCodes.SUCCESS;
        c.setWriteType(type);return c.setValue(data)&&g.writeCharacteristic(c);
    }
    final class Callback extends BluetoothGattCallback {
        void post(BluetoothGatt g,Runnable r){main.post(()->{
            if(live!=g||!wanted)return;
            try{r.run();}catch(RuntimeException e){fail("Связь прервана");}
        });}
        public void onConnectionStateChange(BluetoothGatt g,int status,int state){
            post(g,()->{
                if(status!=0||state==BluetoothProfile.STATE_DISCONNECTED)fail("Связь потеряна");
                else if(state==BluetoothProfile.STATE_CONNECTED&&!waitingMtu&&current==null&&!ready){
                    main.removeCallbacks(timeout);
                    if((!hintModel.isEmpty()||!generation(advertised).isEmpty())&&g.requestMtu(185)){
                        waitingMtu=true;main.postDelayed(timeout,3500);
                    }else discover();
                }
            });
        }
        public void onMtuChanged(BluetoothGatt g,int mtu,int status){post(g,()->{if(waitingMtu)discover();});}
        public void onServicesDiscovered(BluetoothGatt g,int status){
            post(g,()->{
                if(status!=0){fail("Сервисы недоступны");return;}
                if(current!=null)return;
                main.removeCallbacks(timeout);ready=true;refresh();
            });
        }
        @SuppressWarnings("deprecation")
        public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,int status){
            if(Build.VERSION.SDK_INT<33)onCharacteristicRead(g,c,c.getValue(),status);
        }
        public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data,int status){
            byte[] copy=data==null?null:data.clone();
            post(g,()->{
                if(current==null||current.kind!=READ||c!=activeChar)return;
                if(status==0&&copy!=null)accept(current,copy);
                else if(status!=0){
                    if(MODEL.equals(c.getUuid())||BRAND.equals(c.getUuid()))invalidIdentity=true;
                    notice="Доступ к части полей ограничен. Проверьте сопряжение.";
                }
                finishStep();
            });
        }
        public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int status){
            post(g,()->{
                if(current==null||current.kind!=SUBSCRIBE||d.getCharacteristic()!=activeChar||!CCC.equals(d.getUuid()))return;
                subscribed=status==0;if(!subscribed)notice="Доступ к DSP не разрешён";
                finishStep();
            });
        }
        public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int status){
            post(g,()->{
                if(current==null||activeChar!=c||current.kind!=REQUEST&&current.kind!=SET)return;
                if(status!=0){
                    notice="Колонка отклонила запрос";if(verifyKey!=0)lastWrite=notice;
                    if(current.kind==SET||status==5||status==15)operations.clear();
                    verifyKey=0;finishStep();return;
                }
                writeDone=true;
                if(awaitingNotice&&pending==null)return;
                if(awaitingNotice)accept(current,pending);
                finishStep();
            });
        }
        @SuppressWarnings("deprecation")
        public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){
            if(Build.VERSION.SDK_INT<33)onCharacteristicChanged(g,c,c.getValue());
        }
        public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data){
            if(data==null)return;byte[] copy=data.clone();
            post(g,()->{
                if(current==null||current.kind!=REQUEST)return;
                byte[] value;
                if(SERVICE.equals(current.service)){
                    BluetoothGattService s=live.getService(SERVICE);
                    if(s==null||c!=s.getCharacteristic(RX))return;
                    value=payload(copy,current.key);
                }else{
                    if(c!=activeChar)return;
                    value=response(copy,current.key);
                }
                if(value==null)return;
                if(!writeDone){pending=value;return;}
                accept(current,value);finishStep();
            });
        }
    }
}
