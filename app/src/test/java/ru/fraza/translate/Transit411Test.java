package ru.fraza.translate;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class Transit411Test {
    private String fix(String fr,String en){return Transit411.correct("fra_Latn","eng_Latn",fr,en);}
    @Test public void modeAndTime(){
        assertEquals("She took the wrong train this morning.",fix("Elle s’est trompée de train ce matin.","She missed the train this morning."));
        assertEquals("We took the wrong streetcar.",fix("Nous nous sommes trompés de tramway.","We have missed the streetcar."));
        assertEquals("I took the wrong bus yesterday.",fix("Je me suis trompé de bus hier.","I missed my bus yesterday."));
    }
    @Test public void preserveLateDepartureAndNegation(){
        String out="I missed the train.";
        for(String fr:new String[]{"J'ai manqué le train.","J’ai raté le train.","Je ne me suis pas trompé de train.",
            "Je me suis trompé de bus.","Il s'est trompé de train.","Je me suis trompé de train et j'ai raté mon bus."})
            assertEquals(out,fix(fr,out));
    }
    @Test public void preserveOtherReadings(){
        String fr="Je me suis trompé de métro.";
        for(String en:new String[]{"I got the wrong subway.","I missed the subway. You were there.","I missed the subway station." , "I missed the subway's opening."})
            assertEquals(en,fix(fr,en));
        assertEquals("I missed the subway.",Transit411.correct("ita_Latn","eng_Latn",fr,"I missed the subway."));
    }
}
