package ru.atlas.one;
import android.app.*;
import android.content.*;
import android.hardware.usb.*;
import android.os.*;
import android.text.*;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import ru.tools.FieldDialog;

/** Explicit CDC ACM terminal, 8N1. No automatic send, firmware operations or reconnection. */
final class UsbConsole {
    static final int[] RATES={9600,19200,38400,57600,115200,230400};
    static byte[] config(int rate){
        for(int n:RATES)if(rate==n)return ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN).putInt(rate)
            .put((byte)0).put((byte)0).put((byte)8).array();
        throw new IllegalArgumentException("Недопустимая скорость");
    }
    static String key(UsbDevice d){return "baud."+d.getVendorId()+"."+d.getProductId();}
    static final class Port {
        UsbInterface ctrl,data;
        UsbEndpoint in,out;
        Port(UsbDevice device)throws IOException{
            for(int i=0;i<device.getInterfaceCount();i++){
                UsbInterface x=device.getInterface(i);
                if(x.getInterfaceClass()==UsbConstants.USB_CLASS_COMM&&x.getInterfaceSubclass()==2){
                    if(ctrl!=null)throw new IOException("Несколько портов CDC");
                    ctrl=x;
                }
                if(x.getInterfaceClass()==UsbConstants.USB_CLASS_CDC_DATA){
                    if(data!=null)throw new IOException("Несколько каналов данных");
                    data=x;
                    for(int j=0;j<x.getEndpointCount();j++){
                        UsbEndpoint ep=x.getEndpoint(j);
                        if(ep.getType()!=UsbConstants.USB_ENDPOINT_XFER_BULK)continue;
                        if(ep.getDirection()==UsbConstants.USB_DIR_IN)in=ep;else out=ep;
                    }
                }
            }
            if(ctrl==null||in==null||out==null)throw new IOException("Требуется один последовательный порт USB CDC ACM");
        }
    }
    private final Hub host;
    private final UsbManager usb;
    private final String grant="ru.atlas.one.CDC."+UUID.randomUUID();
    private final SharedPreferences prefs;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean registered;
    private UsbDevice current;
    private AlertDialog screen;
    private Future<?> running;
    private volatile int generation;
    UsbConsole(Hub h){host=h;usb=h.getSystemService(UsbManager.class);prefs=h.getSharedPreferences("cdc",0);}
    private final BroadcastReceiver events=new BroadcastReceiver(){
        public void onReceive(Context c,Intent intent){
            if(current==null)return;
            if(UsbManager.ACTION_USB_DEVICE_DETACHED.equals(intent.getAction())){
                if(!usb.getDeviceList().containsKey(current.getDeviceName())){stop();host.message("Устройство отключено");}
            }else if(grant.equals(intent.getAction())&&screen==null){
                if(!usb.hasPermission(current)){stop();host.message("Доступ к USB отклонён");return;}
                rates(current);
            }
        }
    };
    void stop(){
        generation++;
        handler.removeCallbacksAndMessages(null);
        if(registered){host.unregisterReceiver(events);registered=false;}
        if(running!=null){running.cancel(true);running=null;}
        current=null;
        if(screen!=null){screen.setOnDismissListener(null);screen.dismiss();screen=null;}
    }
    void open(){
        stop();
        if(usb==null){host.message("USB Host недоступен");return;}
        List<UsbDevice> devices=new ArrayList<>();List<String> labels=new ArrayList<>();
        for(UsbDevice d:usb.getDeviceList().values())try{
            new Port(d);devices.add(d);
            labels.add(String.format(Locale.ROOT,"CDC • %04X:%04X  № %d",d.getVendorId(),d.getProductId(),d.getDeviceId()));
        }catch(IOException skip){/* Reject unsupported USB classes. */}
        if(devices.isEmpty()){host.report("USB-терминал","Подключите Arduino или ESP с одним портом USB CDC ACM через OTG. Переходники CH340, FTDI и CP210x требуют других драйверов.");return;}
        new FieldDialog(host).setTitle("Порт USB • 8N1").setItems(labels.toArray(new String[0]),(dialog,i)->{
            try{
                current=devices.get(i);
                IntentFilter f=new IntentFilter(grant);f.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
                if(Build.VERSION.SDK_INT>=33)host.registerReceiver(events,f,Context.RECEIVER_NOT_EXPORTED);
                else host.registerReceiver(events,f);
                registered=true;
                if(usb.hasPermission(current))rates(current);
                else usb.requestPermission(current,PendingIntent.getBroadcast(host,37,new Intent(grant).setPackage(host.getPackageName()),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_ONE_SHOT));
            }catch(RuntimeException denied){stop();host.message("Не удалось открыть USB");}
        }).show();
    }
    private void rates(UsbDevice device){
        int last=prefs.getInt(key(device),115200);
        String[] options=new String[RATES.length];
        for(int i=0;i<options.length;i++)options[i]=RATES[i]+" бод"+(RATES[i]==last?" • выбрано":"");
        screen=new FieldDialog(host).setTitle("Скорость порта").setItems(options,(d,i)->{
            if(device==current)connect(device,RATES[i]);
        }).setOnCancelListener(d->stop()).show();
    }
    static byte[] line(String text){
        if(text.isEmpty()||text.length()>512||text.matches("(?s).*\\p{Cc}.*"))throw new IllegalArgumentException("Одна строка до 512 знаков");
        return (text+"\n").getBytes(StandardCharsets.UTF_8);
    }
    private void connect(UsbDevice device,int rate){
        int id=++generation;
        ArrayBlockingQueue<byte[]> tx=new ArrayBlockingQueue<>(4);
        LinearLayout box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);
        TextView log=new TextView(host);log.setTextColor(0xff263247);log.setTextIsSelectable(true);log.setLines(9);log.setGravity(android.view.Gravity.BOTTOM);log.setMovementMethod(new android.text.method.ScrollingMovementMethod());log.setText("Открываем порт…");box.addView(log);
        EditText input=new EditText(host);input.setSingleLine();input.setSaveEnabled(false);input.setHint("Команда UTF-8 + LF");box.addView(input);
        Button send=new Button(host);send.setText("Отправить");send.setEnabled(false);box.addView(send);
        send.setOnClickListener(v->{try{
            if(tx.offer(line(input.getText().toString())))input.setText("");else host.message("Очередь заполнена");
        }catch(IllegalArgumentException bad){host.message(bad.getMessage());}});
        screen=new FieldDialog(host).setTitle("USB • "+rate+" бод").setView(box).setNegativeButton("Отключить",null).show();
        screen.setOnDismissListener(d->{if(generation==id)stop();});
        running=host.pool.submit(()->{
            UsbDeviceConnection conn=null;
            try{
                Port p=new Port(device);
                conn=usb.openDevice(device);
                if(conn==null||!conn.claimInterface(p.ctrl,false)||!conn.claimInterface(p.data,false))throw new IOException();
                if(conn.controlTransfer(0x21,0x20,0,p.ctrl.getId(),config(rate),7,500)!=7)throw new IOException();
                handler.post(()->{if(id==generation){log.setText("");send.setEnabled(true);prefs.edit().putInt(key(device),rate).apply();}});
                byte[] rx=new byte[Math.max(512,p.in.getMaxPacketSize())];
                ByteBuffer bytes=ByteBuffer.allocate(rx.length+4);CharBuffer chars=CharBuffer.allocate(bytes.capacity());
                java.nio.charset.CharsetDecoder decoder=StandardCharsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE);
                StringBuilder history=new StringBuilder();
                long last=0;boolean dirty=false;
                while(id==generation&&!Thread.currentThread().isInterrupted()){
                    byte[] cmd=tx.poll();
                    if(cmd!=null&&id==generation&&conn.bulkTransfer(p.out,cmd,cmd.length,500)!=cmd.length)throw new IOException();
                    int count=conn.bulkTransfer(p.in,rx,rx.length,120);
                    if(count>0){
                        bytes.put(rx,0,count).flip();chars.clear();decoder.decode(bytes,chars,false);bytes.compact();chars.flip();history.append(chars);
                        if(history.length()>4096)history.delete(0,history.length()-4096);
                        dirty=true;
                    }else if(!usb.getDeviceList().containsKey(device.getDeviceName()))throw new IOException();
                    else Thread.sleep(15);
                    if(dirty&&SystemClock.elapsedRealtime()-last>=120){
                        String text=history.toString();last=SystemClock.elapsedRealtime();dirty=false;
                        handler.post(()->{if(id==generation)log.setText(text);});
                    }
                }
            }catch(InterruptedException stop){Thread.currentThread().interrupt();}
            catch(IOException|RuntimeException failure){handler.post(()->{if(id==generation){stop();host.message("Порт недоступен или устройство отключено");}});}
            finally{tx.clear();if(conn!=null)conn.close();}
        });
    }
}
