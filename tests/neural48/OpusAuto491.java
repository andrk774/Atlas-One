package ru.fraza.translate;
import android.content.Context;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;
import static ru.fraza.translate.Engine46.*;

/** Check the normal application path separately from Quality491's raw neural decoder. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
// Match EmbeddedScreen48 so Robolectric can reuse the loader of the JNI library.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class OpusAuto491 {
    @Test public void outsideDictionary()throws Exception{
        Context c=RuntimeEnvironment.getApplication();
        List<String> samples=Collections.singletonList("Can I leave my blue bag here until noon?");
        List<String> lines=new ArrayList<>();
        lines.add("code\tengine\tstatus\tliteral\tmissing\toutput");
        for(Neural48.Language route:Neural48.languages(c).values()){
            if(!route.isOpus())continue;
            Plan auto=plan(c,samples,"en",route.code,AUTO);
            assertFalse(auto.remote());
            assertFalse(Offline47.load(c,"en",route.code).contains(samples.get(0)));
            assertEquals(route.manual()?Offline47.ID:Neural48.ID,auto.engine);
            String answer="",status="OK";
            try{answer=Engine46.run(c,auto,false,k->{}).get(0);}
            catch(Failure rejected){status="rejected";}
            lines.add(String.join("\t",route.code,auto.engine,status,String.valueOf(auto.literal),
                    String.valueOf(auto.missing),answer.replace('\n',' ').replace('\t',' ')));
        }
        assertEquals(24,lines.size());
        Files.write(Paths.get(System.getenv("ATLAS_QUALITY"),"auto-new.tsv"),lines,StandardCharsets.UTF_8);
    }
    @Test public void offlineRouting()throws Exception{
        Context c=RuntimeEnvironment.getApplication();
        assertTrue(Neural48.present(c));
        Path root=Paths.get(System.getenv("ATLAS_QUALITY"));
        List<String> lines=new ArrayList<>();
        lines.add("id\tcode\tdirection\tengine\tstatus\tliteral\tmissing\toutput");
        int count=0;
        for(String row:Files.readAllLines(root.resolve("reference.tsv"))){
            String[] r=row.split("\t");
            if(r[0].equals("id")||!Neural48.languages(c).get(r[1]).isOpus())continue;
            for(boolean reverse:new boolean[]{false,true}){
                String from=reverse?r[1]:"en", to=reverse?"en":r[1];
                List<String> text=Collections.singletonList(reverse?r[3]:r[2]);
                Plan auto=plan(c,text,from,to,AUTO);
                assertFalse(auto.remote());
                assertEquals(Neural48.ID,plan(c,text,from,to,Neural48.ID).engine);
                if(Neural48.manual(c,from,to))assertEquals(Offline47.ID,auto.engine);
                String answer="",status="OK";
                try{
                    answer=Engine46.run(c,auto,false,k->{}).get(0);
                    assertFalse(answer.trim().isEmpty());
                }catch(Failure rejected){status="rejected";}
                lines.add(String.join("\t",r[0],r[1],reverse?"to-en":"from-en",auto.engine,status,
                        String.valueOf(auto.literal),String.valueOf(auto.missing),answer.replace('\n',' ').replace('\t',' ')));
                count++;
            }
        }
        assertEquals(46,count);
        Files.write(root.resolve("auto-opus.tsv"),lines,StandardCharsets.UTF_8);
    }
}
