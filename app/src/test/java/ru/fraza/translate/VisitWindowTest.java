package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class VisitWindowTest {
    private static String fr(String src,String dst) {
        return VisitWindow.reconcile("eng_Latn","fra_Latn",src,dst);
    }

    @Test public void spokenHoursSurviveTheQuantityCheck() {
        String s="My cousin will arrive between three and five tomorrow.";
        String out=fr(s,"Mon cousin arrivera demain entre 3 et 5 heures.");
        assertEquals("Mon cousin arrivera demain entre trois et cinq heures.",out);
        assertFalse(Inference48.distorted(s,out));
        assertEquals("Entre onze et une heure.",fr("Call between eleven and one.","Entre 11 h et 1 h."));
        assertEquals("On passera entre huit et dix heures.",fr("We'll come by sometime between eight and ten.",
                "On passera entre 8 et 10."));
    }

    @Test public void mismatchesAreNotHidden() {
        String s="Please drop by between three and five.";
        for(String wrong: new String[]{"Entre 3 et 6.","Entre 5 et 3.","Entre 3 et 5.5.","Entre 3 et 5 minutes.",
                "Entre 3 et 5. Entre 3 et 5.","Entre 3 et 5 h 15.","Entre 3 et 5 heures. 45 €."})
            assertTrue(wrong,Inference48.distorted(s,fr(s,wrong)));
    }
    @Test public void leaveCountsAndOtherRoutesAlone() {
        String out="Entre 3 et 5.";
        assertEquals(out,fr("Allow between three and five days.",out));
        assertEquals(out,fr("Call between three and five people.",out));
        assertEquals(out,fr("Arrive between 3 and 5.",out));
        assertEquals(out,VisitWindow.reconcile("eng_Latn","spa_Latn","Call between three and five.",out));
    }
}
