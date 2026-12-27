package ru.tools;

import android.content.*;
import android.graphics.*;
import android.app.job.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.net.InetAddress;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import okhttp3.*;
import static org.junit.Assert.*;
import static ru.tools.KnowledgeStore.*;
import static ru.tools.AiMemory.bytes;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Knowledge43Test {
    Context ctx;
    @Before public void setup(){
        ctx=RuntimeEnvironment.getApplication();ctx.deleteDatabase("atlas-knowledge-43.db");
        ctx.getSharedPreferences(KnowledgeJob.PREF,0).edit().clear().commit();
    }
    @Test public void rankRussianParagraphsAndDelete()throws Exception{
        Doc d=Doc.text("note","Звёзды",String.join(" ",Collections.nCopies(90,"Наблюдение"))+" Атлас неба на севере",""); 
        try(KnowledgeStore db=new KnowledgeStore(ctx)){db.put(d);db.mark(d.id,12);db.put(Doc.text("note","Погода","Облака",""));}
        try(KnowledgeStore db=new KnowledgeStore(ctx)){
            assertEquals(2,db.list().size());assertEquals(12,db.get(d.id).position);
            List<Hit> found=db.search("Атлас Звезды");assertEquals(1,found.size());assertEquals(d.id,found.get(0).id);
            assertTrue(context(found).contains("Атлас неба"));assertEquals(0,db.search("трамвай").size());
            db.delete(d.id);assertTrue(db.search("Атлас").isEmpty());
            assertThrows(AiNet.Problem.class,()->db.search("..."));
        }
    }
    @Test public void cleanCourseTextAndIndexUpdates()throws Exception{
        try(InputStream in=ctx.getAssets().open("knowledge/field.json");KnowledgeStore db=new KnowledgeStore(ctx)){
            String sample=AiDeveloper.utf8(AiNet.read(in,50000));
            Doc d=Doc.text("course","Карты",sample,"");db.put(d);
            String excerpt=context(db.search("карты"));
            assertTrue(excerpt.contains("До поездки"));assertFalse(excerpt.contains("correct"));
            assertTrue(db.search("options").isEmpty());assertFalse(db.search("Координаты").isEmpty());
            db.put(new Doc(d.id,"wiki","Лето","Берёза","ru",12));
            assertTrue(db.search("карты").isEmpty());assertEquals(1,db.search("береза").size());
            assertTrue(db.refresh(db.get(d.id),"Трава"));assertTrue(db.search("береза").isEmpty());
            assertEquals(1,db.search("трава").size());db.delete(d.id);
            assertEquals(0,android.database.DatabaseUtils.queryNumEntries(db.getReadableDatabase(),"words"));
        }
    }
    @Test public void courseSchema()throws Exception{
        try(InputStream in=ctx.getAssets().open("knowledge/field.json")){
            String sample=AiDeveloper.utf8(AiNet.read(in,50000));
            assertEquals(3,new KnowledgeCourse(sample).lessons.length());
            assertThrows(Exception.class,()->new KnowledgeCourse(sample.replace("\"correct\": 1","\"correct\": 9")));
        }
        assertThrows(Exception.class,()->new KnowledgeCourse("{\"title\":\"Title\",\"lessons\":[]}"));
    }
    @Test public void refreshRetainsCurrentOnFailure()throws Exception{
        Doc d=Doc.text("wiki","test","old","ru");Doc failed=Doc.text("wiki","broken","safe","ru");
        try(KnowledgeStore db=new KnowledgeStore(ctx)){db.put(d);db.put(failed);db.put(Doc.text("note","Other","Other",""));}
        String status=KnowledgeJob.refresh(ctx,(title,lang)->{if(title.equals("test"))return "new";throw new IOException();});
        assertTrue(status.contains("Ошибок · 1"));
        try(KnowledgeStore db=new KnowledgeStore(ctx)){
            assertEquals("new",db.get(d.id).body);assertEquals("safe",db.get(failed.id).body);
            assertFalse(db.refresh(d,"stale"));db.delete(d.id);assertFalse(db.refresh(d,"revive"));assertNull(db.get(d.id));
        }
    }
    @SuppressWarnings("deprecation") @Test public void scheduleAndCancel(){
        assertFalse(KnowledgeJob.schedule(ctx,3));assertTrue(KnowledgeJob.schedule(ctx,7));
        JobScheduler manager=ctx.getSystemService(JobScheduler.class);JobInfo info=manager.getPendingJob(KnowledgeJob.ID);
        assertEquals(JobInfo.NETWORK_TYPE_UNMETERED,info.getNetworkType());assertTrue(info.isPersisted());
        assertEquals(604800000L,info.getIntervalMillis());assertTrue(KnowledgeJob.schedule(ctx,0));assertNull(manager.getPendingJob(KnowledgeJob.ID));
    }
    @Test public void libraryFeedRejectsArbitraryHosts()throws Exception{
        String xml="<feed><entry><title>Книга</title><link href=\"https://lb.download.kiwix.org/zim/abc.zim\" length=\"4294967296\"/></entry></feed>";
        assertTrue(KnowledgeNet.catalog(xml).get(0).size.contains("4096"));
        assertTrue(KnowledgeNet.catalog(xml.replace("kiwix.org","kiwix.org.attacker.test")).isEmpty());
        assertTrue(KnowledgeNet.catalog(xml.replace("https:","http:")).isEmpty());
        assertTrue(KnowledgeNet.catalog(xml.replace("abc.zim","abc.zim.meta4")).get(0).url.endsWith(".zim"));
        String path=System.getenv("KIWIX_SAMPLE");
        if(path!=null)assertEquals(2,KnowledgeNet.catalog(new String(java.nio.file.Files.readAllBytes(new File(path).toPath()),StandardCharsets.UTF_8)).size());
    }
    @Test public void wikiEscapesAndParses()throws Exception{
        String url=KnowledgeNet.wikiUrl("A&B", "ru");assertTrue(url.contains("titles=A%26B"));
        assertThrows(Exception.class,()->KnowledgeNet.wikiUrl("Article","other"));
        assertEquals("abc",KnowledgeNet.extract("{\"query\":{\"pages\":[{\"extract\":\"abc\"}]}}"));
        assertThrows(Exception.class,()->KnowledgeNet.extract("{\"query\":{\"pages\":[]}}"));
        assertThrows(Exception.class,()->KnowledgeNet.home("https://example.com"));
        assertEquals("http://192.168.1.9:8080/",KnowledgeNet.home("http://192.168.1.9:8080"));
    }
    @Test public void localModelWithSources()throws Exception{
        String context=KnowledgeStore.context(Collections.singletonList(best(Doc.text("note","Курс","Лес",""),vector("лес"))));
        OkHttpClient fake=new OkHttpClient.Builder().addInterceptor(chain->{
            Request r=chain.request();assertEquals("http://127.0.0.1:9010/v1/chat/completions",r.url().toString());
            okio.Buffer buf=new okio.Buffer();r.body().writeTo(buf);assertTrue(buf.readUtf8().contains("[1] Курс"));
            return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).message("OK").code(200)
                .body(ResponseBody.create(MediaType.parse("application/json"),"{\"choices\":[{\"message\":{\"content\":\"Ответ [1]\"}}]}")).build();
        }).build();
        assertEquals("Ответ [1]",KnowledgeNet.answer(fake,"9010",KnowledgeNet.prompt("лес",context)));
        assertThrows(Exception.class,()->KnowledgeNet.answer(fake,"8080@evil","q"));
        assertFalse(KnowledgeNet.LOCAL.followRedirects());
    }
    @Test public void syncPreservesBothVersionsAndRollsBack()throws Exception{
        Doc one=Doc.text("note","Карты","Север",""),two=Doc.text("note","Карты","Юг","");
        try(KnowledgeStore db=new KnowledgeStore(ctx)){
            db.put(one);
            assertEquals(1,db.merge(Arrays.asList(one,two,two)));
            assertEquals(0,db.merge(Collections.singletonList(two)));
            assertThrows(AiNet.Problem.class,()->db.merge(Arrays.asList(Doc.text("note","A","B",""),Doc.text("map","M","",""))));
            assertEquals(2,db.list().size());assertEquals("Север",db.get(one.id).body);
            assertThrows(AiNet.Problem.class,()->KnowledgeLink.encode(Collections.nCopies(21,two)));
            assertThrows(AiNet.Problem.class,()->KnowledgeLink.encode(Collections.emptyList()));
        }
    }
    @Test public void loopbackAndTamper()throws Exception{
        InetAddress local=InetAddress.getByName("127.0.0.1");
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try(KnowledgeLink link=new KnowledgeLink(local)){
            String invite=link.invitation();Doc d=Doc.text("note","title","Листья","");
            Future<?> sent=worker.submit(()->{link.send(KnowledgeLink.encode(Arrays.asList(d,Doc.text("note","Второй","Север",""))));return null;});
            List<Doc> copies=KnowledgeLink.receive(invite,local);assertEquals(2,copies.size());Doc result=copies.get(0);sent.get(3,TimeUnit.SECONDS);
            assertEquals(d.body,result.body);assertNotEquals(d.id,result.id);
            assertTrue(link.listener.isClosed());
            byte[] sealed=KnowledgeLink.encrypt(bytes("abc"),link.key);sealed[14]^=1;
            assertThrows(Exception.class,()->KnowledgeLink.decrypt(sealed,link.key));
            assertThrows(Exception.class,()->KnowledgeLink.receive(invite.replace("127.0.0.1","8.8.8.8"),local));
            assertThrows(AiNet.Problem.class,()->Doc.text("pdf","file","","content://doc").pack());
        }finally{worker.shutdownNow();}
    }
    static ByteBuffer buffer(int n){return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);}
    static FileChannel file(byte[] bytes)throws Exception{
        File f=File.createTempFile("atlas",".data");f.deleteOnExit();
        try(FileOutputStream stream=new FileOutputStream(f)){stream.write(bytes);}
        return new FileInputStream(f).getChannel();
    }
    static byte[] zim(boolean cycle,boolean xz)throws Exception{
        byte[] body=bytes("<p>Река Волга</p><script>no()</script>");
        ByteBuffer b=buffer(512);b.putInt(0x044d495a).putShort((short)6);
        b.position(24);b.putInt(2).putInt(1).putLong(128).putLong(-1).putLong(144).putLong(80);
        b.position(80);b.put(bytes("text/html\0\0"));
        b.position(128);b.putLong(160).putLong(205).putLong(256);
        b.position(160);b.putShort((short)-1).put((byte)0).put((byte)'C').putInt(0).putInt(cycle?0:1).put(bytes("River\0\0"));
        b.position(208);b.put((byte)'C');b.position(221);b.put(bytes("Volga\0Волга\0"));
        byte[] chunk=buffer(body.length+8).putInt(8).putInt(8+body.length).put(body).array();
        b.position(256);
        if(xz){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(org.tukaani.xz.XZOutputStream stream=new org.tukaani.xz.XZOutputStream(out,new org.tukaani.xz.LZMA2Options(1))){stream.write(chunk);}
            b.put((byte)4).put(out.toByteArray());
        }else b.put((byte)1).put(chunk);
        b.putLong(72,b.position());return Arrays.copyOf(b.array(),b.position()+16);
    }
    @Test public void zimPathsRedirectAndXz()throws Exception{
        for(boolean xz:new boolean[]{false,true})try(FileChannel f=file(zim(false,xz))){
            OfflineArchive.Zim reader=new OfflineArchive.Zim(f);
            assertEquals("Волга",reader.find("vol").get(1L));assertEquals("Река Волга",reader.article(0));
            assertTrue(reader.find("unknown").isEmpty());
        }
        try(FileChannel f=file(zim(true,false))){assertThrows(Exception.class,()->new OfflineArchive.Zim(f).article(0));}
        try(FileChannel f=file(new byte[130])){assertThrows(Exception.class,()->new OfflineArchive.Zim(f));}
    }
    @Test public void hilbertAndTileLookup()throws Exception{
        assertEquals(0,AtlasTiles.id(0,0,0));assertEquals(1,AtlasTiles.id(1,0,0));assertEquals(3,AtlasTiles.id(1,1,1));
        Set<Long> ids=new HashSet<>();for(int y=0;y<16;y++)for(int x=0;x<16;x++)ids.add(AtlasTiles.id(4,x,y));assertEquals(256,ids.size());
        ByteBuffer b=buffer(135);b.put(bytes("PMTiles")).put((byte)3).putLong(127).putLong(5);
        b.putLong(56,132);b.position(97);b.put(new byte[]{1,1,1,0,1});b.position(127);b.put(new byte[]{1,0,1,3,1,5,6,7});
        try(FileChannel f=file(b.array())){
            AtlasTiles map=new AtlasTiles(f);assertArrayEquals(new byte[]{5,6,7},map.tile(0,0,0));assertThrows(Exception.class,()->map.tile(1,0,0));
        }
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(GZIPOutputStream g=new GZIPOutputStream(buf)){g.write(bytes("data"));}
        assertArrayEquals(bytes("data"),OfflineArchive.inflate(buf.toByteArray(),2,10));
        assertThrows(Exception.class,()->OfflineArchive.inflate(buf.toByteArray(),2,3));
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) public void pointAndCorruptedVectorTile()throws Exception{
        Bitmap tile=AtlasTiles.vector(new byte[]{26,11,18,9,24,1,34,5,9,(byte)128,32,(byte)128,32});
        assertNotEquals(tile.getPixel(1,1),tile.getPixel(350,350));
        assertThrows(Exception.class,()->AtlasTiles.vector(new byte[]{26,100,1}));
    }
    @Test public void realBenchmark()throws Exception{assertTrue(benchmark().contains("100 из 100"));}
}
