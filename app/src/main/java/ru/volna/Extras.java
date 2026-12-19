package ru.volna;
import android.content.*;
import android.media.*;
import android.app.job.*;
import java.util.*;
class Extras {
    Player p;long a=-1,b=-1;int stalls;boolean buffering,played;String route="";
    TimedText original=new TimedText();
    Extras(Player p){this.p=p;}
    static String line(Home h,Guide.Show s){
        return h.flag("sports")?s.line().substring(0,Math.max(0,s.line().length()-s.title.length()))+"Передача • скрыто":s.line();
    }
    static void settings(Home h){
        h.choose("Эфир",new String[]{h.option("sports","Скрывать названия передач"),"Лимит потоков • "+h.prefs().getInt("streams",3)},i->{
            if(i==0){h.prefs().edit().putBoolean("sports",!h.flag("sports")).apply();h.refresh();}
            else h.choose("Одновременных подключений",new String[]{"1","2","3"},n->h.prefs().edit().putInt("streams",n+1).apply());
        });
    }
    static boolean conflict(Home h,Guide.Show s){
        for(JobInfo j:h.getSystemService(JobScheduler.class).getAllPendingJobs()){
            android.os.PersistableBundle b=j.getExtras();
            if(b.getBoolean("rec")&&b.getLong("start",0)<s.stop&&b.getLong("end")>s.start){
                h.hint("Пересечение • планировщик поддерживает одну запись. Измените расписание.");Schedule.list(h);return true;
            }
        }
        if(Dvr.active.size()>=h.prefs().getInt("streams",3)){
            h.hint("Лимит потоков занят. Остановите запись или буфер.");return true;
        }
        return false;
    }
    void tick(long pos){
        if(b>a&&a>=0&&pos>=b&&p.player.isSeekable())p.player.setTime(a);
        if(p.player.isPlaying()&&android.os.SystemClock.elapsedRealtime()>next){
            next=android.os.SystemClock.elapsedRealtime()+2000;
            String current=output();
            if(!route.equals(current)){route=current;apply();if(p.audio!=null)p.audio.load();if(p.center!=null)p.center.routeChanged();}
        }
    }
    long next;
    String output(){return output(p);}
    static String output(Screen p){
        String manual=p.prefs().getString("fixedRoute","");
        if(!manual.isEmpty())return manual;
        String auto=detected(p);
        return resolveProfile(p.prefs(),auto);
    }
    static String resolveProfile(SharedPreferences prefs,String auto){
        String linked=prefs.getString(binding(auto),"");
        if(!linked.isEmpty())return linked;
        if("Общий".equals(auto))return prefs.getString("lastManual",auto);
        return auto;
    }
    static String binding(String identity){return "outputProfile."+identity;}
    static String detected(Screen p){
        try{
            if(android.os.Build.VERSION.SDK_INT>=33){
                List<AudioDeviceInfo> list=p.getSystemService(AudioManager.class).getAudioDevicesForAttributes(
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build());
                if(list.size()==1){
                    AudioDeviceInfo d=list.get(0);
                    if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)return "Динамик";
                    String address=d.getAddress();
                    if(address==null||address.isEmpty()||address.matches("(?i)(00|02)(:00){5}"))return "Общий";
                    return d.getType()+" • "+d.getProductName()+" · "+Integer.toHexString(address.hashCode());
                }
            }
        }catch(RuntimeException unavailable){}
        return "Общий";
    }
    void profiles(){
        ArrayList<String> choices=new ArrayList<>(Arrays.asList("Авто • Android 13+","Динамик","Наушники 1","Наушники 2","Новый профиль","Сцены WLED"));
        choices.addAll(p.prefs().getStringSet("namedAudio",Collections.emptySet()));
        p.choose("Эквалайзер и задержка • "+route,choices.toArray(new String[0]),i->{
            if(i==5){Scenes.setup(p,"");return;}
            if(i==4){p.ask("Название профиля","Например, гарнитура",s->{
                if(s.trim().isEmpty()||s.length()>60)return;
                Set<String> names=new TreeSet<>(p.prefs().getStringSet("namedAudio",Collections.emptySet()));
                String name="Мой • "+s.trim();names.add(name);
                p.prefs().edit().putStringSet("namedAudio",names).apply();select(name);
            });return;}
            select(i==0?"":choices.get(i));
        });
    }
    void select(String name){
        p.prefs().edit().putString("fixedRoute",name).apply();route=output();apply();p.audio.load();p.audio.equalizer();
    }
    void apply(){if(p.player!=null)p.player.setAudioDelay(1000L*p.prefs().getInt("delay"+route,0));}
    void menu(){
        p.choose("Инструменты просмотра",new String[]{"Повтор A–B из закладок","Отключить повтор","Задержка • "+output(),p.option("dual","Показывать оригинал"),"Сохранить строку в «Фразу»","Сеть • остановок "+stalls+" • буфер "+(p.flag("slow")?5:1.5)+" с"},i->{
            if(i==0){
                TreeSet<String> marks=new TreeSet<>(p.prefs().getStringSet("marks"+p.key,Collections.emptySet()));
                if(marks.size()<2||!p.player.isSeekable()){p.hint("Нужны две закладки в файле с перемоткой");return;}
                String[] list=marks.stream().map(s->p.clock(Long.parseLong(s))).toArray(String[]::new),values=marks.toArray(new String[0]);
                p.choose("Начало A",list,x->p.choose("Конец B",list,y->{
                    if(y<=x){p.hint("B должна быть позже A");return;}
                    a=Long.parseLong(values[x]);b=Long.parseLong(values[y]);p.player.setTime(a);
                }));
            }
            if(i==1){a=b=-1;p.hint("Повтор отключён");}
            if(i==2){
                route=output();String selectedRoute=route;p.ask("Поправка в мс • "+p.prefs().getInt("delay"+route,0),"От −5000 до 5000",v->{
                    try{int value=Integer.parseInt(v);if(value< -5000||value>5000)throw new Exception();p.prefs().edit().putInt("delay"+selectedRoute,value).apply();apply();}catch(Exception e){p.hint("Введите число от −5000 до 5000");}
                });
            }
            if(i==3)p.prefs().edit().putBoolean("dual",!p.flag("dual")).apply();
            if(i==4){
                long ms=p.player.getTime();String text=original.current(ms);if(text.isEmpty())text=p.panel.captions.current(ms);
                if(text.isEmpty()){p.hint("Нужна активная строка субтитров");return;}
                Intent it=new Intent("ru.fraza.ADD").setClassName("ru.atlas.one","ru.fraza.Main").putExtra("phrase",text).putExtra("ms",ms);
                if("content".equals(p.uri.getScheme()))it.setData(p.uri).addFlags(65);
                try{p.startActivity(it);}catch(Exception e){p.hint("Установите «Фразу» или проверьте разрешения на файл");}
            }
            if(i==5)p.choose("Профиль сети",new String[]{"Обычный","Слабая сеть • до 720p для адаптивных потоков"},n->{p.prefs().edit().putBoolean("slow",n==1).apply();p.restart();});
        });
    }
}
