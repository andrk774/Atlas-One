package ru.atlas.one;

import android.content.SharedPreferences;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import org.json.JSONTokener;
import org.json.JSONObject;

/** A rule contains only whitelisted local operations. No addresses, permissions or runtime state. */
final class RuleFile {
    static final int CLOCK=4, LOW=5, HIGH=6, JOIN=7, LEAVE=8, BT_ON=9, BT_OFF=10, AUDIO=11, AUDIO_OFF=12;
    static final int LIMIT=4096;
    final String name,tail,extra,room;
    final boolean resume,any;
    private static final int EXTENDED=1_000_000;
    final int code,alternate,when,condition,task,section,parameter;

    // Keep the original decimal slots for old archives. New codes add a one-based
    // prefix for the trigger parameter, leaving two digits for the trigger id.
    static int encode(int when,int parameter,int condition,int task,int section){
        if(when<0||when>=RulesPage.WHEN.length||parameter<0||parameter>1439||condition<0||
                condition>=RulesPage.IF.length||task<0||task>3||section<0||section>=Section.values().length)
            throw new IllegalArgumentException();
        int prefix=when>=CLOCK||condition>=5?(parameter+1)*EXTENDED:0;
        int code=prefix+when*10000+condition*1000+task*100+section;
        if(!validCode(code)||prefix==0&&parameter!=0)throw new IllegalArgumentException();
        return code;
    }
    static boolean validCode(int code){
        if(code<0)return false;
        int when=code/10000%100,condition=code/1000%10,task=code/100%10;
        if(code%100>=Section.values().length||task>(when==0?3:2))return false;
        if(code<EXTENDED)return when<CLOCK&&condition<5;
        if(when>=RulesPage.WHEN.length||condition>=RulesPage.IF.length||when<CLOCK&&condition<5)return false;
        int parameter=code/EXTENDED-1;
        if(when==CLOCK)return parameter<1440;
        if(when==LOW||when==HIGH)return parameter<=100;
        return parameter==0;
    }
    RuleFile(int code,int alternate)throws IOException{
        this(code,alternate,"Сценарий","",false,"",false);
    }
    RuleFile(int code,int alternate,String name,String tail,boolean resume,String extra,boolean any)throws IOException{
        this(code,alternate,name,tail,resume,extra,any,"");
    }
    RuleFile(int code,int alternate,String name,String tail,boolean resume,String extra,boolean any,String room)throws IOException{
        if(room==null||!room.isEmpty()&&(!Sequences.valid("room0",room)||code/100%10!=3||code%100!=Section.LIGHT.ordinal()))
            throw new IOException("Комнату можно указать только для перехода в раздел «Свет»");
        this.room=room;
        if(!validCode(code)||alternate<0||alternate>=RulesPage.ELSE.length||
                !Sequences.valid("name0",name)||!Sequences.valid("tail0",tail)||
                !validGroup(code,extra,any))throw new IOException("Недопустимое условие или действие");
        this.code=code;this.alternate=alternate;
        this.name=name;this.tail=tail;this.resume=resume;this.extra=extra;this.any=any;
        when=code/10000%100;condition=code/1000%10;task=code/100%10;section=code%100;
        parameter=Math.max(0,code/EXTENDED-1);
    }
    static boolean validGroup(int code,String extra,boolean any){
        if(!Sequences.valid("extra0",extra))return false;
        if(extra.isEmpty())return !any;
        String tests=(code/1000%10)+extra;
        return tests.charAt(0)!='0'&&tests.chars().distinct().count()==tests.length();
    }
    String tests(){return condition+extra;}
    Boolean matches(RuleSignal signal){
        boolean missing=false;
        for(char id:tests().toCharArray()){
            Boolean value=signal.condition(id-'0');
            if(value==null)missing=true;
            else if(value==any)return any;
        }
        return missing?null:!any;
    }
    static RuleFile blank(int n){
        try{return new RuleFile(0,0,"Сценарий "+(n+1),"",false,"",false);}
        catch(IOException impossible){throw new IllegalStateException(impossible);}
    }
    static RuleFile load(SharedPreferences db,int n)throws IOException{
        // Read a single immutable snapshot, even when a save races a job.
        Map<String,?> slot=db.getAll();
        Integer code=(Integer)slot.get(slot.containsKey("draft"+n)?"draft"+n:"rule"+n);
        Integer alternate=(Integer)slot.get("else"+n);
        return new RuleFile(code==null?0:code,alternate==null?0:alternate,
            slot.containsKey("name"+n)?(String)slot.get("name"+n):"Сценарий "+(n+1),
            slot.containsKey("tail"+n)?(String)slot.get("tail"+n):"",Boolean.TRUE.equals(slot.get("resume"+n)),
            slot.containsKey("extra"+n)?(String)slot.get("extra"+n):"",Boolean.TRUE.equals(slot.get("any"+n)),slot.containsKey("room"+n)?(String)slot.get("room"+n):"");
    }
    SharedPreferences.Editor write(SharedPreferences.Editor e,int n,boolean draft){
        if(room.isEmpty())e.remove("room"+n);else e.putString("room"+n,room);
        return e.remove((draft?"rule":"draft")+n).putInt((draft?"draft":"rule")+n,code)
            .putInt("else"+n,alternate).putString("name"+n,name).putString("tail"+n,tail)
            .putBoolean("resume"+n,resume).putString("extra"+n,extra).putBoolean("any"+n,any);
    }
    boolean same(RuleFile r){
        return r!=null&&room.equals(r.room)&&code==r.code&&alternate==r.alternate&&tail.equals(r.tail)&&name.equals(r.name)
            &&resume==r.resume&&extra.equals(r.extra)&&any==r.any;
    }
    static RuleFile read(InputStream in)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] chunk=new byte[512];int n;
        while((n=in.read(chunk))!=-1){
            if(n+data.size()>LIMIT)throw new IOException("Слишком большой сценарий");
            data.write(chunk,0,n);
        }
        return read(new String(data.toByteArray(),StandardCharsets.UTF_8));
    }
    static RuleFile read(String data)throws IOException{
        if(data.length()>LIMIT)throw new IOException("Слишком большой сценарий");
        try{
            JSONTokener tokens=new JSONTokener(data);
            JSONObject j=new JSONObject(tokens);
            if(tokens.nextClean()!=0||!(j.opt("code") instanceof Integer)||!(j.opt("else") instanceof Integer))
                throw new IOException("Нужен один сценарий");
            int code=j.getInt("code"),alternate=j.getInt("else");
            if(j.length()==3&&(code>=EXTENDED?"AtlasRule2":"AtlasRule1").equals(j.opt("format")))
                return new RuleFile(code,alternate);
            boolean zone="AtlasRule4".equals(j.opt("format"));
            if(zone&&!Sequences.valid("room0",j.opt("room")))throw new IOException("Некорректное имя комнаты");
            if(j.length()!=(zone?9:8)||!zone&&!"AtlasRule3".equals(j.opt("format"))||!(j.opt("name") instanceof String)||
                !(j.opt("tail") instanceof String)||!(j.opt("extra") instanceof String)||
                !(j.opt("any") instanceof Boolean)||!(j.opt("resume") instanceof Boolean))
                throw new IOException("Неизвестный формат");
            return new RuleFile(code,alternate,j.getString("name"),j.getString("tail"),j.getBoolean("resume"),
                    j.getString("extra"),j.getBoolean("any"),zone?j.getString("room"):"");
        }catch(org.json.JSONException bad){throw new IOException("Повреждённый сценарий",bad);}
    }
    String json(){
        try{
            return new JSONObject().put("format",room.isEmpty()?"AtlasRule3":"AtlasRule4").put("room",room.isEmpty()?null:room).put("code",code).put("else",alternate)
                .put("name",name).put("tail",tail).put("resume",resume).put("extra",extra).put("any",any).toString();
        }catch(org.json.JSONException impossible){throw new IllegalStateException(impossible);}
    }
    boolean bluetooth(){return when>=BT_ON||tests().matches(".*[567].*");}
    String conditionLabel(){
        if(extra.isEmpty())return RulesPage.IF[condition];
        StringBuilder text=new StringBuilder(any?"Любое":"Все");
        for(char id:tests().toCharArray())text.append("\n• ").append(RulesPage.IF[id-'0']);
        return text.toString();
    }
    String first(){return task==3?"Открыть раздел «"+Section.values()[section].label+"»"+(room.isEmpty()?"":" · "+room):RulesPage.THEN[task];}
    String policy(){return "При ошибке • "+(resume?"продолжать":"остановиться");}
    static String trigger(int when,int parameter){
        String title=RulesPage.WHEN[when];
        if(when==CLOCK)return "Ежедневно в "+String.format(Locale.ROOT,"%02d:%02d",parameter/60,parameter%60);
        if(when==LOW||when==HIGH)return title+" "+parameter+"%";
        return title;
    }
    String description(){
        return name+"\nКогда · "+trigger(when,parameter)+"\nЕсли · "+conditionLabel()+"\nТогда\n1. "+
            first()+Sequences.describe(tail)+"\n"+policy()+"\nИначе · "+RulesPage.ELSE[alternate]+
            (condition==0?" (не используется)":"")+
            (when>=CLOCK?"\n\nAndroid проверяет условия примерно раз в 15 минут. Короткие изменения можно пропустить.":"")+
            (bluetooth()?"\n\nДля Bluetooth в Android 12 и новее нужен доступ к устройствам поблизости.":"");
    }
    String preview(){
        return description()+"\n\nИспользуются состояние сети и батареи, локальные данные приложения. Новый сценарий будет выключен до сохранения.";
    }
    int add(SharedPreferences db)throws IOException{return add(db,java.util.Collections.emptySet());}
    int add(SharedPreferences db,java.util.Set<Integer> editing)throws IOException{
        int n=0;while(n<Sequences.MAX&&(editing.contains(n)||db.contains("rule"+n)||db.contains("draft"+n)||db.contains("name"+n)||db.contains("tail"+n)))n++;
        if(n==Sequences.MAX)throw new IOException("Все 48 мест заняты. Освободите одно.");
        SharedPreferences.Editor edit=db.edit();
        RuleJob.clearState(edit,n);
        if(!write(edit,n,true).commit())throw new IOException("Не удалось записать сценарий");
        return n;
    }
}
