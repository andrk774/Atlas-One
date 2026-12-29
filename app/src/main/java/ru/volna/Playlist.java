package ru.volna;

import java.util.*;
import java.util.regex.*;
import java.net.*;

final class Playlist {
    static final class Item {
        final String title, url, group, id;
        String logo="", country="", catchup="",guideName="",month="",album="",artist="";
        Item(String name, String link, String category) {
            this(name,link,category,"");
        }
        Item(String name,String link,String category,String channelId){
            id=channelId;
            title=name; url=link; group=category;
        }
    }
    static String token(String value){
        return UUID.nameUUIDFromBytes(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }
    static String stream(String text){
        if(text==null)return "";
        Matcher m=Pattern.compile("(?i)\\b(?:https?|rtsp|rtmp|udp|rtp)://[^\\s<>\"«»]+").matcher(text);
        while(m.find()){
            String url=m.group();
            if(valid(url))return url;
        }
        return "";
    }
    static boolean valid(String link) {
        try {
            URI u = new URI(link);
            return u.getHost()!=null && u.getPort()!=0 && u.getPort()<=65535 && Arrays.asList("http","https","rtsp","rtmp","udp","rtp","ftp","smb","ftps")
                    .contains(u.getScheme().toLowerCase(Locale.ROOT));
        } catch (Exception e) { return false; }
    }
    private static final Pattern ATTRIBUTE=Pattern.compile("(?:^|\\s)([\\w-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s,]+))");
    static String attr(String line,String key){
        Matcher m=ATTRIBUTE.matcher(line);
        while(m.find())if(key.equalsIgnoreCase(m.group(1)))
            return (m.group(2)!=null?m.group(2):m.group(3)!=null?m.group(3):m.group(4)).trim();
        return "";
    }
    static String guideUrl(String data,URL base){
        String first=data.substring(0,Math.min(8192,data.length())).trim().replace("\uFEFF","");
        int end=first.indexOf('\n');
        if(end>=0)first=first.substring(0,end);
        if(!first.startsWith("#EXTM3U"))return "";
        for(String key:new String[]{"x-tvg-url","url-tvg","tvg-url"}){
            String value=attr(first,key);
            if(value.isEmpty())continue;
            for(String candidate:value.split(",")){
                if(candidate.trim().isEmpty())continue;
                try{
                    URL url=new URL(base,candidate.trim());
                    if("https".equals(url.getProtocol())&&url.getUserInfo()==null&&valid(url.toString()))return url.toString();
                }catch(MalformedURLException ignored){}
            }
        }
        return "";
    }
    static String archive(Item item,long start,long stop){
        if(start<0||stop<=start)return "";
        String url=item.catchup.replace("${start}",""+start/1000).replace("{start}",""+start/1000).replace("{utc}",""+start/1000)
            .replace("${end}",""+stop/1000).replace("{end}",""+stop/1000).replace("${duration}",""+(stop-start)/1000)
            .replace("{duration}",""+(stop-start)/1000);
        if(url.startsWith("?")||url.startsWith("&")){
            int hash=item.url.indexOf('#');
            String path=hash<0?item.url:item.url.substring(0,hash);
            int query=path.indexOf('?');
            String delimiter=query<0?"?":(query==path.length()-1||path.endsWith("&"))?"":"&";
            String fragment=hash>=0&&url.indexOf('#')<0?item.url.substring(hash):"";
            url=path+delimiter+url.substring(1)+fragment;
        }
        return valid(url)&&url.matches("(?i)https?://.*")?url:"";
    }
    static final class Audit {
        int duplicate,unnamed,invalid,epg;
        String summary(int added){
            return "Каналов "+added+" • повторы "+duplicate+" • без названия "+unnamed+" • без tvg-id "+(added-epg)+" • отклонено "+invalid;
        }
    }
    static List<Item> parse(String data, URL base, String origin) {return parse(data,base,origin,new Audit());}
    static List<Item> parse(String data, URL base, String origin,Audit audit) {
        Map<String,Item> items=new LinkedHashMap<>();
        String title="",group="",id="",meta="";
        for(int offset=0;offset<data.length();){
            int end=data.indexOf('\n',offset);
            if(end<0)end=data.length();
            String raw=data.substring(offset,end);offset=end+1;
            String s=raw.replace("\uFEFF","").trim();
            if(s.startsWith("#EXT-X-")) {
                return Collections.singletonList(new Item("HLS",origin,"Прямой поток"));
            }
            if(s.startsWith("#EXTINF:")) {
                meta=s;
                title="";
                char quoted=0;
                for(int i=0;i<s.length();i++) {
                    char c=s.charAt(i);
                    if(c==quoted)quoted=0;
                    else if(quoted==0&&(c=='"'||c=='\''))quoted=c;
                    if(c==','&&quoted==0){meta=s.substring(0,i);title=s.substring(i+1).trim();break;}
                }
                id=attr(meta,"tvg-id");group=attr(meta,"group-title");
                if(title.isEmpty())title=attr(meta,"tvg-name");
            } else if(s.startsWith("#EXTGRP:")) group=s.substring(8).trim();
            else if(!s.isEmpty()&&!s.startsWith("#")) {
                if(base!=null && !s.contains("://")) {
                    try { s=new URL(base,s).toString(); } catch(Exception ignored) {}
                }
                if(valid(s)){ Item item=new Item(title.isEmpty()?URI.create(s).getHost():title,s,
                        group.isEmpty()?"IPTV":group,id);
                    item.logo=attr(meta,"tvg-logo");item.country=attr(meta,"tvg-country");item.catchup=attr(meta,"catchup-source");
                    item.guideName=attr(meta,"tvg-name");
                    if(items.put(s,item)!=null)audit.duplicate++;
                    if(title.isEmpty())audit.unnamed++;
                }else audit.invalid++;
                meta="";
                title=group=id="";
            }
        }
        for(Item item:items.values())if(!item.id.isEmpty())audit.epg++;
        return new ArrayList<>(items.values());
    }
}
