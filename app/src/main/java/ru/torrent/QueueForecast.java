package ru.torrent;

import android.content.Context;
import ru.atlas.one.Limits;
import java.util.*;

/** Preview and both schedulers share one slot assignment. Empty reason means run. */
public final class QueueForecast {
    private QueueForecast(){}
    static boolean oversized(Transfer.Live live,long general,long rss){
        if(live.seeding||live.copying||live.needsCopy)return false;
        long specific=live.fromFeed?rss:live.cap;
        return general>0&&live.total>general||specific>0&&live.total>specific;
    }
    static Map<String,String> plan(Collection<Transfer.Live> jobs,int slots,long general,long rss,String blocked){
        List<Transfer.Live> ordered=new ArrayList<>(jobs);
        // Never interrupt an in-progress local copy to reclaim a network slot.
        ordered.sort(Comparator.comparingInt((Transfer.Live x)->x.copying?0:x.running?1:2)
            .thenComparingLong(x->x.order));
        Map<String,String> result=new LinkedHashMap<>();
        int running=0,seeds=0;
        for(Transfer.Live l:ordered){
            String why="";
            if(l.manual)why="Ручная пауза";
            else if(l.copying)running++;
            else if(!blocked.isEmpty())why=blocked;
            else if(oversized(l,general,rss))why="Превышен размер загрузки"+(l.fromFeed?" или лимит RSS":"");
            else if(l.seeding){if(seeds>=2)why="Заняты 2 места для раздач";else seeds++;}
            else if(running>=slots)why="Лимит одновременных загрузок · "+slots;
            else running++;
            result.put(l.id,why);
        }
        return result;
    }
    static Map<String,String> current(Policy policy,String blocked){
        return plan(Transfer.active.values(),policy.parallel(),policy.maxBytes(),Limits.RSS_SIZE.bytes(policy.prefs),blocked);
    }
    public static String preview(Context context,int slots,int generalMb,int rssMb,int down,int up){
        Policy p=new Policy(context);
        List<Transfer.Live> live=new ArrayList<>(Transfer.active.values());
        Set<String> seen=new HashSet<>();
        StringBuilder text=new StringBuilder();
        long general=generalMb*1048576L,rss=rssMb*1048576L;
        String blocked=p.blocked();
        Map<String,String> plan=plan(live,slots,general,rss,blocked);
        live.sort(Comparator.comparingInt((Transfer.Live x)->x.copying?0:x.running?1:2).thenComparingLong(x->x.order));
        for(Transfer.Live l:live){
            seen.add(l.id);
            String why=plan.get(l.id);
            String action=l.manual?"Пауза":!why.isEmpty()?"В очереди · "+why:
                l.copying?"Копирование продолжится":l.running?"Продолжится":"Запустится";
            text.append(l.name).append(" • ключ ").append(l.order).append(" — ").append(action).append('\n');
        }
        for(Jobs.Item item:new Jobs(context).list()){
            if(seen.contains(item.id)||!item.eligible()||!p.waiting(item.id))continue;
            String why=oversized(new Transfer.Live(item),general,rss)?"превышен размер":
                blocked.isEmpty()?"по расписанию Android":blocked;
            text.append(item.name).append(" — в очереди · ").append(why).append('\n');
        }
        if(text.length()==0)return "";
        return "Одновременно до "+slots+" · приём "+Limits.DOWN.value(down)+" · отдача "+Limits.UP.value(up)+
            "\n\n"+text+"\nЗадания на ручной паузе не запустятся. Для magnet размер проверяется после получения описания.";
    }
}
