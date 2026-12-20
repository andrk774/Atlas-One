package ru.volna;

import android.bluetooth.*;
import android.content.Context;
import android.os.*;
import java.util.UUID;
import java.util.function.Consumer;

/** A single, explicit read of the standard BLE Battery Service. No scanning or pairing. */
final class BatteryRead extends BluetoothGattCallback {
    static final UUID SERVICE=UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb");
    static final UUID LEVEL=UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb");
    private final Handler ui=new Handler(Looper.getMainLooper());
    private BluetoothGatt active;
    private Consumer<Integer> reply;
    static int parse(byte[] data){
        return data!=null&&data.length==1&&(data[0]&255)<=100?(data[0]&255):-1;
    }
    void read(Context ctx,String address,Consumer<Integer> reply){
        close();this.reply=reply;
        try{
            BluetoothDevice device=ctx.getSystemService(BluetoothManager.class).getAdapter().getRemoteDevice(address);
            if(device.getBondState()!=BluetoothDevice.BOND_BONDED)throw new IllegalStateException();
            active=device.connectGatt(ctx.getApplicationContext(),false,this,BluetoothDevice.TRANSPORT_LE);
            if(active==null)throw new IllegalStateException();
            ui.postDelayed(()->finish(-1),9000);
        }catch(RuntimeException ex){finish(-1);}
    }
    private void run(BluetoothGatt g,Runnable action){
        ui.post(()->{
            if(g!=active)return;
            try{action.run();}catch(RuntimeException ex){finish(-1);}
        });
    }
    @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){
        run(g,()->{
            if(status!=BluetoothGatt.GATT_SUCCESS||state==BluetoothProfile.STATE_DISCONNECTED)finish(-1);
            else if(state==BluetoothProfile.STATE_CONNECTED&&!g.discoverServices())finish(-1);
        });
    }
    @Override public void onServicesDiscovered(BluetoothGatt g,int status){
        run(g,()->{
            BluetoothGattService s=g.getService(SERVICE);
            BluetoothGattCharacteristic c=s==null?null:s.getCharacteristic(LEVEL);
            if(status!=BluetoothGatt.GATT_SUCCESS||c==null||(c.getProperties()&BluetoothGattCharacteristic.PROPERTY_READ)==0
                ||!g.readCharacteristic(c))finish(-1);
        });
    }
    // Android 8–12 only provide the original callback and characteristic value.
    @Override @SuppressWarnings("deprecation")
    public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,int status){
        if(Build.VERSION.SDK_INT>=33)return;
        onCharacteristicRead(g,c,c.getValue(),status);
    }
    @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data,int status){
        int value=LEVEL.equals(c.getUuid())&&status==BluetoothGatt.GATT_SUCCESS?parse(data):-1;
        run(g,()->finish(value));
    }
    private void finish(int level){
        Consumer<Integer> cb=reply;close();if(cb!=null)cb.accept(level);
    }
    boolean busy(){return active!=null;}
    void close(){
        ui.removeCallbacksAndMessages(null);reply=null;
        BluetoothGatt g=active;active=null;
        if(g!=null)try{g.close();}catch(RuntimeException ignored){}
    }
}
