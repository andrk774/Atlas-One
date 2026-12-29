package ru.fraza.translate;

import android.content.Context;
import java.util.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static ru.fraza.translate.Engine46.*;

/** Exercises the actual HTTP adapter on the test machine. No keys or public services. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public final class Route46Test {
    private final Context app=RuntimeEnvironment.getApplication();
    @Test public void autoRequiresConsentAndDoesNotRetryOnHttpFailure()throws Exception{
        try(ServerSocket socket=new ServerSocket(0,2,InetAddress.getByName("127.0.0.1"))){
            String endpoint="http://127.0.0.1:"+socket.getLocalPort()+"/v1";
            Cloud46.save(app,new CloudApi46.Options("model",endpoint,"test","en ru tok"),"",null,false);
            assertTrue(languages(app).contains("tok"));
            Plan selected=plan(app,Collections.singletonList("test only"),"en","tok",AUTO);
            assertTrue(selected.remote());assertEquals("model",selected.engine);
            assertEquals(endpoint+"/chat/completions",selected.destination);
            assertThrows(Failure.class,()->Engine46.run(app,selected,false,n->fail()));
            assertThrows(Failure.class,()->plan(app,selected.rows,"en","tok",LOCAL));
            socket.setSoTimeout(200);assertThrows(SocketTimeoutException.class,socket::accept);
            ExecutorService executor=Executors.newSingleThreadExecutor();
            try{
                for(boolean error:new boolean[]{false,true}){
                    socket.setSoTimeout(6000);
                    Future<String> client=executor.submit(()->Engine46.run(app,selected,true,n->{}).get(0));
                    try(Socket s=socket.accept()){
                        s.setSoTimeout(5000);
                        BufferedReader in=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII));
                        assertEquals("POST /v1/chat/completions HTTP/1.1",in.readLine());
                        String line;int len=-1;
                        while((line=in.readLine())!=null&&!line.isEmpty()){
                            if(line.startsWith("Content-Length: "))len=Integer.parseInt(line.substring(16));
                        }
                        assertTrue(len>0&&len<3000);
                        char[] body=new char[len];int pos=0;
                        while(pos<len){int read=in.read(body,pos,len-pos);assertTrue(read>0);pos+=read;}
                        assertTrue(new String(body).contains("test only"));
                        String json=error?"{}":"{\"choices\":[{\"message\":{\"content\":\"測試\"},\"finish_reason\":\"stop\"}]}";
                        byte[] bytes=json.getBytes(StandardCharsets.UTF_8);
                        String response="HTTP/1.1 "+(error?"503 Service Unavailable\r\nRetry-After: 0":"200 OK")+
                                "\r\nContent-Type: application/json\r\nConnection: close\r\nContent-Length: "+bytes.length+"\r\n\r\n";
                        s.getOutputStream().write(response.getBytes(StandardCharsets.US_ASCII));s.getOutputStream().write(bytes);
                    }
                    if(!error)assertEquals("測試",client.get(6,TimeUnit.SECONDS));
                    else assertThrows(ExecutionException.class,()->client.get(6,TimeUnit.SECONDS));
                    socket.setSoTimeout(200);assertThrows(SocketTimeoutException.class,socket::accept);
                }
            }finally{executor.shutdownNow();}
        }
    }
}
