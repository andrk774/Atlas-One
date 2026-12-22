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
    final boolean power,wifi;
    final Boolean bluetooth,audio;

    RuleSignal(int battery,boolean power,boolean wifi,Boolean bluetooth,Boolean audio){
        this.battery=battery;this.power=power;this.wifi=wifi;this.bluetooth=bluetooth;this.audio=audio;
    }
    static boolean permission(Context c){
        return Build.VERSION.SDK_INT<31||c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;
    }
    static RuleSignal read(Context c,boolean needBluetooth){
        BatteryManager bm=c.getSystemService(BatteryManager.class);
        ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
        NetworkCapabilities net=cm.getNetworkCapabilities(cm.getActiveNetwork());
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
        int charge=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return new RuleSignal(charge>=0&&charge<=100?charge:-1,bm.isCharging(),
            net!=null&&net.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),enabled,connected);
    }
    Boolean condition(int type){
        switch(type){
            case 3:return battery<0||battery>100?null:battery>=50;
            case 5:return bluetooth;
            case 6:return bluetooth==null?null:!bluetooth;
            case 7:return audio;
            case 8:return !wifi;
            default:return RulesPage.matches(type,wifi,power,battery);
        }
    }
    // An unavailable sensor is never interpreted as a disconnection.
    Boolean active(RuleFile rule){
        switch(rule.when){
            case RuleFile.LOW:return battery<0?null:battery<=rule.parameter;
            case RuleFile.HIGH:return battery<0?null:battery>=rule.parameter;
            case RuleFile.JOIN:return wifi;
            case RuleFile.LEAVE:return !wifi;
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
