package ru.volna;
import java.util.concurrent.*;
import android.app.AlertDialog;

final class Scenes{
    static final ScheduledThreadPoolExecutor queue=new ScheduledThreadPoolExecutor(1);
    static {queue.setRemoveOnCancelPolicy(true);}
    static ScheduledFuture<?> future;
    static volatile int generation;
    static boolean local(String ip){
        if(ip==null||!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))return false;
        String[] parts=ip.split("\\.");
        for(String value:parts)if(!value.equals(""+Integer.parseInt(value))||Integer.parseInt(value)>255)return false;
        int a=Integer.parseInt(parts[0]),b=Integer.parseInt(parts[1]);
        return !parts[3].equals("255")&&(a==10||a==192&&b==168||a==172&&b>=16&&b<=31);
    }
    static void setup(Screen h,String ip){
        if(h.kids())return;
        if(ip.isEmpty()){
            h.choose("WLED • "+h.prefs().getString("scenes","выкл"),new String[]{"Настроить","Отключить"},i->{
                if(i==1){generation++;h.prefs().edit().remove("scenes").apply();h.hint("Сцены выключены");return;}
                h.ask("Адрес WLED","192.168.1.10",v->setup(h,v.trim()));
            });return;
        }
        if(!local(ip)){h.hint("Укажите локальный IPv4");return;}
        h.ask("Сцены • старт, пауза, стоп","Три номера от 1 до 250 через пробел",s->{
            String[] values=s.trim().split("\\s+");
            if(values.length!=3){h.hint("Нужны три номера");return;}
            for(String v:values)if(!v.matches("[1-9][0-9]{0,2}")||Integer.parseInt(v)>250){h.hint("Сцены от 1 до 250");return;}
            String value=ip+" "+String.join(" ",values);
            new ru.tools.FieldDialog(h).setTitle("Управлять WLED?")
                .setMessage("Контроллер "+ip+" будет получать номера сцен по локальной сети при запуске, паузе и остановке. Используйте только доверенную сеть.\n"+s)
                .setNegativeButton("Отмена",null).setPositiveButton("Включить",(dialog,k)->{
                    generation++;h.prefs().edit().putString("scenes",value).apply();h.hint("Сцены включены");
                }).show();
        });
    }
    static synchronized void play(Player p,int action){
        String[] v=p.prefs().getString("scenes","").split(" ");
        if(v.length!=4||!local(v[0])||p.kids()||p.hidden)return;
        int seq=++generation;if(future!=null)future.cancel(false);
        future=queue.schedule(()->{
            if(seq!=generation)return;
            try{
                ru.atlas.Lights.applyScene(v[0],Integer.parseInt(v[action+1]));
            }catch(Exception unavailable){
                android.util.Log.w("Volna","WLED scene unavailable");
            }
        },500,TimeUnit.MILLISECONDS);
    }
}
