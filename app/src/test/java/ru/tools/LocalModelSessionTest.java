package ru.tools;
import org.junit.Test;
import org.json.JSONObject;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import okhttp3.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class LocalModelSessionTest {
    @Test public void cancelOnlyOwnedCall(){
        LocalModelSession session=new LocalModelSession();OkHttpClient client=new OkHttpClient();
        Request r=new Request.Builder().url("http://127.0.0.1:8080/health").build();
        Call a=session.begin(client,r),b=session.begin(client,r);
        assertTrue(a.isCanceled());assertFalse(b.isCanceled());session.finish(a);session.cancel();assertTrue(b.isCanceled());
    }
    @Test public void validatesLoopbackPort()throws Exception{
        assertEquals("http://127.0.0.1:8080",LocalModelSession.base("8080"));
        for(String invalid:new String[]{"22","65536","8080/path","host:8080"})assertThrows(Exception.class,()->LocalModelSession.base(invalid));
    }
    @Test public void bufferedResponseNeverClaimsFirstToken()throws Exception{
        String text=LocalModelSession.metrics(new JSONObject("{\"timings\":{\"predicted_per_second\":12.5}}"),80);
        assertTrue(text.contains("80 мс"));assertTrue(text.contains("12.5"));assertTrue(text.contains("не измерены"));
    }
    @Test public void streamIgnoresRoleAndUsageFrames()throws Exception {
        assertEquals("",LocalModelSession.delta(new JSONObject("{\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}")));
        assertEquals("",LocalModelSession.delta(new JSONObject("{\"usage\":{\"completion_tokens\":3}}")));
        assertEquals("Hello",LocalModelSession.delta(new JSONObject("{\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}")));
    }
    @Test public void streamsLocalFixtureWithoutInferringTokenCount()throws Exception {
        try(java.net.ServerSocket server=new java.net.ServerSocket(0,1,java.net.InetAddress.getLoopbackAddress())) {
            Thread serving=new Thread(()->{try(java.net.Socket socket=server.accept()){
                java.io.BufferedReader in=new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream(),java.nio.charset.StandardCharsets.UTF_8));
                String line;int length=0;while((line=in.readLine())!=null&&!line.isEmpty())if(line.toLowerCase().startsWith("content-length:"))length=Integer.parseInt(line.substring(15).trim());
                for(int n=0;n<length;n++)in.read();
                String body="data: {\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}\n\ndata: [DONE]\n\n";
                byte[] payload=body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nContent-Length: "+payload.length+"\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                socket.getOutputStream().write(payload);
            }catch(Exception e){throw new RuntimeException(e);}});serving.start();
            String result=new LocalModelSession().streamedAnswer(Integer.toString(server.getLocalPort()),"test");
            assertTrue(result.startsWith("Hello"));assertTrue(result.contains("Первый фрагмент текста (stream):"));assertTrue(result.contains("выходных токенов: неизвестно"));
            serving.join(1000);assertFalse(serving.isAlive());
        }
    }
}
