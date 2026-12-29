package ru.volna;

import android.app.Activity;
import android.content.Intent;
import java.util.*;
import ru.fraza.translate.TranslatorActivity;

/** Local translations are tied to the selected subtitle timeline, never to an absolute video clock. */
final class CaptionBridge46 {
    static final int ONE=4613,MANY=4614;
    private final LinkedHashMap<Long,String> translated=new LinkedHashMap<>();
    private Ticket pending;
    private boolean show=true;
    private int serial;

    static final class Ticket {
        final int generation;
        final TimedText source;
        final ArrayList<String> text=new ArrayList<>();
        final ArrayList<Long> keys=new ArrayList<>();
        Ticket(int version,TimedText source){this.generation=version;this.source=source;}
    }
    int revision(){return serial;}
    void invalidate(boolean clear){
        serial++;pending=null;
        if(clear){translated.clear();show=true;}
    }
    Ticket take(TimedText track,long at,int count){
        Long key=track.lines.floorKey(at);
        if(key==null||track.lines.get(key).trim().isEmpty())return null;
        Ticket q=new Ticket(serial,track);
        int total=0;
        for(Map.Entry<Long,String> e:track.lines.tailMap(key,true).entrySet()){
            String s=e.getValue().trim();
            if(s.isEmpty())continue;
            if(s.length()>3500||(total+=s.length())>16000||q.keys.size()>=count)break;
            q.keys.add(e.getKey());q.text.add(s);
        }
        return q.keys.isEmpty()?null:q;
    }
    boolean complete(Ticket q,TimedText current,List<String> values){
        if(q==null||q.source!=current||q.generation!=serial||values==null||values.size()!=q.text.size())return false;
        for(int i=0;i<values.size();i++){
            String now=current.lines.get(q.keys.get(i)),out=values.get(i);
            if(now==null||!now.trim().equals(q.text.get(i))||out==null||out.trim().isEmpty()||out.length()>16000)return false;
        }
        for(int i=0;i<values.size();i++){
            translated.put(q.keys.get(i),values.get(i).trim());
            if(translated.size()>400)translated.remove(translated.keySet().iterator().next());
        }
        show=true;return true;
    }
    String current(TimedText track,long at){
        if(!show||translated.isEmpty())return "";
        Long key=track.lines.floorKey(at);
        return key==null||track.lines.get(key).isEmpty()?"":translated.getOrDefault(key,"");
    }
    private static TimedText source(Player p){
        return p.extra.original.lines.isEmpty()?p.panel.captions:p.extra.original;
    }
    void menu(Player p){
        if(p.kids()||p.hidden||p.panel.locked||p.player==null)return;
        long ms=p.player.getTime(),at=ms-p.panel.captionDelay;
        Ticket one=take(source(p),at,1);
        if(one==null){p.hint("Нужна активная реплика SRT, VTT или LRC до 3500 символов");return;}
        if(p.player.isPlaying())p.player.pause();
        p.choose("Перевод реплики",new String[]{"Перевести и показать рядом","Перевести до 10 реплик отсюда",
                "Открыть перевод и сохранить карточку",show?"Скрыть переведённые строки":"Вернуть переведённые строки"},i->{
            if(p.isFinishing()||p.isDestroyed()||p.player==null||p.kids()||p.hidden)return;
            if(i==3){show=!show;return;}
            if(one.generation!=serial||source(p)!=one.source){p.hint("Дорожка изменилась. Выберите реплику снова");return;}
            try{
                if(i==2){
                    String origin=p.uri!=null&&"content".equals(p.uri.getScheme())?p.uri.toString():"";
                    TranslatorActivity.open(p,one.text.get(0),origin,ms,"",0,0);return;
                }
                pending=i==0?one:take(one.source,at,10);
                if(pending==null){p.hint("Реплика изменилась");return;}
                if(i==0)TranslatorActivity.request(p,pending.text.get(0),ONE);
                else TranslatorActivity.requestBatch(p,pending.text,MANY);
            }catch(RuntimeException ex){pending=null;p.hint("Переводчик недоступен");}
        });
    }
    void receive(Player p,int code,int result,Intent data){
        Ticket q=pending;pending=null;
        if(p.player==null||p.hidden||p.kids()||result!=Activity.RESULT_OK||data==null)return;
        List<String> lines=code==ONE?Collections.singletonList(data.getStringExtra("translation")):data.getStringArrayListExtra("translations");
        if(!complete(q,source(p),lines)){p.hint("Перевод устарел или получен не полностью");return;}
        p.hint("Переведено реплик · "+lines.size());
    }
}
