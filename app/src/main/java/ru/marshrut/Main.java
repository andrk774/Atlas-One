package ru.marshrut;
import android.content.*;
import android.net.Uri;
import android.media.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;
public class Main extends Desk {
    JSONArray stops;String current;MediaRecorder mic;MediaPlayer audio;RouteMap map;TextView toggle;
    void init()throws Exception{
        stops=new JSONArray(prefs.getString("route","[]"));
        info.setText("Автономная схема пути по координатам. Записи и заметки остаются на устройстве.");
        key(ru.atlas.one.R.drawable.atlas_map,"Пешком по карте .osm · офлайн",()->{if(stops.length()<2)say("Добавьте начальную и конечную точки");else pick("*/*",27);});
        key(ru.atlas.one.R.drawable.drop_layers,"Карта OSM • MBTiles",()->startActivity(new Intent(this,ru.atlas.one.Hub.class).putExtra("map",true)));
        key(ru.atlas.one.R.drawable.bt_add,"Добавить точку",()->ask("Название и заметка","",note->ask("Широта долгота • например 55.75 37.62","",s->{
            double[] xy=coordinates(s);
            if(note.trim().isEmpty()){say("Введите название");return;}
            if(xy!=null){addPoint(note,xy);return;}
            double[] swap=swapped(s);
            if(swap==null){say("Проверьте широту и долготу");return;}
            confirm("Широта вне диапазона ±90°. Поменять координаты местами?\nШирота • "+swap[0]+"\nДолгота • "+swap[1],()->addPoint(note,swap));
        })));
        key(ru.atlas.one.R.drawable.one_star,"Мои остановки",this::list);
        key(ru.atlas.one.R.drawable.atlas_transfer,"Обратный маршрут",()->{
            if(stops.length()<2){say("Добавьте две точки");return;}
            confirm("Развернуть маршрут? Текущий порядок сохранится в резерве вместо прежнего.",()->{
                finishNote();
                try{
                    JSONArray copy=reverse(stops);
                    prefs.edit().putString("previous",stops.toString()).putString("route",copy.toString()).apply();
                    stops=copy;refresh();
                }catch(Exception e){error(e);}
            });
        });
        key(ru.atlas.one.R.drawable.drop_layers,"Комплект поездки • офлайн",()->TripBundle.menu(this));
        key(ru.atlas.one.R.drawable.drop_launch,"Навигация по точкам • GPS",()->startActivity(new Intent(this,Navigator.class)));
        key(ru.atlas.one.R.drawable.atlas_car,"Android Auto • показ остановок",()->{
            boolean active=prefs.getBoolean("share_route",false);
            confirm(active?"Скрыть остановки с экрана автомобиля?":"Показывать сохранённые названия и координаты в Android Auto? Выбор точки передаст её установленному навигатору.",()->{
                prefs.edit().putBoolean("share_route",!active).apply();
                say(active?"Остановки скрыты":"Остановки доступны в Android Auto");
            });
        });
        key(ru.atlas.one.R.drawable.atlas_transfer,"Поменять маршруты местами",()->{
            if(get("previous").isEmpty()){say("Резервного маршрута нет");return;}
            confirm("Открыть предыдущий маршрут и сохранить текущий в резерве?",()->{
                try{finishNote();JSONArray next=new JSONArray(get("previous"));
                    prefs.edit().putString("previous",stops.toString()).putString("route",next.toString()).apply();
                    stops=next;refresh();
                }catch(Exception e){error(e);}
            });
        });
        toggle=key(ru.atlas.one.R.drawable.bt_pause,"Остановить запись",this::finishNote);toggle.setVisibility(View.GONE);
        map=new RouteMap(this,()->stops);body.addView(map,-1,dp(300));
        TextView measurement=label(Gpx.summary(stops),15,ink);

        TextView ruler=key(ru.atlas.one.R.drawable.atlas_map,"Измерить линию на схеме",()->{
            if(stops.length()==0){say("Сначала добавьте точки для масштаба схемы");return;}
            measuring=!measuring;map.measure(measuring);
            if(!measuring)measurement.setText(Gpx.summary(stops));
        });
        TextView undo=key(ru.atlas.one.R.drawable.bt_pause,"Отменить последнюю точку измерения",map::undo);
        undo.setVisibility(View.GONE);
        map.report=message->{
            undo.setVisibility(measuring?View.VISIBLE:View.GONE);
            ruler.setText(measuring?"Завершить измерение":"Измерить линию на схеме");
            measurement.setText(message);
        };
        summary=measurement;
        key(ru.atlas.one.R.drawable.atlas_map,"Проверить границы карты MBTiles",()->pick("*/*",66));
        key(ru.atlas.one.R.drawable.drop_layers,"Профиль высоты и расстояние",()->Elevation.show(this));
        key(ru.atlas.one.R.drawable.bt_clock,"Темп по километрам",()->{
            try{show("Километровые отрезки",Gpx.laps(stops));}catch(IllegalArgumentException invalid){say(invalid.getMessage());}
        });
        key(ru.atlas.one.R.drawable.drop_download,"Импорт GPX или GeoJSON • просмотр",()->pick("*/*",2));
        key(ru.atlas.one.R.drawable.drop_up,"Экспорт GeoJSON",()->selectExport(false));
        key(ru.atlas.one.R.drawable.drop_up,"Экспорт трека GPX",()->selectExport(true));
        key(ru.atlas.one.R.drawable.bt_add,"Начать новый маршрут",()->confirm("Сохранить маршрут в резерве и начать новый? Это заменит предыдущий резерв.",()->{
            finishNote();if(stops.length()==0)return;
            prefs.edit().putString("previous",stops.toString()).putString("route","[]").apply();stops=new JSONArray();refresh();
        }));
    }
    void addPoint(String note,double[] xy){
        stops.put(new JSONArray().put(note).put(Double.toString(xy[0])).put(Double.toString(xy[1])).put(UUID.randomUUID().toString()));store();
    }
    static double[] swapped(String text){
        if(coordinates(text)!=null)return null;
        String[] parts=text.trim().split("\\s+");
        return parts.length==2?coordinates(parts[1]+" "+parts[0]):null;
    }
    static double[] coordinates(String text){
        String[] parts=text.trim().replace(',','.').split("\\s+");
        if(parts.length!=2)return null;
        try{
            double lat=Double.parseDouble(parts[0]),lon=Double.parseDouble(parts[1]);
            return Math.abs(lat)<=90&&Math.abs(lon)<=180?new double[]{lat,lon}:null;
        }catch(NumberFormatException e){return null;}
    }
    private TextView summary;
    private boolean measuring;
    void refresh(){
        measuring=false;map.measure(false);map.invalidate();
        if(summary!=null)summary.setText(Gpx.summary(stops));
    }
    void store(){put("route",stops.toString());refresh();}
    void list(){
        if(mic!=null){say("Сначала завершите запись");return;}
        String[] names=new String[stops.length()];for(int i=0;i<names.length;i++)names[i]=(i+1)+" • "+stops.optJSONArray(i).optString(0);
        menu("Остановки",names,i->{
            JSONArray r=stops.optJSONArray(i);String xy=r.optString(1)+","+r.optString(2);File f=new File(getFilesDir(),r.optString(3)+".m4a");
            menu(names[i]+"\n"+xy,new String[]{"Открыть в картах","Добавить голосовую заметку","Слушать","Изменить текст","Ехать на автомобиле"},k->{
                try{
                    if(k==0)open(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:"+xy+"?q="+xy)));
                    if(k==4){
                        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("google.navigation:q="+xy+"&mode=d")));}
                        catch(ActivityNotFoundException e){open(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:0,0?q="+xy)));}
                    }
                    if(k==1){
                        if(f.exists()){say("Для этой точки запись уже есть");return;}
                        if(checkSelfPermission("android.permission.RECORD_AUDIO")!=0){requestPermissions(new String[]{"android.permission.RECORD_AUDIO"},12);return;}
                        releaseAudio();current=f.getPath();mic=ru.tools.Platform.recorder(this);mic.setAudioSource(1);mic.setOutputFormat(2);mic.setAudioEncoder(3);mic.setOutputFile(current);mic.prepare();mic.start();toggle.setVisibility(View.VISIBLE);
                    }
                    if(k==2){
                        if(!f.isFile()||f.length()==0){say("Для этой остановки ещё нет записи");return;}
                        releaseAudio();audio=new MediaPlayer();audio.setDataSource(f.getPath());
                        audio.setOnPreparedListener(mp->{if(mp==audio)try{mp.start();}catch(IllegalStateException e){releaseAudio();error(e);}});
                        audio.setOnCompletionListener(mp->{if(mp==audio)releaseAudio();});
                        audio.setOnErrorListener((mp,w,x)->{if(mp==audio){releaseAudio();say("Ошибка аудиозаписи");}return true;});
                        audio.prepareAsync();
                    }
                    if(k==3)ask("Заметка",r.optString(0),s->{try{r.put(0,s);store();}catch(Exception e){error(e);}});
                }catch(Exception e){releaseAudio();finishNote();error(e);}
            });
        });
    }
    void finishNote(){if(mic!=null){try{mic.stop();}catch(Exception e){new File(current).delete();}mic.release();mic=null;toggle.setVisibility(View.GONE);}}
    void releaseAudio(){
        MediaPlayer old=audio;audio=null;
        if(old!=null)old.release();
    }
    protected void onStop(){finishNote();releaseAudio();super.onStop();}
    protected void onActivityResult(int c,int r,Intent data){
        if(r!=RESULT_OK||data==null||data.getData()==null)return;
        if(c==TripBundle.WITH_MAP){TripBundle.store(this,data.getData());return;}
        if(c==TripBundle.EXPORT){TripBundle.export(this,data.getData());return;}
        if(c==66){
            String snapshot=stops.toString();
            work(()->Coverage.read(this,data.getData(),snapshot),levels->{
                if(!snapshot.equals(stops.toString())){say("Маршрут изменился. Повторите проверку.");return;}
                String[] labels=new String[levels.size()+1];
                for(int i=0;i<levels.size();i++)labels[i]=levels.get(i).label();
                labels[levels.size()]="Скрыть границы";
                menu("Проверка точек • "+levels.get(0).millis()+" мс. Красный цвет отмечает выход за рамку. Для поиска пропусков нужен индекс, до 4096 тайлов.",labels,n->{
                    if(!snapshot.equals(stops.toString())){say("Маршрут изменился. Повторите проверку.");return;}
                    map.coverage(n==levels.size()?null:levels.get(n));
                    summary.setText(Gpx.summary(stops)+"\n"+labels[n]);
                });
            });return;
        }
        if(c==27){
            Uri uri=data.getData();String snapshot=stops.toString();
            boolean[] checked=new boolean[Math.max(0,stops.length()-2)];Arrays.fill(checked,true);
            String[] names=new String[checked.length];
            for(int i=0;i<names.length;i++)names[i]=stops.optJSONArray(i+1).optString(0);
            Runnable build=()->work(()->{
                JSONArray saved=new JSONArray(snapshot),path=new JSONArray();
                for(int i=0;i<saved.length();i++)if(i==0||i==saved.length()-1||checked[i-1])path.put(saved.getJSONArray(i));
                try(InputStream in=getContentResolver().openInputStream(uri)){return FootPaths.read(in).via(path);}
            },summary->show("Пешком через выбранные остановки",summary));
            if(checked.length==0)build.run();
            else new ru.tools.FieldDialog(this).setTitle("Обязательные промежуточные остановки")
                .setMultiChoiceItems(names,checked,(d,i,on)->checked[i]=on)
                .setNegativeButton("Отмена",null).setPositiveButton("Проложить",(d,k)->build.run()).show();
            return;
        }
        if(c==2){
            String before=stops.toString();
            work(()->preview(text(getContentResolver().openInputStream(data.getData())),before),p->{
                if(p.rows.length()==0){show("Нет новых точек",p.summary());return;}
                confirm(p.summary()+"\nДобавить в маршрут?",()->{
                    if(!stops.toString().equals(before)){say("Маршрут изменился. Повторите импорт");return;}
                    put("previous",before);
                    for(int j=0;j<p.rows.length();j++)stops.put(p.rows.opt(j));
                    store();say("Добавлено • "+p.rows.length());
                });
            });return;
        }
        if((c!=1&&c!=3)||export==null)return;
        String snapshot=export;export=null;
        work(()->{
            JSONArray stops=new JSONArray(snapshot);
            JSONArray features=new JSONArray();
            for(int i=0;i<stops.length();i++){
                JSONArray x=stops.getJSONArray(i);
                features.put(new JSONObject().put("type","Feature").put("properties",new JSONObject().put("name",x.getString(0))).put("geometry",new JSONObject().put("type","Point").put("coordinates",new JSONArray().put(x.getDouble(2)).put(x.getDouble(1)))));
            }
            byte[] payload=c==3?Gpx.track(stops):new JSONObject().put("type","FeatureCollection").put("features",features).toString().getBytes("UTF-8");
            try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                if(out==null)throw new IOException("Файл недоступен");
                out.write(payload);
            }
            return true;
        },ok->say("Сохранено"));
    }
    static JSONArray reverse(JSONArray rows)throws JSONException{
        JSONArray copy=new JSONArray(rows.toString()),result=new JSONArray();
        for(int n=copy.length()-1;n>=0;n--)result.put(copy.getJSONArray(n));
        return result;
    }
    static JSONArray select(JSONArray stops,boolean[] chosen,boolean notes,int radius){
        JSONArray list=new JSONArray();
        for(int i=0;i<chosen.length;i++)if(chosen[i]){
            JSONArray r=stops.optJSONArray(i);
            if(radius>0&&(distance(r,stops.optJSONArray(0))<=radius||distance(r,stops.optJSONArray(stops.length()-1))<=radius))continue;
            JSONArray item=new JSONArray().put(notes?r.optString(0):"Точка "+(list.length()+1)).put(r.optString(1)).put(r.optString(2));
            if(Gpx.metadata(r)!=null){
                JSONObject safe=new JSONObject();
                try{safe.put("segment",Gpx.segment(r));}catch(JSONException impossible){throw new IllegalStateException(impossible);}
                item.put("").put(notes?Gpx.metadata(r):safe);
            }
            list.put(item);
        }
        return list;
    }
    static double distance(JSONArray a,JSONArray b){
        return metres(a.optDouble(1),a.optDouble(2),b.optDouble(1),b.optDouble(2));
    }
    static double metres(double a,double b,double c,double d){
        double lat1=Math.toRadians(a),lat2=Math.toRadians(c);
        double h=Math.pow(Math.sin((lat1-lat2)*.5),2)+Math.cos(lat1)*Math.cos(lat2)*
                Math.pow(Math.sin(Math.toRadians(b-d)*.5),2);
        return 12742000*Math.asin(Math.sqrt(Math.min(h,1)));
    }
    String export;
    void selectExport(boolean gpx){
        int n=stops.length();if(n==0){say("Нет остановок");return;}
        String snapshot=stops.toString();
        String[] names=new String[n];boolean[] chosen=new boolean[n];
        for(int i=0;i<n;i++)names[i]=stops.optJSONArray(i).optString(0);
        new ru.tools.FieldDialog(this).setTitle("Точки для передачи • без звука")
            .setMultiChoiceItems(names,chosen,(d,i,on)->chosen[i]=on).setNegativeButton("Отмена",null)
            .setPositiveButton("Далее",(d,k)->menu("Что сохранить для передачи через Мост?",new String[]{"Только координаты","Координаты и заметки"+(gpx?" • с высотой и временем":"")},opt->
                menu("Скрыть точки у старта и финиша?",new String[]{"Оставить все выбранные","В радиусе 100 м","В радиусе 500 м","В радиусе 1 км"},choice->{
                    try{
                        JSONArray list=select(new JSONArray(snapshot),chosen,opt==1,new int[]{0,100,500,1000}[choice]);
                        if(list.length()==0){say("Нет точек для экспорта");return;}
                        export=list.toString();if(gpx)save("route.gpx","application/gpx+xml",3);else save("route.geojson","application/geo+json",1);
                    }catch(JSONException bad){say("Повторите выбор точек");}
                }))).show();
    }
    static class Preview{
        JSONArray rows=new JSONArray();int duplicate,bad;StringBuilder list=new StringBuilder();
        String summary(){return Gpx.summary(rows)+"\nНовых • "+rows.length()+"   Повторов • "+duplicate+"   Ошибок • "+bad+"\n"+list;}
    }
    static String point(double lat,double lon){return (lat+0.0)+","+(lon+0.0);}
    static Preview preview(String raw,String previous)throws Exception{
        if(raw.startsWith("\ufeff"))raw=raw.substring(1);
        JSONObject doc=new JSONObject(Gpx.toGeo(raw));
        if(!"FeatureCollection".equals(doc.optString("type")))throw new IOException("Нужен GeoJSON FeatureCollection");
        JSONArray items=doc.getJSONArray("features"),old=new JSONArray(previous);
        if(items.length()>500)throw new IOException("Разделите маршрут на части по 500 точек");
        Preview p=new Preview();HashSet<String> seen=new HashSet<>();
        boolean gpx=raw.trim().startsWith("<");
        for(int i=0;i<old.length();i++){JSONArray r=old.getJSONArray(i);seen.add(point(r.getDouble(1),r.getDouble(2)));}
        for(int i=0;i<items.length();i++)try{
            JSONObject f=items.getJSONObject(i),g=f.getJSONObject("geometry"),prop=f.optJSONObject("properties");
            JSONArray xy=g.getJSONArray("coordinates");double x=xy.getDouble(0),y=xy.getDouble(1);
            if(!"Feature".equals(f.optString("type"))||!"Point".equals(g.optString("type"))||
                !(xy.get(0) instanceof Number)||!(xy.get(1) instanceof Number)||!(Math.abs(x)<=180&&Math.abs(y)<=90))throw new JSONException("point");
            if(gpx?seen.contains(point(y,x)):!seen.add(point(y,x))){p.duplicate++;p.list.append("\n№"+(i+1)+" • повтор");continue;}
            String name=prop==null?"":prop.optString("name","").trim();
            if(name.isEmpty())name="Точка "+(i+1);
            name=name.substring(0,Math.min(200,name.length()));
            JSONArray row=new JSONArray().put(name).put(""+y).put(""+x).put(UUID.randomUUID().toString());
            if(gpx&&prop!=null&&prop.optJSONObject("gpx")!=null)row.put(prop.optJSONObject("gpx"));
            p.rows.put(row);
            p.list.append("\n"+name+" • "+point(y,x));
        }catch(JSONException bad){p.bad++;p.list.append("\n№"+(i+1)+" • неверная точка");}
        return p;
    }
}
