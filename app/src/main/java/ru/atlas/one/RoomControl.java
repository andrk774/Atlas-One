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
    static final class Session {
        final String origin;
        private volatile String token;
        Session(String origin,String token)throws IOException{
            this.origin=HomeLink.origin(origin);
            if(!token.matches("[A-Za-z0-9._~+/-]{8,8192}={0,2}"))throw new IOException("Проверьте токен Home Assistant");
            this.token=token;
        }
        void close(){token=null;}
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
