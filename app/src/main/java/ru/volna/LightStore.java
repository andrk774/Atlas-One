package ru.volna;

import android.content.*;
import java.util.*;
import org.json.*;
import ru.atlas.Lights;

/** Existing WLED address book stays authoritative, including external deletions. */
final class LightStore {
    static final String IP="wled.addresses",BT="strips",ROOM="room/",ALL="*",DEMO="";
    final SharedPreferences db,files;
    LightStore(Context context){
        db=context.getSharedPreferences("lighting",0);
        files=context.getSharedPreferences("settings",0);
    }
    static boolean wled(String s){
        try{Lights.local(s);return true;}catch(Exception invalid){return false;}
    }
    static String name(String s){
        String clean=s.trim().replaceAll("[\\p{Cc}\\p{Cf}]","");
        if(clean.isEmpty()||clean.length()>40)throw new IllegalArgumentException();
        return clean;
    }
    Set<String> devices(){
        Set<String> set=new TreeSet<>();
        for(String ip:files.getStringSet(IP,Collections.emptySet()))if(wled(ip))set.add(ip);
        for(String device:db.getStringSet(BT,Collections.emptySet()))if(LedBle.valid(device))set.add(device);
        return set;
    }
    void put(String address,String name,String room){
        boolean wifi=wled(address);
        if(!wifi&&!LedBle.valid(address))throw new IllegalArgumentException();
        String nick=name.isEmpty()?address:name(name),zone=room.isEmpty()?"":name(room);
        SharedPreferences prefs=wifi?files:db;
        String key=wifi?IP:BT;
        Set<String> copy=new HashSet<>(prefs.getStringSet(key,Collections.emptySet()));
        copy.add(address);prefs.edit().putStringSet(key,copy).apply();
        db.edit().putString("name:"+address,nick).putString("zone:"+address,zone).apply();
    }
    void remove(String address){
        boolean wifi=wled(address);
        SharedPreferences prefs=wifi?files:db;String key=wifi?IP:BT;
        Set<String> copy=new HashSet<>(prefs.getStringSet(key,Collections.emptySet()));
        copy.remove(address);prefs.edit().putStringSet(key,copy).apply();
        db.edit().remove("name:"+address).remove("zone:"+address).apply();
    }
    void renameRoom(String from,String name)throws JSONException{
        String title=name(name),to=ROOM+title;
        if(!rooms().contains(from)||rooms().contains(to))throw new IllegalArgumentException();
        SharedPreferences.Editor editor=db.edit();
        for(String d:targets(from))editor.putString("zone:"+d,title);
        if(saved().equals(from))editor.putString("selected",to);
        for(int i=0;i<LightJob.COUNT;i++){
            String key="daily"+i;
            if(!db.contains(key))continue;
            JSONObject rule=new JSONObject(db.getString(key,""));
            if(from.equals(rule.optString("label")))
                editor.putString(key,rule.put("label",to).put("name",title).toString());
        }
        editor.apply();
    }
    String zone(String addr){return db.getString("zone:"+addr,"");}
    Set<String> rooms(){
        Set<String> rooms=new TreeSet<>();
        for(String d:devices())if(!zone(d).isEmpty())rooms.add(ROOM+zone(d));
        return rooms;
    }
    String label(String id){
        if(id.isEmpty())return "Демо-лента";
        if(id.equals(ALL))return "Все устройства";
        if(id.startsWith(ROOM))return id.substring(ROOM.length());
        return db.getString("name:"+id,id);
    }
    List<String> targets(String selection){
        List<String> list=new ArrayList<>();
        for(String d:devices()){
            if(selection.equals(d)||selection.equals(ALL)||(!zone(d).isEmpty()&&selection.equals(ROOM+zone(d))))list.add(d);
        }
        return list;
    }
    String saved(){
        String id=db.getString("selected",DEMO);
        return targets(id).isEmpty()?DEMO:id;
    }
    static LinkedHashMap<Integer,String> presets(String body)throws Exception{
        JSONObject data=new JSONObject(body);
        LinkedHashMap<Integer,String> rows=new LinkedHashMap<>();
        for(int i=1;i<=250;i++){
            JSONObject item=data.optJSONObject(""+i);if(item==null)continue;
            String title=item.optString("n","").replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();
            rows.put(i,title.isEmpty()?"Сцена "+i:title.substring(0,Math.min(60,title.length())));
        }
        return rows;
    }
}
