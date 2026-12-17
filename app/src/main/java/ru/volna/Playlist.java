package ru.volna;

import java.util.*;
import java.util.regex.*;
import java.net.*;

final class Playlist {
    static final class Item {
        final String title, url, group, id;
        String logo="", country="", catchup="";
        Item(String name, String link, String category) {
            this(name,link,category,"");
        }
        Item(String name,String link,String category,String channelId){
            id=channelId;
            title=name; url=link; group=category;
        }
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
            return u.getHost()!=null && Arrays.asList("http","https","rtsp","rtmp","udp","rtp","ftp","smb","ftps")
                    .contains(u.getScheme().toLowerCase(Locale.ROOT));
        } catch (Exception e) { return false; }
    }
    static String attr(String line,String key){
        Matcher m=Pattern.compile("(?i)"+key+"\\s*=\\s*\"([^\"]*)\"").matcher(line);
        return m.find()?m.group(1):"";
    }
    static String archive(Item item,long start,long stop){
        String url=item.catchup.replace("${start}",""+start/1000).replace("{utc}",""+start/1000)
            .replace("${end}",""+stop/1000).replace("${duration}",""+(stop-start)/1000)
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
    static final Pattern ID=Pattern.compile("(?i)tvg-id\\s*=\\s*\"([^\"]*)\"");
    static final Pattern GROUP=Pattern.compile("(?i)group-title\\s*=\\s*\"([^\"]*)\"");
    static List<Item> parse(String data, URL base, String origin) {
        Map<String,Item> items=new LinkedHashMap<>();
        String title="",group="",id="",meta="";
        for(String raw:data.split("\n")) {
            String s=raw.replace("\uFEFF","").trim();
            if(s.startsWith("#EXT-X-")) {
                return Collections.singletonList(new Item("HLS",origin,"Прямой поток"));
            }
            if(s.startsWith("#EXTINF:")) {
                meta=s;Matcher match=ID.matcher(s); id=match.find()?match.group(1):"";
                Matcher m=GROUP.matcher(s);
                group=m.find()?m.group(1):"";
                title="";
                boolean quoted=false;
                for(int i=0;i<s.length();i++) {
                    char c=s.charAt(i);
                    if(c=='"') quoted=!quoted;
                    if(c==','&&!quoted) { title=s.substring(i+1).trim(); break; }
                }
            } else if(s.startsWith("#EXTGRP:")) group=s.substring(8).trim();
            else if(!s.isEmpty()&&!s.startsWith("#")) {
                if(base!=null && !s.contains("://")) {
                    try { s=new URL(base,s).toString(); } catch(Exception ignored) {}
                }
                if(valid(s)){ Item item=new Item(title.isEmpty()?URI.create(s).getHost():title,s,
                        group.isEmpty()?"IPTV":group,id);
                    item.logo=attr(meta,"tvg-logo");item.country=attr(meta,"tvg-country");item.catchup=attr(meta,"catchup-source");
                    items.put(s,item);
                }
                meta="";
                title=group=id="";
            }
        }
        return new ArrayList<>(items.values());
    }
}
