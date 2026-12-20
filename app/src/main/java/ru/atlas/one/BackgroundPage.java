package ru.atlas.one;
import android.app.job.*;
import android.content.*;
import android.os.Bundle;
import android.widget.TextView;
import java.io.IOException;

public final class BackgroundPage extends SheetPage {
    static final String[] NAMES={"Мои сценарии","Фраза","Релизы","Торренты","Свет","Волна · программа передач","Атлас · задания","Атлас · очистка"};
    static final int[] IDS={RulesPage.BASE,711,712,9417,-1,-1,-1,-1};
    private final TextView[] rows=new TextView[NAMES.length];
    public static boolean paused(Context c,int index){
        return c.getSharedPreferences("atlas.background",0).getBoolean("paused."+index,false);
    }
    static void change(Context c,int index,boolean pause)throws IOException{
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        SharedPreferences prefs=c.getSharedPreferences("atlas.background",0);
        SharedPreferences.Editor edit=prefs.edit().putBoolean("paused."+index,pause);
        int id=IDS[index];
        if(id<0){edit.apply();return;}
        if(pause){
            if(index==1||index==2)edit.putBoolean("restore."+index,jobs.getPendingJob(id)!=null);
            edit.apply();
            for(int i=0;i<(index==0?Sequences.MAX:1);i++)jobs.cancel(id+i);
            return;
        }
        edit.apply();
        try{
            if(index==0)RuleJob.recover(c);
            else if(index==3)ru.torrent.Automation.restoreBackground(c);
            else if(prefs.getBoolean("restore."+index,false)){
                ComponentName target=new ComponentName(c,index==1?ru.fraza.Reminder.class:ru.reliz.Reminder.class);
                JobInfo.Builder spec=new JobInfo.Builder(id,target).setPeriodic(86400000L);
                if(index==2)spec.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
                if(jobs.schedule(spec.build())!=JobScheduler.RESULT_SUCCESS)throw new IOException("Android не принял расписание");
            }
        }catch(Exception error){prefs.edit().putBoolean("paused."+index,true).apply();throw new IOException(error);}
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        showPage("Фоновая работа","Управляйте расписаниями отдельно от плиток. Разрешение на работу не создаёт новые задания.");
        for(int i=0;i<NAMES.length;i++){
            int k=i;
            rows[i]=action("",()->{
                boolean stop=!paused(this,k);
                confirm((stop?"Приостановить · ":"Возобновить · ")+NAMES[k],
                    stop&&k>=4?"Уже начатые операции продолжатся. Запуски во время паузы будут пропущены, в том числе разовые.":stop?"Плановые задания могут прерваться. Ручные операции продолжатся. Настройки сохранятся.":"Будут восстановлены сохранённые расписания.",
                    ()->{try{change(this,k,stop);status.setText("Настройки изменены");}
                        catch(Exception ex){status.setText("Не удалось изменить расписание");}render();});
            });
        }
        render();
    }
    void render(){for(int i=0;i<rows.length;i++)rows[i].setText(NAMES[i]+"\n"+(paused(this,i)?"Приостановлено":"Разрешено")+"    ▾");}
}
