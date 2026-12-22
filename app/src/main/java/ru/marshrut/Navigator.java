package ru.marshrut;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.widget.TextView;
import java.util.*;
import org.json.*;
import ru.atlas.one.SheetPage;

public final class Navigator extends SheetPage implements LocationListener {
    JSONArray route;
    LocationManager manager;
    TextToSpeech voice;
    boolean ready,active;
    int index;
    TextView point;
    long lastSpoken,lastPlan=-1;
    FootPaths graph;
    TextView directions;
    int revision;
    int threshold,offCourse;
    boolean courseUp;
    float heading;
    Location last,home;
    RouteMap map;
    TextView homeText,arrow,margin;
    final android.os.Handler timer=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable stale=()->{
        if(!active||last==null)return;
        long elapsed=android.os.SystemClock.elapsedRealtime()-last.getElapsedRealtimeNanos()/1000000;
        if(elapsed>30000){
            hideArrow();offCourse=0;
            status.setText("Последнее положение • "+elapsed/1000+" с назад. Жду новую позицию");
        }
    };
    static boolean reliableCourse(Location loc){
        return loc.hasSpeed()&&loc.getSpeed()>=1.2f&&loc.hasAccuracy()&&loc.getAccuracy()>0&&loc.getAccuracy()<=25&&
            loc.hasBearing()&&(!loc.hasBearingAccuracy()||loc.getBearingAccuracyDegrees()<=25);
    }
    static int consecutive(int previous,double distance,float accuracy,int threshold){
        return accuracy>0&&accuracy<=35&&distance>threshold+accuracy?Math.min(3,previous+1):0;
    }
    void thresholdMenu(){
        int[] values={25,45,75,120};
        new ru.tools.FieldDialog(this).setTitle("Порог отклонения плюс погрешность GPS")
            .setItems(new String[]{"25 м","45 м","75 м","120 м"},(d,i)->{
                threshold=values[i];offCourse=0;
                margin.setText("Порог отклонения • "+threshold+" м");
                getSharedPreferences("data.marshrut",0).edit().putInt("deviation",threshold).apply();
            }).show();
    }
    void hideArrow(){
        if(arrow!=null){arrow.setText("—");arrow.setRotation(0);}
        if(homeText!=null&&home!=null)homeText.setText("Место старта сохранено • жду свежую позицию");
    }
    void saveHome(){
        if(!active||last==null||!current(last.getElapsedRealtimeNanos()/1000000,android.os.SystemClock.elapsedRealtime())||
            !last.hasAccuracy()||last.getAccuracy()<=0||last.getAccuracy()>35){
            homeText.setText("Начните навигацию и дождитесь точной позиции GPS");return;
        }
        home=new Location(last);
        getSharedPreferences("data.marshrut",0).edit().putString("homeLat",Double.toString(home.getLatitude()))
            .putString("homeLon",Double.toString(home.getLongitude())).apply();
        returnBearing(last);
    }
    void returnBearing(Location loc){
        if(home==null)return;
        float distance=loc.distanceTo(home),bearing=(loc.bearingTo(home)+360)%360;
        boolean moving=reliableCourse(loc)&&distance>Math.max(3,loc.getAccuracy());
        arrow.setText(moving?"↑":"—");arrow.setRotation(moving?bearing-loc.getBearing():0);
        homeText.setText("К старту по прямой • "+Math.round(distance)+" м • азимут "+Math.round(bearing)+"°"+
            (moving?"\nСтрелка относительно курса":"\nБез точного курса стрелка выключена"));
    }
    static double deviation(double lat,double lon,double a,double b,double c,double d){
        double scale=Math.cos(Math.toRadians(lat));
        double x=(b-lon)*scale,y=a-lat,dx=(d-b)*scale,dy=c-a;
        double norm=dx*dx+dy*dy;
        double t=norm==0?0:Math.max(0,Math.min(1,-(x*dx+y*dy)/norm));
        return 111195*Math.hypot(x+t*dx,y+t*dy);
    }
    void reroute(Location loc,JSONArray destination,long now)throws JSONException{
        if(index==0||!loc.hasAccuracy()){offCourse=0;return;}
        double lat=loc.getLatitude(),lon=loc.getLongitude();
        double a=destination.getDouble(1),b=destination.getDouble(2);
        JSONArray prev=route.getJSONArray(Math.max(0,index-1));
        if(!Gpx.linked(prev,destination)){offCourse=0;return;}
        double drift=deviation(lat,lon,prev.getDouble(1),prev.getDouble(2),a,b);
        offCourse=consecutive(offCourse,drift,loc.getAccuracy(),threshold);
        if(offCourse<3){
            if(offCourse==0&&lastPlan>=0){directions.setText("");revision++;lastPlan=-1;}
            return;
        }
        if(lastPlan>=0&&now-lastPlan<30000)return;
        lastPlan=now;int request=revision;
        String warning="Отклонение от отрезка • "+Math.round(drift)+" м. Порог "+threshold+" м.\n";
        directions.setText(warning);
        if(graph==null)return;
        FootPaths local=graph;
        work(()->{
            try{return local.route(new double[]{lat,lon},new double[]{a,b});}
            catch(java.io.IOException missing){return missing.getMessage()+" Выберите OSM с дорогами до точки.";}
        },text->{if(active&&request==revision)directions.setText(warning+text);});
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request!=28||result!=RESULT_OK||data==null||data.getData()==null)return;
        work(()->{
            try(java.io.InputStream in=getContentResolver().openInputStream(data.getData())){return FootPaths.read(in);}
        },map->{graph=map;revision++;lastPlan=-1;directions.setText("Карта загружена. При трёх последовательных отклонениях от отрезка появится путь к текущей точке.");});
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        try{route=new JSONArray(getSharedPreferences("data.marshrut",0).getString("route","[]"));}
        catch(JSONException e){route=new JSONArray();}
        showPage("По точкам маршрута",route.length()==0?"Добавьте остановки или импортируйте GPX в «Маршруте».":"GPS без интернета. Расстояние и азимут по прямой. Не учитывает дороги, препятствия и правила движения.");
        if(route.length()==0)return;
        manager=getSystemService(LocationManager.class);
        index=b==null?0:Math.max(0,Math.min(b.getInt("index"),route.length()-1));
        android.content.SharedPreferences settings=getSharedPreferences("data.marshrut",0);
        threshold=settings.getInt("deviation",45);
        point=action("",this::next);
        map=new RouteMap(this,()->route);page.addView(map,-1,dp(210));
        action("Ориентация по курсу",()->{
            courseUp=true;
            if(last!=null&&active&&current(last.getElapsedRealtimeNanos()/1000000,android.os.SystemClock.elapsedRealtime())&&reliableCourse(last)){
                heading=last.getBearing();map.orient(heading);
            }else status.setText("Жду движения с точным курсом GPS");
        });
        action("Север сверху",()->{courseUp=false;heading=0;map.orient(0);});
        margin=action("Порог отклонения • "+threshold+" м",this::thresholdMenu);
        action("Перестроение пешком · выбрать карту OSM",()->startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),28));
        directions=ru.tools.Fields.note(this,"");page.addView(directions);
        prompt();
        action("Начать навигацию",this::startGps);
        action("Предыдущая точка",()->{index=Math.max(0,index-1);prompt();});
        action("Остановить навигацию",this::stopGps);
        homeText=ru.tools.Fields.note(this,"Сохраните старт для возврата по прямой без интернета.");
        page.addView(homeText);
        arrow=ru.tools.Fields.note(this,"—");arrow.setGravity(android.view.Gravity.CENTER);arrow.setTextSize(38);
        android.widget.LinearLayout.LayoutParams layout=new android.widget.LinearLayout.LayoutParams(dp(64),dp(64));
        layout.gravity=android.view.Gravity.CENTER_HORIZONTAL;page.addView(arrow,layout);
        if(settings.contains("homeLat")&&settings.contains("homeLon"))try{
            home=new Location("saved");
            home.setLatitude(Double.parseDouble(settings.getString("homeLat","")));
            home.setLongitude(Double.parseDouble(settings.getString("homeLon","")));
            hideArrow();
        }catch(NumberFormatException invalid){home=null;}
        action("Сохранить текущую позицию как старт",this::saveHome);
        action("Забыть место старта",()->{
            home=null;settings.edit().remove("homeLat").remove("homeLon").apply();hideArrow();
            homeText.setText("Место старта удалено");
        });
        action("Включить голосовые подсказки",()->{
            if(voice!=null)return;
            voice=new TextToSpeech(this,code->{
                if(voice==null||isDestroyed())return;
                if(code==TextToSpeech.SUCCESS&&voice.getVoices()!=null)for(android.speech.tts.Voice v:voice.getVoices()){
                    if(!v.isNetworkConnectionRequired()&&"ru".equals(v.getLocale().getLanguage())&&voice.setVoice(v)==TextToSpeech.SUCCESS){ready=true;break;}
                }
                status.setText(ready?"Локальная озвучка включена":"Нет локального русского голоса");
            });
        });
    }
    void prompt(){
        JSONArray row=route.optJSONArray(index);
        point.setText((index+1)+" из "+route.length()+"  ·  "+(row==null?"—":row.optString(0))+"\nПерейти к следующей   ›");
        offCourse=0;if(map!=null)map.select(index);
        lastSpoken=0;lastPlan=-1;revision++;if(directions!=null)directions.setText("");
    }
    void next(){
        if(index+1<route.length()){index++;prompt();}
        else{stopGps();status.setText("Маршрут завершён");}
    }
    void startGps(){
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},8);return;
        }
        try{
            if(manager==null||!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)){status.setText("Включите GPS");return;}
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,2000,2,this);
            active=true;status.setText("Ожидаю сигнал GPS…");
        }catch(RuntimeException e){status.setText("GPS недоступен");}
    }
    @Override public void onRequestPermissionsResult(int n,String[] p,int[] result){
        super.onRequestPermissionsResult(n,p,result);
        if(n==8&&result.length>0&&result[0]==0)startGps();else status.setText("Нужен доступ к точному местоположению");
    }
    static boolean current(long stamp,long now){return stamp>0&&stamp<=now&&now-stamp<=30000;}
    static boolean arrived(float distance,float accuracy){return accuracy>0&&accuracy<=35&&distance<=Math.max(12,accuracy);}
    @Override public void onLocationChanged(Location loc){
        if(!active)return;
        long stamp=loc.getElapsedRealtimeNanos()/1000000;
        long at=android.os.SystemClock.elapsedRealtime();
        if(!current(stamp,at)){
            offCourse=0;hideArrow();
            status.setText(stamp<=0||stamp>at?"Время точки GPS неизвестно":"Последняя точка • "+(at-stamp)/1000+" с назад. Жду новую позицию");
            return;
        }
        try{
            last=new Location(loc);timer.removeCallbacks(stale);timer.postDelayed(stale,30001-(at-stamp));
            if(courseUp&&reliableCourse(loc))heading=loc.getBearing();
            map.position(loc.getLatitude(),loc.getLongitude(),heading);
            returnBearing(loc);
            JSONArray r=route.getJSONArray(index);
            float[] data=new float[2];
            Location.distanceBetween(loc.getLatitude(),loc.getLongitude(),r.getDouble(1),r.getDouble(2),data);
            String s=r.getString(0)+"\n"+Math.round(data[0])+" м · азимут "+((Math.round(data[1])+360)%360)+"°";
            long now=android.os.SystemClock.elapsedRealtime();
            boolean near=arrived(data[0],loc.getAccuracy());
            status.setText(s+"\nТочность GPS ±"+Math.round(loc.getAccuracy())+" м");
            if(near)next();else reroute(loc,r,now);
            if(ready&&(near||lastSpoken==0||now-lastSpoken>45000)){
                voice.speak(near?"Точка достигнута":s,TextToSpeech.QUEUE_FLUSH,null,"route");lastSpoken=now;
            }
        }catch(JSONException e){stopGps();status.setText("Неверная точка маршрута");}
    }
    @SuppressWarnings("deprecation") // Required by LocationListener on Android 8.
    public void onStatusChanged(String p,int state,Bundle data){}
    public void onProviderEnabled(String p){}
    public void onProviderDisabled(String p){stopGps();status.setText("GPS отключён");}
    void stopGps(){
        revision++;offCourse=0;hideArrow();timer.removeCallbacks(stale);last=null;
        if(active){manager.removeUpdates(this);active=false;}
        if(voice!=null)voice.stop();
        status.setText("Навигация остановлена");
    }
    @Override protected void onSaveInstanceState(Bundle b){b.putInt("index",index);super.onSaveInstanceState(b);}
    @Override protected void onStop(){stopGps();super.onStop();}
    @Override protected void onDestroy(){if(voice!=null)voice.shutdown();super.onDestroy();}
}
