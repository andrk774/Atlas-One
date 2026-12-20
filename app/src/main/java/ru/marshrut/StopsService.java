package ru.marshrut;

import android.content.*;
import android.net.Uri;
import androidx.car.app.*;
import androidx.car.app.model.*;
import androidx.car.app.constraints.ConstraintManager;
import androidx.car.app.validation.HostValidator;
import androidx.lifecycle.*;
import org.json.*;
import java.util.*;

public final class StopsService extends CarAppService {
    @Override public HostValidator createHostValidator(){
        return new HostValidator.Builder(this)
            .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build();
    }
    @Override public Session onCreateSession(){
        return new Session(){
            @Override public Screen onCreateScreen(Intent intent){return new Stops(getCarContext(),0);}
        };
    }
    static final class Stop{
        final double lat,lon;final String title;
        Stop(String label,double latitude,double longitude){
            title=label;lat=latitude;lon=longitude;
        }
        String coordinates(){return Double.toString(lat)+","+Double.toString(lon);}
        Intent navigate(){return new Intent(CarContext.ACTION_NAVIGATE,Uri.parse("geo:0,0?q="+coordinates()));}
    }
    static List<Stop> points(SharedPreferences prefs){
        List<Stop> list=new ArrayList<>();
        if(!prefs.getBoolean("share_route",false))return list;
        try{
            JSONArray rows=new JSONArray(prefs.getString("route","[]"));
            for(int i=0;i<rows.length();i++){
                JSONArray row=rows.optJSONArray(i);if(row==null)continue;
                double lat=row.optDouble(1),lon=row.optDouble(2);
                String title=row.optString(0).trim();
                if(!title.isEmpty()&&Math.abs(lat)<=90&&Math.abs(lon)<=180)
                    list.add(new Stop(title,lat,lon));
            }
        }catch(JSONException ignored){}
        return list;
    }
    static final class Stops extends Screen implements DefaultLifecycleObserver,SharedPreferences.OnSharedPreferenceChangeListener{
        final SharedPreferences prefs;final int start;
        Stops(CarContext context,int start){
            super(context);this.start=start;prefs=context.getSharedPreferences("data.marshrut",0);
            getLifecycle().addObserver(this);
        }
        @Override public void onStart(LifecycleOwner l){prefs.registerOnSharedPreferenceChangeListener(this);invalidate();}
        @Override public void onStop(LifecycleOwner l){prefs.unregisterOnSharedPreferenceChangeListener(this);}
        @Override public void onSharedPreferenceChanged(SharedPreferences p,String key){invalidate();}
        @Override public Template onGetTemplate(){
            CarContext c=getCarContext();
            List<Stop> stops=points(prefs);
            Action back=start==0?Action.APP_ICON:Action.BACK;
            if(stops.size()<=start){
                String tip=prefs.getBoolean("share_route",false)?"Добавьте остановки на телефоне на стоянке":"На стоянке включите показ остановок в приложении «Маршрут»";
                MessageTemplate.Builder box=new MessageTemplate.Builder(tip);
                if(c.getCarAppApiLevel()>=7)box.setHeader(header(back));else legacyHeader(box,back);
                return box.build();
            }
            int max=5;
            if(c.getCarAppApiLevel()>=2){
                int limit=c.getCarService(ConstraintManager.class).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST);
                if(limit>=2)max=Math.min(40,limit);
            }
            final int end=stops.size()<=start+max?stops.size():start+max-1;
            ItemList.Builder items=new ItemList.Builder();
            for(int i=start;i<end;i++){
                Stop stop=stops.get(i);
                items.addItem(new Row.Builder().setTitle(stop.title).addText("Маршрут до точки · "+stop.coordinates())
                    .setMetadata(new Metadata.Builder().setPlace(new Place.Builder(CarLocation.create(stop.lat,stop.lon)).build()).build())
                    .setOnClickListener(()->{
                        if(!prefs.getBoolean("share_route",false)){invalidate();return;}
                        try{c.startCarApp(stop.navigate());}
                        catch(RuntimeException missing){CarToast.makeText(c,"Нет доступного навигатора",CarToast.LENGTH_SHORT).show();}
                    }).build());
            }
            if(end<stops.size())items.addItem(new Row.Builder().setTitle("Следующие остановки").setBrowsable(true)
                .setOnClickListener(()->getScreenManager().push(new Stops(c,end))).build());
            ListTemplate.Builder box=new ListTemplate.Builder().setSingleList(items.build());
            if(c.getCarAppApiLevel()>=7)box.setHeader(header(back));else legacyHeader(box,back);
            return box.build();
        }
    }

    private static Header header(Action back){return new Header.Builder().setTitle("Остановки").setStartHeaderAction(back).build();}
    @SuppressWarnings("deprecation") // Older car hosts do not support Header.
    private static void legacyHeader(MessageTemplate.Builder b,Action a){b.setTitle("Остановки").setHeaderAction(a);}
    @SuppressWarnings("deprecation")
    private static void legacyHeader(ListTemplate.Builder b,Action a){b.setTitle("Остановки").setHeaderAction(a);}
}
