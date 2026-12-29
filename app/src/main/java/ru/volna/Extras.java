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
        String line=s.line();
        return h.flag("sports")?line.substring(0,line.length()-s.title.length())+"Передача • скрыто":line;
    }
    static void settings(Home h){
        h.choose("Эфир",new String[]{h.option("sports","Скрывать названия передач"),"Лимит потоков • "+h.prefs().getInt("streams",3)},i->{
            if(i==0){h.prefs().edit().putBoolean("sports",!h.flag("sports")).apply();h.refresh();}
            else h.choose("Одновременных подключений",new String[]{"1","2","3"},n->h.prefs().edit().putInt("streams",n+1).apply());
        });
    }
    static boolean conflict(Home h,Guide.Show s){
        for(JobInfo j:h.getSystemService(JobScheduler.class).getAllPendingJobs()){
            if(!j.getService().equals(new ComponentName(h,Schedule.class)))continue;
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
    int remaining=-1,pauseMs;
    boolean waiting,rewound;
    final Runnable replay=()->{
        waiting=false;
        if(!p.routePaused&&!p.background&&p.player!=null&&!p.player.isPlaying()&&!p.ended)p.player.play();
    };
    void cancelPause(){waiting=false;p.handler.removeCallbacks(replay);}
    void tick(long pos){
        if(pos<b)rewound=false;
        if(b>a&&a>=0&&pos>=b&&!rewound&&!waiting&&p.player.isPlaying()&&p.player.isSeekable()){
            if(remaining==0){a=b=-1;p.hint("Тренировка завершена");}
            else{
                if(remaining>0)remaining--;
                rewound=true;
                if(pauseMs>0){p.player.pause();waiting=true;p.handler.postDelayed(replay,pauseMs);}
                p.player.setTime(a);
            }
        }
        if(p.player.isPlaying()&&android.os.SystemClock.elapsedRealtime()>next)syncRoute(false);
    }
    void syncRoute(boolean resumed){
        next=android.os.SystemClock.elapsedRealtime()+2000;
        String current=output();
        if(!route.equals(current)){
            route=current;apply();
            if(p.audio!=null)p.audio.load();
            if(p.center!=null)p.center.routeChanged();
        }
        else if(resumed)apply();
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
    static String bluetoothId(String address){
        if(address==null||!address.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")||
                address.matches("(?i)(00|02)(:00){5}|ff(:ff){5}"))return "Общий";
        try{
            byte[] hash=java.security.MessageDigest.getInstance("SHA-256")
                .digest(address.toUpperCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            StringBuilder key=new StringBuilder("Bluetooth · ");
            for(int i=0;i<8;i++)key.append(Integer.toHexString(256+(hash[i]&255)),1,3);
            return key.toString();
        }catch(java.security.NoSuchAlgorithmException unavailable){return "Общий";}
    }
    // Retain settings made with the 0.29 name/type-based key on the first use.
    static void migrateBluetooth(SharedPreferences db,String old,String id){
        if("Общий".equals(id)||db.contains("seen:"+id))return;
        SharedPreferences.Editor update=db.edit().putBoolean("seen:"+id,true);
        String target=db.getString(binding(old),"");
        if(!target.isEmpty()&&!target.equals(old)&&!db.contains(binding(id)))update.putString(binding(id),target);
        if(db.contains("eq:"+old)&&!db.contains("eq:"+id))update.putString("eq:"+id,db.getString("eq:"+old,"[]"));
        for(String prefix:new String[]{"pan:","space:","delay"})
            if(db.contains(prefix+old)&&!db.contains(prefix+id))update.putInt(prefix+id,db.getInt(prefix+old,0));
        update.apply();
    }
    static AudioDeviceInfo mediaDevice(AudioManager manager){
        if(android.os.Build.VERSION.SDK_INT>=33){
            List<AudioDeviceInfo> list=manager.getAudioDevicesForAttributes(
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build());
            return list.size()==1?list.get(0):null;
        }
        // Older Android exposes connected devices only. Do not guess between
        // simultaneous outputs, and do not treat a calls-only headset as media.
        if(android.os.Build.VERSION.SDK_INT<28)return null;
        AudioDeviceInfo candidate=null;
        for(AudioDeviceInfo d:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
            switch(d.getType()){
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                    if(candidate!=null)return null;
                    candidate=d;break;
                case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE:
                case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:
                case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE:
                case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                case AudioDeviceInfo.TYPE_TELEPHONY:break;
                default:return null;
            }
        }
        return candidate;
    }
    static String detected(Screen p){
        try{
            AudioDeviceInfo d=mediaDevice(p.getSystemService(AudioManager.class));
            if(d==null)return "Общий";
            if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)return "Динамик";
            String address=d.getAddress();
            if(address==null||address.isEmpty()||address.matches("(?i)(00|02)(:00){5}"))return "Общий";
            String old=d.getType()+" • "+d.getProductName()+" · "+Integer.toHexString(address.hashCode());
            if(AudioCenter.bluetooth(d.getType())){
                String id=bluetoothId(address);
                migrateBluetooth(p.prefs(),old,id);
                return id;
            }
            return old;
        }catch(RuntimeException unavailable){}
        return "Общий";
    }
    void profiles(){
        ArrayList<String> choices=new ArrayList<>(Arrays.asList("Авто • по аудиовыходу","Динамик","Наушники 1","Наушники 2","Новый профиль","Сцены WLED"));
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
                    p.choose("Повторы фрагмента",new String[]{"Без ограничения","1 повтор","2 повтора","3 повтора","5 повторов","10 повторов"},count->
                        p.choose("Пауза между повторами",new String[]{"Без паузы","1 с","2 с","3 с","5 с"},delay->{
                            cancelPause();rewound=false;
                            remaining=new int[]{-1,1,2,3,5,10}[count];pauseMs=new int[]{0,1000,2000,3000,5000}[delay];
                            a=Long.parseLong(values[x]);b=Long.parseLong(values[y]);p.player.setTime(a);p.playSelected();
                        }));
                }));
            }
            if(i==1){cancelPause();a=b=-1;p.hint("Повтор отключён");}
            if(i==2){
                route=output();String selectedRoute=route;p.ask("Поправка в мс • "+p.prefs().getInt("delay"+route,0),"От −5000 до 5000",v->{
                    try{int value=Integer.parseInt(v);if(value< -5000||value>5000)throw new Exception();p.prefs().edit().putInt("delay"+selectedRoute,value).apply();apply();}catch(Exception e){p.hint("Введите число от −5000 до 5000");}
                });
            }
            if(i==3)p.prefs().edit().putBoolean("dual",!p.flag("dual")).apply();
            if(i==4){
                long ms=p.player.getTime(),at=ms-p.panel.captionDelay;String text=original.current(at);if(text.isEmpty())text=p.panel.captions.current(at);
                if(text.isEmpty()){p.hint("Нужна активная строка субтитров");return;}
                Intent it=new Intent("ru.fraza.ADD").setClassName("ru.atlas.one","ru.fraza.Main").putExtra("phrase",text).putExtra("ms",ms);
                if("content".equals(p.uri.getScheme()))it.setData(p.uri).addFlags(65);
                try{p.startActivity(it);}catch(Exception e){p.hint("Установите «Фразу» или проверьте разрешения на файл");}
            }
            if(i==5)p.choose("Профиль сети",new String[]{"Обычный","Слабая сеть • до 720p для адаптивных потоков"},n->{p.prefs().edit().putBoolean("slow",n==1).apply();p.restart();});
        });
    }
}
