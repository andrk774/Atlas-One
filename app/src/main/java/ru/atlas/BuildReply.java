package ru.atlas;

import android.app.PendingIntent;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.util.UUID;

public final class BuildReply extends BroadcastReceiver {
    static SharedPreferences store(Context c){return c.getSharedPreferences("studio.build.result",Context.MODE_PRIVATE);}
    static PendingIntent register(Context c,String label){
        String job=UUID.randomUUID().toString();
        Intent i=new Intent(c,BuildReply.class).setData(Uri.parse("atlas-build://local/"+job));
        store(c).edit().clear().putString("job",job).putString("title",label)
            .putString("pending",label+" • ожидается ответ Termux").putLong("time",System.currentTimeMillis()).apply();
        return PendingIntent.getBroadcast(c,501,i,PendingIntent.FLAG_ONE_SHOT|
                (Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0));
    }
    static boolean busy(Context c){return store(c).contains("job");}
    static void reset(Context c){store(c).edit().clear().apply();}
    static String tail(String s){
        return s==null?"":s.substring(Math.max(0,s.length()-12000)).trim();
    }
    static String format(Bundle b){
        if(b==null)return "Termux не вернул результат";
        int code=b.getInt("exitCode",Integer.MIN_VALUE),error=b.getInt("err",0);
        String msg=error>0?"Ошибка Termux":code==0?"Успешно":code==130||code==143?"Прервано":
                code==Integer.MIN_VALUE?"Нет кода завершения":"Ошибка сборки • код "+code;
        return (msg+"\n"+tail(b.getString("errmsg"))+"\n"+tail(b.getString("stderr"))+"\n"+tail(b.getString("stdout"))).trim();
    }
    public void onReceive(Context c,Intent i){
        SharedPreferences p=store(c);
        String job=p.getString("job",null);
        if(i==null||job==null||i.getData()==null||!job.equals(i.getData().getLastPathSegment()))return;
        String body;
        try{body=format(i.getBundleExtra("result"));}catch(RuntimeException e){body="Не удалось прочитать ответ Termux";}
        p.edit().remove("job").remove("pending").putString("output",p.getString("title","Сборка")+"\n"+body).apply();
    }
}
