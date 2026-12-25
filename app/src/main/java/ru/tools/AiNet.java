package ru.tools;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import org.json.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;
import static ru.tools.AiMemory.clip;

/** Only explicit requests. The DNS filter is used by the actual socket factory path. */
final class AiNet {
    static final int LIMIT=1024*1024;
    static final String[] SOURCES={"Сайт или статья","RSS или Atom","GitHub","Reddit","Справочник MDN","Субтитры YouTube","Сравнить страницы"};
    static final class Problem extends IOException {Problem(String s){super(s);}}
    static void require(boolean ok,String message)throws Problem{if(!ok)throw new Problem(message);}
    static boolean publicAddress(InetAddress a){
        if(a.isLoopbackAddress()||a.isAnyLocalAddress()||a.isLinkLocalAddress()||a.isSiteLocalAddress()||a.isMulticastAddress())return false;
        byte[] b=a.getAddress();int x=b[0]&255,y=b[1]&255,z=b[2]&255;
        if(b.length==16)return (x&224)==32 && !(x==32&&(y==2||y==1&&(z==0||z==13&&(b[3]&255)==184)));
        return x>0&&x<224&&!(x==100&&y>=64&&y<128||x==192&&(y==0||y==88&&z==99)||
            x==198&&(y==18||y==19||y==51&&z==100)||x==203&&y==0&&z==113);
    }
    static HttpUrl url(String raw)throws Problem{
        HttpUrl u=HttpUrl.parse(raw);
        require(u!=null&&u.isHttps()&&u.port()==443&&u.username().isEmpty()&&u.password().isEmpty()
            &&u.host().contains(".")&&!u.host().endsWith(".local")&&!u.host().matches("[0-9.]+")&&!u.host().contains(":"),
            "Укажите публичный HTTPS-адрес без пароля и нестандартного порта");
        return u.newBuilder().fragment(null).build();
    }
    private static final OkHttpClient client=new OkHttpClient.Builder().proxy(Proxy.NO_PROXY)
        .dns(host->{
            List<InetAddress> answers=Dns.SYSTEM.lookup(host);
            for(InetAddress a:answers)if(!publicAddress(a))throw new UnknownHostException();
            return answers;
        }).callTimeout(14,TimeUnit.SECONDS).readTimeout(10,TimeUnit.SECONDS).connectTimeout(6,TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build();
    static byte[] read(InputStream in,int max)throws IOException{
        if(in==null)throw new IOException();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];
        for(int n;(n=in.read(buf))!=-1;){
            require(out.size()+n<=max,"Превышен предел чтения в "+max+" байт");
            out.write(buf,0,n);
        }
        return out.toByteArray();
    }
    static String body(Response r)throws IOException{
        ResponseBody b=r.body();
        if(b==null)return "";
        return new String(read(b.byteStream(),LIMIT),b.contentType()==null?StandardCharsets.UTF_8:b.contentType().charset(StandardCharsets.UTF_8));
    }
    static class Page {
        final String url,text; final int code; final long ms;
        Page(String u,String s,int status,long elapsed){url=u;text=s;code=status;ms=elapsed;}
    }
    static Page get(String src,String bearer,boolean head,boolean sameOrigin)throws IOException{
        long start=System.nanoTime();
        HttpUrl orig=url(src),current=orig;
        for(int hops=0;hops<=3;hops++){
            Request.Builder req=new Request.Builder().url(current).header("User-Agent","AtlasOne/0.41 (Android; reader)");
            if(head)req.head();
            if(!bearer.isEmpty())req.header("Authorization","Bearer "+bearer);
            try(Response r=client.newCall(req.build()).execute()){
                if(r.isRedirect()&&bearer.isEmpty()&&r.header("Location")!=null){
                    HttpUrl next=current.resolve(r.header("Location"));
                    require(next!=null&&(!sameOrigin||next.host().equals(orig.host())),"Перенаправление за пределы сайта");
                    current=url(next.toString());continue;
                }
                String s=head||!r.isSuccessful()?"":body(r);
                return new Page(current.toString(),s,r.code(),(System.nanoTime()-start)/1000000);
            }
        }
        throw new Problem("Слишком много перенаправлений");
    }
    static Page load(String src,String bearer)throws IOException{
        Page p=get(src,bearer,false,false);
        require(p.code>=200&&p.code<300,"HTTP "+p.code+" · источник ограничил запрос или недоступен");
        return p;
    }
    static String searchUrl(int kind,String q){
        String base=kind==2?"https://api.github.com/search/repositories":kind==3?"https://www.reddit.com/search.json":"https://developer.mozilla.org/api/v1/search";
        return HttpUrl.get(base).newBuilder().addQueryParameter("q",q).addQueryParameter(kind==2?"per_page":"limit","8").build().toString();
    }
    static String format(int kind,Page p)throws Exception{
        StringBuilder b=new StringBuilder();
        if(kind==0){
            Document d=Jsoup.parse(p.text,p.url);
            d.select("nav,aside,footer,script,style,noscript").remove();
            Element e=d.selectFirst("article,main");
            b.append(d.title()).append("\n\n");
            for(Element row:(e==null?d.body():e).select("p,h1,h2,h3,li,pre")){
                if(!row.text().isEmpty())b.append(row.text()).append("\n\n");
                if(b.length()>14000)break;
            }
            if(b.length()<=d.title().length()+2)b.append(d.body().text());
        }else if(kind==1){
            Document feed=Jsoup.parse(p.text,p.url,Parser.xmlParser());
            int n=0;
            for(Element item:feed.select("item,entry")){
                Element link=item.selectFirst("link");
                String href=link==null?"":link.hasAttr("href")?link.absUrl("href"):link.text();
                b.append(item.select("title").text()).append('\n').append(href).append("\n\n");
                if(++n==15)break;
            }
        }else{
            JSONObject json=new JSONObject(p.text);
            JSONArray list=kind==2?json.getJSONArray("items"):kind==3?json.getJSONObject("data").getJSONArray("children"):json.getJSONArray("documents");
            for(int i=0;i<Math.min(8,list.length());i++){
                JSONObject item=list.getJSONObject(i);
                if(kind==3)item=item.getJSONObject("data");
                String title=item.optString(kind==2?"full_name":"title");
                String link=kind==2?item.optString("html_url"):kind==3?"https://www.reddit.com"+item.optString("permalink"):
                    "https://developer.mozilla.org"+item.optString("mdn_url");
                b.append(title).append("\n").append(link).append("\n")
                    .append(clip(item.optString(kind==2?"description":kind==3?"selftext":"summary",""),300)).append("\n\n");
            }
        }
        return "Источник · "+p.url+"\n\n"+(b.length()==0?"Нет доступных материалов":clip(b.toString().trim(),15000));
    }
    static String compare(Page first,Page second)throws Exception{
        String a=format(0,first),b=format(0,second);
        Set<String> common=AiMemory.words(a.substring(a.indexOf('\n')));
        common.retainAll(AiMemory.words(b.substring(b.indexOf('\n'))));
        common.removeIf(s->s.startsWith("~")||s.length()<5);
        return "Общие слова\n"+(common.isEmpty()?"Совпадений нет":clip(String.join(", ",common),440))+
            "\n\n1 · "+first.url+"\n"+AiMemory.summary(a.substring(a.indexOf('\n')))+
            "\n\n2 · "+second.url+"\n"+AiMemory.summary(b.substring(b.indexOf('\n')));
    }
    static String research(int kind,String query,String other,String token)throws Exception{
        require(!query.isEmpty(),"Введите запрос");
        if(kind==6)return compare(load(query,""),load(other,""));
        if(kind==5){
            require(!token.isEmpty()&&query.matches("[\\w-]{11}"),"Нужны ID видео и OAuth с правом управления субтитрами");
            String base="https://www.googleapis.com/youtube/v3/captions";
            JSONArray items=new JSONObject(load(base+"?part=snippet&videoId="+query,token).text).getJSONArray("items");
            for(int i=0;i<items.length();i++){
                JSONObject item=items.getJSONObject(i);
                String lang=item.getJSONObject("snippet").getString("language");
                if(!other.isEmpty()&&!other.equalsIgnoreCase(lang))continue;
                String endpoint=HttpUrl.get(base).newBuilder().addPathSegment(item.getString("id")).addQueryParameter("tfmt","vtt").build().toString();
                return "https://www.youtube.com/watch?v="+query+" · "+lang+"\n"+clip(load(endpoint,token).text,17000);
            }
            throw new Problem("Нет подходящей дорожки субтитров");
        }
        return format(kind,load(kind<2?query:searchUrl(kind,query),""));
    }
    static String ask(int provider,String model,String token,String prompt)throws Exception{
        require(!token.isEmpty()&&!model.isEmpty()&&!prompt.isEmpty(),"Укажите модель, ключ и запрос");
        HttpURLConnection c=(HttpURLConnection)new URL(PanelAi.BASES[provider]).openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(45000);
            c.setDoOutput(true);c.setRequestMethod("POST");
            byte[] data=AiMemory.bytes(PanelAi.request(provider,c,token,model,prompt).toString());
            c.setFixedLengthStreamingMode(data.length);
            try(OutputStream out=c.getOutputStream()){out.write(data);}
            int code=c.getResponseCode();
            require(code>=200&&code<300,"Модель ответила HTTP "+code);
            try(InputStream in=c.getInputStream()){
                return clip(PanelAi.reply(provider,new JSONObject(new String(read(in,LIMIT),StandardCharsets.UTF_8))),18000);
            }
        }finally{c.disconnect();}
    }
    // MCP is deliberately restricted to discovery. No model invocation or tool execution.
    static class Catalog {
        String session="",version="2025-03-26";
        final Call.Factory transport;
        Catalog(){this(client);}
        Catalog(Call.Factory transport){this.transport=transport;}
        JSONObject rpc(HttpUrl host,int id,String method,JSONObject params)throws Exception{
            JSONObject json=new JSONObject().put("jsonrpc","2.0").put("method",method).put("params",params);
            if(id>0)json.put("id",id);
            Request.Builder req=new Request.Builder().url(host).header("Accept","application/json, text/event-stream")
                .post(RequestBody.create(MediaType.parse("application/json"),json.toString()));
            if(!session.isEmpty())req.header("Mcp-Session-Id",session);
            if(id!=1)req.header("MCP-Protocol-Version",version);
            try(Response r=transport.newCall(req.build()).execute()){
                require(r.isSuccessful(),"MCP · HTTP "+r.code());
                if(id==1)session=r.header("Mcp-Session-Id","");
                if(id==0)return new JSONObject();
                if(r.header("Content-Type","").contains("text/event-stream")){
                    okio.BufferedSource source=r.body().source();
                    int remaining=LIMIT;
                    while(remaining>0&&!source.exhausted()){
                        String line=source.readUtf8LineStrict(remaining);remaining-=AiMemory.bytes(line).length+1;
                        if(line.startsWith("data:")){
                            JSONObject o=new JSONObject(line.substring(5).trim());
                            if(o.optInt("id",-1)==id)return o.getJSONObject("result");
                        }
                    }
                    throw new Problem("Нет ответа MCP с ожидаемым ID");
                }
                JSONObject o=new JSONObject(body(r));
                require(o.optInt("id",-1)==id&&o.has("result"),"MCP отклонил запрос");
                return o.getJSONObject("result");
            }
        }
        String list(String endpoint)throws Exception{
            HttpUrl u=url(endpoint);
            JSONObject init=rpc(u,1,"initialize",new JSONObject().put("protocolVersion",version)
                .put("clientInfo",new JSONObject().put("name","Atlas").put("version","0.41")).put("capabilities",new JSONObject()));
            version=init.getString("protocolVersion");
            require(version.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"),"Неизвестная версия MCP");
            rpc(u,0,"notifications/initialized",new JSONObject());
            StringBuilder b=new StringBuilder("MCP · "+version+"\n");
            int id=2;
            for(String kind:new String[]{"tools","resources","prompts"}){
                if(!init.getJSONObject("capabilities").has(kind))continue;
                JSONArray data=rpc(u,id++,kind+"/list",new JSONObject()).getJSONArray(kind);
                b.append("\n").append(kind).append(" · ").append(data.length()).append('\n');
                for(int i=0;i<Math.min(40,data.length());i++){
                    JSONObject entry=data.getJSONObject(i);
                    b.append(clip(entry.optString("name")+"  "+entry.optString("description"),250)).append('\n');
                }
            }
            return b.toString();
        }
    }
}
