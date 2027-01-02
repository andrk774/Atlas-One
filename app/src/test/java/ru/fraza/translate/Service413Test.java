package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Service413Test {
    private static final String EN = "eng_Latn", RU = "rus_Cyrl";

    private static void check(String input, String original, String expected) {
        String result = Service413.correct(EN, RU, input, original);
        assertEquals(input, expected, result);
        assertEquals(input, result, Service413.correct(EN, RU, input, result));
        assertEquals(input, original, Service413.correct("deu_Latn", RU, input, original));
        assertEquals(input, original, Service413.correct(EN, "ukr_Cyrl", input, original));
    }

    @Test public void rinseFood() {
        check("Please rinse the grapes before you put them in the bowl.",
                "Пожалуйста, омойте виноград перед тем, как положить его в миску.",
                "Пожалуйста, промойте виноград перед тем, как положить его в миску.");
        check("Rinse the apples!", "Омой яблоки!", "Промой яблоки!");
        check("Rinse rice with water.", "Омойте рис водой.", "Промойте рис водой.");
        String t = "Омой яблоки!";
        for (String s : new String[]{"Do not rinse the apples!", "Rinse the grapes!", "Rinse the apples! Go!"})
            check(s, t, t);
        check("Rinse the apples!", "Сполосни яблоки!", "Сполосни яблоки!");
    }

    @Test public void nightlyCharge() {
        String s = "How much do you charge for a single room per night?";
        String t = "Сколько ты платишь за одну комнату в ночь?";
        check(s, t, "Сколько вы берёте за ночь в одноместном номере?");
        check("How much do you charge for a double room a night?",
                "Сколько вы платите за двухместный номер за ночь?",
                "Сколько вы берёте за ночь в двухместном номере?");
        for (String other : new String[]{"How much do you pay for a single room per night?",
                "How much do they charge for a single room per night?",
                "How much do you charge for a single room per week?",
                "How much do you charge for two single rooms per night?"}) check(other, t, t);
        for (String other : new String[]{"Сколько я плачу за одну комнату в ночь?",
                "Сколько ты платишь за одну комнату в месяц?", "Сколько вы платите за двухместный номер в ночь?",
                "Сколько стоит одноместный номер за ночь?"}) check(s, other, other);
    }

    @Test public void restoreMissingDistance() {
        String t = "Мы вышли из метро слишком рано.";
        String s = "We got off the subway one stop too early.";
        check(s, t, "Мы вышли из метро на одну остановку раньше, чем нужно.");
        check("They got off the bus two stops too late!", "Они вышли из автобуса слишком поздно!",
                "Они вышли из автобуса на две остановки позже, чем нужно!");
        check("I got off the tram 5 stops too early.", "Я вышла из трамвая слишком рано.",
                "Я вышла из трамвая на пять остановок раньше, чем нужно.");
        for (String other : new String[]{"They got off the metro one stop too early.",
                "We got off the subway two minutes too early.", "We got off the subway one stop too late.",
                "We got off the tram one stop too early.", "We got off the subway too early.",
                "We got off the subway 1.5 stops too early."}) check(other, t, t);
        for (String other : new String[]{"Мы вышли из метро на остановку раньше.",
                "Мы вышли из метро на две остановки слишком рано.", "Мы не вышли из метро слишком рано."})
            check(s, other, other);
    }

    @Test public void pronounAgreement() {
        String t = "Если ребенок начнет плакать, попробуй петь ей.";
        String s = "If the baby starts crying, try singing to her.";
        check(s, t, "Если малышка начнет плакать, попробуй спеть ей.");
        check("When the baby cries, try talking to her.", "Когда малыш плачет, попробуйте поговорить с ней.",
                "Когда малышка плачет, попробуйте поговорить с ней.");
        for (String other : new String[]{"If the baby starts crying, try singing to him.",
                "If the baby starts crying, try singing to her mother.", "If the baby starts crying, try talking to her.",
                "When the baby starts crying, try singing to her."}) check(other, t, t);
        for (String other : new String[]{"Если ребенок начнет плакать, попробуй петь ему.",
                "Если ребенок начнет плакать, не пробуй петь ей."}) check(s, other, other);
    }
}
