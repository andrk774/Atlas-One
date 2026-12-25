package ru.tools;

import android.app.Application;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.*;
import javax.crypto.spec.SecretKeySpec;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import java.time.Duration;
import static ru.tools.AiMemory.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AtlasAi41Test {
    Application app;
    SecretKey key=new SecretKeySpec(new byte[32],"AES");
    @Before public void setup(){
        app=RuntimeEnvironment.getApplication();
        app.getSharedPreferences("atlas.one.launcher",0).edit().putInt("motion",1).apply();
    }
    @Test public void encryptedHistorySurvivesRestartAndExpires()throws Exception{
        long now=System.currentTimeMillis();
        try(AiMemory m=new AiMemory(app,key)){
            m.save("Один","Заметка","старая","ответ",now-2*86400000L,30);
            m.save("Два","Заметка","моя задача","ответ",now,30);
            m.save("Один","Заметка","второе","расход ОЗУ",now,30);
            try(android.database.Cursor c=m.getReadableDatabase().rawQuery("SELECT body FROM entries",null)){
                assertTrue(c.moveToFirst());assertFalse(new String(c.getBlob(0),"UTF-8").contains("старая"));
            }
        }
        try(AiMemory m=new AiMemory(app,key)){
            assertEquals(2,m.find("","",1).size());
            List<Note> matches=m.find("память","Один",1);
            assertEquals(1,matches.size());assertEquals("второе",matches.get(0).query);
            m.forget(matches.get(0).id);assertEquals(1,m.find("","",30).size());
            m.forget(null);assertTrue(m.find("","",0).isEmpty());
        }
    }
    @Test public void swappedOrCorruptedRecordFailsClosed()throws Exception{
        byte[] encoded=seal(key,"id/40","Запись");
        assertEquals("Запись",open(key,"id/40",encoded));
        assertFalse(Arrays.equals(encoded,seal(key,"id/40","Запись")));
        assertThrows(GeneralSecurityException.class,()->open(key,"id/41",encoded));
        encoded[18]^=1;assertThrows(GeneralSecurityException.class,()->open(key,"id/40",encoded));
        assertFalse(scrub("api_key = sample-secret\nAuthorization: Bearer other-secret").contains("secret"));
    }
    @Test public void queryAndNetworkBoundaries()throws Exception{
        for(String bad:new String[]{"http://example.org","https://127.0.0.1","https://u:p@example.org",
            "https://[::1]/","https://localhost","https://example.org:8000","https://device.local/"})
            assertThrows(AiNet.Problem.class,()->AiNet.url(bad));
        for(String ip:new String[]{"::1","fe80::1","192.168.1.1","10.1.1.1","169.254.169.254","100.64.1.2","fc00::1","0.0.0.0","203.0.113.1"})
            assertFalse(ip,AiNet.publicAddress(InetAddress.getByName(ip)));
        assertTrue(AiNet.publicAddress(InetAddress.getByName("8.8.8.8")));
        for(int i=2;i<=4;i++){
            String q="Android & Kotlin #1";
            assertEquals(q,AiNet.url(AiNet.searchUrl(i,q)).queryParameter("q"));
        }
        assertThrows(AiNet.Problem.class,()->AiNet.read(new ByteArrayInputStream(new byte[201]),200));
    }
    AiNet.Page page(String s){return new AiNet.Page("https://example.org/a",s,200,10);}
    @Test public void githubRedditAndDocsFixtures()throws Exception{
        assertTrue(AiNet.format(2,page("{\"items\":[{\"full_name\":\"a/example\",\"html_url\":\"https://github.com/a/example\"}]}")).contains("github.com/a/example"));
        assertTrue(AiNet.format(3,page("{\"data\":{\"children\":[{\"data\":{\"title\":\"Demo\",\"permalink\":\"/r/example/\"}}]}}")).contains("reddit.com/r/example/"));
        assertTrue(AiNet.format(4,page("{\"documents\":[{\"title\":\"CSS\",\"mdn_url\":\"/en-US/docs/Web/CSS\"}]}")).contains("mozilla.org/en-US/docs/Web/CSS"));
    }
    @Test public void sourceComparisonRssAndAtom()throws Exception{
        assertTrue(AiNet.format(1,page("<rss><channel><item><title>Тест</title><link>https://example.org/item</link></item></channel></rss>")).contains("/item"));
        assertTrue(AiNet.format(1,page("<feed><entry><title>Тест</title><link href='/news'/></entry></feed>")).contains("https://example.org/news"));
        String report=AiNet.compare(page("<main><p>Керамика ручной работы</p></main><nav>ignore</nav>"),page("<p>Керамика и живопись</p>"));
        assertTrue(report.contains("керамика"));assertFalse(report.contains("ignore"));
    }
    @Test public void htmlFindingsComparisonSchemaAndScope()throws Exception{
        String before="<h1>Атлас</h1><p>Мой &quot;сайт&quot;.</p><img src='x'><input id='i'><a href='/a'>A</a>"+
            "<a href='https://another.example.org/b'>B</a><a href='/action?id=2'>C</a><script type='application/ld+json'>{</script>";
        AiAudit a=AiAudit.inspect(before,"https://example.org/");
        assertTrue(a.report(null).contains("Изображений без alt · 1"));
        assertEquals(1,a.links.size());assertTrue(a.changes.toString().contains("&quot;"));
        assertTrue(a.report(null).contains("Проверьте блоки"));
        AiAudit b=AiAudit.inspect("<title>Atlas</title><html lang='ru'><h1>Атлас</h1><img alt='Город'><label for='i'>Имя</label><input id='i'>"+
            "<script type='application/ld+json'>{\"@context\":\"https://schema.org\",\"@type\":\"Article\"}</script>","https://example.org/");
        assertTrue(b.diff(a).contains("Исправлено · Заголовок страницы"));
        assertEquals("",b.checks.get("Schema.org в JSON-LD"));
        assertEquals("",b.checks.get("Подписи полей"));
    }
    static ByteArrayInputStream zip(String[] names,String body)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(out)){
            for(String name:names){z.putNextEntry(new ZipEntry(name));z.write(bytes(body));z.closeEntry();}
        }
        return new ByteArrayInputStream(out.toByteArray());
    }
    @Test public void projectInspectsWithoutUnpacking()throws Exception{
        String text="implementation('org.test:app:1.+')\nimplementation('org.test:app:2.0')\nignore();\nThread.sleep(1);\nfile.readAllBytes();\ncatch(Exception e) {}";
        AiDeveloper project=AiDeveloper.parse(zip(new String[]{"folder/main.java","folder/copy.java","image.png"},text),"demo.zip");
        String report=project.report();
        for(String term:new String[]{"Копия","Повтор блока","Разные версии","Плавающая версия","Пустой catch","интерфейс","потоковое"})assertTrue(term,report.contains(term));
        assertEquals(1,project.skipped);
        assertThrows(IOException.class,()->AiDeveloper.parse(zip(new String[]{"../outside.kt"},"x"),"bad.zip"));
        assertThrows(IOException.class,()->AiDeveloper.parse(zip(new String[]{"big.txt"},new String(new char[AiDeveloper.MAX_FILE+1])),"big.zip"));
    }
    @Test public void diffAndTestTemplates(){
        String original="line   \r\nfinal   ";
        String fixed=AiDeveloper.tidy(original);
        assertEquals("line\r\nfinal\r\n",fixed);assertTrue(AiDeveloper.diff(original,fixed).contains("···"));
        assertTrue(AiDeveloper.tests("def add(a,b):").contains("assert add(*args)"));
        assertTrue(AiDeveloper.tests("public int size()").contains("sizeTest"));
        assertTrue(summary("Один. Два. Три. Четыре.").split("\n").length<=3);
    }
    static View find(View v,String s){
        if(v instanceof TextView&&((TextView)v).getText().toString().replace("\u200B","").equals(s))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            View child=find(((ViewGroup)v).getChildAt(i),s);if(child!=null)return child;
        }
        return null;
    }
    static void waitFor(AiHome a)throws Exception{
        for(int i=0;i<200&&a.busy;i++){
            Thread.sleep(12);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        }
        assertFalse("operation timed out",a.busy);
    }
    static void shot(AiHome a,String name,int width)throws Exception{
        View root=a.findViewById(android.R.id.content);
        int height=850;
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);
        assertTrue(a.list.getWidth()>0);
        if(System.getenv("SCREENSHOTS")==null)return;
        Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        try(OutputStream stream=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),"ai-"+name+".png"))){
            assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,stream));
        }finally{b.recycle();}
    }
    @Test public void allElevenSectionsAndOfflineWorkflow()throws Exception{
        try(ActivityController<AiHome> c=Robolectric.buildActivity(AiHome.class).setup()){
            AiHome a=c.get();assertFalse(a.auto());assertEquals(11,AiHome.NAMES.length);
            assertTrue((a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            shot(a,"home",392);
            for(int i=0;i<AiHome.NAMES.length;i++){
                if(i>0)assertNotNull(find(a.list,AiHome.NAMES[i]));
                a.open(i);waitFor(a);assertEquals(i,a.page);
                shot(a,"page-"+i,392);a.back();assertEquals(-1,a.page);
            }
            a.open(3);find(a.list,"Подставить локальный пример").performClick();
            find(a.list,"Проверить разметку офлайн").performClick();waitFor(a);
            assertNotNull(a.result);assertTrue(a.result.getText().toString().contains("Школа керамики"));
            a.scroll.scrollTo(0,a.result.getTop());shot(a,"report",392);
            a.open(4);a.editor.setText("def add(a,b):\n    return a+b\n");
            find(a.list,"Создать шаблон тестов").performClick();waitFor(a);
            assertTrue(a.result.getText().toString().contains("test_add"));
            find(a.list,"Продолжить с ассистентом").performClick();assertEquals(0,a.page);
            assertTrue(a.draft.contains("test_add"));assertFalse(a.auto());
        }
    }
    @Test public void lightSmallAndTablet()throws Exception{
        app.getSharedPreferences("atlas.one.launcher",0).edit().putString("theme","Светлая").apply();
        try(ActivityController<AiHome> c=Robolectric.buildActivity(AiHome.class).setup()){
            AiHome a=c.get();assertTrue(a.p.light);
            shot(a,"light",320);shot(a,"tablet",920);
        }
    }

    @Test public void executableTestsFromExamples()throws Exception{
        String examples="[[[2,3],5],[[0,-1],-1]]";
        String py=AiDeveloper.examples("def add(a,b):\n    return a+b",examples);
        String java=AiDeveloper.examples("public class Sum { public static int add(int a,int b){ return a+b; }}",examples);
        assertTrue(py.contains("assert add(0, -1) == -1"));assertTrue(java.contains("assertEquals(5, Sum.add(2, 3));"));
        assertThrows(AiNet.Problem.class,()->AiDeveloper.examples("def add(a,b):","[[[1,2],{}]]"));
        if(System.getenv("SCREENSHOTS")!=null){
            File dir=new File(System.getenv("SCREENSHOTS"));
            try(FileOutputStream f=new FileOutputStream(new File(dir,"test_subject.py"))){f.write(bytes(py));}
            try(FileOutputStream f=new FileOutputStream(new File(dir,"SumTest.java"))){f.write(bytes(java));}
        }
    }
    @Test public void mcpReadOnlyAndSession()throws Exception{
        List<String> calls=new ArrayList<>();
        okhttp3.OkHttpClient fake=new okhttp3.OkHttpClient.Builder().addInterceptor(chain->{
            okhttp3.Request request=chain.request();okio.Buffer wire=new okio.Buffer();
            request.body().writeTo(wire);
            String reply="",content="application/json";
            try{
                org.json.JSONObject json=new org.json.JSONObject(wire.readUtf8());
                String method=json.getString("method");calls.add(method);
                if(method.equals("initialize"))reply="{\"id\":1,\"result\":{\"protocolVersion\":\"2025-03-26\",\"capabilities\":{\"tools\":{}}}}";
                else{
                    assertEquals("test-session",request.header("Mcp-Session-Id"));
                    if(method.equals("tools/list")){
                        reply="data: {\"id\":2,\"result\":{\"tools\":[{\"name\":\"sample\"}]}}\n\n";content="text/event-stream";
                    }
                }
            }catch(org.json.JSONException e){throw new IOException(e);}
            return new okhttp3.Response.Builder().code(200).message("OK").protocol(okhttp3.Protocol.HTTP_1_1).request(request)
                .header("Mcp-Session-Id","test-session").header("Content-Type",content)
                .body(okhttp3.ResponseBody.create(okhttp3.MediaType.parse(content),reply)).build();
        }).build();
        assertTrue(new AiNet.Catalog(fake).list("https://example.org/mcp").contains("sample"));
        assertEquals(Arrays.asList("initialize","notifications/initialized","tools/list"),calls);
    }
    @Test @Config(sdk=26) @GraphicsMode(GraphicsMode.Mode.LEGACY)
    public void androidEightOpensModulesAndReadsHtml()throws Exception{
        try(ActivityController<AiHome> c=Robolectric.buildActivity(AiHome.class).setup()){
            AiHome a=c.get();
            a.open(3);assertNotNull(find(a.list,"Проверить разметку офлайн"));
            assertEquals("Тест",AiAudit.inspect("<title>Тест</title>","").title);
            a.open(2);assertNotNull(find(a.list,"Получить материалы"));
            a.open(4);assertNotNull(find(a.list,"Проверить код"));
        }
    }
}
