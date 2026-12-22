package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import ru.tools.FieldDialog;

/** Optional counters live only for the lifetime of this process. */
public final class LocalHealth {
    private static final Map<Activity,Window.OnFrameMetricsAvailableListener> listeners=new WeakHashMap<>();
    private static final Map<String,long[]> entries=new TreeMap<>();
    private static boolean active;
    private static HandlerThread counter;
    public static void enter(Activity a){
        if(!active||listeners.containsKey(a))return;
        if(counter==null){counter=new HandlerThread("atlas-frame-time");counter.start();}
        String name=a.getClass().getName().replaceFirst("^ru\\.","");
        android.view.Display display=a.getWindow().getDecorView().getDisplay();
        float refresh=display==null?60:display.getRefreshRate();
        long budget=Math.round(1_000_000_000.0/(refresh>0?refresh:60));
        Window.OnFrameMetricsAvailableListener listener=(w,f,loss)->{
            long t=f.getMetric(FrameMetrics.TOTAL_DURATION);if(t<=0)return;
            synchronized(entries){
                long[] p=entries.computeIfAbsent(name,k->new long[4]);
                p[0]++;p[1]+=t;if(t>budget)p[2]++;p[3]+=loss;
            }
        };
        try{a.getWindow().addOnFrameMetricsAvailableListener(listener,new Handler(counter.getLooper()));listeners.put(a,listener);}
        catch(RuntimeException ignored){}
    }
    public static void leave(Activity a){
        Window.OnFrameMetricsAvailableListener l=listeners.remove(a);
        if(l!=null)try{a.getWindow().removeOnFrameMetricsAvailableListener(l);}catch(RuntimeException ignored){}
    }
    static void toggle(Activity a){
        active=!active;
        if(active){synchronized(entries){entries.clear();}enter(a);}
        else{
            for(Activity target:new ArrayList<>(listeners.keySet()))leave(target);
            if(counter!=null)counter.quitSafely();counter=null;
        }
    }
    static String frames(){
        StringBuilder b=new StringBuilder();
        synchronized(entries){
            for(String key:entries.keySet()){
                long[] p=entries.get(key);
                b.append(String.format(Locale.getDefault(),"\n%s · %d кадров · %.1f мс в среднем · %.1f%% сверх бюджета · пропущено %d\n",key,p[0],p[1]/1e6/p[0],100.0*p[2]/p[0],p[3]));
            }
        }
        return b.length()==0?"Пока нет данных о кадрах.":b.toString();
    }
    static String check(Context a,String title,String feature,String permission){
        if(!a.getPackageManager().hasSystemFeature(feature))return title+" · нет оборудования\n";
        if(permission!=null&&a.checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED)return title+" · нужен доступ в настройках приложения\n";
        return title+" · оборудование есть, доступ разрешён\n";
    }
    static String capabilities(Context a){
        return "Android "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT+"\n"+
            check(a,"Камера",PackageManager.FEATURE_CAMERA_ANY,android.Manifest.permission.CAMERA)+
            check(a,"Микрофон",PackageManager.FEATURE_MICROPHONE,android.Manifest.permission.RECORD_AUDIO)+
            check(a,"Bluetooth",PackageManager.FEATURE_BLUETOOTH,Build.VERSION.SDK_INT>=31?android.Manifest.permission.BLUETOOTH_CONNECT:android.Manifest.permission.BLUETOOTH)+
            (Build.VERSION.SDK_INT<29?"Системная запись звука требует Android 10 или новее.\n":"Запись звука зависит от разрешения источника.\n");
    }
    static String background(Context c){
        StringBuilder b=new StringBuilder("Фоновая работа · "+java.text.DateFormat.getTimeInstance().format(new Date())+"\n");
        try{
            PowerManager pm=c.getSystemService(PowerManager.class);
            ActivityManager am=c.getSystemService(ActivityManager.class);
            if(Build.VERSION.SDK_INT>=28)b.append("Ограничение приложения · ").append(am.isBackgroundRestricted()?"да":"нет").append('\n');
            b.append("Энергосбережение · ").append(pm.isPowerSaveMode()?"да":"нет").append("\nРежим простоя · ").append(pm.isDeviceIdleMode()?"да":"нет");
            b.append("\nОптимизация батареи · ").append(pm.isIgnoringBatteryOptimizations(c.getPackageName())?"нет":"да");
        }catch(RuntimeException e){b.append("Данные недоступны");}
        return b+"\nТочная причина задержки конкретного задания неизвестна.";
    }
    @SuppressWarnings("deprecation")
    private static int protection(PermissionInfo info){
        return Build.VERSION.SDK_INT>=28?info.getProtection():info.protectionLevel&PermissionInfo.PROTECTION_MASK_BASE;
    }
    static String portability(Context a){
        StringBuilder b=new StringBuilder("На этом устройстве\n");
        try{
            int read=0,write=0;
            for(android.content.UriPermission perm:a.getContentResolver().getPersistedUriPermissions()){
                if(perm.isReadPermission())read++;if(perm.isWritePermission())write++;
            }
            b.append("Постоянных разрешений на документы для чтения · ").append(read).append(", для записи · ").append(write)
             .append(". После переноса выберите документы и папки заново.\n\n");
            PackageInfo p=a.getPackageManager().getPackageInfo(a.getPackageName(),PackageManager.GET_PERMISSIONS);
            if(p.requestedPermissions!=null)for(String perm:p.requestedPermissions){
                try{PermissionInfo info=a.getPackageManager().getPermissionInfo(perm,0);
                    if(protection(info)==PermissionInfo.PROTECTION_DANGEROUS&&
                       a.checkSelfPermission(perm)==PackageManager.PERMISSION_GRANTED)
                        b.append("Проверить разрешение · ").append(info.loadLabel(a.getPackageManager())).append('\n');
                }catch(PackageManager.NameNotFoundException ignored){}
            }
        }catch(Exception e){b.append("Не все разрешения доступны.\n");}
        return b+"\nИмена документов, адреса и пароли не включены. Сопряжения Bluetooth и ключи не переносятся.";
    }
    static void open(Activity a){
        new FieldDialog(a).setTitle("Состояние устройства").setMessage(capabilities(a)+"\n"+background(a)+"\n\nКадры · "+(active?"идёт замер":"замер выключен")+"\n"+frames())
            .setPositiveButton("Закрыть",null).setNegativeButton("Обновить",(d,i)->open(a))
            .setNeutralButton(active?"Остановить":"Измерять кадры",(d,i)->{toggle(a);open(a);}).show();
    }
}
