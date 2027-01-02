package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Russian418Test {
    private static void check(String ru, String en, String expected) {
        String fixed = Russian418.fix(ru, en);
        assertEquals(expected, fixed);
        assertEquals(fixed, Russian418.fix(ru, fixed));
    }

    private static void same(String ru, String en) {
        check(ru, en, en);
    }

    @Test public void exitAtAStop() {
        check("Вы не помните, на какой станции мне нужно выйти?",
                "Don’t you remember which station I’m going to?",
                "Do you remember which station I should get off at?");
        check("Скажи, на какой остановке нам выходить.",
                "Tell me what bus stop we're going to.",
                "Tell me what bus stop we should get off at.");
        same("Ты знаешь, на какую остановку мы едем?", "Do you know which stop we're going to?");
        same("На какой остановке нам выходить?", "Which stop should we get off at?");
        same("Скажи, на какой остановке им выходить.", "Tell me what stop we're going to.");
        same("На какой станции мне выйти на работу?", "Which station I'm going to?");
    }

    @Test public void proposingATime() {
        check("Перенесем звонок на завтра, если вам удобно.",
                "Let's move the call to tomorrow if you're comfortable.",
                "Let's move the call to tomorrow, if that works for you.");
        check("Назначим нашу встречу на среду, если тебе так удобно?",
                "Shall we schedule our meeting for Wednesday, if you are comfortable?",
                "Shall we schedule our meeting for Wednesday, if that works for you?");
        same("Оставайтесь здесь, если вам удобно.", "Stay here if you're comfortable.");
        same("Перенесём урок на завтра, если тебе удобно сидеть здесь.",
                "Let's move the lesson to tomorrow if you're comfortable.");
        same("Назначим звонок на утро, если вам удобно.",
                "Let's schedule a call for the morning if you're comfortable with that.");
    }

    @Test public void residentOfAFloor() {
        check("Оставь посылку у соседа со второго этажа.",
                "Leave the parcel at the neighbour's second floor.",
                "Leave the parcel with the neighbour on the second floor.");
        check("Она оставила письмо у соседки с 12-го этажа.",
                "She left a letter with our neighbor’s 12th floor.",
                "She left a letter with our neighbor on the 12th floor.");
        same("Мы оставили велосипед на втором этаже у соседа.",
                "We left the bike at the neighbor's second floor.");
        same("Он оставил сумку у соседа с первого этажа.",
                "He left his bag with the neighbor on the first floor.");
    }

    @Test public void haircutRequest() {
        check("Мне челку покороче.", "I want a shorter check.", "I'd like my bangs a bit shorter.");
        check("Мне сегодня чёлку короче, пожалуйста.", "I'm gonna need a shorter check today, please.",
                "I'd like my bangs shorter today, please.");
        same("Мне чек покороче.", "I need a shorter check.");
        same("Не делайте мне чёлку покороче.", "I need a shorter check.");
        same("Мне чёлку покороче.", "I'd like my bangs a little shorter.");
        same("Мне чёлку покороче.", "I need a shorter check for ATX461ZX.");
        same("«Мне чёлку покороче».", "I need a shorter check.");
        same("Мне чёлку покороче.", "I need a shorter check. Thanks!");
        same(null, "I need a shorter check.");
    }
}
