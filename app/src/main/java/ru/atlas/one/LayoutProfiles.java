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
    static String key(int profile,boolean redo){return "layout.history."+profile+(redo?".redo":".undo");}
    static void clear(SharedPreferences.Editor edit){
        edit.remove("layout.undo");
        for(int i=0;i<3;i++)edit.remove(key(i,false)).remove(key(i,true));
    }
    private static org.json.JSONArray stack(SharedPreferences p,int active,boolean redo){
        org.json.JSONArray result=new org.json.JSONArray();
        try{
            String k=key(active,redo);
            if(p.contains(k))return new org.json.JSONArray(p.getString(k,"[]"));
            if(!redo&&p.contains("layout.undo"))result.put(p.getString("layout.undo","{}"));
        }catch(Exception ignored){}
        return result;
    }
    static void push(SharedPreferences p,SharedPreferences.Editor e,int active,boolean redo){
        org.json.JSONArray a=stack(p,active,redo);
        while(a.length()>=5)a.remove(0);
        e.putString(key(active,redo),a.put(snapshot(p,false)).toString());
    }
    static SharedPreferences.Editor before(SharedPreferences p){
        int active=p.getInt("layout.active",0);
        SharedPreferences.Editor e=p.edit().remove("layout.undo").remove(key(active,true));
        push(p,e,active,false);
        return e;
    }
    static synchronized boolean restore(SharedPreferences p,int index){
        int old=p.getInt("layout.active",0);
        if(locked(p)||index==old||index>=3||index< -2)return false;
        boolean full=index>=0,redo=index== -2;
        try{
            SharedPreferences.Editor edit=p.edit().remove("layout.undo");
            JSONObject o;
            if(full){
                o=new JSONObject(p.getString("layout."+index,"{}"));
                if(p.contains("layout.undo"))edit.putString(key(old,false),stack(p,old,false).toString());
                edit.putInt("layout.active",index).putString("layout."+old,snapshot(p,true));
            }else{
                org.json.JSONArray history=stack(p,old,redo);
                if(history.length()==0)return false;
                o=new JSONObject(history.getString(history.length()-1));
                history.remove(history.length()-1);
                edit.putString(key(old,redo),history.toString());
                push(p,edit,old,!redo);
            }
            if(!SettingsTransfer.hasVisibleSection(o))return false;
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
