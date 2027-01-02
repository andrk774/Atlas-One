package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class EverydayUsageTest {
    private static final String EN = "eng_Latn", RU = "rus_Cyrl";

    private static void check(String from, String source, String raw, String expected) {
        String to = RU.equals(from) ? EN : RU;
        String fixed = EverydayUsage.fix(from, to, source, raw);
        assertEquals(expected, fixed);
        assertEquals(fixed, EverydayUsage.fix(from, to, source, fixed));
    }

    private static void same(String from, String source, String raw) {
        check(from, source, raw, raw);
    }

    @Test public void estimateAndLunch() {
        check(RU, "Смету обсудим после обеда.", "We'll discuss the budget this afternoon.",
                "We'll discuss the cost estimate after lunch.");
        check(RU, "Обсудили смету утром.", "We discussed a budget this morning.",
                "We discussed a cost estimate this morning.");
        same(RU, "Обсудим бюджет и смету после обеда.", "We'll discuss our budget and the estimate this afternoon.");
        same(RU, "Днём обсудим смету.", "We'll discuss the estimate this afternoon.");
    }

    @Test public void collectingFootwear() {
        check(RU, "Я забрала твои ботинки из ремонта.", "I took your shoes from the repairs.",
                "I picked up your boots from the repair shop.");
        check(RU, "Мы забрали из ремонта ботинки.", "We got the boots from repairs.",
                "We picked up the boots from the repair shop.");
        same(RU, "Я взял твои туфли из ремонта.", "I took your shoes from the repairs.");
        same(RU, "Она забрала ботинки из ремонта.", "She took the boots from the shelf.");
    }

    @Test public void differenceInStops() {
        check(RU, "Давай выйдем на остановку раньше.", "Let's get to the stop early.",
                "Let's get off one stop early.");
        check(RU, "Они вышли на одну остановку раньше.", "They got to the bus stop earlier.",
                "They got off one stop earlier.");
        same(RU, "Мы вышли на остановку раньше обычного.", "We got to the stop earlier.");
        same(RU, "Придём на остановку раньше.", "We'll get to the stop early.");
    }

    @Test public void weightAndFruit() {
        check(EN, "We picked nearly six kilos of gooseberries.", "Мы собрали около шести килограммов гусяники.",
                "Мы собрали почти шесть килограммов крыжовника.");
        check(EN, "Almost eight kilograms of gooseberries!", "Около восьми килограммов крыжовника!",
                "Почти восемь килограммов крыжовника!");
        check(EN, "About five kilos of gooseberries.", "Около пяти килограммов гусяники.",
                "Около пяти килограммов крыжовника.");
        same(EN, "We picked nearly six kilos of cherries.", "Мы собрали около шести килограммов вишни.");
    }

    @Test public void workShift() {
        check(EN, "I can cover your Saturday shift.", "Я могу прикрыть твою смену в субботу.",
                "Я могу отработать твою смену в субботу.");
        check(EN, "Will you cover my night shift?", "Можешь прикрыть мою ночную смену?",
                "Можешь отработать мою ночную смену?");
        same(EN, "I can cover your team.", "Я могу прикрыть твою смену.");
    }

    @Test public void athleteAndWarmup() {
        check(EN, "Our goalkeeper hurt her wrist warming up before kickoff.",
                "Наш вратарь повредил ей запястье перед началом игры.",
                "Вратарь нашей команды повредила запястье на разминке перед началом игры.");
        check(EN, "Your goalie injured her wrist while warming up.", "Ваш вратарь ушиб себе запястье на разминке.",
                "Вратарь вашей команды ушибла запястье на разминке.");
        same(EN, "Our goalkeeper hurt her wrist in a collision.", "Наш вратарь повредил ей запястье в столкновении.");
        same(EN, "Our goalkeeper hurt his wrist warming up.", "Наш вратарь повредил запястье.");
    }

    @Test public void paintingObjects() {
        check(EN, "Wait while I paint the gate.", "Подожди, пока я рисую ворота.", "Подожди, пока я крашу ворота.");
        check(EN, "They are painting our fence.", "Они рисуют забор.", "Они красят забор.");
        check(EN, "You paint the gate.", "Вы рисуете ворота.", "Вы красите ворота.");
        same(EN, "I paint the gate on canvas.", "Я рисую ворота на холсте.");
        same(EN, "I paint a fence.", "Я рисую ворота.");
        same(EN, "I draw the gate.", "Я рисую ворота.");
    }

    @Test public void guardrails() {
        same(EN, "I paint the gate. Do you?", "Я рисую ворота.");
        same(EN, "I paint the gate ATX463ZX", "Я рисую ворота.");
        same(EN, "I paint the gate.", "«Я рисую ворота.»");
        assertEquals("Я рисую ворота.", EverydayUsage.fix(EN, "ukr_Cyrl", "I paint the gate.", "Я рисую ворота."));
        assertEquals(null, EverydayUsage.fix(EN, RU, "I paint the gate.", null));
    }
}
