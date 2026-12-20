package ru.tools;

import android.app.AppOpsManager;
import android.bluetooth.*;
import android.content.Context;
import android.content.pm.PermissionInfo;
import android.media.MediaRecorder;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;

/** API 26 is the lower bound. Keep legacy overloads out of the modern branches. */
public final class Platform {
    private Platform(){}
    public static MediaRecorder recorder(Context c){
        return Build.VERSION.SDK_INT>=31?new MediaRecorder(c):olderRecorder();
    }
    @SuppressWarnings("deprecation")
    private static MediaRecorder olderRecorder(){return new MediaRecorder();}
    public static boolean send(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data,int mode){
        if(Build.VERSION.SDK_INT>=33)return g.writeCharacteristic(c,data,mode)==0;
        return legacySend(g,c,data,mode);
    }
    @SuppressWarnings("deprecation")
    private static boolean legacySend(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data,int mode){
        c.setWriteType(mode);
        return c.setValue(data)&&g.writeCharacteristic(c);
    }
    public static boolean subscribe(BluetoothGatt g,BluetoothGattDescriptor d,byte[] data){
        return Build.VERSION.SDK_INT>=33?g.writeDescriptor(d,data)==0:legacyDescriptor(g,d,data);
    }
    @SuppressWarnings("deprecation")
    private static boolean legacyDescriptor(BluetoothGatt g,BluetoothGattDescriptor d,byte[] data){
        return d.setValue(data)&&g.writeDescriptor(d);
    }
    // One-shot lookup across active transports including a Wi-Fi link behind a VPN.
    // The default-network API cannot provide the other interfaces.
    @SuppressWarnings("deprecation")
    public static Network[] snapshot(ConnectivityManager manager){return manager.getAllNetworks();}
    @SuppressWarnings("deprecation") // Android 8 has no PermissionInfo.getProtection().
    public static boolean dangerous(PermissionInfo p){
        int protection=Build.VERSION.SDK_INT>=28?p.getProtection():p.protectionLevel&PermissionInfo.PROTECTION_MASK_BASE;
        return protection==PermissionInfo.PROTECTION_DANGEROUS;
    }
    @SuppressWarnings("deprecation") // checkOpNoThrow was renamed in API 29.
    public static boolean usage(Context c){
        AppOpsManager m=c.getSystemService(AppOpsManager.class);
        if(m==null)return false;
        int uid=android.os.Process.myUid();
        String op=AppOpsManager.OPSTR_GET_USAGE_STATS;
        return (Build.VERSION.SDK_INT>=29 ? m.unsafeCheckOpNoThrow(op,uid,c.getPackageName()):
            m.checkOpNoThrow(op,uid,c.getPackageName()))==AppOpsManager.MODE_ALLOWED;
    }
    // Floating dialogs still use the resize soft-input contract on pre-edge-to-edge Android.
    @SuppressWarnings("deprecation")
    public static void resize(android.view.Window window){
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
}
