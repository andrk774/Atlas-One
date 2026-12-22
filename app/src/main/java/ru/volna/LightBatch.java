package ru.volna;

import android.content.Context;
import java.util.*;
import org.json.JSONObject;

/** One user command. Retrying keeps the original scene and can only narrow its target set. */
final class LightBatch {
    interface Exchange {JSONObject send(String ip,JSONObject change)throws Exception;}
    enum Status {
        CONFIRMED("подтверждено"), BLE("передано по BLE, чтение состояния недоступно"),
        REMOVED("пропущено, устройство удалено из группы"),
        DIFFERENT("запрос отправлен, состояние отличается"),
        SENT("запрос отправлен, нет подтверждения"), FAILED("нет ответа на команду");
        final String text;
        Status(String text){this.text=text;}
        boolean retry(){return this==DIFFERENT||this==SENT||this==FAILED;}
    }
    final String source;
    final int action;
    final LightScene scene;
    java.util.function.Consumer<String> progress=message->{};
    private final Map<String,JSONObject> previous=new LinkedHashMap<>();
    static JSONObject snapshot(JSONObject state)throws Exception{
        JSONObject copy=new JSONObject().put("on",state.getBoolean("on")).put("bri",state.getInt("bri"));
        org.json.JSONArray segments=state.optJSONArray("seg");
        JSONObject seg=segments==null?state.optJSONObject("seg"):segments.optJSONObject(0);
        if(seg!=null){
            JSONObject out=new JSONObject().put("id",seg.optInt("id",0));
            for(String key:new String[]{"col","fx","sx","pal","cct"})if(seg.has(key))out.put(key,seg.get(key));
            copy.put("seg",out);
        }
        return copy;
    }
    String restore(LightStore store,Exchange network){
        int count=0;
        for(Map.Entry<String,JSONObject> e:previous.entrySet()){
            String id=e.getKey();
            if(!store.targets(source).contains(id)||store.db.getBoolean("gentle/"+id,false))continue;
            try{
                JSONObject before=e.getValue();
                network.send(id,before);
                JSONObject after=snapshot(network.send(id,null));
                if(before.getInt("bri")==after.getInt("bri")&&before.getBoolean("on")==after.getBoolean("on")&&
                    before.optString("seg").equals(after.optString("seg")))count++;
            }catch(Exception ignored){}
        }
        return "Возврат подтверждён • "+count+" из "+results.size()+". Без обратной связи возврат недоступен.";
    }
    private final Map<String,Status> results=new LinkedHashMap<>();
    LightBatch(String source,List<String> group,int action,LightScene scene){
        this.source=source;this.action=action;this.scene=scene;
        for(String id:group)results.put(id,Status.FAILED);
    }
    boolean canRetry(){return results.values().stream().anyMatch(Status::retry);}
    boolean confirmed(){return !results.isEmpty()&&results.values().stream().allMatch(s->s==Status.CONFIRMED);}
    static Status apply(String ip,JSONObject request,Exchange network){
        try{network.send(ip,request);}catch(Exception failed){return Status.FAILED;}
        if(Thread.currentThread().isInterrupted())return Status.SENT;
        try{
            // WLED may echo the requested values. Read the controller separately.
            JSONObject state=network.send(ip,null);
            boolean same=request.has("seg")?LightScene.confirmed(request,state):
                request.getBoolean("on")==state.getBoolean("on")&&(!request.has("bri")||request.getInt("bri")==state.getInt("bri"));
            return same?Status.CONFIRMED:Status.DIFFERENT;
        }catch(Exception unreadable){return Status.SENT;}
    }
    String run(Context context,LightStore store,Exchange network)throws Exception{
        StringBuilder lines=new StringBuilder();
        int count=0;
        for(Map.Entry<String,Status> entry:results.entrySet()){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            String id=entry.getKey();
            if(entry.getValue().retry()){
                if(!store.targets(source).contains(id))entry.setValue(Status.REMOVED);
                else if(LedBle.valid(id)){
                    try{
                        if(action==LedBle.APPLY&&(store.db.getBoolean("gentle/"+id,false)||store.db.getBoolean("gentle/"+source,false)))
                            throw new IllegalStateException();
                        LedBle.send(context,id,action,scene,progress);entry.setValue(Status.BLE);}
                    catch(Exception failed){entry.setValue(Status.FAILED);}
                }else{
                    JSONObject request=action==LedBle.APPLY?scene.wled():new JSONObject().put("on",action==LedBle.ON);
                    if(action==LedBle.APPLY){
                        JSONObject state=null;
                        try{state=snapshot(network.send(id,null));previous.putIfAbsent(id,state);}
                        catch(Exception ignored){}
                        JSONObject seg=request.getJSONObject("seg");
                        seg.put("id",0);
                        String features=store.db.getString("features/"+id,"");
                        if(features.equals("DIM"))request.remove("seg");
                        if(features.equals("RGBW"))seg.getJSONArray("col").getJSONArray(0).put(store.db.getInt("white/"+id,0));
                        if(store.db.getBoolean("gentle/"+id,false)||store.db.getBoolean("gentle/"+source,false)){
                            if(state==null||scene.fx!=0||!state.getBoolean("on")){
                                entry.setValue(Status.FAILED);
                                lines.append("\n").append(store.label(id)).append(" · нужен ровный свет и включённая WLED с обратной связью");
                                continue;
                            }
                            int current=state.getInt("bri");
                            request.put("bri",Math.max(current-25,Math.min(current+25,request.getInt("bri")))).put("transition",10);
                        }
                    }
                    entry.setValue(apply(id,request,network));
                }
            }
            if(entry.getValue()==Status.CONFIRMED)count++;
            lines.append("\n").append(store.label(id)).append(" · ").append(entry.getValue().text);
        }
        return "Подтверждено "+count+" из "+results.size()+lines;
    }
}
