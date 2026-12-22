package ru.atlas.one;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;
import ru.atlas.Lights;

/** Only status reads and explicit power changes, always scoped to the configured transport. */
final class RoomControl {
    static final String BOARD_PATH="/api/atlas/state";
    interface Transport {
        JSONObject call(RoomDevice device,String path,JSONObject body)throws Exception;
    }
    static String age(JSONObject message,long now){
        long ms=-1;
        Object value=message.has("timestamp")?message.opt("timestamp"):message.opt("ts");
        if(value!=null)try{
            String s=value.toString();
            if(s.matches("[0-9]{10}"))ms=Long.parseLong(s)*1000L;
            else if(s.matches("[0-9]{13}"))ms=Long.parseLong(s);
            else ms=java.time.Instant.parse(s).toEpochMilli();
        }catch(RuntimeException ignored){}
        if(ms<=0||ms>now)return "Давность неизвестна";
        long seconds=(now-ms)/1000;
        return seconds<60?seconds+" с назад":seconds<3600?seconds/60+" мин назад":seconds/3600+" ч назад";
    }
    static final class Session {
        final String origin;
        private volatile String token;
        Session(String origin,String token)throws IOException{
            this.origin=HomeLink.origin(origin);
            if(!token.matches("[A-Za-z0-9._~+/-]{8,8192}={0,2}"))throw new IOException("Проверьте токен Home Assistant");
            this.token=token;
        }
        private volatile okhttp3.WebSocket monitor;
        void close(){token=null;if(monitor!=null)monitor.cancel();monitor=null;}
        Runnable listen(String topic,java.util.function.Consumer<String> display){
            if(!active()||!RoomDevice.topic(topic))throw new IllegalArgumentException();
            if(monitor!=null)monitor.cancel();
            okhttp3.OkHttpClient client=new okhttp3.OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false).proxy(Proxy.NO_PROXY).build();
            okhttp3.Request request=new okhttp3.Request.Builder().url(origin+"/api/websocket").build();
            okhttp3.WebSocket socket=client.newWebSocket(request,new okhttp3.WebSocketListener(){
                @Override public void onMessage(okhttp3.WebSocket ws,String text){
                    if(!active()||text.length()>262144){ws.cancel();return;}
                    try{
                        JSONObject msg=new JSONObject(text);
                        switch(msg.getString("type")){
                            case "auth_required":
                                ws.send(new JSONObject().put("type","auth").put("access_token",token).toString());break;
                            case "auth_ok":
                                ws.send(new JSONObject().put("id",1).put("type","mqtt/subscribe").put("topic",topic).toString());break;
                            case "auth_invalid":display.accept("Проверьте доступ Home Assistant");ws.close(1000,null);break;
                            case "result":
                                if(!msg.optBoolean("success")){display.accept("Подписка недоступна. Проверьте MQTT и права в Home Assistant.");ws.close(1000,null);}
                                break;
                            case "event":
                                JSONObject evt=msg.getJSONObject("event");
                                if(!topic.equals(evt.optString("topic")))return;
                                String payload=evt.optString("payload");
                                JSONObject data;
                                try{data=new JSONObject(payload);}catch(Exception raw){data=new JSONObject();}
                                display.accept((evt.optBoolean("retain")?"Сохранённое сообщение • ":"")+
                                    age(data,System.currentTimeMillis())+"\n"+payload.substring(0,Math.min(payload.length(),2048)));
                                break;
                        }
                    }catch(Exception invalid){display.accept("Не удалось прочитать сообщение");}
                }
                @Override public void onFailure(okhttp3.WebSocket ws,Throwable cause,okhttp3.Response response){
                    if(active())display.accept("Нет подключения к Home Assistant");
                }
            });
            monitor=socket;
            return ()->{if(monitor==socket)monitor=null;socket.cancel();};
        }
        boolean active(){return token!=null;}
        String request(String path,JSONObject payload)throws Exception{
            String current=token;
            if(current==null)throw new Hub.UserError("Подключите Home Assistant");
            return https(origin,"/api/"+path,payload,current,8388608);
        }
    }
    static Transport network(Session session){
        return (d,path,body)->{
            switch(d.link){
                case WLED:return Lights.exchange(d.address,body);
                case HTTPS:return new JSONObject(https(d.server,BOARD_PATH,body,null,16384));
                default:
                    if(session==null||!session.origin.equals(d.server))throw new Hub.UserError("Подключите Home Assistant · "+d.server);
                    String response=session.request(path,body);
                    // HA service responses contain a list of affected states, sometimes empty.
                    return body==null?new JSONObject(response):null;
            }
        };
    }
    private static String https(String origin,String path,JSONObject payload,String token,int limit)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(origin+path).openConnection(Proxy.NO_PROXY);
        try{
            c.setConnectTimeout(7000);c.setReadTimeout(12000);c.setUseCaches(false);c.setInstanceFollowRedirects(false);
            if(token!=null)c.setRequestProperty("Authorization","Bearer "+token);
            if(payload!=null){
                byte[] bytes=payload.toString().getBytes(StandardCharsets.UTF_8);
                c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");
                c.setDoOutput(true);c.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            }
            int code=c.getResponseCode();
            if(code/100!=2)throw new Hub.UserError((token==null?"Плата":"Home Assistant")+" · HTTP "+code);
            try(InputStream input=c.getInputStream();ByteArrayOutputStream buf=new ByteArrayOutputStream()){
                byte[] block=new byte[8192];int n;
                while((n=input.read(block))>0){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    if(buf.size()+n>limit)throw new Hub.UserError("Слишком большой ответ сервера");
                    buf.write(block,0,n);
                }
                return buf.toString("UTF-8");
            }
        }finally{c.disconnect();}
    }
    static String apply(RoomDevice d,Boolean power,Transport transport)throws Exception{
        boolean on;
        if(d.link==RoomDevice.Link.MQTT){
            if(power==null)return "Состояние по теме команд недоступно";
            transport.call(d,"services/mqtt/publish",new JSONObject().put("topic",d.address)
                .put("payload",power?"ON":"OFF").put("retain",false));
            return "Сервер принял сообщение, состояние не подтверждено";
        }
        if(d.link==RoomDevice.Link.HA){
            if(power!=null){
                String domain=d.address.substring(0,d.address.indexOf('.'));
                transport.call(d,"services/"+domain+(power?"/turn_on":"/turn_off"),new JSONObject().put("entity_id",d.address));
            }
            String value=transport.call(d,"states/"+d.address,null).optString("state");
            if(!value.equals("on")&&!value.equals("off"))return "Состояние недоступно";
            on=value.equals("on");
        }else{
            JSONObject state=transport.call(d,d.link==RoomDevice.Link.WLED?"/json/state":BOARD_PATH,
                power==null?null:new JSONObject().put("on",power));
            if(!(state.opt("on") instanceof Boolean))return "Нет подтверждения состояния";
            on=state.getBoolean("on");
        }
        if(power!=null&&power!=on)return "Состояние отличается или ещё не обновлено";
        return on?"Включено":"Выключено";
    }
    static String group(List<RoomDevice> list,Boolean power,Transport transport)throws InterruptedIOException{
        StringBuilder report=new StringBuilder();
        for(RoomDevice device:list){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            report.append(device.name).append(" · ");
            try{report.append(apply(device,power,transport));}
            catch(Hub.UserError e){report.append(e.getMessage());}
            catch(Exception unavailable){report.append("Нет подтверждения. Проверьте подключение.");}
            report.append('\n');
        }
        return report.toString().trim();
    }
}
