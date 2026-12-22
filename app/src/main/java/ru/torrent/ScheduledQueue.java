package ru.torrent;

import java.util.*;

/** A background time slice shares the foreground service's limit. Attempt each job at most once. */
final class ScheduledQueue {
    interface Work {void run(Transfer.Live live);}
    private final Policy policy;
    private final Jobs jobs;
    private final Work work;
    private final ArrayDeque<String> next=new ArrayDeque<>();
    private final List<Thread> workers=new ArrayList<>();
    private volatile boolean cancelled;
    private int started;
    ScheduledQueue(Policy p,Jobs j,Work work){policy=p;jobs=j;this.work=work;}

    int run()throws InterruptedException{
        List<Jobs.Item> all=jobs.list();
        Collections.reverse(all);
        boolean shortest=policy.prefs.getBoolean("shortest",false);
        if(shortest)all.sort(Comparator.comparingLong(x->x.total<=0?Long.MAX_VALUE:x.total-Math.max(0,Math.min(x.total,x.have))));
        for(Jobs.Item item:all)if(item.eligible()&&policy.waiting(item.id))next.add(item.id);
        // Give the next time slice to items that did not get a turn when Android stopped the last one.
        String cursor=policy.prefs.getString("cursor","");
        if(shortest){
            // Persist the age of every eligible job. Ties retain shortest-first order.
            Map<String,Integer> age=new HashMap<>();
            android.content.SharedPreferences.Editor update=policy.prefs.edit();
            for(String key:policy.prefs.getAll().keySet())
                if(key.startsWith("wait.")&&!next.contains(key.substring(5)))update.remove(key);
            for(String id:next){
                int slices=policy.prefs.getInt("wait."+id,0);
                age.put(id,slices);
                update.putInt("wait."+id,Math.min(1000000,slices+1));
            }
            update.apply();
            List<String> order=new ArrayList<>(next);
            prioritize(order,age);
            next.clear();next.addAll(order);
        }else if(next.contains(cursor)){
            String head;
            do{head=next.removeFirst();next.addLast(head);}while(!cursor.equals(head));
        }
        try{
            int limit=Math.min(policy.parallel(),next.size());
            for(int i=0;i<limit;i++){
                Thread w=new Thread(this::drain,"atlas-auto-"+i);
                workers.add(w);w.start();
            }
            for(Thread w:workers)w.join();
            return started;
        }finally{
            cancelled=true;
            for(Thread w:workers)if(w.isAlive())w.interrupt();
        }
    }
    static void prioritize(List<String> order,Map<String,Integer> age){
        order.sort(Comparator.comparingInt(id->-Math.max(0,age.getOrDefault(id,0)-2)));
    }
    private synchronized Transfer.Live reserve(){
        while(!next.isEmpty()&&!cancelled&&!Thread.currentThread().isInterrupted()&&policy.auto()&&policy.blocked().isEmpty()){
            String id=next.removeFirst();Jobs.Item item=jobs.get(id);
            if(item==null||!item.eligible()||!policy.waiting(id))continue;
            synchronized(Transfer.active){
                if(Transfer.owns(id))continue;
                Transfer.Live live=new Transfer.Live(item);live.scheduled=true;
                if(QueueForecast.oversized(live,policy.maxBytes(),policy.rssCap()))continue;
                if(!Transfer.reserve(live,policy.parallel()))return null;
                if(Transfer.active.putIfAbsent(id,live)!=null)continue;
                started++;policy.prefs.edit().putString("cursor",id).remove("wait."+id).apply();
                return live;
            }
        }
        return null;
    }
    private void drain(){
        Transfer.Live live;
        while((live=reserve())!=null){
            try{if(!cancelled&&policy.waiting(live.id)&&!live.stop())work.run(live);}
            finally{Transfer.active.remove(live.id,live);}
        }
    }
}
