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
    JSONArray stops;String current;MediaRecorder mic;MediaPlayer audio;View map;TextView toggle;
    void init()throws Exception{
        stops=new JSONArray(prefs.getString("route","[]"));
        info.setText("Автономная схема пути по координатам. Записи и заметки остаются на устройстве.");
        key(ru.atlas.one.R.drawable.atlas_map,"Пешком по карте .osm · офлайн",()->{if(stops.length()<2)say("Добавьте начальную и конечную точки");else pick("*/*",27);});
        key(ru.atlas.one.R.drawable.drop_layers,"Карта OSM • MBTiles",()->startActivity(new Intent(this,ru.atlas.one.Hub.class).putExtra("map",true)));
        key(ru.atlas.one.R.drawable.bt_add,"Добавить точку",()->ask("Название и заметка","",note->ask("Широта долгота • например 55.75 37.62","",s->{
            double[] xy=coordinates(s);
            if(xy==null||note.trim().isEmpty()){say("Проверьте две координаты и название");return;}
            stops.put(new JSONArray().put(note).put(Double.toString(xy[0])).put(Double.toString(xy[1])).put(UUID.randomUUID().toString()));store();
        })));
        key(ru.atlas.one.R.drawable.one_star,"Мои остановки",this::list);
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
                    stops=next;map.invalidate();
                }catch(Exception e){error(e);}
            });
        });
        toggle=key(ru.atlas.one.R.drawable.bt_pause,"Остановить запись",this::finishNote);toggle.setVisibility(View.GONE);
        map=new View(this){
            Paint p=new Paint(3);
            protected void onDraw(Canvas c){
                int w=getWidth(),h=getHeight(),n=stops.length();
                p.setColor(0xff20374c);p.setStrokeWidth(1);
                for(int j=0;j<w;j+=50)c.drawLine(j,0,j,h,p);for(int j=0;j<h;j+=50)c.drawLine(0,j,w,j,p);
                double a=90,b=-90,d=180,e=-180;
                for(int i=0;i<n;i++){JSONArray r=stops.optJSONArray(i);double x=r.optDouble(1),y=r.optDouble(2);a=Math.min(a,x);b=Math.max(b,x);d=Math.min(d,y);e=Math.max(e,y);}
                float x0=0,y0=0;p.setTextSize(dp(14));p.setStrokeWidth(dp(2));
                for(int i=0;i<n;i++){
                    JSONArray r=stops.optJSONArray(i);
                    float x=e==d?w/2:45+(float)((r.optDouble(2)-d)/(e-d)*(w-90)),y=b==a?h/2:60+(float)((b-r.optDouble(1))/(b-a)*(h-100));
                    p.setColor(ink);if(i>0)c.drawLine(x0,y0,x,y,p);c.drawCircle(x,y,dp(5),p);c.drawText(""+(i+1),x-8,y-20,p);x0=x;y0=y;
                }
            }
        };body.addView(map,-1,dp(300));
        key(ru.atlas.one.R.drawable.drop_download,"Импорт GPX или GeoJSON • просмотр",()->pick("*/*",2));
        key(ru.atlas.one.R.drawable.drop_up,"Экспорт GeoJSON",()->selectExport(false));
        key(ru.atlas.one.R.drawable.drop_up,"Экспорт трека GPX",()->selectExport(true));
        key(ru.atlas.one.R.drawable.bt_add,"Начать новый маршрут",()->confirm("Сохранить маршрут в резерве и начать новый? Это заменит предыдущий резерв.",()->{
            finishNote();if(stops.length()==0)return;
            prefs.edit().putString("previous",stops.toString()).putString("route","[]").apply();stops=new JSONArray();map.invalidate();
        }));
    }
    static double[] coordinates(String text){
        String[] parts=text.trim().replace(',','.').split("\\s+");
        if(parts.length!=2)return null;
        try{
            double lat=Double.parseDouble(parts[0]),lon=Double.parseDouble(parts[1]);
            return Math.abs(lat)<=90&&Math.abs(lon)<=180?new double[]{lat,lon}:null;
        }catch(NumberFormatException e){return null;}
    }
    void store(){put("route",stops.toString());map.invalidate();}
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
        if(c==27){
            String points=stops.toString();Uri uri=data.getData();
            work(()->{
                JSONArray saved=new JSONArray(points);JSONArray a=saved.getJSONArray(0),b=saved.getJSONArray(saved.length()-1);
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    return FootPaths.read(in).route(new double[]{a.getDouble(1),a.getDouble(2)},new double[]{b.getDouble(1),b.getDouble(2)});
                }
            },summary->show("От первой до последней точки",summary));return;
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
    String export;
    void selectExport(boolean gpx){
        int n=stops.length();if(n==0){say("Нет остановок");return;}
        String[] names=new String[n];boolean[] chosen=new boolean[n];
        for(int i=0;i<n;i++)names[i]=stops.optJSONArray(i).optString(0);
        new ru.tools.FieldDialog(this).setTitle("Точки для передачи • без звука")
            .setMultiChoiceItems(names,chosen,(d,i,on)->chosen[i]=on).setNegativeButton("Отмена",null)
            .setPositiveButton("Далее",(d,k)->menu("Что сохранить для передачи через Мост?",new String[]{"Только координаты","Координаты и заметки"},opt->{
                JSONArray list=new JSONArray();
                for(int i=0;i<n;i++)if(chosen[i]){
                    JSONArray r=stops.optJSONArray(i);
                    list.put(new JSONArray().put(opt==0?"Точка "+(list.length()+1):names[i]).put(r.optString(1)).put(r.optString(2)));
                }
                if(list.length()==0){say("Выберите точки");return;}
                export=list.toString();if(gpx)save("route.gpx","application/gpx+xml",3);else save("route.geojson","application/geo+json",1);
            })).show();
    }
    static class Preview{
        JSONArray rows=new JSONArray();int duplicate,bad;StringBuilder list=new StringBuilder();
        String summary(){return "Новых • "+rows.length()+"   Повторов • "+duplicate+"   Ошибок • "+bad+"\n"+list;}
    }
    static String point(double lat,double lon){return (lat+0.0)+","+(lon+0.0);}
    static Preview preview(String raw,String previous)throws Exception{
        JSONObject doc=new JSONObject(Gpx.toGeo(raw));
        if(!"FeatureCollection".equals(doc.optString("type")))throw new IOException("Нужен GeoJSON FeatureCollection");
        JSONArray items=doc.getJSONArray("features"),old=new JSONArray(previous);
        if(items.length()>500)throw new IOException("Разделите маршрут на части по 500 точек");
        Preview p=new Preview();HashSet<String> seen=new HashSet<>();
        for(int i=0;i<old.length();i++){JSONArray r=old.getJSONArray(i);seen.add(point(r.getDouble(1),r.getDouble(2)));}
        for(int i=0;i<items.length();i++)try{
            JSONObject f=items.getJSONObject(i),g=f.getJSONObject("geometry"),prop=f.optJSONObject("properties");
            JSONArray xy=g.getJSONArray("coordinates");double x=xy.getDouble(0),y=xy.getDouble(1);
            if(!"Feature".equals(f.optString("type"))||!"Point".equals(g.optString("type"))||
                !(xy.get(0) instanceof Number)||!(xy.get(1) instanceof Number)||!(Math.abs(x)<=180&&Math.abs(y)<=90))throw new JSONException("point");
            if(!seen.add(point(y,x))){p.duplicate++;p.list.append("\n№"+(i+1)+" • повтор");continue;}
            String name=prop==null?"":prop.optString("name","").trim();
            if(name.isEmpty())name="Точка "+(i+1);
            name=name.substring(0,Math.min(200,name.length()));
            p.rows.put(new JSONArray().put(name).put(""+y).put(""+x).put(UUID.randomUUID().toString()));
            p.list.append("\n"+name+" • "+point(y,x));
        }catch(JSONException bad){p.bad++;p.list.append("\n№"+(i+1)+" • неверная точка");}
        return p;
    }
}
