package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Requests417Test {
    private static void check(String en, String ru, String expected) {
        String got = Requests417.fix(en, ru);
        assertEquals(en, expected, got);
        assertEquals(en, got, Requests417.fix(en, got));
    }

    private static void keep(String en, String ru) { check(en, ru, ru); }

    @Test public void volume() {
        check("Can you turn the music down a bit while I'm on the phone?",
                "Можешь выключить музыку немного, пока я говорю по телефону?",
                "Можешь немного убавить музыку, пока я говорю по телефону?");
        check("Turn down the radio.", "Выключи радио.", "Убавь радио.");
        check("Turn the volume down!", "Выключите звук!", "Убавьте звук!");
        check("She turned down the music.", "Она выключила музыку.", "Она убавила музыку.");
        keep("Turn off the music.", "Выключи музыку.");
        keep("Turn down the music and turn off the radio.", "Выключи радио.");
        keep("Turn down the music.", "Выключи радио.");
        keep("Turn down the music.", "Сделай музыку тише.");
    }

    @Test public void partySize() {
        check("Did you manage to get a table for six?", "Тебе удалось достать столик на шесть?",
                "Тебе удалось найти столик на шестерых?");
        check("A table for 2, please.", "Столик на два, пожалуйста.", "Столик на двоих, пожалуйста.");
        check("Book a table for four at seven.", "Закажи столик на 4 в семь.", "Закажи столик на четверых в семь.");
        keep("A table for six o'clock.", "Столик на шесть.");
        keep("A table for six hours.", "Столик на шесть.");
        keep("A table for six.", "Столик на шесть часов.");
        keep("A table for six.", "Столик на шесть человек.");
        keep("A table for six.", "Столик на пять.");
    }

    @Test public void weather() {
        check("Let's wait until the rain lets up before we head out.",
                "Давай подождем, пока дождь не поднимется, прежде чем мы выйдем.",
                "Давай подождем, пока дождь не утихнет, прежде чем мы выйдем.");
        check("The rain finally let up.", "Дождь наконец поднялся.", "Дождь наконец утих.");
        keep("The rain gets worse.", "Дождь поднимется.");
        keep("The rain lets up.", "Ветер поднимется.");
        keep("The rain lets up.", "Дождь стихает.");
    }

    @Test public void delivery() {
        check("I'll drop off your jacket on my way to work tomorrow.",
                "Я привезу твою куртку по пути на работу завтра.", "Я завтра завезу твою куртку по пути на работу.");
        check("I’ll drop off the books on my way home tomorrow!",
                "Я привезу книги по дороге домой завтра!", "Я завтра завезу книги по дороге домой!");
        keep("I'll bring the books on my way home tomorrow.", "Я привезу книги по дороге домой завтра.");
        keep("I'll drop off the books on my way home tomorrow.", "Я привезу книги по дороге домой сегодня.");
    }

    @Test public void protectedText() {
        keep("Turn the music down. Stop!", "Выключи музыку.");
        keep("Turn down the music.", "«Выключи музыку».");
        keep("Turn down the music ATX469ZX.", "Выключи музыку.");
    }
}
