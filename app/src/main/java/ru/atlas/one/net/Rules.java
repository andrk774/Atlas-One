package ru.atlas.one.net;

import java.util.*;

final class Rules {
    final Set<Integer> ports=new HashSet<>();
    final Set<String> hosts=new HashSet<>();
    final boolean offline;
    final long threshold;
    Rules(String domains,String numbers,boolean block,String mib){
        offline=block;
        if(domains.length()>4096||numbers.length()>1024)throw new IllegalArgumentException("Список слишком длинный");
        for(String d:domains.split("[\\s,;]+"))if(!d.isEmpty())hosts.add(Packet.domain(d));
        for(String p:numbers.split("[\\s,;]+"))if(!p.isEmpty()){
            int port=number(p,65535);
            if(port<1)throw new IllegalArgumentException("Порт от 1 до 65535");
            ports.add(port);
        }
        threshold=number(mib.trim().isEmpty()?"0":mib.trim(),1048576)*1048576L;
    }
    private static int number(String s,int max){
        if(!s.matches("[0-9]{1,7}")||Integer.parseInt(s)>max)throw new IllegalArgumentException("Ожидается целое число до "+max);
        return Integer.parseInt(s);
    }
    String deny(Packet p){
        if(offline)return "Сеть выключена для приложения";
        if(ports.contains(p.dport))return "Порт "+p.dport;
        if(Packet.matches(p.name,hosts))return "Имя из списка";
        return "";
    }
}
