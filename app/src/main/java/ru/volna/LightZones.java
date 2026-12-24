package ru.volna;

import org.json.*;
import ru.atlas.Lights;
import java.util.*;

/** Stage separate per-segment scenes. Never resize strips or change master power or brightness. */
final class LightZones {
    final LightActivity screen;
    final String host;
    final SortedMap<Integer,String> names=new TreeMap<>();
    final SortedMap<Integer,LightScene> staged=new TreeMap<>();
    LightZones(LightActivity screen){this.screen=screen;host=screen.selected;}
    static String label(JSONObject s){
        int id=s.optInt("id",-1),start=s.optInt("start",-1),end=s.optInt("stop",-1);
        return "Зона "+id+"  "+s.optString("n","")+(start>=0&&end>start?" • LED "+start+"–"+(end-1):"");
    }
    static JSONObject segment(JSONObject state,int id)throws JSONException {
        JSONArray seg=state.getJSONArray("seg");
        for(int i=0;i<seg.length();i++){
            JSONObject s=seg.optJSONObject(i);
            if(s!=null&&s.optInt("id",-1)==id&&s.optInt("stop",1)>s.optInt("start",0))return s;
        }
        throw new JSONException("Отсутствует сегмент "+id);
    }
    static JSONObject command(Map<Integer,LightScene> zones,JSONObject current)throws JSONException {
        JSONArray result=new JSONArray();
        if(zones.isEmpty())throw new JSONException("Нет зон");
        for(Map.Entry<Integer,LightScene> pair:zones.entrySet()){
            int id=pair.getKey();
            if(id<0||id>255)throw new JSONException("ID");
            segment(current,id);
            JSONObject scene=pair.getValue().wled();
            result.put(scene.getJSONObject("seg").put("id",id).put("on",true).put("bri",scene.getInt("bri")));
        }
        return new JSONObject().put("seg",result);
    }
    static boolean matches(Map<Integer,LightScene> zones,JSONObject reply)throws JSONException {
        for(Map.Entry<Integer,LightScene> pair:zones.entrySet()){
            JSONObject s=segment(reply,pair.getKey());
            JSONObject local=new JSONObject().put("on",s.getBoolean("on")).put("bri",s.getInt("bri")).put("seg",s);
            if(!LightScene.confirmed(pair.getValue().wled(),local))return false;
        }
        return !zones.isEmpty();
    }
    String key(){return "zones/"+host;}
    void open(){
        if(!screen.devices.single())return;
        if(screen.dimOnly()){screen.hint("Для зон нужен профиль RGB");return;}
        screen.stopMusic();
        screen.run("Читаем сегменты WLED…",()->{
            JSONArray data=Lights.exchange(host,null).getJSONArray("seg");
            for(int i=0;i<data.length();i++){
                JSONObject s=data.optJSONObject(i);
                if(s==null)continue;
                int id=s.optInt("id",-1);
                if(id>=0&&id<=255&&s.optInt("stop",1)>s.optInt("start",0))
                    names.put(id,label(s));
            }
            return "Зон WLED · "+names.size();
        },msg->{
            if(names.isEmpty()){screen.hint("Настройте сегменты на контроллере");return;}
            try{
                JSONObject saved=new JSONObject(screen.store.db.getString(key(),"{}"));
                for(int id:names.keySet())if(saved.has(""+id))staged.put(id,LightScene.read(saved.getJSONObject(""+id)));
            }catch(Exception bad){staged.clear();}
            menu();
        });
    }
    void save(){
        JSONObject data=new JSONObject();
        try{for(int id:staged.keySet())data.put(""+id,staged.get(id).json());}
        catch(JSONException bad){screen.hint("Ошибка сцены");return;}
        screen.store.db.edit().putString(key(),data.toString()).apply();
    }
    void menu(){
        List<String> list=new ArrayList<>();
        List<Integer> ids=new ArrayList<>(names.keySet());
        for(int id:ids)list.add(names.get(id)+" · "+(staged.containsKey(id)?staged.get(id).title():"без изменений"));
        list.add("Применить сохранённые зоны · "+staged.size());
        screen.choose("Сегменты · "+host,list.toArray(new String[0]),i->{
            if(i==ids.size()){apply();return;}
            int id=ids.get(i);
            screen.choose(names.get(id),new String[]{"Запомнить с панели · "+screen.scene.title(),"Открыть на панели","Убрать из сцены"},n->{
                if(n==1){if(staged.containsKey(id))screen.preview(staged.get(id));else screen.hint("Сначала запомните цвет с панели");return;}
                if(n==0)staged.put(id,screen.scene);else staged.remove(id);
                save();menu();
            });
        });
    }
    void apply(){
        if(staged.isEmpty()){screen.hint("Выберите зону и запомните цвет с панели");return;}
        screen.confirm("Применить зоны WLED","Контроллер "+host+" · зоны "+staged.keySet()+". Общий выключатель и общая яркость останутся без изменений.","Применить",()->{
            if(!screen.selected.equals(host)||!screen.devices.single())return;
            screen.stopMusic();
            screen.run("Проверяем зоны…",()->{
                JSONObject current=Lights.exchange(host,null);
                for(int id:staged.keySet()){
                    if(!label(segment(current,id)).equals(names.get(id)))
                        return "Зона "+id+" изменилась. Заново откройте список зон.";
                }
                JSONObject sent=command(staged,current);
                JSONObject reply=Lights.exchange(host,sent);
                return matches(staged,reply)?"Зоны подтверждены · "+staged.size()+(reply.optBoolean("on")?"":" · общий свет выключен"):"Не все зоны совпали с заданными";
            },screen::hint);
        });
    }
}
