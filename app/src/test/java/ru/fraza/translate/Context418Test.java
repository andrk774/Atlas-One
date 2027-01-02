package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class Context418Test {
    private static void check(String ru, String en, String expected) {
        String fixed = Context418.fix(ru, en);
        assertEquals(expected, fixed);
        assertEquals(fixed, Context418.fix(ru, fixed));
    }

    private static void same(String ru, String en) {
        check(ru, en, en);
    }

    @Test public void unqualifiedFirstAidItem() {
        check("Когда дойдёшь до аптеки, купи мне пластырь.",
                "When you get to the pharmacy, buy me a patch.",
                "When you get to the pharmacy, buy me an adhesive bandage.");
        check("Купите нам один пластырь в аптеке!", "Get us one patch at the pharmacy!",
                "Get us one adhesive bandage at the pharmacy!");
        check("В аптеке возьми лейкопластырь.", "Pick up a patch at the pharmacy.",
                "Pick up an adhesive bandage at the pharmacy.");
        same("В аптеке купи никотиновый пластырь.", "Buy a patch at the pharmacy.");
        same("Купи пластырь от боли в аптеке.", "Get a patch at the pharmacy.");
        same("Купи пластырь.", "Buy a patch.");
        same("Купи пластырь в аптеке.", "Buy an adhesive bandage at the pharmacy.");
        same("В аптеке купи пластырь и запасной пластырь.", "Buy a patch and a spare patch.");
    }

    @Test public void recurringLeak() {
        check("У нас опять капает из крана на кухне.", "We have another tap dripping in the kitchen.",
                "Our tap in the kitchen is dripping again.");
        check("В ванной кран снова течёт.", "Another faucet is leaking in the bathroom.",
                "The faucet in the bathroom is leaking again.");
        check("У меня из крана вновь капает.", "I’ve got another tap dripping.",
                "My tap is dripping again.");
        same("У нас другой кран опять течёт.", "We have another tap leaking.");
        same("Кран опять течёт?", "Another tap is leaking?");
        same("У нас течёт ещё один кран.", "We have another tap leaking.");
        same("Кран снова капает.", "The tap is dripping again.");
        same("Кран снова капает.", "Another tap is dripping again.");
    }

    @Test public void transportInsteadOfEnergy() {
        check("Давайте выйдем пораньше, иначе опоздаем на электричку.",
                "Let's get out early, or we'll be late for power again.",
                "Let's leave a little earlier, or we'll miss the commuter train again.");
        check("Он опоздал на электричку вчера.", "He was late for electricity yesterday.",
                "He missed the commuter train yesterday.");
        check("Ты опоздаешь на электричку!", "You’ll be late for the power!",
                "You’ll miss the commuter train!");
        same("Опоздаем на электричку.", "We'll miss the train.");
        same("Опоздаем на поезд.", "We'll be late for power.");
        same("Мы опоздали на электричку из-за отключения электричества.", "We were late for power.");
        same("Мы опоздали на электричку.", "We were late for power training.");
    }

    @Test public void comparativeWithMatchingExperiencer() {
        check("Мне больше понравился тот шарф, который ты выбрал.", "I liked the scarf you picked.",
                "I preferred the scarf you picked.");
        check("Ей больше понравилась первая пара.", "She liked the first pair.",
                "She preferred the first pair.");
        check("Нам больше понравились эти кресла.", "We liked these chairs.", "We preferred these chairs.");
        same("Мне очень понравился тот шарф.", "I liked the scarf.");
        same("Мне больше понравился тот шарф.", "I liked the scarf better.");
        same("Им больше понравились те стулья.", "We liked those chairs.");
        same("Мне больше понравилось бы то платье.", "I liked that dress.");
        same("Ему понравилось больше двух книг.", "He liked the books.");
        same("Мне больше понравился этот фильм.", "I liked the film, but I liked the book too.");
    }

    @Test public void protectedAndMultipleSentences() {
        same("«Мне больше понравилась эта куртка».", "I liked the jacket.");
        same("Кран снова капает.", "Another ATX46123ZX tap is dripping.");
        same("Опоздаем на электричку.", "We'll be late for power. Hurry!");
        same("Кран снова капает.\nСтранно.", "Another tap is dripping.");
        same("В аптеке купи пластырь.", "Buy a patch at https://example.com.");
    }
}
