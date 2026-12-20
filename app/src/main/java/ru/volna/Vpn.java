package ru.volna;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.*;
import android.os.Build;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Vpn {
    static boolean active(Screen h){
        ConnectivityManager cm=h.getSystemService(ConnectivityManager.class);
        if(cm==null)return false;
        try{
            android.net.Network route=cm.getActiveNetwork();if(route==null)return false;
            NetworkCapabilities caps=cm.getNetworkCapabilities(route);
            return caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        }catch(SecurityException denied){return false;}
    }
    static void menu(Home h){
        if(h.kids())return;
        h.choose(active(h)?"VPN • активен для плеера":"VPN • не обнаружен",new String[]{"Системные настройки VPN","Установленные клиенты","WireGuard","OpenVPN Connect","OpenVPN for Android","IKEv2 / IPsec • профиль Волны","Обновить статус",(ru.tools.AiRoute.required(h)?"✓ ":"○ ")+"ИИ только через VPN"},i->{
            if(i==0)settings(h);
            if(i==1)clients(h);
            if(i>=2&&i<=4)launch(h,new String[]{"com.wireguard.android","net.openvpn.openvpn","de.blinkt.openvpn"}[i-2]);
            if(i==5){
                if(Build.VERSION.SDK_INT>=30&&h.getPackageManager().hasSystemFeature("android.software.ipsec_tunnels"))Ike.menu(h);
                else h.hint("Нужен Android 11 или новее с системной поддержкой IPsec");
            }
            if(i==6)menu(h);
            if(i==7){
                ru.tools.AiRoute.set(h,!ru.tools.AiRoute.required(h));
                h.hint(ru.tools.AiRoute.required(h)?"Без VPN запросы ИИ блокируются":"ИИ использует сеть Android по умолчанию");
                menu(h);
            }
        });
    }
    static void settings(Home h){
        try{h.startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));}
        catch(Exception e){h.hint("Откройте VPN в настройках сети устройства");}
    }
    static void launch(Home h,String pkg){
        PackageManager pm=h.getPackageManager();Intent i=pm.getLaunchIntentForPackage(pkg);
        if(i==null)i=pm.getLeanbackLaunchIntentForPackage(pkg);
        if(i!=null)try{h.startActivity(i);return;}catch(Exception ignored){}
        h.hint("Клиент не установлен или недоступен. Проверьте системные настройки VPN");
    }
    static void clients(Home h){
        PackageManager pm=h.getPackageManager();
        TreeMap<String,String> apps=new TreeMap<>();
        for(ResolveInfo r:pm.queryIntentServices(new Intent(VpnService.SERVICE_INTERFACE),0)){
            ServiceInfo info=r.serviceInfo;
            if(info!=null&&"android.permission.BIND_VPN_SERVICE".equals(info.permission))
                apps.put(info.applicationInfo.loadLabel(pm)+" • "+info.packageName,info.packageName);
        }
        if(apps.isEmpty()){settings(h);return;}
        String[] names=apps.keySet().toArray(new String[0]);
        h.choose("VPN-клиенты",names,i->launch(h,apps.get(names[i])));
    }
    static final class Ike {
        static void menu(Home h){
            h.choose("Системный профиль Волны",new String[]{"Настроить IKEv2 • логин и пароль","Настроить IKEv2 • общий ключ","Подключить профиль","Отключить профиль","Удалить профиль"},i->{
                if(i<2)configure(h,i==1);
                if(i==2)confirm(h);
                if(i==3)change(h,false);
                if(i==4)new ru.tools.FieldDialog(h).setTitle("Удалить профиль Волны с устройства?")
                    .setPositiveButton("Удалить",(d,n)->{
                        try{h.getSystemService(VpnManager.class).deleteProvisionedVpnProfile();h.hint("Профиль удалён");}
                        catch(Exception ex){h.hint("Не удалось удалить профиль");}
                    }).setNegativeButton("Отмена",null).show();
            });
        }
        static void confirm(Home h){
            new ru.tools.FieldDialog(h).setTitle("Подключить VPN устройства?")
                .setMessage("Android может заменить действующее VPN-подключение. Изменение затронет другие приложения и обнаружение телевизоров.")
                .setPositiveButton("Подключить",(d,n)->change(h,true)).setNegativeButton("Отмена",null).show();
        }
        static void change(Home h,boolean start){
            try{
                VpnManager manager=h.getSystemService(VpnManager.class);
                if(!start)manager.stopProvisionedVpnProfile();
                else if(android.os.Build.VERSION.SDK_INT>=33)manager.startProvisionedVpnProfileSession();
                else legacyStart(manager);
                h.hint(start?"Запрос отправлен. Проверьте статус в настройках Android":"Запрошено отключение");
            }catch(Exception ex){h.hint("Проверьте системный профиль и разрешения Android");}
        }
        @SuppressWarnings("deprecation") // API 30–32.
        static void legacyStart(VpnManager manager){manager.startProvisionedVpnProfile();}
        static void configure(Home h,boolean shared){
            LinearLayout fields=h.box(false);ScrollView scroll=new ScrollView(h);scroll.addView(fields);
            EditText host=new EditText(h),id=new EditText(h),user=new EditText(h),secret=new EditText(h);
            host.setHint("Сервер без https://");id.setHint("Идентификатор IKE");user.setHint("Логин");
            secret.setHint(shared?"Общий ключ в текстовом виде":"Пароль");secret.setInputType(129);
            for(EditText e:new EditText[]{host,id,user,secret}){
                if(e==user&&shared)continue;
                e.setSingleLine();e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);fields.addView(e,-1,-2);
            }
            AlertDialog dialog=new ru.tools.FieldDialog(h).setTitle("IKEv2 / IPsec").setView(scroll)
                .setMessage("Используйте данные своего провайдера. Профиль хранится в Android и заменит предыдущий профиль Волны для всех пользователей приложения.")
                .setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null).create();
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.show();
            dialog.getButton(-1).setOnClickListener(v->{
                try{
                    String server=host.getText().toString().trim(),identity=id.getText().toString().trim();
                    if(server.isEmpty()||server.contains("/")||identity.isEmpty()||secret.length()==0||(!shared&&user.length()==0))throw new IllegalArgumentException();
                    Ikev2VpnProfile.Builder builder=new Ikev2VpnProfile.Builder(server,identity);
                    if(shared)builder.setAuthPsk(secret.getText().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    else builder.setAuthUsernamePassword(user.getText().toString(),secret.getText().toString(),null);
                    Intent approval=h.getSystemService(VpnManager.class).provisionVpnProfile(builder.build());
                    secret.getText().clear();dialog.dismiss();
                    if(approval!=null)h.startActivityForResult(approval,90);else confirm(h);
                }catch(Exception ex){h.hint("Не удалось сохранить профиль. Проверьте адрес, идентификатор и данные доступа");}
            });
        }
    }
}
