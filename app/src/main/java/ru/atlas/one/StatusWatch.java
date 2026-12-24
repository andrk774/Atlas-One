package ru.atlas.one;

import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import okhttp3.*;
import org.json.JSONObject;

/** Read-only Home Assistant MQTT subscription. All state belongs to the main looper.
 * Never stores outgoing commands or payloads for replay. */
final class StatusWatch implements Runnable {
    static final int MAX_ATTEMPTS=5;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final WebSocket.Factory sockets;
    private final Request request;
    private final String topic;
    private final Supplier<String> token;
    private final Consumer<String> display;
    private WebSocket current;
    private boolean stopped;
    private int stage,retries;
    private final Runnable reconnect=this::connect;
    private final Runnable timeout=()->lost(current,false);
    private final Runnable stable=()->retries=0;
    StatusWatch(String origin,String topic,Supplier<String> token,Consumer<String> display,WebSocket.Factory sockets){
        if(!RoomDevice.topic(topic))throw new IllegalArgumentException();
        this.request=new Request.Builder().url(origin+"/api/websocket").build();
        this.sockets=sockets;this.topic=topic;this.token=token;this.display=display;
    }
    static WebSocket.Factory factory(){
        return new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .proxy(java.net.Proxy.NO_PROXY).pingInterval(25,TimeUnit.SECONDS).build();
    }
    void connect(){
        if(stopped||current!=null||token.get()==null)return;
        stage=0;
        current=sockets.newWebSocket(request,new WebSocketListener(){
            @Override public void onMessage(WebSocket ws,String text){
                if(text.length()>262144){ui.post(()->fail(ws,"Слишком большое сообщение"));return;}
                ui.post(()->receive(ws,text));
            }
            @Override public void onClosing(WebSocket ws,int code,String reason){ui.post(()->lost(ws,code==1008));}
            @Override public void onClosed(WebSocket ws,int code,String reason){ui.post(()->lost(ws,code==1008));}
            @Override public void onFailure(WebSocket ws,Throwable cause,Response response){
                boolean denied=cause instanceof javax.net.ssl.SSLException||
                    response!=null&&(response.code()==401||response.code()==403);
                ui.post(()->lost(ws,denied));
            }
        });
        ui.postDelayed(timeout,20000);
    }
    private boolean live(WebSocket ws){return !stopped&&ws!=null&&ws==current&&token.get()!=null;}
    private void release(){
        ui.removeCallbacks(timeout);ui.removeCallbacks(stable);ui.removeCallbacks(reconnect);
        WebSocket old=current;current=null;
        if(old!=null)old.cancel();
    }
    @Override public void run(){stopped=true;release();}
    private void fail(WebSocket ws,String message){
        if(!live(ws))return;
        run();display.accept(message);
    }
    private void lost(WebSocket ws,boolean denied){
        if(!live(ws))return;
        if(denied){fail(ws,"Проверьте сертификат и доступ Home Assistant");return;}
        if(retries>=MAX_ATTEMPTS){fail(ws,"Связь не восстановлена. Откройте подписку заново.");return;}
        release();
        int seconds=1<<retries++;
        ui.postDelayed(reconnect,seconds*1000L);
        display.accept("Связь потеряна. Повтор через "+seconds+" с · "+retries+" из "+MAX_ATTEMPTS);
    }
    private void receive(WebSocket ws,String text){
        if(!live(ws))return;
        try{
            JSONObject msg=new JSONObject(text);
            switch(msg.getString("type")){
                case "auth_required":
                    if(stage!=0)return;
                    stage=1;
                    if(!ws.send(new JSONObject().put("type","auth").put("access_token",token.get()).toString()))lost(ws,false);
                    return;
                case "auth_ok":
                    if(stage!=1)return;
                    stage=2;
                    if(!ws.send(new JSONObject().put("id",1).put("type","mqtt/subscribe").put("topic",topic).toString()))lost(ws,false);
                    return;
                case "auth_invalid": fail(ws,"Проверьте доступ Home Assistant");return;
                case "result":
                    if(stage!=2||msg.optInt("id")!=1)return;
                    if(!msg.optBoolean("success")){fail(ws,"Подписка недоступна. Проверьте MQTT и права в Home Assistant.");return;}
                    stage=3;ui.removeCallbacks(timeout);ui.postDelayed(stable,60000);
                    display.accept("Подписка активна. Ожидаем сообщение…");return;
                case "event":
                    if(stage!=3||msg.optInt("id")!=1)return;
                    JSONObject evt=msg.getJSONObject("event");
                    if(!topic.equals(evt.optString("topic")))return;
                    String payload=evt.optString("payload");
                    JSONObject data;
                    try{data=new JSONObject(payload);}catch(Exception raw){data=new JSONObject();}
                    display.accept((evt.optBoolean("retain")?"Сохранённое сообщение • ":"")+
                        RoomControl.age(data,System.currentTimeMillis())+"\n"+payload.substring(0,Math.min(payload.length(),2048)));
                    return;
                default:break;
            }
        }catch(Exception invalid){fail(ws,"Не удалось прочитать сообщение");}
    }
}
