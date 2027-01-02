package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Requests416Test {
    private static void check(String source, String result, String expected) {
        String actual = Requests416.fix(source, result);
        assertEquals(source, expected, actual);
        assertEquals(source, actual, Requests416.fix(source, actual));
    }

    private static void keep(String source, String result) {
        check(source, result, result);
    }

    @Test public void preserveTheOrderAndDistinguishDrinkFromContainer() {
        check("Можно мне кофе с собой и ещё один стаканчик?",
                "Can I have some coffee and another drink?",
                "Can I have some coffee to go and an extra cup?");
        check("Дайте мне чай навынос и еще один стаканчик, пожалуйста.",
                "Give me some tea and another drink, please.",
                "Give me some tea to go and an extra cup, please.");
        check("Можно мне кофе с собой и ещё один пустой стакан?",
                "Can I have some coffee and another empty glass?",
                "Can I have some coffee to go and another empty glass?");
        check("Можно мне латте навынос и ещё один стаканчик?",
                "Can I get a latte to go and another drink?",
                "Can I get a latte to go and an extra cup?");
    }

    @Test public void keepAmbiguousOrAlreadyCorrectOrders() {
        keep("Можно кофе с собой и ещё один напиток?", "Can I have coffee and another drink?");
        keep("Можно кофе с собой и ещё один стаканчик сока?", "Can I get coffee and another drink?");
        keep("Взял кофе с собой и ещё один стаканчик.", "I took coffee and another drink.");
        keep("Можно чай с собой и ещё один стаканчик?", "Can I have coffee and another drink?");
        keep("Можно кофе с собой и ещё один стаканчик?", "Can I get a takeaway coffee and an extra cup?");
    }

    @Test public void repeatedLeakIsAnEvent() {
        check("В квартире над нами опять потекла труба.",
                "There was another pipe in the apartment above us.",
                "A pipe started leaking again in the apartment above us.");
        check("Вчера на кухне труба снова протекла!",
                "Yesterday there was another pipe in the kitchen!",
                "Yesterday a pipe started leaking again in the kitchen!");
        check("Опять начал протекать кран в ванной.", "There was another faucet in the bathroom.",
                "A faucet started leaking again in the bathroom.");
        keep("В подвале опять потекла труба.", "The pipe in the basement leaked again.");
        keep("В подвале потекла ещё одна труба.", "There was another pipe in the basement.");
        keep("Если опять потекла труба, позвони.", "There was another pipe in the kitchen.");
        keep("Снова потекла труба.", "There was another pipe fitting.");
        keep("Труба снова не потекла.", "There was another pipe.");
    }

    @Test public void moveToADayButKeepDurationsAndExistingBookings() {
        check("Я записан на среду, но хотел бы перенести приём на пятницу.",
                "I'm booked for Wednesday, but I'd like to postpone the appointment for Friday.",
                "I'm booked for Wednesday, but I'd like to postpone the appointment to Friday.");
        check("Можно перенести встречу на вторник?", "Can we postpone our meeting for Tuesday?",
                "Can we postpone our meeting to Tuesday?");
        keep("Можно перенести встречу на неделю?", "Can we postpone our meeting for a week?");
        keep("Хочу перенести пятничный приём.", "I want to postpone the appointment for Friday.");
        keep("Перенести приём на субботу?", "Postpone the appointment for Friday?");
        keep("Перенести приём на субботу?", "Postpone the appointment for Saturday at ATX461ZX?");
        keep("Он сказал «перенести приём на субботу».", "He said to postpone the appointment for Saturday.");
    }
}
