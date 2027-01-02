package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Roles413Test {
    private static final String EN = "eng_Latn", RU = "rus_Cyrl", DE = "deu_Latn";

    private static void check(String dst, String input, String raw, String expected) {
        String result = Roles413.correct(EN, dst, input, raw);
        assertEquals(input, expected, result);
        assertEquals(input, result, Roles413.correct(EN, dst, input, result));
    }

    @Test public void borrowerReturnsTheSameProperty() {
        check(RU, "You can borrow my camera as long as you bring it back on Friday.",
                "Можешь одолжить мой фотоаппарат, если привезешь его в пятницу.",
                "Можешь взять мой фотоаппарат, если вернёшь его в пятницу.");
        check(RU, "You may borrow my keys as long as you return them tonight.",
                "Можешь одолжить мои ключи, если вернешь их сегодня.",
                "Можешь взять мои ключи, если вернешь их сегодня.");
        check(RU, "You can borrow my car if you bring it back this evening.",
                "Можешь взять мою машину, если привезешь ее сегодня вечером.",
                "Можешь взять мою машину, если вернёшь ее сегодня вечером.");
        check(RU, "You can borrow our spare bike, provided that you bring it back tomorrow.",
                "Вы можете одолжить наш запасной велосипед, если завтра принесёте его.",
                "Вы можете взять наш запасной велосипед, если завтра вернёте его.");
    }

    @Test public void preserveOtherRolesAndConditions() {
        String raw = "Можешь одолжить мой велосипед, если привезёшь его в пятницу.";
        for (String s : new String[]{"You can lend my bike if you bring it back on Friday.",
                "You can borrow my bike if you bring it on Friday.",
                "You can borrow my bike if you do not bring it back on Friday.",
                "You can borrow our bike if you return it on Friday.",
                "You can borrow my bikes if you return them on Friday.",
                "I can lend you my bike if you bring it back on Friday.",
                "You can borrow my bike if she brings it back on Friday."})
            check(RU, s, raw, raw);
        String s = "You can borrow my bike if you bring it back on Friday.";
        for (String t : new String[]{"Можешь взять мой велосипед, если вернёшь его в пятницу.",
                "Можешь одолжить ему мой велосипед, если привезёшь его в пятницу.",
                "Можешь одолжить мой велосипед, если не привезёшь его в пятницу.",
                "Можешь одолжить мой велосипед, если привезёшь её в пятницу.",
                "Можешь одолжить мой велосипед, если она привезёт его в пятницу."})
            check(RU, s, t, t);
    }

    @Test public void matchReflexiveToGermanSubject() {
        check(DE, "Can you explain how to connect to the network?",
                "Können Sie erklären, wie ich mit dem Netzwerk verbinden kann?",
                "Können Sie erklären, wie ich mich mit dem Netzwerk verbinden kann?");
        check(DE, "How can we connect to the Wi-Fi?",
                "Wie können wir mit dem WLAN verbinden?", "Wie können wir uns mit dem WLAN verbinden?");
        check(DE, "Show me how to connect to WiFi.",
                "Zeig mir, wie man mit dem Wi-Fi verbinden kann.",
                "Zeig mir, wie man sich mit dem Wi-Fi verbinden kann.");
        check(DE, "Do you know how I can connect to this server?",
                "Weißt du, wie ich mit diesem Server verbinden kann?",
                "Weißt du, wie ich mich mit diesem Server verbinden kann?");
    }

    @Test public void leaveTransitiveAndAlreadyCorrectConnectionsAlone() {
        String raw = "Wie kann ich mit dem Internet verbinden?";
        for (String s : new String[]{"How can I connect my phone to the Internet?",
                "How can I connect to the server?", "How can we connect to the Internet?",
                "How can I reconnect to the Internet?", "Look. How can I connect to the Internet?",
                "ATX461ZX how to connect to the Internet?", "«How can I connect to the Internet?»"})
            check(DE, s, raw, raw);
        String s = "How can I connect to the Internet?";
        for (String t : new String[]{"Wie kann ich mich mit dem Internet verbinden?",
                "Wie kann ich das Telefon mit dem Internet verbinden?",
                "Wie kann ich mit dem Internet etwas verbinden?",
                "Wie kann ich eine Internetverbindung herstellen?",
                "Wie kann ich mit dem Internet verbinden? Danke!"})
            check(DE, s, t, t);
        assertEquals(raw, Roles413.correct(RU, DE, s, raw));
        assertEquals(raw, Roles413.correct(EN, "fra_Latn", s, raw));
    }
}
