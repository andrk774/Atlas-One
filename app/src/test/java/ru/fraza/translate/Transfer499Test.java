package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class Transfer499Test {
    private static final String RU="rus_Cyrl",EN="eng_Latn",DE="deu_Latn",ES="spa_Latn";
    @Test public void noUnfoundedSharedHousing(){
        assertEquals("Our neighbor arrived.",Sense499.clarify(RU,EN,"Наш сосед приехал.","Our roommate arrived."));
        assertEquals("Neighbors left.",Sense499.clarify(RU,EN,"Соседи ушли.","Roommates left."));
        for(String s:new String[]{"Сосед по комнате.","Мы живём вместе.","Сосед и его сосед.","Сосед из общежития."})
            assertEquals("Roommate.",Sense499.clarify(RU,EN,s,"Roommate."));
    }
    @Test public void keepsMetricAndImperialDistancesSeparate(){
        assertEquals("A kilometer and a half.",Sense499.clarify(RU,EN,"Полтора километра.","A mile and a half."));
        assertEquals("It was 9 miles.",Sense499.clarify(RU,EN,"Было 9 миль.","It was 9 kilometers."));
        assertEquals("It is 1.5 kilometers.",Sense499.clarify(RU,EN,"До цели 1,5 км.","It is 1.5 miles."));
        assertEquals("We walked a mile and a half.",Sense499.clarify(RU,EN,"Мы прошли полторы мили.","We walked a mile and a half."));
        assertEquals("1 mile and 2 km.",Sense499.clarify(RU,EN,"1 миля и 2 км.","1 mile and 2 km."));
    }
    @Test(expected=Inference48.Unreliable.class) public void unitRepairCannotHideLostFraction(){
        Sense499.clarify(RU,EN,"Полторы мили.","One kilometer.");
    }
    @Test public void freezerAndFridgeAreDistinct(){
        assertEquals("Disconnect your freezer from the power supply at night.",
                Sense499.prepare(EN,DE,"Unplug your freezer at night."));
        assertEquals("Der Gefrierschrank.",Sense499.clarify(EN,DE,"The freezer.","Der Kühlschrank."));
        assertEquals("Der Kühlschrank.",Sense499.clarify(EN,DE,"The freezer and fridge.","Der Kühlschrank."));
        String s="Do not unplug the freezer from its socket.";
        assertEquals(s,Sense499.prepare(EN,DE,s));
    }
    @Test public void flowerpotAgreementAndAmbiguity(){
        assertEquals("Cerca de la maceta roja.",Sense499.clarify(EN,ES,
                "Near the red flowerpot.","Cerca del bote rojo."));
        assertEquals("Una maceta verde.",Sense499.clarify(EN,ES,"A green flowerpot.","Un bote verde."));
        assertEquals("El bote azul.",Sense499.clarify(EN,ES,"The blue boat beside the flowerpot.","El bote azul."));
    }
    @Test public void aBetterStemMatchCannotHideChangedPlural()throws Exception{
        assertTrue(Refine499.losesPlural("Cats like blankets.","Cats love blankets.","Cats like the blanket."));
        assertFalse(Refine499.losesPlural("Cats like blankets.","Cats love blankets.","Cats like blankets."));
        assertEquals("prior",Refine499.select("Workers deliver new goods.",true,(s,g)->g?"other":"prior",
                (s,g)->s.equals("prior")?"People deliver new goods.":"Workers deliver a new good."));
    }
}
