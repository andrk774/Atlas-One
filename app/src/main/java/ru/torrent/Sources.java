package ru.torrent;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;
import okhttp3.*;
import org.json.*;

final class Sources {
    static OkHttpClient.Builder http(){
        return new OkHttpClient.Builder().connectTimeout(12,TimeUnit.SECONDS).readTimeout(18,TimeUnit.SECONDS)
            .callTimeout(30,TimeUnit.SECONDS).followSslRedirects(false).retryOnConnectionFailure(false);
    }
    static HttpUrl https(String raw)throws IOException{
        HttpUrl u=HttpUrl.parse(raw.trim());
        if(u==null||!u.isHttps()||!u.username().isEmpty()||!u.password().isEmpty())throw new IOException("Требуется адрес HTTPS без имени и пароля");
        return u;
    }
    static byte[] body(Response response)throws IOException{
        if(!response.isSuccessful()||response.body()==null)throw new IOException("HTTP "+response.code()+". Проверьте адрес и доступ.");
        if(response.body().contentLength()>Engine.MAX_META)throw new IOException("Ответ больше 8 МиБ");
        return Jobs.read(response.body().byteStream());
    }
    static byte[] fetch(String url)throws IOException{
        return fetch(http().build(),url);
    }
    static byte[] fetch(OkHttpClient client,String url)throws IOException{
        try(Response r=client.newCall(new Request.Builder().url(https(url)).header("User-Agent","AtlasOne/0.7 Android").build()).execute()){
            return body(r);
        }
    }
    static class Result {
        final String name,link;
        Result(String n,String l){name=n;link=l;}
        public String toString(){return name;}
    }
    static List<Result> combined(Set<String> feeds,String search)throws Exception{
        Map<String,Result> entries=new LinkedHashMap<>();
        Map<String,Set<String>> origins=new LinkedHashMap<>();
        int fetched=0;
        for(String source:feeds){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            for(Result row:feed(Tools.feedUrl(source),search)){
                String id;
                try{
                    if(row.link.startsWith("magnet:?"))id=Engine.parse(row.link,null).id;
                    else if(fetched++<30)id=Engine.parse(null,fetch(row.link)).id;
                    else id=row.link;
                }catch(IOException invalid){continue;}
                entries.putIfAbsent(id,row);origins.computeIfAbsent(id,key->new LinkedHashSet<>()).add(source);
            }
        }
        List<Result> rows=new ArrayList<>();
        for(Map.Entry<String,Result> entry:entries.entrySet()){
            Result row=entry.getValue();
            rows.add(new Result(row.name+"\n"+String.join("\n",origins.get(entry.getKey())),row.link));
        }
        return rows;
    }
    static List<Result> archive(String query)throws Exception{
        String q=query.replaceAll("[^\\p{L}\\p{N} _-]"," ").trim();
        if(q.length()<2||q.length()>140)throw new IOException("Введите от 2 до 140 букв или цифр");
        HttpUrl url=https("https://archive.org/advancedsearch.php").newBuilder()
            .addQueryParameter("q","title:(\""+q+"\") AND format:\"Archive BitTorrent\" AND NOT mediatype:collection")
            .addQueryParameter("fl[]","identifier").addQueryParameter("fl[]","title")
            .addQueryParameter("rows","40").addQueryParameter("output","json").build();
        return documents(new String(fetch(url.toString()),StandardCharsets.UTF_8));
    }
    static List<Result> documents(String json)throws Exception{
        JSONArray docs=new JSONObject(json).getJSONObject("response").getJSONArray("docs");
        List<Result> hits=new ArrayList<>();
        for(int i=0;i<docs.length()&&hits.size()<40;i++){
            JSONObject doc=docs.getJSONObject(i);String id=doc.optString("identifier","");
            if(id.matches("[a-zA-Z0-9_-][a-zA-Z0-9_.-]{0,180}"))
                hits.add(new Result(doc.optString("title",id),"https://archive.org/download/"+id+"/"+id+"_archive.torrent"));
        }
        return hits;
    }
    static List<Result> feed(String address,String filter)throws Exception{
        return parseFeed(new String(fetch(address),StandardCharsets.UTF_8),filter);
    }
    static List<Result> parseFeed(String xml,String filter)throws Exception{
        if(xml.length()>2097152||xml.contains("<!DOCTYPE")||xml.contains("<!ENTITY"))throw new IOException("Нужен RSS или Atom до 2 МиБ без DTD");
        List<Result> rows=new ArrayList<>();
        SAXParserFactory f=SAXParserFactory.newInstance();f.setNamespaceAware(true);
        XMLReader reader=f.newSAXParser().getXMLReader();
        reader.setEntityResolver((a,b)->{throw new SAXException("Внешние ссылки XML отключены");});
        DefaultHandler handler=new DefaultHandler(){
            int level,entry;String title,link;StringBuilder text=new StringBuilder();
            void accept(String u,boolean torrent){
                if(u==null||u.length()>16384)return;
                u=u.trim();
                if(u.startsWith("magnet:?"))link=u;
                else if(link==null&&u.startsWith("https://")&&(torrent||u.toLowerCase(Locale.ROOT).matches(".*\\.torrent([?#].*)?")))link=u;
            }
            public void startElement(String ns,String tag,String q,Attributes attrs)throws SAXException{
                if(++level>70)throw new SAXException("Слишком глубокий XML");
                text.setLength(0);
                if("item".equals(tag)||"entry".equals(tag)){entry=level;title="";link=null;}
                if(entry>0){
                    boolean torrent="application/x-bittorrent".equalsIgnoreCase(attrs.getValue("type"));
                    if("enclosure".equals(tag))accept(attrs.getValue("url"),torrent);
                    if("link".equals(tag))accept(attrs.getValue("href"),torrent);
                }
            }
            public void characters(char[] b,int i,int n){if(text.length()<17000)text.append(b,i,Math.min(n,17000-text.length()));}
            public void endElement(String ns,String tag,String q){
                if(entry>0){
                    String val=text.toString().trim();
                    if("title".equals(tag))title=val.substring(0,Math.min(260,val.length()));
                    if("link".equals(tag)||"magneturi".equalsIgnoreCase(tag)||"guid".equals(tag))accept(val,false);
                    if(level==entry){
                        if(rows.size()<250&&link!=null&&title.toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT)))
                            rows.add(new Result(title.isEmpty()?"Без названия":title,link));
                        entry=0;
                    }
                }
                text.setLength(0);level--;
            }
        };
        reader.setContentHandler(handler);reader.setErrorHandler(handler);reader.parse(new InputSource(new StringReader(xml)));
        return rows;
    }
}
