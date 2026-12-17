package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.*;
import android.nfc.NfcAdapter;
import android.provider.Settings;
import android.widget.Toast;
import java.util.*;

final class Diagnostics {
    private final Activity a;
    private final PackageManager pm;
    private final List<String> labels=new ArrayList<>();
    private final List<Intent> intents=new ArrayList<>();
    Diagnostics(Activity a){this.a=a;pm=a.getPackageManager();}
    private void link(String title,Intent action){
        labels.add(title);intents.add(action);
    }
    private void show(String title){
        new ru.tools.FieldDialog(a).setTitle(title).setItems(labels.toArray(new String[0]),(d,i)->{
            Intent intent=intents.get(i);
            if(intent==null)return;
            try{a.startActivity(intent);}
            catch(ActivityNotFoundException|SecurityException e){Toast.makeText(a,"Действие недоступно",Toast.LENGTH_LONG).show();}
        }).setPositiveButton("Закрыть",null).show();
    }
    String nfcState(){
        if(!pm.hasSystemFeature(PackageManager.FEATURE_NFC))return "Устройство не поддерживает NFC";
        try{
            NfcAdapter n=NfcAdapter.getDefaultAdapter(a);
            if(n!=null)return n.isEnabled()?"NFC включён":"NFC выключен";
        }catch(RuntimeException ignored){}
        return "Состояние NFC неизвестно";
    }
    void nfc(){
        if(pm.hasSystemFeature(PackageManager.FEATURE_NFC)){
            for(String action:new String[]{Settings.ACTION_NFC_SETTINGS,Settings.ACTION_NFC_PAYMENT_SETTINGS}){
                Intent intent=new Intent(action);
                boolean available=intent.resolveActivity(pm)!=null;
                link((action.equals(Settings.ACTION_NFC_SETTINGS)?"Настройки NFC":"Бесконтактная оплата")+
                    (available?"":" • недоступно"),available?intent:null);
            }
        }
        link("Справка Google Кошелька ↗",new Intent(Intent.ACTION_VIEW,Uri.parse("https://support.google.com/wallet/answer/12060037?hl=ru")));
        link("Справка о сертификации ↗",new Intent(Intent.ACTION_VIEW,Uri.parse("https://support.google.com/googleplay/answer/7165974?hl=ru")));
        show(nfcState()+"\nОплата и карты не проверяются");
    }
    void dependencies(){
        String vpn="Не удалось проверить сеть";
        try{
            ConnectivityManager m=a.getSystemService(ConnectivityManager.class);
            NetworkCapabilities c=m.getNetworkCapabilities(m.getActiveNetwork());
            vpn=c==null?"Нет активной сети":c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?"VPN активен для приложения":"VPN не обнаружен";
        }catch(RuntimeException ignored){}
        link(vpn,new Intent(Settings.ACTION_VPN_SETTINGS));
        for(String[] entry:new String[][]{{"Termux","com.termux"},{"Orbot","org.torproject.android"},
            {"Tor Browser","org.torproject.torbrowser"},{"WireGuard","com.wireguard.android"},
            {"OpenVPN Connect","net.openvpn.openvpn"},{"OpenVPN for Android","de.blinkt.openvpn"}}){
            Intent launch=pm.getLaunchIntentForPackage(entry[1]);
            link(entry[0]+(launch!=null?"  •  открыть":"  •  недоступно"),launch);
        }
        link("Bluetooth LE  •  "+(pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)?"есть":"нет"),null);
        link("USB Host  •  "+(pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST)?"есть":"нет"),null);
        show("Сеть и инструменты");
    }
}
