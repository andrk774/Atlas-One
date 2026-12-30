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
public final class MeaningApk494 {
    @Test public void shipmentAndLandUseDifferentSenses()throws Exception{
        Context app=RuntimeEnvironment.getApplication();
        assertTrue(Neural48.present(app));
        for(String source:new String[]{"The parcel weighs 2.5 kg.","The parcel of land is expensive."}){
            Engine46.Plan plan=Engine46.plan(app,Collections.singletonList(source),"en","ru",Engine46.AUTO);
            assertEquals(Neural48.ID,plan.engine);
            String answer=Engine46.run(app,plan,false,n->{}).get(0).toLowerCase(Locale.ROOT);
            System.out.println(source+" -> "+answer);
            if(source.contains("weighs")){
                assertTrue(answer.contains("посылк"));
                assertTrue(answer.replace(',','.').contains("2.5"));
                assertFalse(answer.contains("паркет"));
            }else{
                assertFalse(answer.contains("посылк"));
                assertTrue(answer.contains("земл")||answer.contains("участ"));
            }
        }
    }
    private String local(Context app,String from,String to,String text)throws Exception{
        Engine46.Plan plan=Engine46.plan(app,Collections.singletonList(text),from,to,Engine46.AUTO);
        assertEquals(Neural48.ID,plan.engine);
        String answer=Engine46.run(app,plan,false,n->{}).get(0).toLowerCase(Locale.ROOT);
        System.out.println(text+" -> "+answer);
        return answer;
    }
    @Test public void bankingKeysAndPricesUseTheEmbeddedModel()throws Exception{
        Context app=RuntimeEnvironment.getApplication();
        String bank=local(app,"ru","en","Банк взял с меня комиссию за перевод.");
        assertTrue(bank.contains("transfer"));
        assertFalse(bank.contains("translation"));
        String key=local(app,"en","ru","Press the space bar to pause the video.");
        assertTrue(key.contains("пробел")&&key.contains("приостановить"));
        String price=local(app,"en","ru","Pay between 5 and 10 euros.");
        assertTrue(price.contains("5")&&price.contains("10")&&price.contains("евро"));
    }
    @Test public void explicitRouteStaysNeuralWhileAutoMayUseExactTerm()throws Exception{
        Context app=RuntimeEnvironment.getApplication();
        String word="𑂥𑂳𑂪𑂪";
        Engine46.Plan auto=Engine46.plan(app,Collections.singletonList(word),"mag","en",Engine46.AUTO);
        assertEquals(Offline47.ID,auto.engine);
        assertEquals("walk",Engine46.run(app,auto,false,n->{}).get(0));
        assertEquals(Neural48.ID,Engine46.plan(app,Collections.singletonList(word),"mag","en",Neural48.ID).engine);
    }
}
