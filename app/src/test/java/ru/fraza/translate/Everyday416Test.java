package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Everyday416Test {
    private static void check(String source, String result, String expected) {
        String actual = Everyday416.fix(source, result);
        assertEquals(source, expected, actual);
        assertEquals(source, actual, Everyday416.fix(source, actual));
    }

    private static void keep(String source, String result) {
        check(source, result, result);
    }

    @Test public void agreeWithPluralIngredients() {
        check("В этом супе есть орехи или молочные продукты?",
                "Is there any nuts or dairy in this soup?", "Are there any nuts or dairy in this soup?");
        check("В салате есть яйца?", "Is there eggs in the salad?", "Are there eggs in the salad?");
        check("Скажите, в печенье есть следы арахиса?", "Excuse me, is there any traces of peanuts in the cookies?",
                "Excuse me, are there any traces of peanuts in the cookies?");
        check("В этом соусе не было грибов?", "Wasn’t there any mushrooms in this sauce?",
                "Weren’t there any mushrooms in this sauce?");
        check("В составе нет молочных продуктов?", "Is there no dairy products in it?",
                "Are there no dairy products in it?");
        check("В каше есть семечки?", "IS THERE ANY SEEDS IN THE PORRIDGE?",
                "ARE THERE ANY SEEDS IN THE PORRIDGE?");
    }

    @Test public void leaveMassNounsAndOtherHeadsAlone() {
        keep("В супе есть молоко или орехи?", "Is there any milk or nuts in the soup?");
        keep("В нём есть ореховое масло?", "Is there any nut butter in it?");
        keep("В салате есть орехи?", "Is there a handful of nuts in the salad?");
        keep("Есть ли здесь орехи?", "Are there any nuts here?");
        keep("Есть ли здесь орехи?", "Is there any nuts-and-seeds mix here?");
        keep("Здесь есть яйца Бенедикт?", "Is there any eggs Benedict on the menu?");
        keep("В коробке есть гайки?", "Is there any nuts in the box?");
        keep("В супе есть орехи?", "Does this soup contain nuts?");
    }

    @Test public void waterPlantsAndKeepInflection() {
        check("Ты не мог бы полить цветы, пока я в отпуске?",
                "Could you pour the flowers while I'm on vacation?",
                "Could you water the flowers while I'm on vacation?");
        check("Полейте мои комнатные растения завтра!", "Pour my houseplants tomorrow!",
                "Water my houseplants tomorrow!");
        check("Я не полила розы вчера.", "I didn't pour the roses yesterday.",
                "I didn't water the roses yesterday.");
        check("Дедушка поливает эти цветы утром.", "Grandpa pours these flowers in the morning.",
                "Grandpa waters these flowers in the morning.");
        check("Мы поливали рассаду.", "We were pouring the seedlings.", "We were watering the seedlings.");
        check("Полил цветок и налил чай.", "I poured the flower and poured tea.",
                "I watered the flower and poured tea.");
        check("Не поливай это растение!", "Don't pour this plant!", "Don't water this plant!");
        check("Полей, пожалуйста, наши цветы на балконе.", "Please pour our flowers on the balcony.",
                "Please water our flowers on the balcony.");
        check("Налей воду в вазу, а потом полей орхидеи.", "Pour water into the vase, then pour the orchids.",
                "Pour water into the vase, then water the orchids.");
    }

    @Test public void distinguishWateringFromLiteralPouring() {
        keep("Полей цветы.", "Water the flowers.");
        keep("Полей растения.", "Pour water on the plants.");
        keep("Полей торт шоколадом.", "Pour chocolate over the cake.");
        keep("Налей воду в вазу с цветами.", "Pour water into the vase with flowers.");
        keep("Высыпь цветы в вазу.", "Pour the flowers into the vase.");
        keep("Полей цветы.", "Pour the flower water into the pot.");
        keep("Полей растение.", "Pour the plant food slowly.");
        keep("Полей цветы сиропом.", "Pour the flowers with syrup.");
        keep("Полить соусом, украсить цветами.", "Pour the flowers on top.");
    }

    @Test public void leaveLiteralsAndUnalignedSpansAlone() {
        keep("Он сказал «полей цветы».", "He said, “Pour the flowers.”");
        keep("Полей цветы.", "Pour the flowers at ATX4622ZX.");
        keep("Полей цветы. Потом уходи.", "Pour the flowers. Then go.");
        keep("Полей цветы.", "Pour the flowers and pour the plants.");
    }
}
