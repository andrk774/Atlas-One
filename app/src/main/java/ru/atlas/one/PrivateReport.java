package ru.atlas.one;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Debug;
import java.util.Map;
import ru.tools.FieldDialog;

final class PrivateReport {
    // Never forward free text, even if a log message resembles a known event.
    static String summarize(Map<String,?> values){
        StringBuilder out=new StringBuilder("Атлас One · 0.49.18-b32-preview\n");
        for(String field:new String[]{"Android API","PSS, КиБ","Свободно, МиБ","Заданий","На паузе"}){
            Object n=values.get(field);
            if((n instanceof Integer||n instanceof Long)&&((Number)n).longValue()>=0)
                out.append('\n').append(field).append(" · ").append(n);
        }
        return out.toString();
    }
    static void preview(Activity a){
        Map<String,Number> m=new java.util.LinkedHashMap<>();
        m.put("Android API",Build.VERSION.SDK_INT);
        m.put("PSS, КиБ",Debug.getPss());
        m.put("Свободно, МиБ",a.getFilesDir().getUsableSpace()/1048576);
        m.put("Заданий",a.getSystemService(android.app.job.JobScheduler.class).getAllPendingJobs().size());
        int paused=0;
        for(int i=0;i<BackgroundPage.IDS.length;i++)if(BackgroundPage.paused(a,i))paused++;
        m.put("На паузе",paused);
        String text=summarize(m);
        new FieldDialog(a).setTitle("Предпросмотр отчёта").setMessage(text+"\n\nВ отчёт входят только эти показатели.")
            .setNegativeButton("Отмена",null).setPositiveButton("Поделиться",(d,i)->a.startActivity(Intent.createChooser(
            new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),"Передать отчёт"))).show();
    }
}
