package ru.fraza.translate;

import static org.junit.Assert.*;
import org.junit.Test;

public class Instructions410Test {
    private static final String EN="eng_Latn",DE="deu_Latn",ES="spa_Latn",FR="fra_Latn";
    private static String apply(String src,String dst,String input,String out){
        String x=Instructions410.clarify(src,dst,input,out);
        assertEquals(x,Instructions410.clarify(src,dst,input,x));
        return x;
    }
    @Test public void distinguishLoweringHeatingFromSwitchingOff(){
        String off="Bitte schalten Sie die Heizung im Bad aus.";
        assertEquals("Bitte drehen Sie die Heizung im Bad herunter.",
                apply(EN,DE,"Please turn the heating down in the bathroom.",off));
        assertEquals("Drehe den Heizkörper herunter.",apply(EN,DE,
                "Turn down the radiator.","Schalte den Heizkörper ab."));
        for(String input:new String[]{"Please turn off the heating in the bathroom.",
                "Do not turn down the heating.","Turn down the heating and switch off the light.",
                "Turn down the music.","Turn the heating up."})assertEquals(input,off,apply(EN,DE,input,off));
        assertEquals(off,apply(DE,EN,"Turn down the heating.",off));
    }
    @Test public void distinguishTighteningFromExtraction(){
        assertEquals("Tighten the nuts on the bike.",apply(DE,EN,
                "Ziehen Sie die Muttern am Fahrrad nach.","Pull the nuts to the bike."));
        for(String s:new String[]{"Zieh die Schraube heraus.","Zieh die Schraube nicht nach.",
                "Zieh die Schraube aus dem Holz.","Zieh den Wagen nach."})
            assertEquals("Pull the screw.",apply(DE,EN,s,"Pull the screw."));
    }
    @Test public void preserveNegativeAirflowInstruction(){
        assertEquals("Do not cover the air inlet.",apply(ES,EN,
                "No cubras la entrada de aire.","Do not tap the air inlet."));
        assertEquals("Don't tap the air vent.",apply(ES,EN,
                "No golpees la rejilla de ventilación.","Don't tap the air vent."));
        assertEquals("Do not block the air inlet.",apply(ES,EN,
                "No tapes la entrada de aire.","Do not block the air inlet."));
    }
    @Test public void skipAmbiguousAndQuotedSpans(){
        String out="Pull the screw out.";
        assertEquals(out,apply(DE,EN,"Zieh die Schraube nach.",out));
        String words="Take the clamps from the toolbox.";
        assertEquals(words,apply(FR,EN,"Prends les pinces dans la boîte à outils “Bleue”.",words));
    }
    @Test public void pliersNeedToolContext(){
        assertEquals("Put the pliers in the toolbox.",apply(FR,EN,
                "Mets les pinces dans la caisse à outils.","Put the clamps in the toolbox."));
        assertEquals("Bring the clothespins.",apply(FR,EN,"Apporte les pinces à linge.","Bring the laundry pads."));
        for(String text:new String[]{"Range les pinces.","Les pinces de serrage sont dans la boîte à outils.",
                "Les pinces du crabe.","Dans la boîte à outils il y a des pinces et des serre-joints."})
            assertEquals("The clamps.",apply(FR,EN,text,"The clamps."));
    }
}
