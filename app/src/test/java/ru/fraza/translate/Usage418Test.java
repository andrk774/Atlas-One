package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Usage418Test {
    private static final String EN = "eng_Latn", RU = "rus_Cyrl", DE = "deu_Latn";

    private static void check(String from, String to, String source, String result, String expected) {
        String actual = Usage418.fix(from, to, source, result);
        assertEquals(expected, actual);
        assertEquals(actual, Usage418.fix(from, to, source, actual));
    }

    private static void same(String from, String to, String source, String result) {
        check(from, to, source, result, result);
    }

    @Test public void proximityToWork() {
        check(EN, RU, "My sister finally found a place close to work.",
                "Моя сестра наконец-то нашла близкое место для работы.",
                "Моя сестра наконец-то нашла жильё рядом с работой.");
        check(EN, RU, "They rented a new place near work yesterday.",
                "Они сняли новое место для работы вчера.", "Они сняли новое жильё рядом с работой вчера.");
        check(EN, RU, "Can you find a place to live not far from work?",
                "Можешь найти место для работы?", "Можешь найти жильё рядом с работой?");
        check(EN, RU, "He didn't find a place near work.",
                "Он не нашёл место для работы.", "Он не нашёл жильё рядом с работой.");
    }

    @Test public void activitiesAndAlreadyCorrectHousing() {
        String ru = "Она нашла место для работы.";
        same(EN, RU, "She found a place to work.", ru);
        same(EN, RU, "She found a place close to work for lunch.", ru);
        same(EN, RU, "She found a place near work to park.", ru);
        same(EN, RU, "For our business she found a place near work.", ru);
        same(EN, RU, "She found a place near work.", "Она нашла квартиру недалеко от работы.");
        same(EN, RU, "She found a place near work.", "Она нашла место для работы с клиентами.");
    }

    @Test public void printOrUsePhone() {
        check(EN, RU, "Do I need to print the tickets or is my phone enough?",
                "Мне нужно напечатать билеты или мой телефон достаточно?",
                "Мне нужно распечатать билеты или достаточно моего телефона?");
        check(EN, RU, "Should we print out our tickets, or is our phone enough?",
                "Нам нужно распечатать наши билеты, или наш телефон достаточно?",
                "Нам нужно распечатать наши билеты, или достаточно нашего телефона?");
        check(EN, RU, "Print a ticket or is your mobile phone enough?",
                "Напечатать билет или ваш телефон достаточно?",
                "Распечатать билет или достаточно вашего телефона?");
        check(EN, RU, "Should I print this ticket or is her phone enough?",
                "Распечатать этот билет или её телефон достаточно?",
                "Распечатать этот билет или достаточно её телефона?");
    }

    @Test public void otherMeaningsOfEnough() {
        String ru = "Напечатать билет или мой телефон достаточно?";
        same(EN, RU, "Print the ticket or is my phone enough to pay?", ru);
        same(EN, RU, "Print the ticket or is your phone enough?", ru);
        same(EN, RU, "Print the tickets or is my phone enough?", ru);
        same(EN, RU, "Print the file or is my phone enough?", ru);
        same(EN, RU, "Print the ticket or is my phone enough?",
                "Напечатать билет или мой телефон достаточно мощный?");
        same(EN, RU, "Print the ticket or is my phone enough?",
                "Распечатать билет или достаточно показать его на телефоне?");
    }

    @Test public void drinks() {
        check(DE, EN, "Ich hätte gern noch ein Glas Wasser ohne Kohlensäure.",
                "I'd like another glass of water without carbonic acid.",
                "I'd like another glass of still water.");
        check(DE, EN, "Zwei Flaschen Mineralwasser ohne Kohlensäure, bitte!",
                "Two bottles of mineral water without carbonic acid, please!",
                "Two bottles of still mineral water, please!");
        check(DE, EN, "Wasser ohne Kohlensäure, bitte.", "Water without carbonic acid, please.",
                "Still water, please.");
    }

    @Test public void chemistryAndOtherDrinks() {
        String en = "I'd like water without carbonic acid.";
        same(DE, EN, "Ich hätte gern Wasser ohne Kohlensäure für ein Experiment.", en);
        same(DE, EN, "Bitte analysieren Sie das Wasser ohne Kohlensäure.", en);
        same(DE, EN, "Wasser ohne Kohlensäure reagiert anders.", en);
        same(DE, EN, "Ich hätte gern Wasser mit Kohlensäure.", en);
        same(DE, EN, "Ich hätte gern Saft ohne Kohlensäure.", en);
        same(DE, EN, "Ich hätte gern Wasser ohne Kohlensäure.", "I'd like still water.");
        same(DE, EN, "Ich hätte gern Wasser ohne Kohlensäure.", "I'd like still water without carbonic acid.");
        same(DE, EN, "Wasser ohne Kohlensäure, bitte.", "Distilled water without carbonic acid, please.");
    }

    @Test public void protectedAndWrongDirection() {
        String en = "We found a place near work.", ru = "Мы нашли место для работы.";
        same(EN, RU, "«We found a place near work.»", ru);
        same(EN, RU, "ATX467ZX " + en, ru);
        same(EN, RU, en, ru + " Потом уехали.");
        same(DE, RU, en, ru);
        same(EN, DE, en, ru);
        same(EN, EN, "Wasser ohne Kohlensäure, bitte.", "Water without carbonic acid, please.");
        same(EN, RU, null, ru);
    }
}
