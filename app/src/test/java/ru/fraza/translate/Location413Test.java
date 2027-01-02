package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Location413Test {
    private String english(String in, String out) {
        return Location413.correct("deu_Latn", "eng_Latn", in, out);
    }

    @Test public void placesBeforeDuration() {
        String s = "Wissen Sie, ob man hier seinen Wagen über Nacht stehen lassen darf?";
        String answer = english(s, "Do you know whether you're allowed to leave your car overnight?");
        assertEquals("Do you know whether you're allowed to leave your car here overnight?", answer);
        assertEquals(answer, english(s,answer));
        assertEquals("Can I leave my suitcase there until tomorrow?",
                english("Kann ich meinen Koffer dort bis morgen lassen?",
                        "Can I leave my suitcase until tomorrow?"));
    }

    @Test public void noObject() {
        assertEquals("May we park here?", english("Dürfen wir hier parken?", "May we park?"));
        assertEquals("Can you swim there?", english("Kann man dort schwimmen?", "Can you swim?"));
        assertEquals("Is it okay to camp here overnight?",
                english("Darf man hier über Nacht zelten?", "Is it okay to camp overnight?"));
    }

    @Test public void unrelatedOrAlreadyLocalized() {
        String t = "May I park?";
        for (String s : new String[]{"Darf ich parken?", "Darf ich hier nicht parken?",
                "Darf ich hier und dort parken?", "Darf ich hier warten?", "Darf ich hier parken? Warum?",
                "Darf ich hier bei der Bank parken?", "Darf ich \"hier\" parken?"}) assertEquals(t,english(s,t));
        for (String x : new String[]{"May I park here?", "May I park there?", "May I not park?",
                "May I park outside?", "May I park a bike?", "May I wait?"}) {
            assertEquals(x,english("Darf ich hier parken?",x));
        }
        assertEquals(t, Location413.correct("eng_Latn","deu_Latn","Darf ich hier parken?",t));
    }
}
