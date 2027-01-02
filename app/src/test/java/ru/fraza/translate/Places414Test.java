package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Places414Test {
    private static void check(String source, String result, String expected) {
        assertEquals(source, expected, Places414.fix(source, result));
        assertEquals(source, expected, Places414.fix(source, expected));
    }

    private static void keep(String source, String result) {
        check(source, result, result);
    }

    @Test public void landmarksAreNotSellers() {
        check("Мы купили фрукты у метро.", "We bought fruit from the subway.",
                "We bought fruit near the subway station.");
        check("У станции метро я покупаю кофе.", "I buy coffee from the metro station.",
                "I buy coffee near the metro station.");
        check("Она купила цветы у вокзала.", "She bought flowers from the train station.",
                "She bought flowers near the train station.");
        check("Он покупает чай у автобусной остановки.", "He buys tea from the bus stop.",
                "He buys tea near the bus stop.");
    }

    @Test public void preserveVendorsAndDepartures() {
        keep("Я купил проездной у метро.", "I bought a pass from the subway.");
        keep("Я купил кофе у продавца у метро.", "I bought coffee from the subway.");
        keep("Я покупаю кофе у метро.", "I buy coffee from the subway kiosk.");
        keep("Она идёт от метро.", "She's walking from the subway.");
        keep("Я купил воду у метро.", "I bought water from the bus stop.");
        keep("Я купил воду у метро.", "I bought water near the metro.");
    }

    @Test public void impersonalChargingQuestions() {
        check("Скажите, где тут можно зарядить телефон?",
                "Could you tell me where you can charge the phone here?",
                "Could you tell me where I can charge my phone around here?");
        check("Где можно подзарядить ноутбук?", "Where can you recharge the laptop?",
                "Where can I recharge my laptop?");
    }

    @Test public void preserveExplicitOwnersAndOtherQuestions() {
        keep("Где можно зарядить твой телефон?", "Where can you charge the phone?");
        keep("Где вы можете зарядить телефон?", "Where can you charge the phone?");
        keep("Где можно зарядить планшет?", "Where can you charge their tablet?");
        keep("Где можно зарядить телефон?", "Where can I charge my phone?");
        keep("Он спросил, где можно зарядить телефон.", "He asked where you can charge the phone.");
    }
}
