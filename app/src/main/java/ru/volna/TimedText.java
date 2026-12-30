package ru.volna;

import java.util.*;
import java.util.regex.*;

final class TimedText {
    static final Pattern SRT=Pattern.compile("(?m)^(?:(\\d+):)?(\\d{2}):(\\d{2})[.,](\\d{3})\\s*-->\\s*(?:(\\d+):)?(\\d{2}):(\\d{2})[.,](\\d{3})[^\\n]*\\n([\\s\\S]*?)(?=\\n\\s*\\n|\\z)");
    static final Pattern LRC=Pattern.compile("\\[(\\d+):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    static long stamp(Matcher m,int base){
        long h=m.group(base)==null?0:Long.parseLong(m.group(base));
        return h*3600000+Long.parseLong(m.group(base+1))*60000+Long.parseLong(m.group(base+2))*1000+Long.parseLong(m.group(base+3));
    }
    final TreeMap<Long,String> lines=new TreeMap<>();
    static TimedText parse(String raw){
        TimedText result=new TimedText();
        String text=raw.replace("\r\n","\n").replace('\r','\n').replace("\ufeff","");
        Matcher m=SRT.matcher(text);
        Map<Long,Long> ends=new HashMap<>();
        while(m.find()){
            long start=stamp(m,1),end=stamp(m,5);
            if(end<=start)continue;
            result.lines.put(start,m.group(9).replaceAll("<[^>]+>","").trim());
            ends.put(start,end);
        }
        // A later cue replaces the earlier one, even if the file is out of order.
        for(Map.Entry<Long,Long> cue:ends.entrySet()){
            Long next=result.lines.higherKey(cue.getKey());
            if(next==null||cue.getValue()<next)result.lines.put(cue.getValue(),"");
        }
        if(result.lines.isEmpty())for(String line:text.split("\n")){
            m=LRC.matcher(line);String lyric=LRC.matcher(line).replaceAll("").trim();
            while(m.find()){
                String fraction=m.group(3)==null?"000":(m.group(3)+"000").substring(0,3);
                result.lines.put(Long.parseLong(m.group(1))*60000+Long.parseLong(m.group(2))*1000+Long.parseLong(fraction),lyric);
            }
        }
        return result;
    }
    Long adjacent(long pos,boolean forward){
        Long key=forward?lines.higherKey(pos):lines.floorKey(pos);
        if(!forward&&key!=null&&!lines.get(key).isEmpty())key=lines.lowerKey(key);
        while(key!=null&&lines.get(key).isEmpty())key=forward?lines.higherKey(key):lines.lowerKey(key);
        return key;
    }
    String current(long pos){
        Map.Entry<Long,String> line=lines.floorEntry(pos);
        return line==null?"":line.getValue();
    }
    List<Long> find(String query){
        List<Long> times=new ArrayList<>();
        for(Map.Entry<Long,String> line:lines.entrySet())if(line.getValue().toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))times.add(line.getKey());
        return times;
    }
}
