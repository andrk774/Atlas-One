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

/** Search never requires the listener's position. Coordinates are supplied by the directory. */
final class RadioDesk {
    final Home h;
    final Broadcast network;
    final List<Station> stations=new ArrayList<>();
    int generation;
    RadioDesk(Broadcast owner){network=owner;h=owner.h;}
    static final class Station {
        final Item item;final double lat,lon;String city="";
        Station(Item item,double lat,double lon){this.item=item;this.lat=lat;this.lon=lon;}
        boolean mapped(){return Math.abs(lat)<=90&&Math.abs(lon)<=180;}
    }
    static List<Station> parse(JSONArray array){
        List<Station> stations=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<array.length();i++){
            JSONObject o=array.optJSONObject(i);if(o==null)continue;
            String url=o.optString("url_resolved","").trim();
            if(!url.matches("(?i)https?://.*")||!Playlist.valid(url)||!seen.add(url))continue;
            String title=o.optString("name","").trim();
            Item item=new Item(title.isEmpty()?Uri.parse(url).getHost():title,url,"Прямой эфир",o.optString("stationuuid",""));
            item.country=o.optString("country","");
            Station station=new Station(item,o.optDouble("geo_lat",Double.NaN),o.optDouble("geo_long",Double.NaN));
            station.city=o.optString("city","").trim();
            stations.add(station);
        }
        return stations;
    }
    static String query(String name,String country,String lang){
        String q="/json/stations/search?hidebroken=true&order=clickcount&reverse=true&limit=120";
        if(!name.isEmpty())q+="&name="+Uri.encode(name);
        if(!country.isEmpty())q+=(country.matches("[a-zA-Z]{2}")?"&countrycode=":"&country=")+Uri.encode(country);
        if(!lang.isEmpty())q+="&language="+Uri.encode(lang);
        return q;
    }
    interface Source{byte[] load(String url)throws Exception;}
    static JSONArray fetch(Source s,String query)throws Exception{
        Exception last=null;
        for(String host:new String[]{"de1","at1","nl1"}){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            try{return new JSONArray(new String(s.load("https://"+host+".api.radio-browser.info"+query),"UTF-8"));}
            catch(IOException|JSONException failure){last=failure;}
        }
        throw last;
    }
    void form(){
        if(h.kids()){h.hint("Радио доступно через избранное");return;}
        LinearLayout form=h.box(false);form.setPadding(h.dp(18),0,h.dp(18),0);
        EditText[] fields=new EditText[3];String[] names={"Станция","Страна","Язык"},tips={"Название или жанр","Например, FR","Например, french"};
        for(int j=0;j<3;j++){
            EditText e=fields[j]=new EditText(h);e.setSingleLine();ru.tools.Fields.label(e,names[j]);e.setHint(tips[j]);form.addView(e);
        }
        form.addView(h.label("Пустой запрос покажет популярные станции.\nИсточник • Radio Browser",13,h.DIM));
        new ru.tools.FieldDialog(h).setTitle("Радио мира").setView(form)
            .setPositiveButton("Найти",(d,k)->search(query(value(fields[0]),value(fields[1]),value(fields[2]))))
            .setNeutralButton("Избранное",(d,k)->{
                stations.clear();
                for(Item x:h.stars)if("Прямой эфир".equals(x.group))stations.add(new Station(x,Double.NaN,Double.NaN));
                if(stations.isEmpty())h.hint("Нет сохранённых эфиров");
                else h.choose("Избранное радио",new String[]{"Все станции","Составить маршрут"},n->{
                    if(n==0)results();else route(new ArrayList<>(),new ArrayList<>(stations));
                });
            }).setNegativeButton("Закрыть",null).show();
    }
    void route(List<Item> queue,List<Station> available){
        if(queue.size()>=5||available.isEmpty()){
            h.choose("Время на станцию",new String[]{"1 мин","5 мин","10 мин","15 мин"},time->
                h.choose("При ошибке",new String[]{"Пропустить станцию","Остановиться"},failure->{
                    if(h.kids())return;
                    h.save("queue",queue);
                    Item item=queue.get(0);
                    h.startActivity(new android.content.Intent(h,Player.class).putExtra("live",true)
                        .putExtra("url",item.url).putExtra("title",item.title).putExtra("routeSkip",failure==0)
                        .putExtra("stationMs",new int[]{1,5,10,15}[time]*60000));
                }));
            return;
        }
        h.choose("Станция "+(queue.size()+1)+" из "+Math.min(5,queue.size()+available.size()),
            available.stream().map(s->s.item.title).toArray(String[]::new),i->{
                queue.add(available.remove(i).item);route(queue,available);
            });
    }
    static String value(EditText f){return f.getText().toString().trim();}
    void search(String query){
        int id=++generation;
        AlertDialog loading=new ru.tools.FieldDialog(h).setMessage("Ищу станции…").setNegativeButton("Отмена",null).create();
        Thread t=new Thread(()->{
            String error=null;List<Station> found=Collections.emptyList();
            try{JSONArray rows=fetch(network::get,query);found=parse(rows);
                if(found.isEmpty())error=rows.length()==0?"По запросу нет станций":"Нет подходящих адресов потоков";
            }catch(JSONException e){error="Некорректный ответ радиокаталога";}
            catch(Exception e){error="Радиокаталог недоступен. Проверьте сеть.";}
            final String message=error;final List<Station> data=found;
            h.runOnUiThread(()->{
                if(h.isDestroyed()||h.isFinishing()||id!=generation||!loading.isShowing())return;
                loading.dismiss();if(h.kids())return;
                if(message==null){stations.clear();stations.addAll(data);results();}
                else new ru.tools.FieldDialog(h).setMessage(message).setPositiveButton("Повторить",(d,k)->search(query))
                    .setNeutralButton("Изменить поиск",(d,k)->form()).setNegativeButton("Закрыть",null).show();
            });
        });
        loading.setOnDismissListener(d->{generation++;t.interrupt();});loading.show();t.start();
    }
    void results(){
        if(h.kids())return;
        LinearLayout root=h.box(false);
        ListView rows=new ListView(h);ArrayList<String> labels=new ArrayList<>();
        for(Station s:stations)labels.add((h.starredUrls.contains(s.item.url)?"★  ":"")+s.item.title+(h.prefs().getInt("drops/"+Playlist.token(s.item.url),0)>=2?"  ·  нестабильно":"")+(s.item.country.isEmpty()?"":"  ·  "+s.item.country));
        rows.setAdapter(new ArrayAdapter<>(ru.tools.Fields.light(h),android.R.layout.simple_list_item_1,labels));
        AlertDialog dialog=new ru.tools.FieldDialog(h).setTitle("Радио мира • "+stations.size()).setView(root)
            .setNeutralButton("Случайный город",null)
            .setPositiveButton("Новый поиск",(d,k)->form()).setNegativeButton("Закрыть",null).create();
        Consumer<Integer> pick=k->{
            if(h.kids())return;
            Station s=stations.get(k);Item x=s.item;
            h.choose(x.title,new String[]{"Слушать",h.starredUrls.contains(x.url)?"Убрать из избранного":"Добавить в избранное","Стабильность станции"},i->{
                if(i==2){
                    String id=Playlist.token(x.url);
                    long time=h.prefs().getLong("played/"+id,0);
                    new ru.tools.FieldDialog(h).setTitle(x.title).setMessage("Обрывы и ошибки • "+h.prefs().getInt("drops/"+id,0)
                        +"\nУспешный запуск • "+(time==0?"нет данных":java.text.DateFormat.getDateTimeInstance().format(new Date(time))))
                        .setPositiveButton("Сбросить",(d,n)->h.prefs().edit().remove("drops/"+id).remove("played/"+id).apply())
                        .setNegativeButton("Закрыть",null).show();
                    return;
                }
                if(h.kids())return;
                if(i==0){List<Item> items=new ArrayList<>();for(Station a:stations)items.add(a.item);
                    dialog.dismiss();h.launch(x,items,true);return;}
                if(!h.stars.removeIf(a->a.url.equals(x.url)))h.stars.add(0,x);
                h.save("stars",h.stars);h.refresh();
                labels.set(k,(h.starredUrls.contains(x.url)?"★  ":"")+x.title+"  ·  "+x.country);
                ((ArrayAdapter<?>)rows.getAdapter()).notifyDataSetChanged();
            });
        };
        if(stations.stream().anyMatch(Station::mapped)){
            root.addView(new World(pick),-1,Math.min(h.dp(174),h.getResources().getDisplayMetrics().heightPixels/4));
        }
        rows.setOnItemClickListener((v,w,k,id)->pick.accept(k));
        root.addView(rows,new LinearLayout.LayoutParams(-1,0,1));
        int available=h.getResources().getDisplayMetrics().heightPixels;
        root.setMinimumHeight(Math.min(h.dp(470),(int)(available*.53)));
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->new RadioTrip(h,stations).randomCity(dialog));
        rows.setLayoutParams(new LinearLayout.LayoutParams(-1,Math.min(h.dp(270),Math.max(h.dp(98),available/3))));
    }
    final class World extends View {
        final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);final Path land=new Path();
        final Consumer<Integer> click;
        World(Consumer<Integer> click){
            super(h);this.click=click;setContentDescription("Карта станций. Все станции доступны и в списке.");
            setBackgroundColor(0xff102535);
            try(InputStream in=h.getResources().openRawResource(h.getResources().getIdentifier("radio_land","raw",h.getPackageName()))){
                JSONArray areas=new JSONArray(new String(Library.bytes(in,160000),"UTF-8"));
                for(int i=0;i<areas.length();i++){
                    JSONArray p=areas.getJSONArray(i);
                    for(int j=0;j<p.length();j+=2){
                        float x=180+p.getInt(j)/100f,y=90-p.getInt(j+1)/100f;
                        if(j==0)land.moveTo(x,y);else land.lineTo(x,y);
                    }
                    land.close();
                }
            }catch(Exception e){land.reset();}
        }
        float x(Station s){return (float)((s.lon+180)*getWidth()/360);}
        float y(Station s){return (float)((90-s.lat)*getHeight()/180);}
        protected void onDraw(Canvas c){
            ink.setColor(0xff325363);int saved=c.save();c.scale(getWidth()/360f,getHeight()/180f);c.drawPath(land,ink);c.restoreToCount(saved);
            ink.setColor(0xff70f6be);
            for(Station s:stations)if(s.mapped())c.drawCircle(x(s),y(s),h.dp(3),ink);
        }
        public boolean onTouchEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_UP){
                performClick();
                List<Integer> group=new ArrayList<>();List<String> labels=new ArrayList<>();
                for(int i=0;i<stations.size();i++){
                    Station s=stations.get(i);
                    if(s.mapped()&&Math.hypot(x(s)-e.getX(),y(s)-e.getY())<=h.dp(14)){group.add(i);labels.add(s.item.title);}
                }
                if(group.size()==1)click.accept(group.get(0));
                else if(!group.isEmpty())h.choose("Рядом на карте",labels.toArray(new String[0]),i->click.accept(group.get(i)));
            }
            return true;
        }
        public boolean performClick(){super.performClick();return true;}
    }
}
