package ru.atlas.one;

import java.util.*;
import java.time.Duration;
import java.io.IOException;
import okhttp3.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import static org.robolectric.Shadows.shadowOf;
import static android.os.Looper.getMainLooper;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
@LooperMode(LooperMode.Mode.PAUSED)
public class StatusWatch37Test {
    final List<Socket> sockets=new ArrayList<>();
    final List<String> out=new ArrayList<>();
    StatusWatch watch;
    static class Socket implements WebSocket {
        final Request request;
        final WebSocketListener listener;
        final List<String> sent=new ArrayList<>();
        boolean cancelled;
        Socket(Request r,WebSocketListener l){request=r;listener=l;}
        public Request request(){return request;}
        public long queueSize(){return 0;}
        public boolean send(String value){sent.add(value);return true;}
        public boolean send(okio.ByteString bytes){throw new AssertionError();}
        public void cancel(){cancelled=true;}
        public boolean close(int code,String reason){cancel();return true;}
        void input(String message){listener.onMessage(this,message);shadowOf(getMainLooper()).idle();}
        void fail(){listener.onFailure(this,new IOException(),null);shadowOf(getMainLooper()).idle();}
        void auth(){
            input("{type:'auth_required'}");input("{type:'auth_ok'}");input("{type:'auth_ok'}");
            input("{type:'result',id:1,success:true}");
        }
    }
    @Before public void open(){
        watch=new StatusWatch("https://ha.example.org","lights/state",()->"exampletoken",out::add,(r,l)->{
            Socket socket=new Socket(r,l);sockets.add(socket);return socket;
        });
        watch.connect();
    }
    @After public void close(){watch.run();}
    void skip(int seconds){shadowOf(getMainLooper()).idleFor(Duration.ofSeconds(seconds));}
    @Test public void resubscribeOnlyNoCommands(){
        Socket a=sockets.get(0);a.auth();a.fail();a.fail();skip(1);
        assertTrue(a.cancelled);assertEquals(2,sockets.size());
        Socket b=sockets.get(1);b.auth();
        for(Socket socket:sockets){
            assertEquals(2,socket.sent.size());
            assertTrue(socket.sent.get(1).contains("subscribe"));
            assertFalse(socket.sent.toString().contains("publish"));
        }
        int count=out.size();
        String event="{type:'event',id:1,event:{topic:'lights/state',payload:'ON',retain:true}}";
        a.input(event);b.input(event.replace("lights/state","lights/set"));
        b.input(event.replace("id:1","id:2"));assertEquals(count,out.size());
        b.input(event);assertEquals(count+1,out.size());
        assertTrue(out.get(count).contains("Сохранённое сообщение"));assertTrue(out.get(count).endsWith("ON"));
        assertEquals(2,b.sent.size());
    }
    @Test public void cancelStopsRetry(){
        sockets.get(0).fail();watch.run();skip(100);
        assertEquals(1,sockets.size());
    }
    @Test public void authFailureStops(){
        sockets.get(0).input("{type:'auth_invalid'}");sockets.get(0).fail();skip(100);
        assertEquals(1,sockets.size());assertTrue(sockets.get(0).cancelled);
    }
    @Test public void missingHandshakeBounded(){
        skip(500);assertEquals(StatusWatch.MAX_ATTEMPTS+1,sockets.size());
        for(Socket s:sockets)assertTrue(s.cancelled);
    }
    @Test public void closedAndFailedRetryOnlyOnce(){
        Socket socket=sockets.get(0);socket.listener.onClosed(socket,1000,"");socket.fail();skip(1);
        assertEquals(2,sockets.size());
    }
}
