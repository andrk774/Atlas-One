package ru.atlas.one;
import android.content.SharedPreferences;
import org.json.*;
import java.time.*;
import java.util.*;

/** Local revisions and exclusions are deliberately separate from portable rules. */
final class RuleArchive {
    static void remember(SharedPreferences prefs,SharedPreferences.Editor edit,int slot,RuleFile old){
        try{
            String key="versions."+slot;
            JSONArray before=new JSONArray(prefs.getString(key,"[]")), after=new JSONArray();
            after.put(new JSONObject().put("time",System.currentTimeMillis()).put("json",old.json()));
            for(int i=0;i<Math.min(9,before.length());i++)after.put(before.get(i));
            edit.putString(key,after.toString());
        }catch(JSONException invalid){throw new IllegalArgumentException("История версий повреждена",invalid);}
    }
    static String conflict(RuleFile r){
        if(r.any)return "";
        String input=r.tests();
        if(input.contains("8")&&(input.contains("1")||input.contains("4")))return "Для одного шага одновременно требуются подключение к Wi-Fi и его отсутствие.";
        if(input.contains("6")&&(input.contains("5")||input.contains("7")))return "Нельзя одновременно выключить Bluetooth и использовать Bluetooth-устройство.";
        return "";
    }
    static boolean excluded(SharedPreferences p,int slot,long ms){
        LocalDate day=Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate();
        return p.getStringSet("exclude."+slot,Collections.emptySet()).contains(day.toString());
    }
    static List<Integer> find(SharedPreferences p,String words){
        String search=words.toLowerCase(Locale.ROOT).trim();
        List<Integer> found=new ArrayList<>();
        for(int i=0;i<Sequences.MAX;i++)if(p.contains("rule"+i)||p.contains("draft"+i)){
            try{
                RuleFile file=RuleFile.load(p,i);
                if((file.name+"\n"+file.description()).toLowerCase(Locale.ROOT).contains(search))found.add(i);
            }catch(Exception ignored){}
        }
        return found;
    }
}
