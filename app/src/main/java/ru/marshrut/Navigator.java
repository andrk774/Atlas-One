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
    static double deviation(double lat,double lon,double a,double b,double c,double d){
        double scale=Math.cos(Math.toRadians(lat));
        double x=(b-lon)*scale,y=a-lat,dx=(d-b)*scale,dy=c-a;
        double norm=dx*dx+dy*dy;
        double t=norm==0?0:Math.max(0,Math.min(1,-(x*dx+y*dy)/norm));
        return 111195*Math.hypot(x+t*dx,y+t*dy);
    }
    void reroute(Location loc,JSONArray destination,long now)throws JSONException{
        if(graph==null||!loc.hasAccuracy()||loc.getAccuracy()>30||lastPlan>=0&&now-lastPlan<30000)return;
        double lat=loc.getLatitude(),lon=loc.getLongitude();
        double a=destination.getDouble(1),b=destination.getDouble(2);
        JSONArray prev=route.getJSONArray(Math.max(0,index-1));
        if(deviation(lat,lon,prev.getDouble(1),prev.getDouble(2),a,b)<Math.max(45,2*loc.getAccuracy()))return;
        lastPlan=now;int request=revision;
        FootPaths local=graph;
        work(()->{
            try{return local.route(new double[]{lat,lon},new double[]{a,b});}
            catch(java.io.IOException missing){return missing.getMessage()+" Выберите OSM с дорогами до точки.";}
        },text->{if(active&&request==revision)directions.setText(text);});
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request!=28||result!=RESULT_OK||data==null||data.getData()==null)return;
        work(()->{
            try(java.io.InputStream in=getContentResolver().openInputStream(data.getData())){return FootPaths.read(in);}
        },map->{graph=map;revision++;lastPlan=-1;directions.setText("Карта загружена. При отклонении от отрезка на 45 м и более появится путь к текущей точке.");});
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        try{route=new JSONArray(getSharedPreferences("data.marshrut",0).getString("route","[]"));}
        catch(JSONException e){route=new JSONArray();}
        showPage("По точкам маршрута",route.length()==0?"Добавьте остановки или импортируйте GPX в «Маршруте».":"GPS без интернета. Расстояние и азимут по прямой. Не учитывает дороги, препятствия и правила движения.");
        if(route.length()==0)return;
        manager=getSystemService(LocationManager.class);
        index=b==null?0:Math.max(0,Math.min(b.getInt("index"),route.length()-1));
        point=action("",this::next);
        action("Перестроение пешком · выбрать карту OSM",()->startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),28));
        directions=ru.tools.Fields.note(this,"");page.addView(directions);
        prompt();
        action("Начать навигацию",this::startGps);
        action("Предыдущая точка",()->{index=Math.max(0,index-1);prompt();});
        action("Остановить навигацию",this::stopGps);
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
    static boolean arrived(float distance,float accuracy){return accuracy>0&&accuracy<=35&&distance<=Math.max(12,accuracy);}
    @Override public void onLocationChanged(Location loc){
        if(!active)return;
        try{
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
        revision++;
        if(active){manager.removeUpdates(this);active=false;}
        if(voice!=null)voice.stop();
        status.setText("Навигация остановлена");
    }
    @Override protected void onSaveInstanceState(Bundle b){b.putInt("index",index);super.onSaveInstanceState(b);}
    @Override protected void onStop(){stopGps();super.onStop();}
    @Override protected void onDestroy(){if(voice!=null)voice.shutdown();super.onDestroy();}
}
