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
                request.getBoolean("on")==state.getBoolean("on");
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
                    try{LedBle.send(context,id,action,scene);entry.setValue(Status.BLE);}
                    catch(Exception failed){entry.setValue(Status.FAILED);}
                }else{
                    JSONObject request=action==LedBle.APPLY?scene.wled():new JSONObject().put("on",action==LedBle.ON);
                    entry.setValue(apply(id,request,network));
                }
            }
            if(entry.getValue()==Status.CONFIRMED)count++;
            lines.append("\n").append(store.label(id)).append(" · ").append(entry.getValue().text);
        }
        return "Подтверждено "+count+" из "+results.size()+lines;
    }
}
