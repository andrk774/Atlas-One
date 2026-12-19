package ru.atlas.one;
import org.json.JSONObject;
import android.content.SharedPreferences;
import java.io.IOException;

final class RuleFile {
    final int code,alternate;
    RuleFile(int code,int alternate)throws IOException{
        if(!SettingsTransfer.valid("rule0",code,false)||!SettingsTransfer.valid("else0",alternate,false))
            throw new IOException("Недопустимое условие или действие");
        this.code=code;this.alternate=alternate;
    }
    static RuleFile read(String data)throws Exception{
        if(data.length()>512)throw new IOException("Слишком большой сценарий");
        JSONObject j=new JSONObject(data);
        if(j.length()!=3||!"AtlasRule1".equals(j.get("format"))||!(j.get("code") instanceof Integer)||!(j.get("else") instanceof Integer))
            throw new IOException("Нужен один сценарий AtlasRule1");
        return new RuleFile(j.getInt("code"),j.getInt("else"));
    }
    String json()throws Exception{
        return new JSONObject().put("format","AtlasRule1").put("code",code).put("else",alternate).toString();
    }
    String preview(){
        int c=code/1000%10,t=code/100%10;
        return "Когда · "+RulesPage.WHEN[code/10000]+"\nЕсли · "+RulesPage.IF[c]+"\nТогда · "+
            (t==3?Section.values()[code%100].label:RulesPage.THEN[t])+"\nИначе · "+RulesPage.ELSE[alternate]+
            (c==0?" (не используется)":"")+"\n\nДоступ · состояние сети и батареи, локальные данные приложения. Дополнительные разрешения не запрашиваются.\n\nНовый сценарий будет выключен до сохранения.";
    }
    int add(SharedPreferences db)throws IOException{
        int n=0;while(n<6&&(db.contains("rule"+n)||db.contains("draft"+n)))n++;
        if(n==6)throw new IOException("Все шесть мест заняты. Освободите одно.");
        if(!db.edit().putInt("draft"+n,code).putInt("else"+n,alternate).commit())throw new IOException("Не удалось записать сценарий");
        return n;
    }
}
