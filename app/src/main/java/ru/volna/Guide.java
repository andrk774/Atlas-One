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
        final String title,episode,subtitle,description,topics;
        Show(long a,long b,String t){this(a,b,t,"","");}
        Show(long a,long b,String t,String e,String sub){this(a,b,t,e,sub,"","");}
        Show(long a,long b,String t,String e,String sub,String desc,String tags){
            start=a;stop=b;title=t;episode=e;subtitle=sub;description=desc;topics=tags;
        }
        boolean sameProgramme(Show other){
            return stop-start==other.stop-other.start&&episode.equals(other.episode)&&subtitle.equals(other.subtitle)
                &&normalized(title).equals(normalized(other.title));
        }
        String line(){
            ZoneId zone=ZoneId.systemDefault();
            return localTime(start,zone,true)+"–"+localTime(stop,zone,false)+"   "+title;
        }
    }
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("dd.MM  HH:mm",Locale.ROOT);
    private static final DateTimeFormatter END=DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT);
    private static final DateTimeFormatter OFFSET=DateTimeFormatter.ofPattern("' UTC'xxx",Locale.ROOT);
    static String localTime(long epoch,ZoneId zone,boolean date){
        ZonedDateTime time=Instant.ofEpochMilli(epoch).atZone(zone);
        String label=time.format(date?TIME:END);
        return zone.getRules().getValidOffsets(time.toLocalDateTime()).size()>1?label+time.format(OFFSET):label;
    }
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("uuuuMMddHHmmss Z",Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    static long stamp(String value){
        if(value==null)return 0;
        String[] parts=SPACES.split(value.trim(),3);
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
    private final Map<String,Show> pending=new HashMap<>();
    private final Map<String,String> titles=new HashMap<>();
    private static final java.util.regex.Pattern SPACES=java.util.regex.Pattern.compile("[\\s\\u00a0]+");
    private static String normalized(String s){
        return SPACES.matcher(s).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
    }
    final long now;
    private String channel,station,field,title,subtitle,episode,system,description,topics;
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
        guide.pending.clear();guide.titles.clear();
        for(Map<String,List<Show>> days:Arrays.asList(guide.schedules,guide.past))
            for(List<Show> list:days.values()){
                list.sort(Comparator.comparingLong((Show x)->x.start).thenComparingLong(x->x.stop).thenComparing(x->x.title));
                Show last=null;int next=0;
                for(Show current:list){
                    if(last!=null&&last.start==current.start&&last.stop==current.stop&&last.title.equals(current.title)){
                        list.set(next-1,current);last=current;continue;
                    }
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
            title=subtitle=episode=description=topics="";
            channel=attrs.getValue("channel");start=stamp(attrs.getValue("start"));
            String end=attrs.getValue("stop");stop=end==null?-1:stamp(end);
        }
        if("episode-num".equals(name))system=attrs.getValue("system");
        if("desc".equals(name)||"category".equals(name)||"title".equals(name)||"display-name".equals(name)||"sub-title".equals(name)||"episode-num".equals(name)){
            field=name;value.setLength(0);
        }
    }
    public void characters(char[] c,int i,int n){if(field!=null&&value.length()<512)value.append(c,i,Math.min(512-value.length(),n));}
    private void add(String key,long from,long until,String name,String number,String sub,String description,String topics)throws SAXException{
        if(from<=0||until<=from||from>=now+7*86400000L||until<=now-7*86400000L)return;
        boolean ended=until<=now;
        if(ended&&count>=100000)return;
        if(++count>350000)throw new SAXException("Too many shows");
        String title=titles.get(name);
        if(title==null){
            title=name;
            if(titles.size()<8192&&name.length()<=128)titles.put(name,name);
        }
        (ended?past:schedules).computeIfAbsent(key,k->new ArrayList<>()).add(new Show(from,until,title,number,sub,description,topics));
    }
    public void endElement(String uri,String name,String q)throws SAXException{
        if(name.equals(field)){
            String text=value.toString().trim();
            if("display-name".equals(name)&&station!=null&&!text.isEmpty()){
                if(ids.size()>=100000)throw new SAXException("Too many stations");
                ids.merge(normalized(text),station,(a,b)->a.equals(b)?a:"");
            }
            if(channel!=null){
                if("desc".equals(name)&&description.isEmpty())description=text.substring(0,Math.min(240,text.length()));
                if("category".equals(name)&&topics.length()<140)topics+=normalized(text)+" ";
                if("title".equals(name)&&title.isEmpty())title=text;
                if("sub-title".equals(name)&&subtitle.isEmpty())subtitle=normalized(text);
                if("episode-num".equals(name)&&episode.isEmpty()&&!text.isEmpty())episode=system+"/"+normalized(text);
            }
            field=null;
        }
        if("programme".equals(name)){
            if(channel!=null&&!channel.isEmpty()&&start>0&&!title.isEmpty()){
                // XMLTV stop is optional. Infer only from the next entry of the same station.
                Show prior=pending.remove(channel);
                if(prior!=null&&start>prior.start&&start-prior.start<=12*3600000L)
                    add(channel,prior.start,start,prior.title,prior.episode,prior.subtitle,prior.description,prior.topics);
                if(stop==-1){
                    if(pending.size()>=20000)throw new SAXException("Too many pending shows");
                    pending.put(channel,new Show(start,0,title,episode,subtitle,description,topics));
                }else add(channel,start,stop,title,episode,subtitle,description,topics);
            }
            channel=null;
        }
        if("channel".equals(name))station=null;
    }
    List<Show> archive(Playlist.Item item,long time){
        String key=key(item,past);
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
    private String key(Playlist.Item item,Map<String,List<Show>> table){
        if(table.containsKey(item.id))return item.id;
        if(!item.guideName.isEmpty()){
            String matched=ids.get(normalized(item.guideName));
            if(table.containsKey(matched))return matched;
        }
        return ids.get(normalized(item.title));
    }
    List<Show> find(Playlist.Item item){
        return schedules.getOrDefault(key(item,schedules),Collections.emptyList());
    }
}
