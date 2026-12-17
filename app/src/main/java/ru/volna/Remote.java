package ru.volna;

import android.app.*;
import android.bluetooth.*;
import android.os.*;
import android.widget.*;
import java.util.*;
import java.io.*;

final class Remote implements Closeable {
    static final UUID ID=UUID.fromString("542b3ada-a2f4-425b-9fd3-799bce59571e");
    volatile BluetoothSocket socket;
    volatile BluetoothServerSocket server;
    volatile boolean closed;
    static BluetoothAdapter adapter(Screen s){
        if(Build.VERSION.SDK_INT>=31&&s.checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=0){
            s.requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"},70);
            s.hint("Разрешите подключение и повторите");return null;
        }
        BluetoothManager manager=s.getSystemService(BluetoothManager.class);
        BluetoothAdapter a=manager==null?null:manager.getAdapter();
        if(a==null||!a.isEnabled()){s.hint("Включите Bluetooth и выполните сопряжение");return null;}
        return a;
    }
    void receive(Player p){
        BluetoothAdapter a=adapter(p);if(a==null)return;
        p.hint("Ожидание пульта • 60 секунд");
        new Thread(()->{
            try{
                server=a.listenUsingRfcommWithServiceRecord("Volna",ID);if(closed)return;
                socket=server.accept(60000);server.close();if(closed)return;
                p.runOnUiThread(()->{
                    if(closed||p.isDestroyed())return;
                    new ru.tools.FieldDialog(p).setTitle("Разрешить управление плеером?").setMessage(socket.getRemoteDevice().getName())
                        .setPositiveButton("Разрешить",(d,i)->new Thread(()->listen(p)).start())
                        .setNegativeButton("Отмена",(d,i)->close()).setOnCancelListener(d->close()).show();
                });
            }catch(Exception ex){if(!closed)p.runOnUiThread(()->p.hint("Пульт не подключён"));close();}
            finally{if(closed)close();}
        }).start();
    }
    void listen(Player p){
        try{
            InputStream in=socket.getInputStream();
            while(!closed){
                int cmd=in.read();if(cmd<0)break;
                p.runOnUiThread(()->{
                    if(closed||p.player==null||p.background||p.panel.locked)return;
                    if(cmd==0)p.toggle.performClick();
                    else if(cmd==1||cmd==2)p.jump(cmd==1?-10000:10000);
                    else if(cmd==3||cmd==4)p.getSystemService(android.media.AudioManager.class).adjustStreamVolume(3,cmd==3?-1:1,1);
                });
            }
        }catch(Exception ignored){}finally{close();}
    }
    void phone(Home h){
        BluetoothAdapter a=adapter(h);if(a==null)return;
        List<BluetoothDevice> devices=new ArrayList<>(a.getBondedDevices());
        if(devices.isEmpty()){h.hint("Сначала выполните сопряжение в настройках Android");return;}
        h.choose("Выберите телевизор",devices.stream().map(BluetoothDevice::getName).toArray(String[]::new),n->new Thread(()->{
            try{
                socket=devices.get(n).createRfcommSocketToServiceRecord(ID);socket.connect();
                h.runOnUiThread(()->{
                    if(h.isDestroyed()){close();return;}
                    LinearLayout l=h.box(false);String[] labels={"Пуск / Пауза","−10 секунд","+10 секунд","Тише","Громче"};
                    for(int i=0;i<labels.length;i++){
                        final int cmd=i;
                        l.addView(h.button(labels[i],i==0,v->new Thread(()->{
                            try{socket.getOutputStream().write(cmd);}catch(Exception e){h.runOnUiThread(()->h.hint("Соединение закрыто"));}
                        }).start()),-1,-2);
                    }
                    new ru.tools.FieldDialog(h).setTitle("Пульт • Bluetooth").setView(l).setOnDismissListener(d->close()).show();
                });
            }catch(Exception e){h.runOnUiThread(()->h.hint("Включите приём пульта в меню плеера на ТВ"));close();}
        }).start());
    }
    public void close(){closed=true;try{if(server!=null)server.close();}catch(Exception ignored){}try{if(socket!=null)socket.close();}catch(Exception ignored){}}
}
