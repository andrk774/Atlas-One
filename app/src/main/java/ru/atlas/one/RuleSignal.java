package ru.atlas.one;

import android.Manifest;
import android.bluetooth.*;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.*;
import android.os.*;
import java.time.*;

/** A single observation is used for both the trigger and its condition. */
final class RuleSignal {
    final int battery;
    final Boolean power,wifi,bluetooth,audio;

    RuleSignal(int battery,Boolean power,Boolean wifi,Boolean bluetooth,Boolean audio){
        this.battery=battery;this.power=power;this.wifi=wifi;this.bluetooth=bluetooth;this.audio=audio;
    }
    static boolean permission(Context c){
        return Build.VERSION.SDK_INT<31||c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;
    }
    static RuleSignal read(Context c,boolean needBluetooth){
        BatteryManager bm=c.getSystemService(BatteryManager.class);
        ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
        Boolean wifi=null;
        try{
            Network network=cm.getActiveNetwork();
            if(network!=null){
                NetworkCapabilities net=cm.getNetworkCapabilities(network);
                if(network.equals(cm.getActiveNetwork()))wifi=wifi(net);
            }
        }catch(RuntimeException unavailable){/* Network changed or access was revoked. */}
        Boolean enabled=null,connected=null;
        if(needBluetooth&&permission(c)){
            try{
                BluetoothManager manager=c.getSystemService(BluetoothManager.class);
                BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
                if(adapter!=null){
                    int state=adapter.getState();
                    if(state==BluetoothAdapter.STATE_OFF){enabled=false;connected=false;}
                    else if(state==BluetoothAdapter.STATE_ON){
                        enabled=true;int profile=adapter.getProfileConnectionState(BluetoothProfile.A2DP);
                        if(profile==BluetoothProfile.STATE_CONNECTED||profile==BluetoothProfile.STATE_DISCONNECTED)
                            connected=profile==BluetoothProfile.STATE_CONNECTED;
                    }
                }
            }catch(RuntimeException unavailable){/* Permission changed or adapter unavailable. */}
        }
        int charge=-1;
        Boolean power=null;
        try{
            charge=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            power=bm.isCharging();
        }catch(RuntimeException unavailable){/* Missing readings remain unknown. */}
        return new RuleSignal(charge>=0&&charge<=100?charge:-1,power,wifi,enabled,connected);
    }
    static Boolean wifi(NetworkCapabilities net){
        if(net==null)return null;
        return transport(net.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
            net.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
            net.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)||net.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
    }
    static Boolean transport(boolean vpn,boolean wifi,boolean other){
        if(vpn||wifi==other)return null;
        return wifi;
    }
    Boolean condition(int type){
        switch(type){
            case 0:return true;
            case 1:return wifi;
            case 2:return power;
            case 3:return battery<0||battery>100?null:battery>=50;
            case 4:return Boolean.FALSE.equals(wifi)||Boolean.FALSE.equals(power)?Boolean.FALSE:
                    wifi==null||power==null?null:Boolean.TRUE;
            case 5:return bluetooth;
            case 6:return bluetooth==null?null:!bluetooth;
            case 7:return audio;
            case 8:return wifi==null?null:!wifi;
            case 9:return battery<0||battery>100?null:battery>50;
            default:return false;
        }
    }
    static String label(Boolean value){return value==null?"нет данных":value?"да":"нет";}
    String inputs(){
        return "Wi-Fi · "+label(wifi)+"   Зарядка · "+label(power)+"   Заряд · "+
                (battery<0?"нет данных":battery+"%")+"\nBluetooth · "+label(bluetooth)+"   A2DP · "+label(audio);
    }
    // An unavailable sensor is never interpreted as a disconnection.
    Boolean active(RuleFile rule){
        switch(rule.when){
            case RuleFile.LOW:return battery<0?null:battery<=rule.parameter;
            case RuleFile.HIGH:return battery<0?null:battery>=rule.parameter;
            case RuleFile.JOIN:return wifi;
            case RuleFile.LEAVE:return wifi==null?null:!wifi;
            case RuleFile.BT_ON:return bluetooth;
            case RuleFile.BT_OFF:return bluetooth==null?null:!bluetooth;
            case RuleFile.AUDIO:return audio;
            case RuleFile.AUDIO_OFF:return audio==null?null:!audio;
            default:return null;
        }
    }
    /** Day of the most recent local scheduled time. Handles a delayed check after midnight. */
    static long day(long now,ZoneId zone,int minute){
        ZonedDateTime local=Instant.ofEpochMilli(now).atZone(zone);
        LocalDate date=local.toLocalDate();
        ZonedDateTime due=date.atTime(minute/60,minute%60).atZone(zone);
        return (local.isBefore(due)?date.minusDays(1):date).toEpochDay();
    }
}
