package ru.atlas;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.net.Uri;
import android.widget.RemoteViews;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import okhttp3.*;

/** Explicit local controllers only. Never forward a command through a proxy or redirect. */
public final class Lights extends AppWidgetProvider {
    private static final String KEY="wled.addresses";
    public static InetAddress local(String input)throws IOException{
        String[] parts=input.split("\\.",-1);
        if(parts.length!=4)throw new IOException("Нужен локальный IPv4-адрес");
        byte[] bytes=new byte[4];
        for(int k=0;k<4;k++){
            if(!parts[k].matches("0|[1-9][0-9]{0,2}")||Integer.parseInt(parts[k])>255)
                throw new IOException("Проверьте IP-адрес");
            bytes[k]=(byte)Integer.parseInt(parts[k]);
        }
        InetAddress ip=InetAddress.getByAddress(bytes);
        if(!ip.isSiteLocalAddress()||(bytes[3]&255)==255)throw new IOException("Укажите адрес контроллера в своей локальной сети");
        return ip;
    }
    /** Share the WLED address book with the light editor and the room panel. */
    public static Set<String> controllers(android.content.Context context){
        Set<String> saved=context.getSharedPreferences("settings",0).getStringSet(KEY,Collections.emptySet());
        Set<String> result=new TreeSet<>();
        for(String ip:saved)try{local(ip);result.add(ip);}catch(IOException ignored){}
        return result;
    }
    public static void saveController(android.content.Context context,String ip,String name,String room)throws IOException{
        local(ip);
        Set<String> devices=controllers(context);
        devices.add(ip);
        context.getSharedPreferences("lighting",0).edit().putString("zone:"+ip,room).putString("name:"+ip,name).apply();
        context.getSharedPreferences("settings",0).edit().putStringSet(KEY,devices).apply();
    }
    public static void removeController(android.content.Context context,String ip){
        Set<String> devices=controllers(context);
        devices.remove(ip);
        context.getSharedPreferences("settings",0).edit().putStringSet(KEY,devices).apply();
        context.getSharedPreferences("lighting",0).edit().remove("zone:"+ip).remove("name:"+ip).apply();
    }
    public static void applyScene(String addr,int scene)throws Exception{
        if(scene<1||scene>250)throw new IOException("Сцена должна быть от 1 до 250");
        exchange(addr,new JSONObject().put("ps",scene));
    }
    public static JSONObject exchange(String addr,JSONObject change)throws Exception{
        JSONObject state=new JSONObject(request(addr,"/json/state",change));
        if(!state.has("on")||!state.has("bri")||state.optInt("error",0)!=0)throw new IOException("Нет подтверждения состояния WLED");
        return state;
    }
    public static String presets(String addr)throws Exception{return request(addr,"/presets.json",null);}
    private static String request(String addr,String path,JSONObject change)throws Exception{
        InetAddress ip=local(addr);
        OkHttpClient client=new OkHttpClient.Builder().dns(name->Collections.singletonList(ip))
            .proxy(Proxy.NO_PROXY).followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).callTimeout(6,TimeUnit.SECONDS).build();
        Request.Builder r=new Request.Builder().url("http://wled.local"+path);
        if(change!=null)r.post(RequestBody.create(MediaType.get("application/json"),change.put("v",true).toString()));
        try(Response response=client.newCall(r.build()).execute()){
            if(!response.isSuccessful()||response.body()==null)throw new IOException("Контроллер вернул HTTP "+response.code());
            return new String(Studio.read(response.body().byteStream(),path.equals("/json/state")?196608:1048576),"UTF-8");
        }finally{client.connectionPool().evictAll();}
    }
    static void open(FilesActivity h){
        ArrayList<String> devices=new ArrayList<>(h.settings.getStringSet(KEY,Collections.emptySet()));
        Collections.sort(devices);
        ArrayList<String> names=new ArrayList<>(devices);
        names.add("＋ Добавить контроллер");names.add("Закрепить виджет");names.add("Цвет, эффекты и комнаты");
        h.choose("Освещение • WLED",names.toArray(new String[0]),k->{
            if(k==devices.size()+2){h.startActivity(new Intent(h,ru.volna.LightActivity.class));return;}
            if(k<devices.size()){control(h,devices.get(k),"");return;}
            if(k==devices.size())h.ask("Локальный IPv4 • домашний Wi-Fi","",ip->{
                try{local(ip);}catch(IOException e){h.error(e);return;}
                h.confirm("Подключить "+ip+"?","Команды отправляются по HTTP в локальной сети. Используйте только свои устройства в доверенной сети.","Добавить",()->{
                    devices.add(ip);h.settings.edit().putStringSet(KEY,new HashSet<>(devices)).apply();
                    control(h,ip,"");
                });
            });
            else{
                AppWidgetManager m=AppWidgetManager.getInstance(h);
                if(!m.isRequestPinAppWidgetSupported()||!m.requestPinAppWidget(new ComponentName(h,Lights.class),null,null))h.toast("Добавьте виджет через рабочий стол");
            }
        });
    }
    static void control(FilesActivity h,String ip,String status){
        h.choose("WLED • "+ip+status,new String[]{"Состояние","Включить","Выключить","Яркость • 1–100%","Сцена • 1–250","Убрать из списка","Связать с Волной"},i->{
            if(i==6){
                try{h.startActivity(new Intent("ru.volna.WLED").setClassName("ru.atlas.one","ru.volna.Home").putExtra("controller",ip));}
                catch(Exception e){h.toast("Нужна Волна 0.17 или новее");}return;
            }
            if(i==5){
                removeController(h,ip);open(h);
            }else if(i<3)send(h,ip,i,0);
            else h.ask(i==3?"Яркость в процентах":"Номер сохранённой сцены",i==3?"60":"1",v->{
                try{int n=Integer.parseInt(v);if(n<1||n>(i==3?100:250))throw new NumberFormatException();send(h,ip,i,n);}
                catch(NumberFormatException bad){h.toast("Значение вне диапазона");}
            });
        });
    }
    static JSONObject command(int action,int n)throws Exception{
        if(action==0)return null;
        if(action==1||action==2)return new JSONObject().put("on",action==1);
        if(action==3&&n>=1&&n<=100)return new JSONObject().put("on",true).put("bri",Math.round(255*n/100f));
        if(action==4&&n>=1&&n<=250)return new JSONObject().put("ps",n);
        throw new IOException("Неверная команда");
    }
    static void send(FilesActivity h,String ip,int i,int value){
        h.task("Связь с WLED",()->exchange(ip,command(i,value)),s->control(h,ip,
            "\n"+(s.optBoolean("on")?"Включено":"Выключено")+" • "+Math.round(100*s.optInt("bri")/255f)+"%"));
    }
    public void onUpdate(Context c,AppWidgetManager m,int[] ids){
        RemoteViews v=new RemoteViews("android",android.R.layout.simple_list_item_1);
        v.setTextViewText(android.R.id.text1,"✦  Свет  ·  WLED");
        v.setTextColor(android.R.id.text1,0xff82ffe9);v.setInt(android.R.id.text1,"setBackgroundColor",0xff192936);
        v.setOnClickPendingIntent(android.R.id.text1,PendingIntent.getActivity(c,57,
                new Intent(c,FilesActivity.class).setAction("ru.atlas.LIGHTS"),PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(ids,v);
    }
    static Uri web(String value)throws Exception{
        URI u=new URI(value);
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null)
            throw new IOException("Укажите полную ссылку HTTPS без учётных данных");
        return Uri.parse(u.toASCIIString());
    }
    static void browsers(FilesActivity h){
        h.choose("Внешние приложения",new String[]{"Открыть ссылку в Tor Browser","Выбрать браузер для ссылки","Открыть Orbot"},k->{
            if(k==2){
                Intent i=h.getPackageManager().getLaunchIntentForPackage("org.torproject.android");
                if(i==null)h.toast("Orbot не установлен");else try{h.startActivity(i);}catch(Exception e){h.toast("Не удалось открыть Orbot");}
                return;
            }
            h.ask("Ссылка HTTPS","https://",s->{
                try{
                    Intent i=new Intent(Intent.ACTION_VIEW,web(s)).addCategory(Intent.CATEGORY_BROWSABLE);
                    if(k==0)i.setPackage("org.torproject.torbrowser");
                    h.confirm(k==0?"Передать ссылку в Tor Browser?":"Передать ссылку браузеру?",
                        "Домен • "+i.getData().getHost()+"\nПриложение • "+(k==0?"Tor Browser":"выбор Android")+"\n"+s+"\n\nЭто не меняет сетевое подключение «Атласа».","Открыть",()->{
                        try{h.startActivity(k==0?i:Intent.createChooser(i,"Выбор браузера"));}
                        catch(Exception e){
                            if(k==0)h.confirm("Tor Browser не установлен","Открыть официальный сайт Tor Project? Введённая ссылка не будет передана.","Загрузки",()->{
                                try{h.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.torproject.org/download/")));}
                                catch(Exception unavailable){h.toast("Нет браузера");}
                            });else h.toast("Подходящее приложение не установлено");
                        }
                    });
                }catch(Exception e){h.toast("Проверьте ссылку HTTPS");}
            });
        });
    }
}
