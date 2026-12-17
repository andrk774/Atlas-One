package ru.tools;

import android.app.*;
import android.content.SharedPreferences;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** Only non-secret, explicitly allowed fields cross package boundaries. */
public final class PanelBackup {
    static final String[] KEYS={"theme","size","shape","english","order","ai","model"};
    static final String[] NAMES={"Тема","Размер меню","Скругление","Английский язык","Порядок кнопок","Провайдер ИИ","Модель"};
    static final Set<String> SOURCES=new HashSet<>(Arrays.asList("ru.atlas.one","ru.atlas","ru.volna","ru.kadr","ru.paket"));
    final String source;
    final LinkedHashMap<String,Object> values=new LinkedHashMap<>();
    PanelBackup(JSONObject j)throws IOException{
        source=j.optString("package","");
        if(!SOURCES.contains(source))throw new IOException("Неизвестная программа");
        for(String key:KEYS){
            if(!j.has(key))continue;Object value=j.opt(key);
            if("order".equals(key)){
                if(!(value instanceof String)||!value.toString().matches("(?:[0-9]{1,3}(?:,[0-9]{1,3}){0,99})?"))
                    throw new IOException("Некорректная последовательность");
            }else if("model".equals(key)){
                if(!(value instanceof String)||!value.toString().matches("[a-zA-Z0-9._:/+@-]{0,150}"))throw new IOException("Некорректная модель");
            }else if("english".equals(key)){
                if(!(value instanceof Boolean))throw new IOException("Некорректный язык");
            }else{
                int max="ai".equals(key)?4:"theme".equals(key)?3:2;
                if(!(value instanceof Integer)||(Integer)value<0||(Integer)value>max)throw new IOException("Недопустимое значение");
            }
            values.put(key,value);
        }
        if(values.isEmpty())throw new IOException("В копии нет настроек");
    }
    void apply(SharedPreferences p,boolean[] selected){
        SharedPreferences.Editor e=p.edit();int n=0;
        for(Map.Entry<String,Object> row:values.entrySet()){
            if(!selected[n++])continue;
            Object v=row.getValue();String key=row.getKey();
            if(v instanceof Boolean)e.putBoolean(key,(Boolean)v);
            if(v instanceof Integer)e.putInt(key,(Integer)v);
            if(v instanceof String)e.putString(key,(String)v);
        }
        e.apply();
    }
    public static void restore(Activity a,android.net.Uri uri){
        new Thread(()->{
            try(java.io.InputStream in=a.getContentResolver().openInputStream(uri)){
                show(a,new JSONObject(Hub.read(in,32768)));
            }catch(Exception error){
                a.runOnUiThread(()->{
                    if(!a.isDestroyed()&&!a.isFinishing())android.widget.Toast.makeText(a,
                        "Проверьте формат резервной копии панели. Максимум 32 КБ.",android.widget.Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }
    public static void show(Activity a,JSONObject j)throws IOException{
        PanelBackup backup=new PanelBackup(j);SharedPreferences p=Hub.prefs(a);
        String[] labels=new String[backup.values.size()];boolean[] selected=new boolean[labels.length];
        int n=0;
        for(Map.Entry<String,Object> row:backup.values.entrySet()){
            String k=row.getKey();
            selected[n]=!k.equals("order")||backup.source.equals(a.getPackageName());
            labels[n++]=NAMES[Arrays.asList(KEYS).indexOf(k)]+"  ·  "+(p.contains(k)?p.getAll().get(k):"по умолчанию")+" → "+row.getValue();
        }
        a.runOnUiThread(()->{
            if(a.isFinishing()||a.isDestroyed())return;
            new ru.tools.FieldDialog(a).setTitle("Настройки панели • "+backup.source)
                .setMultiChoiceItems(labels,selected,(d,i,on)->selected[i]=on)
                .setNeutralButton("Состав",null)
                .setPositiveButton("Применить",(d,k)->{backup.apply(p,selected);a.recreate();})
                .setNegativeButton("Отмена",null).show().getButton(AlertDialog.BUTTON_NEUTRAL)
                .setOnClickListener(v->new ru.tools.FieldDialog(a).setTitle("Что перенесётся")
                    .setMessage("Только отмеченные параметры общей панели. Файлы, карточки, пароли, ключи API и разрешения не переносятся. Порядок кнопок разных разделов может отличаться.")
                    .setPositiveButton("Понятно",null).show());
        });
    }
}
