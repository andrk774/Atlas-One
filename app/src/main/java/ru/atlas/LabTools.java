package ru.atlas;

import android.app.*;
import android.os.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.io.*;
import java.util.*;

final class LabTools {
    private final Activity host;
    private long lastTime,lastCpu;
    LabTools(Activity a){host=a;}
    synchronized String metrics(){
        JSONObject obj=new JSONObject();
        long time=SystemClock.elapsedRealtime(), cpu=android.os.Process.getElapsedCpuTime();
        Runtime rt=Runtime.getRuntime();
        try{
            obj.put("heap",Math.round((rt.totalMemory()-rt.freeMemory())/1048576.0));
            if(time>lastTime && lastTime>0)
                obj.put("cpu",Math.round(100.0*(cpu-lastCpu)/(time-lastTime)));
            lastTime=time;lastCpu=cpu;
            Intent battery=host.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if(battery!=null){
                if(battery.hasExtra(BatteryManager.EXTRA_TEMPERATURE))
                    obj.put("temperature",battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,0)/10.0);
                int voltage=battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE,0);
                int current=host.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                if(voltage>0&&current!=Integer.MIN_VALUE&&current!=0)
                    obj.put("watts",Math.round(voltage*(double)current/10000000.0)/100.0);
            }
        }catch(Exception ignored){}
        return obj.toString();
    }
    String events(){
        if(Build.VERSION.SDK_INT<30)return "История завершений процесса доступна с Android 11.";
        return ExitLog.read(host);
    }
    private static class ExitLog {
        static String read(Activity a){
            int crash=0,anr=0;
            StringBuilder log=new StringBuilder();
            List<ApplicationExitInfo> list=a.getSystemService(ActivityManager.class)
                .getHistoricalProcessExitReasons(a.getPackageName(),0,30);
            for(ApplicationExitInfo event:list){
                int r=event.getReason();
                if(r==ApplicationExitInfo.REASON_ANR)anr++;
                else if(r==ApplicationExitInfo.REASON_CRASH||r==ApplicationExitInfo.REASON_CRASH_NATIVE)crash++;
                else continue;
                log.append("\n").append(new Date(event.getTimestamp())).append(" · ")
                   .append(r==ApplicationExitInfo.REASON_ANR?"ANR":r==ApplicationExitInfo.REASON_CRASH_NATIVE?"Native crash":"Java crash");
            }
            return "Атлас · записей о завершении: "+list.size()+"\nСбои: "+crash+" · ANR: "+anr+log;
        }
    }
    String inspect(android.net.Uri uri)throws Exception{
        File tmp=File.createTempFile("studio-",".sqlite",host.getCacheDir());
        try{
            try(InputStream in=host.getContentResolver().openInputStream(uri);
                OutputStream out=new FileOutputStream(tmp)){
                byte[] data=new byte[16384];int total=0;
                for(int n;(n=in.read(data))!=-1;){
                    total+=n;if(total>16*1024*1024)throw new IOException("База больше 16 МиБ");
                    out.write(data,0,n);
                }
            }
            StringBuilder text=new StringBuilder("SQLite · копия без WAL · до 20 таблиц × 5 строк\n");
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(tmp.getPath(),null,SQLiteDatabase.OPEN_READONLY);
                Cursor tables=db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND upper(sql) NOT LIKE '%VIRTUAL TABLE%' LIMIT 20",null)){
                while(tables.moveToNext()&&text.length()<50000){
                    String name=tables.getString(0);
                    if(name.length()>128)continue;
                    text.append("\n▸ ").append(name).append("\n");
                    try(Cursor rows=db.rawQuery("SELECT * FROM \""+name.replace("\"","\"\"")+"\" LIMIT 5",null)){
                        for(int i=0;i<Math.min(12,rows.getColumnCount());i++)text.append(shorten(rows.getColumnName(i))).append("  ");
                        text.append("\n");
                        while(rows.moveToNext()){
                            for(int i=0;i<Math.min(12,rows.getColumnCount());i++){
                                String value=rows.getType(i)==Cursor.FIELD_TYPE_BLOB?"[BLOB]":rows.getString(i);
                                text.append(shorten(value)).append("  ");
                            }
                            text.append("\n");
                        }
                    }catch(RuntimeException ex){text.append("Просмотр строк недоступен\n");}
                }
            }
            return text.toString();
        }finally{SQLiteDatabase.deleteDatabase(tmp);}
    }
    private static String shorten(String value){
        return value==null?"NULL":value.substring(0,Math.min(90,value.length())).replace('\n',' ');
    }
}
