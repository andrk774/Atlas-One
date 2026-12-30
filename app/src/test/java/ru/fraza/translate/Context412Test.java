package ru.fraza.translate;
import static org.junit.Assert.*;
import org.junit.Test;

public class Context412Test {
    private String en(String src,String answer){
        String fix=Context412.correct("rus_Cyrl","eng_Latn",src,answer);
        assertEquals(fix,Context412.correct("rus_Cyrl","eng_Latn",src,fix));
        return fix;
    }
    private String ru(String src,String answer){
        String fix=Context412.correct("eng_Latn","rus_Cyrl",src,answer);
        assertEquals(fix,Context412.correct("eng_Latn","rus_Cyrl",src,fix));
        return fix;
    }
    @Test public void locationAndStart(){
        assertEquals("There has been no light in our stairwell since last night.",en(
            "В нашем подъезде со вчерашнего вечера не горит свет.","There's no light in our driveway since last night."));
        assertEquals("There has been no light in the stairwell since this morning.",en(
            "В подъезде с утра нет света.","There's no light in the driveway this morning."));
        assertEquals("There have been no lights in my stairwell since yesterday evening.",en(
            "В моём подъезде со вчерашнего вечера нет света.","There are no lights in my driveway since yesterday evening."));
    }
    @Test public void serviceOutage(){
        assertEquals("We haven't had any hot water in the bathroom since this morning.",en(
            "С утра у нас нет горячей воды в ванной.","We don't have any hot water in the bathroom this morning."));
        assertEquals("There has been no electricity in the apartment since last night.",en(
            "В квартире со вчерашнего вечера нет электричества.","There's no electricity in the apartment since last night."));
    }
    @Test public void lamp(){
        assertEquals("The lamp in our stairwell burned out last night.",en(
            "Лампочка в нашем подъезде перегорела вчера вечером.","The lamp in our driveway caught fire last night."));
        assertEquals("The light went out again in our stairwell.",en(
            "В нашем подъезде снова погас свет.","The light went out again in our driveway."));
    }
    @Test public void keepRoadAndUncertainTime(){
        String driveway="There's no light in the driveway this morning.";
        for(String text:new String[]{"Утром не горит свет на подъезде к городу.","С утра нет машин во дворе.",
                "В подъезде к складу не горит свет.","В подъезде не горит свет. Утром будет электрик.",
                "С утра в подъезде не горит свет https://example.org"})assertEquals(driveway,en(text,driveway));
        String snow="It's snowing on the way to the city.";
        assertEquals(snow,en("На подъезде к городу идёт снег.",snow));
        assertEquals(driveway,en("Вчера вечером не горел свет.",driveway));
    }
    @Test public void controls(){
        assertEquals("Убавь музыку, пожалуйста.",ru("Turn the music down, please.","Выключи музыку, пожалуйста."));
        assertEquals("Пожалуйста, убавьте радио.",ru("Please turn down the radio.","Пожалуйста, выключите радио."));
        String answer="Выключи музыку.";
        for(String text:new String[]{"Turn off the music.","Turn down the radio.","Don't turn down the music.",
                "Turn down the music and switch it off.","Please turn down the music all the way."})
            assertEquals(answer,ru(text,answer));
    }
}
