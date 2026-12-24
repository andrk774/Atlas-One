package ru.volna;

import android.bluetooth.*;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** Serial GATT transaction for an explicitly selected strip. No background discovery. */
final class LedBle extends BluetoothGattCallback {
    static final String ELK="ELK-BLEDOM",TRI="Triones";
    static final int APPLY=0,ON=1,OFF=2;
    private final BlockingQueue<Integer> events=new ArrayBlockingQueue<>(8);
    private volatile boolean disconnected;
    private LedBle(){}
    static String profile(String addr){return addr.split("/",2)[0];}
    static boolean valid(String addr){
        String[] parts=addr.split("/",-1);
        return parts.length==2&&(ELK.equals(parts[0])||TRI.equals(parts[0]))&&BluetoothAdapter.checkBluetoothAddress(parts[1]);
    }
    private static byte[] frame(int... bytes){
        byte[] b=new byte[bytes.length];for(int i=0;i<b.length;i++)b[i]=(byte)bytes[i];return b;
    }
    static List<byte[]> commands(String profile,int task,LightScene scene){
        if(task<APPLY||task>OFF)throw new IllegalArgumentException();
        List<byte[]> frames=new ArrayList<>();
        boolean elk=profile.equals(ELK);
        if(!elk&&!profile.equals(TRI))throw new IllegalArgumentException();
        boolean on=task!=OFF;
        frames.add(elk?frame(126,0,4,on?240:0,0,on?1:0,255,0,239):frame(204,on?35:36,51));
        if(task==APPLY){
            if(scene.fx!=0)throw new IllegalArgumentException("Только ровный свет");
            int r=Color.red(scene.rgb),g=Color.green(scene.rgb),b=Color.blue(scene.rgb);
            if(elk){
                frames.add(frame(126,0,5,3,r,g,b,0,239));
                frames.add(frame(126,0,1,scene.level,0,0,0,0,239));
            }else{
                float f=scene.level/100f;
                frames.add(frame(86,Math.round(f*r),Math.round(f*g),Math.round(f*b),0,240,170));
            }
        }
        return frames;
    }
    @Override public void onConnectionStateChange(BluetoothGatt g,int result,int state){
        if(state==BluetoothProfile.STATE_DISCONNECTED||result!=0)disconnected=true;
        if(state==BluetoothProfile.STATE_CONNECTED||state==BluetoothProfile.STATE_DISCONNECTED||result!=0)
            events.offer(result==0&&state==BluetoothProfile.STATE_CONNECTED?1:-1);
    }
    @Override public void onServicesDiscovered(BluetoothGatt g,int status){events.offer(status==0?2:-1);}
    @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int status){events.offer(status==0?3:-1);}
    private void next(int step,int seconds)throws Exception{
        if(!Integer.valueOf(step).equals(events.poll(seconds,TimeUnit.SECONDS))||disconnected)throw new IOException("Нет ответа Bluetooth");
    }
    static void send(Context c,String addr,int task,LightScene scene,java.util.function.Consumer<String> progress)throws Exception{
        if(!valid(addr))throw new IOException("Неверный адрес");
        BleQueue.submit(addr.split("/")[1],ticket->{
            BluetoothManager manager=c.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
            if(adapter==null||!adapter.isEnabled()){ticket.invalidate();throw new IOException("Включите Bluetooth");}
            android.content.BroadcastReceiver changes=new android.content.BroadcastReceiver(){
                @Override public void onReceive(Context context,android.content.Intent event){
                    if(event.getIntExtra(BluetoothAdapter.EXTRA_STATE,-1)!=BluetoothAdapter.STATE_ON)ticket.invalidate();
                }
            };
            android.content.IntentFilter states=new android.content.IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
            if(Build.VERSION.SDK_INT>=33)c.registerReceiver(changes,states,Context.RECEIVER_EXPORTED);
            else c.registerReceiver(changes,states);
            try{
                boolean[] started={false};
                for(int attempt=0;;attempt++){
                    ticket.check();
                    try{transmit(c,addr,task,scene,progress,ticket,started);return;}
                    catch(IOException failed){
                        if(!adapter.isEnabled()){ticket.invalidate();throw failed;}
                        if(attempt>0||started[0]||!"Нет ответа Bluetooth".equals(failed.getMessage()))throw failed;
                        progress.accept("Bluetooth • повтор подключения");Thread.sleep(400);
                    }
                }
            }finally{c.unregisterReceiver(changes);}
        });
    }
    private static void transmit(Context c,String addr,int task,LightScene scene,java.util.function.Consumer<String> progress,
                                 BleQueue.Ticket ticket,boolean[] started)throws Exception{
        String kind=profile(addr);
        List<byte[]> frames=commands(kind,task,scene);
        BluetoothManager m=c.getSystemService(BluetoothManager.class);
        BluetoothAdapter a=m==null?null:m.getAdapter();
        if(a==null||!a.isEnabled())throw new IOException("Включите Bluetooth");
        LedBle cb=new LedBle();
        progress.accept("Bluetooth • подключение");
        BluetoothGatt g=a.getRemoteDevice(addr.split("/")[1]).connectGatt(c,false,cb,BluetoothDevice.TRANSPORT_LE);
        if(g==null)throw new IOException("Нет соединения");
        try{
            cb.next(1,9);progress.accept("Bluetooth • проверка профиля "+kind);
            if(!g.discoverServices())throw new IOException("Нет служб");
            cb.next(2,6);
            UUID id=UUID.fromString("0000"+(ELK.equals(kind)?"fff3":"ffd9")+"-0000-1000-8000-00805f9b34fb");
            BluetoothGattCharacteristic out=null;
            for(BluetoothGattService svc:g.getServices()){
                if(ELK.equals(kind)&&!svc.getUuid().toString().startsWith("0000fff0-"))continue;
                if(svc.getCharacteristic(id)!=null){out=svc.getCharacteristic(id);break;}
            }
            if(out==null)throw new IOException("Профиль не подходит");
            int properties=out.getProperties();
            int mode=(properties&BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)!=0?
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE:BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
            if((properties&(BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))==0)
                throw new IOException("Запись не поддерживается");
            progress.accept("Bluetooth • профиль проверен, отправка команд");
            for(int i=0;i<frames.size();i++){
                if(i!=0)Thread.sleep(320);
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                if(cb.disconnected)throw new IOException("Потеряно соединение");
                ticket.check();
                if(!a.isEnabled()){ticket.invalidate();throw new IOException("Bluetooth выключен");}
                started[0]=true;
                boolean sent=ru.tools.Platform.send(g,out,frames.get(i),mode);
                if(!sent)throw new IOException("Команда отклонена");
                cb.next(3,4);
            }
        }finally{
            try{g.disconnect();}finally{g.close();}
        }
    }
}
