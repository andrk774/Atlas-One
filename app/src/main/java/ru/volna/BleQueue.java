package ru.volna;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/** Keep at most the latest pending scene per physical strip, even across profile changes. */
final class BleQueue {
    private static final java.util.Map<String,BleQueue> active=new java.util.HashMap<>();
    final ReentrantLock lock=new ReentrantLock(true);
    final AtomicLong generation=new AtomicLong();
    int users;
    interface Action { void execute(Ticket ticket)throws Exception; }
    static final class Ticket {
        final BleQueue queue;
        final long generation,created=System.nanoTime();
        Ticket(BleQueue q){queue=q;generation=q.generation.incrementAndGet();}
        void check()throws IOException,InterruptedException{
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            if(generation!=queue.generation.get())throw new IOException("Заменено более новой командой");
            if(System.nanoTime()-created>25000000000L)throw new IOException("Срок команды истёк, повторите вручную");
        }
        void invalidate(){queue.generation.incrementAndGet();}
    }
    static void submit(String mac,Action action)throws Exception{
        final BleQueue q;
        final Ticket t;
        synchronized(active){q=active.computeIfAbsent(mac,k->new BleQueue());q.users++;t=new Ticket(q);}
        try{
            q.lock.lockInterruptibly();
            try{t.check();action.execute(t);}finally{q.lock.unlock();}
        }finally{synchronized(active){if(--q.users==0)active.remove(mac);}}
    }
}
