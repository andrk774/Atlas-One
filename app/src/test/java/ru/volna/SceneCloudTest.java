package ru.volna;

import android.os.Looper;
import java.util.*;
import java.io.*;
import okhttp3.*;
import okio.Buffer;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static ru.volna.SceneCloud.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class SceneCloudTest {
    Request get(){return request("https://music.example.org/folder/mix.json","","");}
    @Test public void onlyHttpsWithoutInlineSecrets(){
        for(String s:new String[]{"http://music.example.org/scene.json","https://name:pass@music.example.org/scene.json",
            "https://music.example.org/scene.json?key=z","https://music.example.org/scene.json#x",
            "https://music.example.org/x/","file:///mine.json","https://music.example.org/file.xml"})
            assertThrows(IllegalArgumentException.class,()->request(s,"",""));
        assertThrows(IllegalArgumentException.class,()->request(get().url().toString(),"u:x","p"));
        assertNull(get().header("Authorization"));
        assertTrue(request(get().url().toString(),"u","p").header("Authorization").startsWith("Basic "));
    }
    @Test public void resolveBothWaysWithoutRemovingUniqueScenes(){
        Map<String,String> a=new LinkedHashMap<>(),b=new LinkedHashMap<>();
        a.put("A","local");b.put("B","cloud");a.put("Зал","1");b.put("Зал","2");
        Plan plan=new Plan(a,new SceneCloud.Remote(b,"\"1\"",false));
        assertEquals(1,plan.download);assertEquals(1,plan.upload);assertEquals(Collections.singletonList("Зал"),plan.conflicts);
        assertEquals("2",plan.merge(true).get("Зал"));assertEquals("1",plan.merge(false).get("Зал"));
        assertEquals(3,plan.merge(true).size());assertEquals(3,plan.merge(false).size());
        assertEquals(2,a.size());assertEquals(2,b.size());
    }
    @Test public void conditionalRequestsAndNoBlindOverwrites()throws Exception{
        Map<String,String> data=Collections.singletonMap("Сцена",new MixState().encode());
        Request create=new SceneCloud.Remote(Collections.emptyMap(),null,true).put(get(),data);
        assertEquals("*",create.header("If-None-Match"));assertNull(create.header("If-Match"));
        Request update=new SceneCloud.Remote(data,"\"v2\"",false).put(get(),data);
        assertEquals("\"v2\"",update.header("If-Match"));assertNull(update.header("If-None-Match"));
        Buffer out=new Buffer();update.body().writeTo(out);assertEquals(data,MixScenes.parseLibrary(out.readUtf8()));
        for(String tag:new String[]{null,"W/\"1\"","*","abc","\"v\",\"u\""})
            assertThrows(IllegalArgumentException.class,()->new SceneCloud.Remote(data,tag,false).put(get(),data));
    }
    static Response reply(Request req,int status,String data){
        return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(status).message("test")
            .header("ETag","\"server\"").body(ResponseBody.create(JSON,data)).build();
    }
    @Test public void invalidRemoteDocumentIsNotAnEmptyLibrary()throws Exception{
        assertTrue(decode(reply(get(),404,"")).missing);
        for(String s:new String[]{"","[]","<html>login</html>","[\"AtlasMixLibrary/1\",[\"1\",\"broken\"]]"})
            assertThrows(Exception.class,()->decode(reply(get(),200,s)));
        assertThrows(Exception.class,()->decode(reply(get(),403,"")));
        assertThrows(IOException.class,()->MixScenes.read(new ByteArrayInputStream(new byte[MAX+1]),MAX));
    }
    static final class Server implements Interceptor {
        volatile String file="",etag="";volatile int reads,writes;
        int status;
        Server(int code){status=code;}
        public Response intercept(Chain chain)throws IOException{
            Request r=chain.request();
            if(r.method().equals("GET")){
                reads++;return reply(r,file.isEmpty()?404:200,file);
            }
            writes++;etag=r.header("If-Match");Buffer buf=new Buffer();r.body().writeTo(buf);
            if(status==204)file=buf.readUtf8();
            return reply(r,status,"");
        }
    }
    void waitFor(SceneCloud cloud)throws Exception{
        long deadline=System.nanoTime()+8000000000L;
        while(cloud.active!=null&&System.nanoTime()<deadline){
            Thread.sleep(15);Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertNull(cloud.active);
    }
    void exchange(int outcome)throws Exception{
        try(ActivityController<ProMixer> c=Robolectric.buildActivity(ProMixer.class).setup()){
            ProMixer h=c.get();h.page(4);
            Server server=new Server(outcome);
            SceneCloud cloud=new SceneCloud(h.scenes,new OkHttpClient.Builder().addInterceptor(server).build());
            h.scenes.put("Локально",h.mix.encode(),null);
            Plan p=new Plan(cloud.local(),new SceneCloud.Remote(Collections.singletonMap("Облако",h.mix.encode()),"\"start\"",false));
            cloud.apply(get(),p,false);waitFor(cloud);
            assertEquals(1,server.writes);assertEquals("\"start\"",server.etag);
            assertEquals(outcome==412?0:1,server.reads);
            if(outcome==204)assertEquals(MixScenes.parseLibrary(server.file),cloud.local());
            else assertEquals(p.local,cloud.local());
            cloud.http.dispatcher().executorService().shutdownNow();
        }
    }
    @Test public void putAndConfirmByReadingBack()throws Exception{exchange(204);}
    @Test public void preconditionFailedDoesNotTouchLocalScenes()throws Exception{exchange(412);}
    @Test public void malformedVerificationDoesNotTouchLocalScenes()throws Exception{exchange(201);}
    @Test public void staleLocalSnapshotCancelsAndFormIsPassive(){
        try(ActivityController<ProMixer> c=Robolectric.buildActivity(ProMixer.class).setup()){
            ProMixer h=c.get();h.page(4);SceneCloud cloud=h.scenes.cloud;
            Plan before=new Plan(cloud.local(),new SceneCloud.Remote(Collections.emptyMap(),null,true));
            h.scenes.put("Вторая",h.mix.encode(),null);cloud.apply(get(),before,false);
            assertNull(cloud.active);assertFalse(cloud.http.followRedirects());assertFalse(cloud.http.followSslRedirects());
            cloud.show();assertNotNull(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
            assertNull(cloud.active);c.pause().stop();assertFalse(cloud.current());
        }
    }

    @Test public void bothCopiesHaveDistinctValidNames(){
        Map<String,String> a=new LinkedHashMap<>(),b=new LinkedHashMap<>();
        String name="Моя большая сцена для зала и репетиций";
        a.put(name,"local");b.put(name,"remote");
        Plan p=new Plan(a,new SceneCloud.Remote(b,"\"tag\"",false));
        Map<String,String> all=p.resolve(BOTH);assertEquals(2,all.size());assertEquals("local",all.get(name));
        assertTrue(all.containsValue("remote"));for(String n:all.keySet())assertEquals(n,MixState.name(n));
        a.put("Зал","x");a.put("Зал · сервер","y");b.put("Зал","z");
        Plan q=new Plan(a,new SceneCloud.Remote(b,"\"new\"",false));
        assertEquals("z",q.resolve(BOTH).get("Зал · сервер 2"));
    }
    @Test public void undoPreservesLaterEditsAndDoesNotContactServer(){
        try(ActivityController<ProMixer> c=Robolectric.buildActivity(ProMixer.class).setup()){
            ProMixer h=c.get();h.page(4);SceneCloud cloud=h.scenes.cloud;
            cloud.beforeSync=cloud.local();h.scenes.put("С сервера",h.mix.encode(),null);cloud.afterSync=cloud.local();
            assertTrue(cloud.canUndo());h.scenes.put("Новый микс",h.mix.encode(),null);cloud.restore();
            assertEquals(2,cloud.local().size());cloud.afterSync=cloud.local();cloud.restore();
            assertTrue(cloud.local().isEmpty());assertFalse(cloud.canUndo());assertNull(cloud.active);
        }
    }
}
