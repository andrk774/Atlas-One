package ru.torrent;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
import android.view.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import java.nio.file.Files;
import okhttp3.*;
import okio.Buffer;
import ru.lab.LabTest;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FeaturesTest {
    static final String HASH="1234567890abcdef1234567890abcdef12345678";
    static final String MAG="magnet:?xt=urn:btih:"+HASH;
    static final String URL="https://nas.example.org/sub/";
    Context app=RuntimeEnvironment.getApplication();
    @Test public void timeAndBattery(){
        assertTrue(Rules.window(22,7,23));assertTrue(Rules.window(22,7,6));assertFalse(Rules.window(22,7,7));
        assertTrue(Rules.window(3,3,11));assertFalse(Rules.window(8,10,11));assertTrue(Rules.window(8,10,8));
        assertTrue(Rules.block(true,false,20,99,true).contains("Wi-Fi"));
        assertTrue(Rules.block(true,true,20,20,false).contains("заряд"));
        assertTrue(Rules.block(true,true,20,10,true).isEmpty());
        assertEquals("1 ч 01 мин",Rules.eta(3660,1));assertEquals("—",Rules.eta(42,0));
        assertTrue(Rules.slot(3,4));assertTrue(Rules.slot(4,8));assertFalse(Rules.slot(8,8));assertFalse(Rules.slot(1,1));
    }
    @Test public void scheduledWorkIsOptInAndManualPauseSurvives()throws Exception{
        Policy p=new Policy(app);
        assertFalse(p.auto());assertFalse(p.waiting(HASH));
        p.prefs.edit().putBoolean("auto",true).putBoolean("plug",true).apply();
        Automation.configure(app,p);JobScheduler js=app.getSystemService(JobScheduler.class);
        JobInfo job=js.getPendingJob(Automation.ID);assertTrue(job.isPersisted());assertTrue(job.isRequireCharging());
        assertEquals(900000,job.getIntervalMillis());
        assertEquals(0,Automation.collect(p,new Jobs(app)));
        p.enqueue(HASH,true);assertTrue(new Policy(app).waiting(HASH));
        p.enqueue(HASH,false);assertFalse(new Policy(app).waiting(HASH));
        p.enqueue(HASH,true);p.prefs.edit().putBoolean("auto",false).apply();Automation.configure(app,p);
        assertNull(js.getPendingJob(Automation.ID));assertFalse(p.prefs.contains("run."+HASH));
    }
    @Test public void autoRulesFilterSizeDeduplicateAndLimit()throws Exception{
        Policy p=new Policy(app);Jobs jobs=new Jobs(app);
        p.prefs.edit().putBoolean("auto",true).putBoolean("rss",true).putString("feed",URL)
            .putString("term","doc").putInt("mb",1).putInt("battery",0).apply();
        List<Sources.Result> rows=new ArrayList<>();
        rows.add(new Sources.Result("Книга",URL+"6"));
        for(int i:new int[]{0,1,2,2,3,4,5})rows.add(new Sources.Result("DOC "+i,URL+i));
        Automation.Reader reader=new Automation.Reader(){
            public byte[] fetch(String url)throws IOException{
                int n=Integer.parseInt(url.substring(url.length()-1));
                if(n==0)throw new IOException("malformed");
                return new byte[]{(byte)n};
            }
            public Engine.Meta parse(String link,byte[] data){
                String id=String.format(Locale.ROOT,"%040x",(int)data[0]);
                return new Engine.Meta(id,"sample",1,data[0]==1?1048577:100,null);
            }
        };
        assertEquals(3,Automation.importEntries(p,jobs,URL,"doc",rows,reader));assertEquals(3,jobs.list().size());
        for(Jobs.Item j:jobs.list()){
            assertTrue(p.waiting(j.id));assertEquals(1048576,j.cap);assertEquals(100,j.total);
            assertFalse(j.id.endsWith("6"));
        }
        Jobs.Item first=jobs.list().get(0);p.enqueue(first.id,false);
        assertEquals(1,Automation.importEntries(p,jobs,URL,"doc",rows,reader));
        assertFalse(p.waiting(first.id));jobs.forget(first.id);
        assertEquals(0,Automation.importEntries(p,jobs,URL,"doc",rows,reader));
        assertNull(jobs.get(first.id));
    }
    @Test public void copyChecksAndUnsafeNames()throws Exception{
        byte[] data=new byte[131073];new Random(7).nextBytes(data);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] hash=Storage.digest(new ByteArrayInputStream(data),out);
        assertArrayEquals(data,out.toByteArray());assertArrayEquals(java.security.MessageDigest.getInstance("SHA-256").digest(data),hash);
        assertFalse(Storage.safe("../outside"));assertFalse(Storage.safe(".."));assertTrue(Storage.safe("фильм.mp4"));
        data[23]^=1;assertFalse(Arrays.equals(hash,Storage.digest(new ByteArrayInputStream(data),null)));
    }
    @Test public void feedsAndArchive()throws Exception{
        String rss="<rss><channel><item><title>Atlas One</title><enclosure type='application/x-bittorrent' url='https://example.org/one'/></item>"
            +"<item><title>abc</title><link>http://example.com/b.torrent</link></item><item><title>Other</title><link>"+MAG+"</link></item></channel></rss>";
        assertEquals(2,Sources.parseFeed(rss,"").size());
        assertEquals("https://example.org/one",Sources.parseFeed(rss,"aTlaS").get(0).link);
        String atom="<feed xmlns='http://www.w3.org/2005/Atom'><entry><title>Пример</title><link href='"+MAG+"'/></entry></feed>";
        assertEquals(MAG,Sources.parseFeed(atom,"ПРИ").get(0).link);
        assertThrows(IOException.class,()->Sources.parseFeed("<!DOCTYPE rss><rss/>",""));
        assertThrows(IOException.class,()->Tools.feedUrl("http://example.org/feed"));
        assertThrows(IOException.class,()->Tools.feedUrl("https://example.org/feed?token=abc"));
        assertEquals(1,Sources.documents("{\"response\":{\"docs\":[{\"identifier\":\"a-b\"},{\"identifier\":\"../b\"}]}}").size());
    }
    static Response response(Request req,int code,String json){
        return new Response.Builder().protocol(Protocol.HTTP_1_1).request(req).code(code).message("test")
            .body(ResponseBody.create(MediaType.parse("application/json"),json)).build();
    }
    @Test public void qbittorrentApi()throws Exception{
        List<String> calls=new ArrayList<>();
        OkHttpClient.Builder mock=Sources.http().addInterceptor(chain->{
            Request req=chain.request();String path=req.url().encodedPath();
            assertTrue(path.startsWith("/sub/api/v2/"));calls.add(path.substring("/sub/api/v2/".length()));
            if(path.endsWith("info"))return response(req,200,"[{\"name\":\"test\",\"hash\":\""+HASH+"\",\"progress\":0.42,\"state\":\"pausedDL\"}]");
            if(path.endsWith("/stop"))return response(req,404,"missing");
            assertEquals("POST",req.method());return response(req,200,"Ok.");
        });
        Remote r=new Remote(URL+"api/v2",true,"tester","example",mock);Remote.Row row=r.list().get(0);
        assertEquals(42,row.progress);r.toggle(row,true);r.toggle(row,false);r.add(MAG);
        assertEquals(Arrays.asList("auth/login","torrents/info","torrents/start","torrents/stop","torrents/pause","torrents/add"),calls);
        assertThrows(IOException.class,()->r.add(MAG+"\n"+MAG));
        assertThrows(IOException.class,()->new Remote("http://example.org",true,"",""));
    }
    @Test public void transmissionApi()throws Exception{
        List<String> calls=new ArrayList<>();
        OkHttpClient.Builder mock=Sources.http().addInterceptor(chain->{
            Request req=chain.request();assertEquals("/sub/transmission/rpc",req.url().encodedPath());
            if(req.header("X-Transmission-Session-Id")==null)return response(req,409,"").newBuilder().header("X-Transmission-Session-Id","fixture").build();
            assertEquals("fixture",req.header("X-Transmission-Session-Id"));
            Buffer body=new Buffer();req.body().writeTo(body);
            try{calls.add(new JSONObject(body.readUtf8()).getString("method"));}catch(Exception ex){throw new IOException(ex);}
            return response(req,200,"{\"result\":\"success\",\"arguments\":{\"torrents\":[{\"id\":7,\"name\":\"Test\",\"percentDone\":0.17,\"status\":4}]}}");
        });
        Remote r=new Remote(URL+"transmission/rpc",false,"","",mock);
        Remote.Row row=r.list().get(0);assertEquals(17,row.progress);assertEquals("Загрузка",row.state);
        r.toggle(row,false);r.toggle(row,true);r.add(MAG);
        assertEquals(Arrays.asList("torrent-get","torrent-stop","torrent-start","torrent-add"),calls);
    }
    @Test public void checkedMediaOnly()throws Exception{
        File file=new File(app.getCacheDir(),"test.mp4");Files.write(file.toPath(),new byte[]{0,1,2,3,4});
        Set<Integer> pieces=new HashSet<>();
        VerifiedStream.Pieces state=new VerifiedStream.Pieces(){
            public boolean ready(int i){return pieces.contains(i);}
            public void request(int i){pieces.add(i);}
        };
        VerifiedStream v=new VerifiedStream(new Selection.Part(0,"test.mp4",5,2),4,file,state);
        byte[] data=new byte[5];assertEquals(2,v.read(0,data,0,5));assertFalse(pieces.contains(1));
        assertEquals(3,v.read(2,data,2,3));assertTrue(pieces.contains(1));assertEquals(-1,v.read(5,data,0,1));
        assertArrayEquals(new byte[]{0,1,2,3,4},data);
        v.close();assertThrows(IOException.class,()->v.read(0,data,0,1));
    }
    @Test public void localAccessAndQueueDisplay()throws Exception{
        RuntimeEnvironment.setQualifiers("w392dp-h800dp-port-mdpi");
        try(org.robolectric.android.controller.ActivityController<Torrents> owner=Robolectric.buildActivity(Torrents.class).setup()){
            Torrents a=owner.get();assertNull(a.host);
            Shadows.shadowOf((Application)app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
            Jobs.Item j=new Jobs.Item(new Engine.Meta(HASH,"Документальное кино • Озёра",2,104857600,null));
            j.have=67108864;j.destination="content://private/secret";a.jobs.save(j);
            a.policy.prefs.edit().putBoolean("auto",true).putInt("startMinute",1350).putInt("endMinute",420).putInt("days",31).apply();a.policy.enqueue(HASH,true);
            String listing=Nearby.process(a,"list");assertFalse(listing.contains(j.destination));
            assertEquals(64,new JSONArray(listing).getJSONArray(0).getInt(2));
            assertEquals("denied",Nearby.process(a,"remove "+HASH));
            assertEquals("denied",Nearby.process(a,"start ../file"));
            assertEquals("ok",Nearby.process(a,"pause "+HASH));assertFalse(new Policy(a).waiting(HASH));
            assertEquals("ok",Nearby.process(a,"start "+HASH));
            assertEquals(Transfer.START,Shadows.shadowOf((Application)app).getNextStartedService().getAction());
            assertEquals("ok",Nearby.process(a,"pause "+HASH));
            a.refresh();LabTest.frame(a.findViewById(android.R.id.content),"transfers");
            a.tools.automation();show("schedule");
            a.tools.settings();show("settings");
            a.tools.servers();show("servers");
            a.tools.login(true);show("remote");
            a.tools.search();show("search");
            j.done=true;a.jobs.save(j);assertEquals("denied",Nearby.process(a,"start "+HASH));
        }
    }
    void show(String name)throws Exception{
        AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());
        LabTest.frame(d.getWindow().getDecorView(),name);d.dismiss();
    }
}
