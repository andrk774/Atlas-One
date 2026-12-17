package ru.atlas.one;

import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import java.util.*;

/** One source of defaults and ranges for the settings UI and transfer workers. */
public enum Limits {
    DOWN("down", "Скачивание", "КиБ/с", 0, 1000000, 0, R.drawable.one_torrent,
            "Скорость получения на одну передачу. 0 снимает ограничение.",0,512,1024,5120),
    UP("up", "Отдача", "КиБ/с", 0, 1000000, 0, R.drawable.one_transfer,
            "Скорость отдачи на одну передачу. 0 снимает ограничение.",0,128,512,1024),
    SIZE("limitMb", "Размер загрузки", "МиБ", 0, 2097152, 0, R.drawable.bt_folder,
            "Сумма размеров выбранных файлов, включая RSS. 0 отключает общий предел. Для magnet размер проверяется после получения описания.",0,512,2048,8192),
    PARALLEL("parallel", "Параллельные загрузки", "", 1, 8, 2, R.drawable.bt_sliders,
            "Общий предел для фоновой и открытой очереди. Больше одновременных загрузок требуют больше памяти и энергии.",1,2,4,8),
    RSS_SIZE("mb", "Размер задания RSS", "МиБ", 0, 2097152, 512, R.drawable.bt_rss,
            "0 снимает отдельный предел RSS. Если действует общий лимит, он сохраняется. Без обоих лимитов лента может занять всё свободное место.",0,512,1024,4096),
    BATCH("batch", "Заданий за проверку", "", 1, 15, 3, R.drawable.one_box,
            "Сколько новых заданий разрешено добавить из ленты за один цикл. Запуск по-прежнему требует включённой автозагрузки RSS.",1,3,5,15),
    SESSION("shareMinutes", "Доступ по Wi-Fi", "мин", 1, 1440, 10, R.drawable.bt_clock,
            "Время следующего сеанса управления с другого телефона. При уходе с экрана доступ закроется раньше.",5,10,30,60),
    TEXT("editorMb", "Файл в редакторе", "МиБ", 0, 64, 4, R.drawable.bt_paper,
            "Размер одного файла UTF-8 при открытии и сравнении. 0 подбирает предел по свободной памяти. Если памяти мало, большой файл не откроется. Черновик сохранится.",0,4,16,64);
    public final String key,title,unit,description;
    public final int min,max,initial,icon;
    final int[] choices;
    Limits(String key,String title,String unit,int min,int max,int initial,int icon,String description,int... choices){
        this.key=key;this.title=title;this.unit=unit;this.min=min;this.max=max;this.initial=initial;
        this.icon=icon;this.description=description;this.choices=choices;
    }
    public static SharedPreferences store(Context c){return c.getSharedPreferences("bt.controls",Context.MODE_PRIVATE);}
    public boolean valid(int n){return n>=min&&n<=max;}
    public int read(SharedPreferences p){
        try{int n=p.getInt(key,initial);return valid(n)?n:initial;}
        catch(ClassCastException corrupt){return initial;}
    }
    public long bytes(SharedPreferences p){return read(p)*1048576L;}
    public String value(int n){
        if(n==0)return this==TEXT?"Авто":"Без лимита";
        return String.valueOf(n)+(unit.isEmpty()?"":" "+unit);
    }
    public static long sessionMs(SharedPreferences p){return 60000L*SESSION.read(p);}
    static final String AUTHORITY="ru.atlas.one.limits";
    public static int editorMb(Context context){
        // The editor lives in :localtools. Query the owning process on each open.
        try{
            Bundle response=context.getContentResolver().call(Uri.parse("content://"+AUTHORITY),"readEditor",null,null);
            if(response!=null){int n=response.getInt("editorMb",TEXT.initial);if(TEXT.valid(n))return n;}
        }catch(RuntimeException unavailable){return TEXT.initial;}
        return TEXT.initial;
    }
}
