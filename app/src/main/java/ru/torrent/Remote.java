package ru.torrent;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import okhttp3.*;

/** One HTTPS endpoint per connection. Login and server cookies live in memory only. */
final class Remote implements Tools.Connection {
    public String title(){return base.host();}
    static final class Row {
        String id,name,state;
        int progress;
        public String toString(){return name+"\n"+progress+"%  ·  "+state;}
    }
    final boolean qb;
    final HttpUrl base;
    final OkHttpClient client;
    final String auth;
    private final List<Cookie> cookies=new ArrayList<>();
    private String token;
    private boolean modern=true;
    Remote(String endpoint,boolean qb,String user,String password)throws Exception{
        this(endpoint,qb,user,password,Sources.http());
    }
    Remote(String endpoint,boolean qb,String user,String password,OkHttpClient.Builder builder)throws Exception{
        String url=endpoint.trim();
        if(!qb&&url.endsWith("/transmission/rpc"))url=url.substring(0,url.length()-17);
        if(qb&&url.endsWith("/api/v2"))url=url.substring(0,url.length()-7);
        base=Sources.https(url.endsWith("/")?url:url+"/");
        if(base.query()!=null||base.fragment()!=null)throw new IOException("Укажите адрес сервера без параметров");
        this.qb=qb;
        auth=qb||user.isEmpty()?null:Credentials.basic(user,password,StandardCharsets.UTF_8);
        client=builder.retryOnConnectionFailure(false).followRedirects(false).cookieJar(new CookieJar(){
            public void saveFromResponse(HttpUrl u,List<Cookie> found){
                for(Cookie v:found){cookies.removeIf(c->c.name().equals(v.name()));cookies.add(v);}
            }
            public List<Cookie> loadForRequest(HttpUrl u){
                List<Cookie> result=new ArrayList<>();for(Cookie v:cookies)if(v.matches(u)&&v.expiresAt()>System.currentTimeMillis())result.add(v);
                return result;
            }
        }).build();
        if(qb&&!user.isEmpty()){
            String reply=query("auth/login",new FormBody.Builder().add("username",user).add("password",password).build());
            if(!"Ok.".equalsIgnoreCase(reply.trim()))throw new IOException("Сервер отклонил вход");
        }
    }
    String query(String action,RequestBody body)throws Exception{
        Request.Builder r=new Request.Builder().url(base.resolve("api/v2/"+action)).header("Referer",base.toString());
        if(body!=null)r.post(body);
        try(Response reply=client.newCall(r.build()).execute()){
            return new String(Sources.body(reply),StandardCharsets.UTF_8);
        }
    }
    JSONObject rpc(String method,JSONObject args)throws Exception{
        JSONObject req=new JSONObject().put("method",method).put("arguments",args);
        for(int n=0;n<2;n++){
            Request.Builder b=new Request.Builder().url(base.resolve("transmission/rpc"))
                .post(RequestBody.create(MediaType.parse("application/json"),req.toString()));
            if(auth!=null)b.header("Authorization",auth);
            if(token!=null)b.header("X-Transmission-Session-Id",token);
            try(Response r=client.newCall(b.build()).execute()){
                if(r.code()==409&&n==0&&(token=r.header("X-Transmission-Session-Id"))!=null)continue;
                JSONObject json=new JSONObject(new String(Sources.body(r),StandardCharsets.UTF_8));
                if(!"success".equals(json.optString("result")))throw new IOException("Transmission не подтвердил действие");
                return json.getJSONObject("arguments");
            }
        }
        throw new IOException("Нет ответа Transmission");
    }
    public List<Row> list()throws Exception{
        JSONArray rows;
        if(qb)rows=new JSONArray(query("torrents/info?limit=300",null));
        else rows=rpc("torrent-get",new JSONObject().put("fields",new JSONArray("[\"id\",\"name\",\"percentDone\",\"status\"]"))).getJSONArray("torrents");
        List<Row> result=new ArrayList<>();
        String[] states={"Пауза","Ожидает проверки","Проверка","В очереди","Загрузка","Ожидает раздачи","Раздача"};
        for(int i=0;i<rows.length()&&i<300;i++){
            JSONObject v=rows.getJSONObject(i);
            Row item=new Row();item.name=v.getString("name");item.id=v.getString(qb?"hash":"id");
            if(!item.id.matches(qb?"[\\da-fA-F]{40}([\\da-fA-F]{24})?":"\\d{1,10}"))continue;
            item.progress=(int)Math.round(v.getDouble(qb?"progress":"percentDone")*100);
            int st=v.optInt("status",-1);item.state=qb?v.optString("state"):st>=0&&st<states.length?states[st]:"—";result.add(item);
        }
        return result;
    }
    public void toggle(Row row,boolean resume)throws Exception{
        if(!qb){rpc(resume?"torrent-start":"torrent-stop",new JSONObject().put("ids",new JSONArray().put(Integer.parseInt(row.id))));return;}
        FormBody form=new FormBody.Builder().add("hashes",row.id).build();
        if(modern){
            try{query(resume?"torrents/start":"torrents/stop",form);return;}
            catch(IOException err){if(!String.valueOf(err.getMessage()).startsWith("HTTP 404."))throw err;modern=false;}
        }
        query(resume?"torrents/resume":"torrents/pause",form);
    }
    static String infoHash(String magnet)throws IOException{
        java.util.regex.Matcher hash=java.util.regex.Pattern.compile("(?i)[?&]xt=urn:bt(?:ih:([0-9a-f]{40})|mh:1220([0-9a-f]{64}))(?:&|$)").matcher(magnet);
        if(!hash.find())throw new IOException("Для проверки повтора нужен идентификатор раздачи в формате HEX");
        return (hash.group(1)==null?hash.group(2):hash.group(1)).toLowerCase(Locale.ROOT);
    }
    private boolean contains(String id)throws Exception{
        JSONArray rows=qb?new JSONArray(query("torrents/info?hashes="+id,null)):
            rpc("torrent-get",new JSONObject().put("fields",new JSONArray().put("hashString")).put("ids",new JSONArray().put(id))).getJSONArray("torrents");
        for(int i=0;i<rows.length();i++)if(id.equalsIgnoreCase(rows.getJSONObject(i).optString(qb?"hash":"hashString")))return true;
        return false;
    }
    synchronized void submit(String magnet)throws Exception{
        String id=infoHash(magnet);
        if(contains(id))return;
        try{add(magnet);}catch(IOException interrupted){
            if(!contains(id))throw interrupted;
        }
    }
    String capabilities(){
        String name=qb?"qBittorrent":"Transmission";
        try{
            String version=qb?query("app/webapiVersion",null).trim():rpc("session-get",new JSONObject()).getString("rpc-version");
            return name+" • API "+version+" • старт, пауза, magnet";
        }catch(Exception unknown){return name+" • версия API не определена";}
    }
    void add(String magnet)throws Exception{
        if(!magnet.startsWith("magnet:?")||magnet.length()>16384||magnet.contains("\n")||magnet.contains("\r"))throw new IOException("Нужна одна magnet-ссылка");
        if(qb){
            String reply=query("torrents/add",new MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("urls",magnet).build());
            if(!reply.trim().equalsIgnoreCase("Ok."))throw new IOException("qBittorrent отклонил ссылку");
        }else rpc("torrent-add",new JSONObject().put("filename",magnet));
    }
}
