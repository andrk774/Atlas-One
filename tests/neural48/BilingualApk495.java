package ru.fraza.translate;

import android.content.Context;
import java.util.Collections;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class BilingualApk495 {
    private String run(String from,String source,String mode,String expected)throws Exception{
        Context app=RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs=Engine46.prefs(app);
        String old=prefs.getString(Bilingual495.KEY,null);
        try{
            prefs.edit().putString(Bilingual495.KEY,mode).commit();
            Engine46.Plan plan=Engine46.plan(app,Collections.singletonList(source),from,
                    "ru".equals(from)?"en":"ru",Engine46.AUTO);
            assertEquals(Neural48.ID,plan.engine);
            assertFalse(plan.remote());
            assertEquals(mode,plan.pairMode);
            String answer=Engine46.run(app,plan,false,n->{}).get(0);
            System.out.println(mode+" "+plan.description()+" | "+source+" -> "+answer);
            assertEquals(expected+" · офлайн",plan.description());
            return answer.toLowerCase(Locale.ROOT);
        }finally{prefs.edit().putString(Bilingual495.KEY,old).commit();}
    }
    @Test public void bothDirectionsLoadFromTheApk()throws Exception{
        String russian=run("en","Did you remember to feed the cat?","auto","OPUS-MT");
        assertTrue(russian.contains("забыл")&&russian.contains("кормить"));
        String english=run("ru","Вы не забыли покормить кота?","opus","OPUS-MT");
        assertTrue(english.contains("remember")&&english.contains("feed")&&english.contains("cat"));
    }
    @Test public void fallbackAndManualGeneralModeRemainOffline()throws Exception{
        String result=run("en","Press the space bar to pause the video.","auto","NLLB");
        assertTrue(result.contains("пробел"));
        assertTrue(run("en","Pay between 5 and 10 euros.","auto","NLLB").contains("10"));
        assertTrue(run("en","Press the space bar to pause the video.","nllb","NLLB").contains("пробел"));
    }
}
