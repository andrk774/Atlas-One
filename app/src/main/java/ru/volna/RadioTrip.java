package ru.volna;

import android.app.*;
import android.graphics.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;
import ru.volna.Playlist.Item;

import ru.volna.RadioDesk.Station;

final class RadioTrip{
    final Set<String> visited;
    final Screen h;
    final List<Station> stations;
    RadioTrip(Screen h,List<Station> list){
        this.h=h;stations=list;
        visited=new HashSet<>(h.prefs().getStringSet("recentRadioCities",Collections.emptySet()));
    }
    static void start(Player p){
        if(p.kids()||p.hidden||p.requested||p.cast.connected()){p.hint("Сначала завершите запись или трансляцию");return;}
        AlertDialog dlg=new ru.tools.FieldDialog(p).setMessage("Загружаю радиостанции…").setNegativeButton("Отмена",null).show();
        Thread thread=new Thread(()->{
            try{
                List<Station> found=RadioDesk.parse(RadioDesk.fetch(Broadcast::catalogBytes,RadioDesk.query("","","")));
                found.removeIf(s->s.item.url.equals(p.uri.toString()));
                p.runOnUiThread(()->{
                    if(p.isDestroyed()||p.isFinishing()||!dlg.isShowing())return;
                    dlg.dismiss();if(!p.kids())new RadioTrip(p,found).randomCity(null);
                });
            }catch(Exception failed){
                p.runOnUiThread(()->{
                    if(p.isDestroyed()||!dlg.isShowing())return;
                    dlg.dismiss();p.hint("Радиокаталог не отвечает. Текущий эфир сохранён");
                });
            }
        });
        dlg.setOnDismissListener(d->thread.interrupt());thread.start();
    }
    static String nearby(double lat,double lon){
        if(!(Math.abs(lat)<=90&&Math.abs(lon)<=180))return "";
        String[] names={"Москва","Санкт-Петербург","Берлин","Париж","Лондон","Мадрид","Барселона","Рим","Вена","Прага","Киев","Варшава","Амстердам","Афины","Стамбул","Лиссабон","Бухарест","Нью-Йорк","Лос-Анджелес","Чикаго","Торонто","Мехико","Сан-Паулу","Буэнос-Айрес","Сидней","Токио","Сеул","Пекин","Дели","Дубай","Каир","Хельсинки","Осло","Стокгольм","Хьюстон","Бангкок","Будапешт","Милан","Мюнхен","Гамбург","Кёльн","Алматы","Минск","Тбилиси","Ереван","Дублин"};
        double[] coords={55.75,37.62,59.94,30.31,52.52,13.4,48.86,2.35,51.51,-.13,40.42,-3.7,41.39,2.17,41.9,12.49,48.21,16.37,50.08,14.43,50.45,30.52,52.23,21.01,52.37,4.90,37.98,23.73,41.01,28.98,38.72,-9.14,44.43,26.1,40.71,-74.01,34.05,-118.24,41.88,-87.63,43.65,-79.38,19.43,-99.13,-23.55,-46.63,-34.6,-58.38,-33.87,151.21,35.68,139.69,37.57,126.98,39.9,116.41,28.61,77.21,25.2,55.27,30.04,31.24,60.17,24.94,59.91,10.75,59.33,18.07,29.76,-95.37,13.76,100.5,47.5,19.04,45.46,9.19,48.14,11.58,53.55,10,50.94,6.96,43.24,76.89,53.9,27.56,41.72,44.79,40.18,44.51,53.35,-6.26};
        for(int i=0;i<names.length;i++)
            if(Math.hypot(lat-coords[i*2],(lon-coords[i*2+1])*Math.cos(Math.toRadians(lat)))<.18)return names[i];
        return "";
    }
    String city(Station s){
        if(!s.city.isEmpty())return s.city;
        if(!s.mapped())return "";
        String nearest=nearby(s.lat,s.lon);if(!nearest.isEmpty())return s.city=nearest;
        String key="city@"+s.lat+":"+s.lon;
        String place=h.prefs().getString(key,"");
        if(!place.isEmpty())return s.city=place;
        try{
            if(android.location.Geocoder.isPresent()){
                List<android.location.Address> found=resolveCity(new android.location.Geocoder(h),s.lat,s.lon);
                if(found!=null&&!found.isEmpty())place=found.get(0).getLocality();
                if(place!=null&&!place.isEmpty()){
                    h.prefs().edit().putString(key,place).apply();return s.city=place;
                }
            }
        }catch(Exception ignored){}
        return "";
    }
    void randomCity(AlertDialog parent){
        if(h.kids())return;
        List<Station> pool=new ArrayList<>(stations);
        Collections.shuffle(pool);Set<String> seen=new HashSet<>(visited);
        AlertDialog busy=new ru.tools.FieldDialog(h).setMessage("Подбираю город по координатам станций…").setNegativeButton("Отмена",null).show();
        Thread task=new Thread(()->{
            Station first=null,chosen=null;
            for(Station s:pool){
                if(Thread.currentThread().isInterrupted())return;
                String city=city(s);if(city.isEmpty())continue;
                if(first==null)first=s;
                if(!seen.contains(city+" • "+s.item.country)){chosen=s;break;}
            }
            boolean cycle=chosen==null;
            Station pick=cycle?first:chosen;
            h.runOnUiThread(()->{
                if(h.isDestroyed()||!busy.isShowing()||h.kids())return;
                busy.dismiss();
                if(pick==null){h.hint("Не удалось определить город. Выберите станцию на карте");return;}
                String label=pick.city+" • "+pick.item.country;
                if(cycle)visited.clear();visited.add(label);
                h.prefs().edit().putStringSet("recentRadioCities",new HashSet<>(visited)).apply();
                List<Station> nearby=new ArrayList<>();nearby.add(pick);
                for(Station other:pool)if(other!=pick&&other.item.country.equals(pick.item.country)
                    &&(other.city.equals(pick.city)||other.mapped()&&pick.mapped()&&Math.abs(other.lat-pick.lat)<.1&&Math.abs(other.lon-pick.lon)<.1))nearby.add(other);
                h.choose(label,new String[]{"Проверить эфир • "+pick.item.title,"Другой город"},i->{
                    if(i==0)probe(parent,nearby,0);else randomCity(parent);
                });
            });
        });
        busy.setOnDismissListener(d->task.interrupt());task.start();
    }
    void probe(AlertDialog parent,List<Station> list,int at){
        if(h.kids())return;
        Station s=list.get(at);
        AlertDialog dlg=new ru.tools.FieldDialog(h).setMessage("Проверяю поток • "+s.item.title).setNegativeButton("Отмена",null).show();
        Thread t=new Thread(()->{
            java.net.HttpURLConnection c=null;boolean success=false;
            try{
                c=(java.net.HttpURLConnection)new java.net.URL(s.item.url).openConnection();
                c.setConnectTimeout(4000);c.setReadTimeout(5000);
                try(InputStream in=c.getInputStream()){
                    String mime=c.getContentType();
                    success=c.getResponseCode()==200&&(mime==null||!mime.toLowerCase(Locale.ROOT).startsWith("text/html"))&&in.read()>=0;
                }
            }catch(Exception ignored){}finally{if(c!=null)c.disconnect();}
            boolean ready=success;
            h.runOnUiThread(()->{
                if(h.isDestroyed()||!dlg.isShowing()||h.kids())return;
                dlg.dismiss();
                if(!ready){
                    if(at+1<list.size())new ru.tools.FieldDialog(h).setMessage("Нет ответа. Проверить другую станцию поблизости?")
                        .setNegativeButton("Закрыть",null).setPositiveButton("Проверить",(d,k)->probe(parent,list,at+1)).show();
                    else h.hint("Станция недоступна. Выберите другой город");
                    return;
                }
                List<Item> items=new ArrayList<>();for(Station station:list)items.add(station.item);
                if(parent!=null)parent.dismiss();
                if(h instanceof Home){((Home)h).launch(s.item,items,true);return;}
                Player p=(Player)h;
                if(p.requested||p.cast.connected()||p.hidden||p.background||p.kids())return;
                JSONArray queue=new JSONArray();
                for(Item entry:items)queue.put(new JSONArray().put(entry.title).put(entry.url).put(entry.group).put(entry.id).put(entry.logo).put(entry.country));
                p.prefs().edit().putString("queue",queue.toString()).apply();
                p.getIntent().putExtra("url",s.item.url).putExtra("live",true).putExtra("title",s.item.title).putExtra("backup",false)
                    .putExtra("queueIndex",at);
                p.restart();
            });
        });
        dlg.setOnDismissListener(d->t.interrupt());t.start();
    }

    // Invoked only on the city selection worker. Bound the wait for a missing provider.
    @SuppressWarnings("deprecation")
    private static List<android.location.Address> resolveCity(android.location.Geocoder g,double lat,double lon)throws Exception{
        if(android.os.Build.VERSION.SDK_INT<33)return g.getFromLocation(lat,lon,1);
        java.util.concurrent.CompletableFuture<List<android.location.Address>> future=new java.util.concurrent.CompletableFuture<>();
        g.getFromLocation(lat,lon,1,new android.location.Geocoder.GeocodeListener(){
            @Override public void onGeocode(List<android.location.Address> addresses){future.complete(addresses);}
            @Override public void onError(String error){future.complete(java.util.Collections.emptyList());}
        });
        try{return future.get(4,java.util.concurrent.TimeUnit.SECONDS);}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw e;}
    }
}
