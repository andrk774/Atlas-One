package ru.fraza.translate;

import android.content.Context;
import java.util.*;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** One known lexical item each way per code, no model, server, download or paid provider. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public final class Coverage47Test {
    @Test public void everyDictionaryReadsFromApplicationAssetsAndRoundTrips()throws Exception{
        Context ctx=RuntimeEnvironment.getApplication();
        assertEquals(233,Offline47.languages(ctx).size());
        int rounds=0;StringBuilder log=new StringBuilder("Код\tИсходник\tРезультат\tОбратно\n");
        for(String tag:Offline47.languages(ctx).keySet()){
            if(tag.equals("ru"))continue;
            String text=tag.equals("dov")?"луна":"вода";
            Offline47.Result translated=Offline47.load(ctx,"ru",tag).translate(text);
            assertTrue(tag,translated.exact);
            assertFalse(tag,translated.text.trim().isEmpty());
            Offline47.Result back=Offline47.load(ctx,tag,"ru").translate(translated.text);
            assertTrue(tag,back.exact);
            assertEquals(tag+" -> "+translated.text,text,back.text.toLowerCase(Locale.ROOT));
            rounds++;
            log.append(tag).append('\t').append(text).append('\t').append(translated.text).append('\t').append(back.text).append('\n');
        }
        Offline47.release();
        assertEquals(232,rounds);
        String dir=System.getenv("SCREENSHOTS");
        if(dir!=null)java.nio.file.Files.write(new File(dir,"roundtrip47.tsv").toPath(),log.toString().getBytes("UTF-8"));
    }
}
