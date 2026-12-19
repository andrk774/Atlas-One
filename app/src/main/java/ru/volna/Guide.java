package ru.volna;

import java.io.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import javax.xml.parsers.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

final class Guide extends DefaultHandler {
    static class Show {
        final long start,stop;
        final String title;
        Show(long a,long b,String t){start=a;stop=b;title=t;}
        String line(){
            return Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).format(TIME)+"   "+title;
        }
    }
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("dd.MM  HH:mm");
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("uuuuMMddHHmmss Z",Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    static long stamp(String value){
        if(value==null)return 0;
        String[] parts=value.trim().split("\\s+");
        String digits=parts[0];
        if(digits.length()==12)digits+="00";
        String zone=parts.length>1?parts[1]:"+0000";
        if(zone.length()==6&&zone.charAt(3)==':')zone=zone.replace(":","");
        if(zone.equals("Z")||zone.equals("UTC"))zone="+0000";
        try{return OffsetDateTime.parse(digits+" "+zone,DATE).toInstant().toEpochMilli();}
        catch(DateTimeException ex){return 0;}
    }
    final Map<String,List<Show>> past=new HashMap<>();
    final Map<String,List<Show>> schedules=new HashMap<>();
    final Map<String,String> ids=new HashMap<>();
    final long now;
    private String channel,station,field;
    private long start,stop;
    private int count;
    private final StringBuilder value=new StringBuilder();
    Guide(long time){now=time;}
    static Guide read(InputStream raw,long time)throws Exception{
        BufferedInputStream buf=new BufferedInputStream(raw); buf.mark(2);
        boolean gzip=buf.read()==31&&buf.read()==139;buf.reset();
        Guide guide=new Guide(time);
        SAXParserFactory factory=SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        try(InputStream data=gzip?new GZIPInputStream(buf):buf){
            InputStream bounded=new FilterInputStream(data){
                long remaining=128L*1024*1024;
                void check(int n)throws IOException{if(n>0&&(remaining-=n)<0)throw new IOException();}
                public int read()throws IOException{int b=super.read();check(b<0?0:1);return b;}
                public int read(byte[] b,int off,int n)throws IOException{int r=super.read(b,off,n);check(r);return r;}
            };
            factory.newSAXParser().parse(bounded,guide);
        }
        if(guide.count==0)throw new IOException("No programmes");
        for(Map<String,List<Show>> days:Arrays.asList(guide.schedules,guide.past))
            for(List<Show> list:days.values()){
                list.sort(Comparator.comparingLong((Show x)->x.start).thenComparingLong(x->x.stop).thenComparing(x->x.title));
                Show last=null;int next=0;
                for(Show current:list){
                    if(last!=null&&last.start==current.start&&last.stop==current.stop&&last.title.equals(current.title))continue;
                    list.set(next++,current);last=current;
                }
                list.subList(next,list.size()).clear();
            }
        return guide;
    }
    public InputSource resolveEntity(String id,String url){return new InputSource(new StringReader(""));}
    public void startElement(String uri,String name,String q,Attributes attrs){
        if("channel".equals(name))station=attrs.getValue("id");
        if("programme".equals(name)){
            channel=attrs.getValue("channel");start=stamp(attrs.getValue("start"));stop=stamp(attrs.getValue("stop"));
        }
        if("title".equals(name)||"display-name".equals(name)){field=name;value.setLength(0);}
    }
    public void characters(char[] c,int i,int n){if(field!=null&&value.length()<512)value.append(c,i,Math.min(512-value.length(),n));}
    public void endElement(String uri,String name,String q)throws SAXException{
        if(name.equals(field)){
            String text=value.toString().trim();
            if("display-name".equals(name)&&station!=null)ids.put(text.toLowerCase(Locale.ROOT),station);
            if("title".equals(name)&&channel!=null&&stop<=now&&stop>now-7*86400000L&&start>0&&start<stop&&count<100000){
                past.computeIfAbsent(channel,k->new ArrayList<>()).add(new Show(start,stop,text));channel=null;count++;
            }
            if("title".equals(name)&&channel!=null&&stop>now&&start>0&&stop>start&&start<now+7*86400000L){
                if(++count>350000)throw new SAXException("Too many shows");
                schedules.computeIfAbsent(channel,k->new ArrayList<>()).add(new Show(start,stop,text));
                channel=null;
            }
            field=null;
        }
        if("programme".equals(name))channel=null;
        if("channel".equals(name))station=null;
    }
    List<Show> archive(Playlist.Item item,long time){
        String key=past.containsKey(item.id)?item.id:ids.get(item.title.toLowerCase(Locale.ROOT));
        List<Show> result=new ArrayList<>();
        long oldest=time-7*86400000L;
        for(Show x:past.getOrDefault(key,Collections.emptyList()))
            if(x.stop<=time&&x.stop>oldest)result.add(x);
        // A guide may stay open across several programme boundaries.
        for(Show x:find(item)){
            if(x.start>time)break;
            if(x.stop<=time&&x.stop>oldest)result.add(x);
        }
        result.sort((x,y)->Long.compare(y.start,x.start));
        return result;
    }
    List<Show> find(Playlist.Item item){
        String k=schedules.containsKey(item.id)?item.id:ids.get(item.title.toLowerCase(Locale.ROOT));
        return schedules.getOrDefault(k,Collections.emptyList());
    }
}
