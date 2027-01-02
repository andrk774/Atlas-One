package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Nuance418Test {
    private static String ru(String a, String b) { return Nuance418.fix("eng_Latn","rus_Cyrl",a,b); }
    private static String en(String a, String b) { return Nuance418.fix("deu_Latn","eng_Latn",a,b); }
    private static String de(String a, String b) { return Nuance418.fix("eng_Latn","deu_Latn",a,b); }

    @Test public void existingOutageAndPotentialFailure() {
        String raw="Сохрани файл, пока принтер не вышел из строя.";
        assertEquals("Сохрани файл, пока принтер не работает.", ru("Save the file while the printer is out of service.",raw));
        assertEquals(raw, ru("Save the file before the printer breaks down.",raw));
        assertEquals("Воспользуйтесь лестницей, пока лифт не работает.",
                ru("Please use the stairs while the elevator is broken.","Воспользуйтесь лестницей, пока лифт сломался."));
    }

    @Test public void bringOutAndShow() {
        String raw="Это платье показывает цвет ее глаз.";
        assertEquals("Это платье подчёркивает цвет ее глаз.",ru("This dress brings out the colour of her eyes.",raw));
        assertEquals(raw,ru("The photo shows the color of her eyes.",raw));
        assertEquals(raw,ru("The \u0060dress\u0060 brings out the color of her eyes.",raw));
    }

    @Test public void arrivalOrReturn() {
        String raw="We'll be back an hour later.";
        assertEquals("We'll be there an hour later.", en("Wir kommen eine Stunde später.",raw));
        assertEquals(raw, en("Wir kommen eine Stunde später zurück.",raw));
        assertEquals(raw, en("Wir kommen eine Stunde später wieder.",raw));
        assertEquals("I'll be there later.",en("Ich komme später.","I'll be back later."));
    }

    @Test public void arrivalByAircraftOrBoat() {
        String raw="Ruf mich an, sobald ihr anlandet.";
        assertEquals("Ruf mich an, sobald ihr landet.", de("Call me once you land.",raw));
        assertEquals(raw, de("Call from the beach once you land.",raw));
        assertEquals(raw, de("Call when you land the job.",raw));
    }
}
