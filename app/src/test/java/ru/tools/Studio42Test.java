package ru.tools;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.json.*;
import okhttp3.*;
import static ru.tools.StudioProject.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Studio42Test {
    @Test public void diagnoseRecheckUndo()throws Exception {
        StudioProject p=example();
        Review r=inspect(p.name,p.code(),p.method,p.cases);
        assertTrue(r.text,r.text.contains("1 из 4"));
        assertNotNull(r.change);
        assertTrue(r.change.preview().contains("return a + b"));
        assertEquals(CODE,p.code());
        p.apply(r.change);
        assertTrue(test(p.code(),p.method,p.cases).success());
        assertNull(inspect(p.name,p.code(),p.method,p.cases).change);
        assertThrows(AiNet.Problem.class,()->p.apply(r.change));
        p.rollback();assertEquals(CODE,p.code());
        assertEquals(0,p.changed());
    }
    @Test public void ambiguityAndMalformedInputs()throws Exception {
        assertNull(inspect(DEMO,CODE.replace(" - "," * "),"add","[[[4,0],4],[[3,0],3]]").change);
        for(String bad:new String[]{"[]","{}","not JSON","[[[1],5]]","[[[true,0],1]]","[[[1,2],3.5]]"})
            assertThrows(AiNet.Problem.class,()->test(CODE,"add",bad));
        assertThrows(AiNet.Problem.class,()->test(CODE.replace("return a - b;","for (;;) {}"),"add",EXAMPLES));
        assertThrows(AiNet.Problem.class,()->test(CODE,"other",EXAMPLES));
    }
    @Test public void safePatches()throws Exception {
        for(String bad:new String[]{"{}","{\"old\":\"a\",\"replacement\":\"b\",\"reason\":\"x\"}",
            "{\"old\":\"missing\",\"replacement\":\"b\",\"reason\":\"x\"}",
            "{\"old\":\"a - b\",\"replacement\":\"b\",\"reason\":\"x\",\"command\":\"no\"}"})
            assertThrows(Exception.class,()->StudioAgents.parse(DEMO,CODE,bad));
        assertThrows(AiNet.Problem.class,()->StudioAgents.prepare(1,DEMO,"token=abc","test"));
        assertThrows(AiNet.Problem.class,()->StudioAgents.prepare(1,DEMO,CODE,""));
    }
    @Test public void agentsKeepIndependentResults()throws Exception {
        List<StudioAgents.Job> jobs=StudioAgents.prepare(4,DEMO,CODE,"add");
        AtomicInteger count=new AtomicInteger();
        StudioAgents.run(jobs,prompt->{
            count.incrementAndGet();
            if(prompt.contains("Проверь логику"))throw new IOException();
            return "{\"old\":\"a - b\",\"replacement\":\"a + b\",\"reason\":\"add\"}";
        });
        assertEquals(4,count.get());assertTrue(jobs.get(2).failed);
        assertTrue(jobs.get(1).change.after.contains("a + b"));assertNull(jobs.get(0).change);
    }
    @Test public void changesAcrossFiles()throws Exception{
        Map<String,String> data=new LinkedHashMap<>();data.put(DEMO,CODE);data.put("a/b.txt","text");
        StudioProject p=new StudioProject(data);
        p.apply(new Change(DEMO,CODE,"first","1"));p.select("a/b.txt");p.apply(new Change(p.name,"text","next","2"));
        assertEquals(2,p.changed());assertEquals(p.files,AiDeveloper.parse(new ByteArrayInputStream(p.exportFiles()),"demo.zip").files);
        p.rollback();p.rollback();assertEquals(data,p.files);
        for(String bad:new String[]{"../bad","/a","a/..","C:/file",".git/config","a\\b","a//b"})
            assertThrows(AiNet.Problem.class,()->validatePath(bad));
    }
    @Test public void githubRequestsUseRemoteRefOnly()throws Exception {
        List<String> calls=new ArrayList<>();
        OkHttpClient fake=new OkHttpClient.Builder().addInterceptor(chain->{
            Request q=chain.request();calls.add(q.method());assertEquals("api.github.com",q.url().host());
            String reply;
            if(q.body()!=null){
                okio.Buffer b=new okio.Buffer();q.body().writeTo(b);
                assertEquals("{\"ref\":\"main\"}",b.readUtf8());assertEquals("Bearer fixture",q.header("Authorization"));reply="";
            }else{
                assertNull(q.header("Authorization"));
                reply=q.url().encodedPath().endsWith("/runs")?"{\"workflow_runs\":[{\"id\":45,\"run_number\":7,\"conclusion\":\"success\"}]}":
                    "{\"type\":\"file\",\"encoding\":\"base64\",\"content\":\"aGk=\"}";
            }
            return new Response.Builder().code(200).message("OK").protocol(Protocol.HTTP_1_1).request(q)
                .body(ResponseBody.create(MediaType.parse("application/json"),reply)).build();
        }).build();
        StudioGit g=new StudioGit(fake,"a/b","main","check.yml");
        assertEquals("hi",g.readFile("foo.java",""));
        assertTrue(g.runs("").contains("https://github.com/a/b/actions/runs/45"));
        assertThrows(AiNet.Problem.class,()->g.dispatch(""));
        assertThrows(AiNet.Problem.class,()->new StudioGit(fake,"evil@a/b","main","check.yml"));
        g.dispatch("fixture");assertEquals(Arrays.asList("GET","GET","POST"),calls);
    }
}
