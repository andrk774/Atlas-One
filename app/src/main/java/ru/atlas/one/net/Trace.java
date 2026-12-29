package ru.atlas.one.net;

import java.util.*;

/** Bounded in-memory capture. No content in saved history or shared summaries. */
final class Trace {
    static final int IN=1, OUT=2, MAX=3000;
    final String label;
    final boolean headers;
    final ArrayDeque<Entry> records=new ArrayDeque<>();
    private final TreeMap<Long,long[]> bins=new TreeMap<>();
    private int memory;
    long received,sent,unknown,total,blocked,discarded,warnings,skipped,errors,last;
    long limit;
    boolean notified;
    Runnable onLimit;
    volatile String state;
    Trace(String label,boolean headers,String state){this.label=label;this.headers=headers;this.state=state;}
    static final class Entry {
        final Packet info;
        final int direction,original;
        final long us;
        final byte[] ip;
        final String deny;
        Entry(Packet p,long time,int dir,byte[] data,int length,String denied){
            info=p;us=time;direction=dir;ip=data;original=length;deny=denied;
        }
        String peer(){return direction==IN?info.from():info.to();}
        String alert(){return !deny.isEmpty()?"Блокировка · "+deny:info.risk();}
        boolean matches(String query){
            Packet p=info;
            return query.isEmpty()||(p.key()+" "+p.type()+" "+p.name+" "+p.detail+" "+alert()).toLowerCase(Locale.ROOT).contains(query);
        }
    }
    synchronized void erase(){records.clear();bins.clear();memory=0;}
    synchronized void skipped(){skipped++;}
    synchronized void error(){errors++;}
    synchronized void add(Packet p,byte[] bytes,long us,int dir,int length,String reason){
        if(p==null){skipped++;return;}
        int n=headers?p.body:p.end;
        Entry e=new Entry(p,us,dir,Arrays.copyOf(bytes,n),length,reason);
        records.addLast(e);memory+=n;
        while(memory>6*1024*1024||records.size()>MAX){memory-=records.removeFirst().ip.length;discarded++;}
        total++;
        if(!reason.isEmpty())blocked++;
        if(!p.risk().isEmpty())warnings++;
        if(dir==IN)received+=length;else if(dir==OUT)sent+=length;else unknown+=length;
        long second=us/1000000;
        last=Math.max(last,second);
        long[] slot=bins.get(second);
        if(slot==null){slot=new long[3];bins.put(second,slot);}
        slot[dir]+=length;
        while(bins.size()>60)bins.pollFirstEntry();
        if(limit>0&&!notified&&sent+received>=limit){
            notified=true;if(onLimit!=null)onLimit.run();
        }
    }
    synchronized long[][] chart(boolean live){
        long now=live?System.currentTimeMillis()/1000:last;
        long[][] data=new long[3][60];
        for(Map.Entry<Long,long[]> bucket:bins.entrySet()){
            long index=59+bucket.getKey()-now;
            if(index>=0&&index<60)for(int k=0;k<3;k++)data[k][(int)index]=bucket.getValue()[k];
        }
        return data;
    }
    synchronized List<Entry> snapshot(){return new ArrayList<>(records);}
    synchronized String report(){
        return "Атлас One · сводка IP\nПакетов "+total+"\nВходящие, байт "+received+
            "\nИсходящие, байт "+sent+"\nБез направления, байт "+unknown+
            "\nЗаблокировано "+blocked+"\nСигналов проверки "+warnings+
            "\nПропущено "+skipped+"\nВытеснено из памяти "+discarded+"\nОшибок "+errors;
    }
    static final class Flow {
        final String path;
        String host="",alert="",type="";
        int count;
        long bytes,us;
        Flow(String path){this.path=path;}
    }
    static List<Flow> flows(List<Entry> entries){
        LinkedHashMap<String,Flow> map=new LinkedHashMap<>(128,.75f,true);
        for(Entry e:entries){
            Packet p=e.info;
            String a=p.from(),b=p.to();
            String key=p.protocol+" "+(a.compareTo(b)<0?a+" "+b:b+" "+a);
            Flow f=map.get(key);
            if(f==null){f=new Flow(e.direction==IN?b+" → "+a:a+" → "+b);map.put(key,f);}
            f.bytes+=e.original;f.us=e.us;f.count++;
            if(!p.name.isEmpty())f.host=p.name;
            if(!e.alert().isEmpty())f.alert=e.alert();
            if(f.type.isEmpty()||p.dns||p.tls)f.type=p.type();
        }
        List<Flow> out=new ArrayList<>(map.values());Collections.reverse(out);return out;
    }
}
