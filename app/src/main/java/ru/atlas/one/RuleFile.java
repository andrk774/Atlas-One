package ru.atlas.one;

import android.content.SharedPreferences;
import java.io.IOException;
import java.util.Locale;
import org.json.JSONObject;

/** A rule contains only whitelisted local operations. No addresses, permissions or runtime state. */
final class RuleFile {
    static final int CLOCK=4, LOW=5, HIGH=6, JOIN=7, LEAVE=8, BT_ON=9, BT_OFF=10, AUDIO=11, AUDIO_OFF=12;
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
        if(!validCode(code)||alternate<0||alternate>=RulesPage.ELSE.length)
            throw new IOException("Недопустимое условие или действие");
        this.code=code;this.alternate=alternate;
        when=code/10000%100;condition=code/1000%10;task=code/100%10;section=code%100;
        parameter=Math.max(0,code/EXTENDED-1);
    }
    static RuleFile read(String data)throws Exception{
        if(data.length()>512)throw new IOException("Слишком большой сценарий");
        JSONObject j=new JSONObject(data);
        if(j.length()!=3||!(j.get("code") instanceof Integer)||!(j.get("else") instanceof Integer))
            throw new IOException("Нужен один сценарий");
        RuleFile rule=new RuleFile(j.getInt("code"),j.getInt("else"));
        if(!rule.format().equals(j.get("format")))throw new IOException("Неизвестный формат");
        return rule;
    }
    private String format(){return code>=EXTENDED?"AtlasRule2":"AtlasRule1";}
    String json()throws Exception{
        return new JSONObject().put("format",format()).put("code",code).put("else",alternate).toString();
    }
    boolean bluetooth(){return when>=BT_ON||condition>=5&&condition<=7;}
    static String trigger(int when,int parameter){
        String title=RulesPage.WHEN[when];
        if(when==CLOCK)return "Ежедневно в "+String.format(Locale.ROOT,"%02d:%02d",parameter/60,parameter%60);
        if(when==LOW||when==HIGH)return title+" "+parameter+"%";
        return title;
    }
    String description(){
        return "Когда · "+trigger(when,parameter)+"\nЕсли · "+RulesPage.IF[condition]+"\nТогда · "+
            (task==3?Section.values()[section].label:RulesPage.THEN[task])+"\nИначе · "+RulesPage.ELSE[alternate]+
            (condition==0?" (не используется)":"")+
            (when>=CLOCK?"\n\nAndroid проверяет условия примерно раз в 15 минут. Короткие изменения можно пропустить.":"")+
            (bluetooth()?"\n\nДля Bluetooth в Android 12 и новее нужен доступ к устройствам поблизости.":"");
    }
    String preview(){
        return description()+"\n\nИспользуются состояние сети и батареи, локальные данные приложения. Новый сценарий будет выключен до сохранения.";
    }
    int add(SharedPreferences db)throws IOException{
        int n=0;while(n<Sequences.MAX&&(db.contains("rule"+n)||db.contains("draft"+n)||db.contains("name"+n)||db.contains("tail"+n)))n++;
        if(n==Sequences.MAX)throw new IOException("Все 48 мест заняты. Освободите одно.");
        if(!db.edit().remove("resume"+n).putInt("draft"+n,code).putInt("else"+n,alternate).commit())throw new IOException("Не удалось записать сценарий");
        return n;
    }
}
