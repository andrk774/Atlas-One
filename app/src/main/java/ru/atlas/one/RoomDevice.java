package ru.atlas.one;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.util.*;
import org.json.JSONObject;
import ru.atlas.Lights;

/** Saved identifiers only. HA credentials belong to the current Hub session. */
final class RoomDevice {
    enum Link { WLED, HA, MQTT, HTTPS }
    static final String[] TYPES={"Home Assistant","WLED","TLED","Aqara","ESP32","Arduino","Raspberry Pi"};
    static final String STORE="atlas.rooms";
    final Link link;
    final String type,room,name,server,address;

    static String label(String input)throws IOException{
        String value=input.trim();
        if(value.isEmpty()||value.length()>40||value.matches("(?s).*[\\p{Cc}\\p{Cf}].*"))
            throw new IOException("Название должно содержать от 1 до 40 символов");
        return value;
    }
    static boolean entity(String id){return id.matches("(light|switch)\\.[a-z0-9_]{1,180}");}
    static boolean topic(String name){return name.matches("[a-zA-Z0-9_./-]{1,192}");}
    RoomDevice(Link link,String type,String room,String name,String server,String address)throws IOException{
        this.link=link;this.type=type;this.room=label(room);this.name=label(name);
        this.server=link==Link.WLED?"":HomeLink.origin(server);
        this.address=address.trim();
        if(!Arrays.asList(TYPES).contains(type))throw new IOException("Неизвестный тип устройства");
        switch(link){
            case WLED:
                if(!type.equals("WLED")||!server.isEmpty())throw new IOException("Нужен контроллер WLED");
                Lights.local(this.address);break;
            case HA:
                if(!entity(this.address))throw new IOException("Нужна сущность light.* или switch.*");break;
            case MQTT:
                if(!topic(this.address))throw new IOException("Проверьте тему MQTT");break;
            case HTTPS:
                if(!address.isEmpty()||!Arrays.asList("ESP32","Arduino","Raspberry Pi").contains(type))
                    throw new IOException("Нужен адрес платы без пути");break;
        }
    }
    boolean bridge(){return link==Link.HA||link==Link.MQTT;}
    String details(){
        String source=link==Link.HA?"Home Assistant":link==Link.MQTT?"MQTT через Home Assistant":
            link==Link.HTTPS?"HTTPS":"HTTP в локальной сети";
        return name+" · "+type+"\n"+source+"\n"+(server.isEmpty()?"":server+"\n")+address;
    }
    private String key(){return link+"|"+server+"|"+address;}
    private String json()throws Exception{
        return new JSONObject().put("type",type).put("room",room).put("name",name).put("server",server)
            .put("link",link.name()).put("address",address).toString();
    }
    static Map<String,List<RoomDevice>> groups(Context c){
        Map<String,List<RoomDevice>> result=new TreeMap<>();
        SharedPreferences lights=c.getSharedPreferences("lighting",0);
        for(String ip:Lights.controllers(c)){
            String room=lights.getString("zone:"+ip,"");
            try{
                RoomDevice d=new RoomDevice(Link.WLED,"WLED",room.isEmpty()?"Без комнаты":room,lights.getString("name:"+ip,ip),"",ip);
                result.computeIfAbsent(d.room,k->new ArrayList<>()).add(d);
            }catch(IOException ignored){}
        }
        for(Map.Entry<String,?> item:c.getSharedPreferences(STORE,0).getAll().entrySet()){
            try{
                JSONObject j=new JSONObject((String)item.getValue());
                RoomDevice d=new RoomDevice(Link.valueOf(j.getString("link")),j.getString("type"),
                    j.getString("room"),j.getString("name"),j.getString("server"),j.getString("address"));
                if(d.link!=Link.WLED&&d.key().equals(item.getKey()))result.computeIfAbsent(d.room,k->new ArrayList<>()).add(d);
            }catch(Exception invalid){/* Never dispatch a malformed saved profile. */}
        }
        for(List<RoomDevice> devices:result.values())devices.sort(Comparator.comparing(d->d.name));
        return result;
    }
    void save(Context c)throws Exception{
        if(link==Link.WLED)Lights.saveController(c,address,name,room);
        else c.getSharedPreferences(STORE,0).edit().putString(key(),json()).apply();
    }
    void remove(Context c){
        if(link==Link.WLED)Lights.removeController(c,address);
        else c.getSharedPreferences(STORE,0).edit().remove(key()).apply();
    }
}
