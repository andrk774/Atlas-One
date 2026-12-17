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
        for(Jobs.Item item:all)if(item.eligible()&&policy.waiting(item.id))next.add(item.id);
        // Give the next time slice to items that did not get a turn when Android stopped the last one.
        String cursor=policy.prefs.getString("cursor","");
        if(next.contains(cursor)){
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
    private synchronized Transfer.Live reserve(){
        while(!next.isEmpty()&&!cancelled&&!Thread.currentThread().isInterrupted()&&policy.auto()&&policy.blocked().isEmpty()){
            String id=next.removeFirst();Jobs.Item item=jobs.get(id);
            if(item==null||!item.eligible()||!policy.waiting(id))continue;
            synchronized(Transfer.active){
                if(Transfer.owns(id))continue;
                Transfer.Live live=new Transfer.Live(item);live.scheduled=true;
                if(!Transfer.reserve(live,policy.parallel()))return null;
                if(Transfer.active.putIfAbsent(id,live)!=null)continue;
                started++;policy.prefs.edit().putString("cursor",id).apply();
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
