package ru.atlas.one;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.*;

final class LayoutProfiles {
    static final String[] NAMES={"Дом","Работа","Авто"};
    static boolean locked(SharedPreferences p){return p.getBoolean("layout.lock",false);}
    static String snapshot(SharedPreferences p,boolean full){
        JSONObject o=new JSONObject();
        try{
            for(Map.Entry<String,?> e:p.getAll().entrySet()){
                String k=e.getKey();
                if(RuleJob.allowed(k)&&(full||k.matches("order|(?:hide|color|folder)\\..*")))o.put(k,e.getValue());
            }
        }catch(Exception ex){throw new IllegalStateException(ex);}
        return o.toString();
    }
    static SharedPreferences.Editor before(SharedPreferences p){
        return p.edit().putString("layout.undo",snapshot(p,false));
    }
    static boolean restore(SharedPreferences p,int index){
        boolean full=index>=0;
        if(locked(p)||index==p.getInt("layout.active",0)||index>=3||(!full&&!p.contains("layout.undo")))return false;
        try{
            int old=p.getInt("layout.active",0);
            JSONObject o=new JSONObject(p.getString(full?"layout."+index:"layout.undo","{}"));
            if(!SettingsTransfer.hasVisibleSection(o))return false;
            SharedPreferences.Editor edit=p.edit().remove("layout.undo");
            if(full)edit.putInt("layout.active",index).putString("layout."+old,snapshot(p,true));
            JSONObject current=new JSONObject(snapshot(p,full));
            for(Iterator<String> it=current.keys();it.hasNext();)edit.remove(it.next());
            for(Iterator<String> it=o.keys();it.hasNext();){
                String k=it.next();Object v=o.get(k);
                if(!RuleJob.allowed(k)||!SettingsTransfer.valid(k,v,true))return false;
                if(v instanceof Integer)edit.putInt(k,(Integer)v);
                else if(v instanceof Boolean)edit.putBoolean(k,(Boolean)v);
                else edit.putString(k,(String)v);
            }
            edit.apply();return true;
        }catch(Exception bad){return false;}
    }
}
