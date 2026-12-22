package ru.atlas.one;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.*;
import android.net.wifi.*;
import android.os.Build;
import java.net.InetAddress;
import java.util.*;

/** Local Android connection information. No LAN scan or connection to a different network. */
final class WifiState {
    boolean wifi,on,known,online,portal,vpn,mobile,metered,active,hasInternet;
    String ssid="",ip="",gateway="",dns="";
    int mhz,rssi,speed;
    String transport="";
    static String safeName(String value){
        if(value==null||value.equalsIgnoreCase("<unknown ssid>")||value.equals("0x"))return "";
        if(value.length()>1&&value.startsWith("\"")&&value.endsWith("\""))value=value.substring(1,value.length()-1);
        return value.replaceAll("[\\p{Cc}\\p{Cf}]","").trim();
    }
    static boolean canName(Context c){
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    static WifiState read(Context c){
        WifiState s=new WifiState();
        WifiManager radio=c.getApplicationContext().getSystemService(WifiManager.class);
        try{if(radio!=null)s.on=radio.isWifiEnabled();}catch(RuntimeException ignored){}
        try{
            ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
            Network primary=cm.getActiveNetwork();
            NetworkCapabilities caps=primary==null?null:cm.getNetworkCapabilities(primary);
            s.known=true;s.active=caps!=null;
            if(caps!=null){
                s.online=caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                s.portal=caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL);
                s.hasInternet=caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
                s.metered=!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
                s.vpn=caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                s.mobile=caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                if(s.vpn){
                    ArrayList<String> names=new ArrayList<>();
                    if(s.mobile)names.add("мобильная сеть");
                    if(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))names.add("Wi-Fi");
                    if(caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))names.add("Ethernet");
                    s.transport=names.isEmpty()?"тип сети скрыт Android":String.join(" + ",names);
                }
            }
            Network target=null;
            if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!s.vpn)target=primary;
            else if(s.on)for(Network n:ru.tools.Platform.snapshot(cm)){
                NetworkCapabilities info=cm.getNetworkCapabilities(n);
                if(info!=null&&info.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!info.hasTransport(NetworkCapabilities.TRANSPORT_VPN)){
                    target=n;break;
                }
            }
            s.wifi=target!=null;
            if(s.wifi){
                s.on=true;
                if(Build.VERSION.SDK_INT>=29){
                    NetworkCapabilities link=cm.getNetworkCapabilities(target);
                    if(link!=null&&link.getTransportInfo() instanceof WifiInfo)
                        s.radio((WifiInfo)link.getTransportInfo(),canName(c));
                }
            }
            Network details=target!=null?target:primary;
            if(details!=null){
                LinkProperties p=cm.getLinkProperties(details);
                if(p!=null)s.addresses(p);
            }
        }catch(RuntimeException unavailable){/* Keep the fields Android did return. */}
        if(s.wifi&&radio!=null&&(Build.VERSION.SDK_INT<31||s.mhz<=0||s.ssid.isEmpty()&&canName(c))){
            try{
                WifiInfo info=legacyInfo(radio);
                if(info!=null&&(s.mhz<=0||s.ssid.isEmpty()))s.radio(info,canName(c));
            }catch(RuntimeException ignored){}
        }
        return s;
    }
    // Android 8–11 and devices that omit transport information even with permission.
    @SuppressWarnings("deprecation")
    private static WifiInfo legacyInfo(WifiManager radio){return radio.getConnectionInfo();}
    private void radio(WifiInfo info,boolean allowSsid){
        if(allowSsid){
            String name=safeName(info.getSSID());
            if(!name.isEmpty())ssid=name;
        }
        int signal=info.getRssi();
        if(signal<0&&signal>-127)rssi=signal;
        if(info.getFrequency()>0)mhz=info.getFrequency();
        if(info.getLinkSpeed()>0)speed=info.getLinkSpeed();
    }
    void addresses(LinkProperties p){
        Set<String> addresses=new LinkedHashSet<>(),routers=new LinkedHashSet<>(),servers=new LinkedHashSet<>();
        for(LinkAddress l:p.getLinkAddresses()){
            InetAddress a=l.getAddress();
            if(!a.isLoopbackAddress()&&!a.isLinkLocalAddress())addresses.add(a.getHostAddress());
        }
        for(RouteInfo r:p.getRoutes())if(r.isDefaultRoute()&&r.getGateway()!=null&&!r.getGateway().isAnyLocalAddress())
            routers.add(r.getGateway().getHostAddress());
        for(InetAddress a:p.getDnsServers())servers.add(a.getHostAddress());
        ip=String.join("\n",addresses);gateway=String.join("\n",routers);dns=String.join("\n",servers);
    }
    String route(){return !known?"Нет данных":!active?"Без сети":vpn?"VPN":mobile?"Мобильная сеть":wifi?"Wi-Fi":"Другая сеть";}
    String band(){
        if(mhz>=2400&&mhz<2500)return "2,4 ГГц";
        if(mhz>=4900&&mhz<5925)return "5 ГГц";
        if(mhz>=5925&&mhz<=7125)return "6 ГГц";
        if(mhz>=57000&&mhz<=71000)return "60 ГГц";
        return mhz>0?mhz+" МГц":"—";
    }
    String signal(){return rssi==0?"Нет данных":rssi>=-55?"Отличный":rssi>=-67?"Хороший":rssi>=-75?"Средний":"Слабый";}
    String status(){
        if(!known)return "Состояние неизвестно";
        if(!active)return "Нет активной сети";
        if(portal)return "Нужен вход в сеть";
        return online?"Есть интернет":"Интернет не подтверждён";
    }
    String diagnostic(){
        ArrayList<String> rows=new ArrayList<>();
        if(!known)return "Android не предоставил сведения о соединении. Откройте настройки сети.";
        rows.add("Основное соединение · "+route()+"\n"+status());
        if(!active)rows.add("Подключитесь к сети в настройках Android.");
        else if(portal)rows.add("Откройте уведомление Android и завершите вход на странице сети.");
        else if(!hasInternet)rows.add("У сети может быть только локальный доступ.");
        else if(!online)rows.add("Android пока не подтвердил доступ в интернет. Проверьте соединение в настройках.");
        if(wifi){
            if(rssi!=0)rows.add("Сигнал Wi-Fi · "+rssi+" дБм"+(rssi<-75?"\nПодойдите ближе к точке доступа.":""));
            if(ip.isEmpty())rows.add("У Wi-Fi нет видимого IP-адреса. Проверьте выдачу адресов на роутере.");
            if(gateway.isEmpty())rows.add("Шлюз Wi-Fi не указан или скрыт системой.");
            if(dns.isEmpty())rows.add("Android не показывает адреса DNS этой сети.");
            if(vpn||mobile)rows.add("Параметры Wi-Fi и основной маршрут могут относиться к разным соединениям.");
        }else rows.add(on?"Точка Wi-Fi не подключена или скрыта системой.":"Проверьте, включён ли Wi-Fi на устройстве.");
        if(metered)rows.add("Android считает это подключение тарифицируемым.");
        rows.add("Проверка использует сведения Android. Внешние запросы не выполняются.");
        return String.join("\n\n",rows);
    }
}
