package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class Errands417Test {
    private static void check(String ru, String en, String expected) {
        String fixed = Errands417.fix(ru, en);
        assertEquals(expected, fixed);
        assertEquals(fixed, Errands417.fix(ru, fixed));
    }

    private static void same(String ru, String en) { check(ru, en, en); }

    @Test public void locationOrCommand() {
        check("Встретимся в парке, там потише.", "Let's meet in the park, keep it down.",
                "Let's meet in the park because it's quieter there.");
        check("Сядем у окна, здесь тише.", "Let's sit by the window, be quiet.",
                "Let's sit by the window because it's quieter here.");
        same("Эй, там потише!", "Hey, keep it down!");
        same("Поговорим, но потише.", "Let's talk, keep it down.");
        same("Давай встретимся у входа, там потише.", "Let's meet by the door, it's quieter there.");
    }

    @Test public void earliestCompletion() {
        check("Машину починят только к пятнице, придётся ждать.",
                "The car's only gonna be fixed by Friday, we'll have to wait.",
                "The car won't be fixed until Friday, we'll have to wait.");
        check("Заказы будут готовы лишь к среде.", "The orders will only be ready by Wednesday.",
                "The orders won't be ready until Wednesday.");
        same("Заказы будут готовы к среде.", "The orders will only be ready by Wednesday.");
        same("Заказы будут готовы только к среде.", "The orders will only be ready by Thursday.");
        same("Кран починят только к субботе.", "The faucet won't be fixed until Saturday.");
        same("Кран починят не только к субботе.", "The faucet will only be fixed by Saturday.");
    }

    @Test public void serviceOrder() {
        check("Можно мне кофе с собой и ещё одну такую булочку?",
                "Can I have a coffee with me and one more of these?",
                "Can I have a coffee to go and one more of these buns?");
        check("Нам чай с собой и еще один такой круассан.",
                "We'd like some tea to go and another one of those.",
                "We'd like some tea to go and another one of those croissants.");
        check("Можно мне латте с собой?", "Could I get a latte with me?", "Could I get a latte to go?");
        same("Можно мне взять чай с собой?", "Can I have tea with me?");
        same("Можно мне кофе с собой?", "Can I have tea with me?");
        same("Можно мне чай с собой и ещё одну такую булочку?",
                "Can I have tea to go and one more of these buns?");
        same("Можно мне чай с собой и ещё одну такую чашку?", "Can I have tea to go and one more of these?");
    }

    @Test public void remainingObligation() {
        check("Извини, мне ещё детей забирать.", "Sorry, I'm gonna have to pick up some more kids.",
                "Sorry, I still have to pick up the kids.");
        check("Ей еще нужно детей забрать из школы.", "She needs to collect more children from school.",
                "She still needs to collect the children from school.");
        same("Нам ещё двоих детей забирать.", "We have to pick up two more kids.");
        same("Мне нужно забрать ещё детей.", "I need to pick up some more kids.");
        same("Мне ещё детей забирать.", "I still have to pick up the kids.");
        same("Мне ещё детей забирать?", "I have to pick up more kids?");
    }

    @Test public void protectedContent() {
        same("«Сядем рядом, там тише».", "Let's sit nearby, keep it down.");
        same("Мне ещё детей забирать.", "ATX461ZX I have to pick up more kids.");
        same("Где чай? Можно мне чай с собой?", "Can I have tea with me?");
    }
}
