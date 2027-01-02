package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Slavic413Test {
    private static final String RU = "rus_Cyrl", EN = "eng_Latn";

    private static void check(String src, String dst, String input, String out, String expected) {
        String result = Slavic413.correct(src, dst, input, out);
        assertEquals(input, expected, result);
        assertEquals(input, result, Slavic413.correct(src, dst, input, result));
    }

    @Test public void kindAndIntensity() {
        check(RU, EN, "Как думаешь, папе понравится такая книга?",
            "Do you think Dad would like that book?", "Do you think Dad would like that kind of book?");
        check(RU, EN, "Как думаешь, папе понравится такой торт?",
            "Do you think dad's going to like this cake", "Do you think Dad will like this kind of cake");
        check(RU, EN, "Как ты думаешь, дедушке понравится такой подарок?",
            "Do you think grandpa's gonna love this gift?", "Do you think Grandpa will like this kind of gift?");
        check(RU, EN, "Как вы думаете, понравится ли маме такая книга?",
            "Do you think that mum’ll love this book?", "Do you think that Mum will like this kind of book?");
        check(RU, EN, "Думаешь, ей понравится такое платье?",
            "Do you think she would like this dress?", "Do you think she would like this kind of dress?");
        check(RU, EN, "Как думаешь, им понравится такой фильм?",
            "Do you think they are going to love this movie?", "Do you think they will like this kind of movie?");
    }

    @Test public void leaveSpecificGiftsAndStrongReactions() {
        String out = "Do you think granny’s gonna love this present?";
        for (String input : new String[]{"Как думаешь, бабушке понравится этот подарок?",
                "Как думаешь, бабушке очень понравится такой подарок?",
                "Как думаешь, бабушке не понравится такой подарок?",
                "Как думаешь, ему понравится такой подарок?",
                "Как думаешь, бабушке понравится такой фильм?"})
            check(RU, EN, input, out, out);
    }

    @Test public void cardinalEndings() {
        check(EN, RU, "How much milk do I need for fourteen pancakes?",
            "Сколько молока нужно на четырнадцать блинчек?", "Сколько молока нужно на четырнадцать блинчиков?");
        check(EN, RU, "I bought two muffins.", "Я купила два маффинов.", "Я купила два маффина.");
        check(EN, RU, "We need to make one donut.", "Нужно сделать один пончика.", "Нужно сделать один пончик.");
        check(EN, RU, "I bought twelve doughnuts!", "Я купил 12 пончик!", "Я купил 12 пончиков!");
        check(EN, RU, "I want 21 pancakes", "Я хочу 21 блинчика", "Я хочу 21 блинчик");
        check(EN, RU, "Buy 22 pancakes.", "Купить 22 блинов.", "Купить 22 блина.");
        check(EN, RU, "I ate 113 pancakes!", "Я съел 113 панкейка!", "Я съел 113 панкейков!");
    }

    @Test public void requireSameCountAndDirectCase() {
        String s = "Enough eggs for 3 pancakes?";
        for (String out : new String[]{"Хватит яиц для 3 блинов?", "Хватит яиц на 4 блинов?",
                "Хватит яиц на 3 пончиков?", "Хватит яиц на 3 блина?", "Хватит яиц на 3,5 блинов?"})
            check(EN, RU, s, out, out);
        String t = "Хватит яиц на три блинов?";
        for (String input : new String[]{"Enough eggs for 1.3 pancakes?", "Enough eggs for twenty-three pancakes?",
                "Enough eggs for three waffles?", "For 3 pancakes. Enough eggs for 3 pancakes?",
                "‘Enough eggs for 3 pancakes?’", "ATX460ZX for 3 pancakes?"})
            check(EN, RU, input, t, t);
        check("deu_Latn", RU, s, t, t);
        check(EN, "ukr_Cyrl", s, t, t);
    }

    @Test public void ongoingLessons() {
        check(EN, RU, "My sister has been taking piano lessons since August.",
            "Моя сестра брала уроки фортепиано с августа.", "Моя сестра берёт уроки фортепиано с августа.");
        check(EN, RU, "I've been taking driving lessons since October.",
            "С октября я брал уроки вождения.", "С октября я беру уроки вождения.");
        check(EN, RU, "They have been taking guitar lessons since 2022.",
            "Они с 2022 года брали уроки игры на гитаре.", "Они с 2022 года берут уроки игры на гитаре.");
        check(EN, RU, "We’ve been taking lessons since May.",
            "Мы брали уроки с мая.", "Мы берём уроки с мая.");
        check(EN, RU, "You have been taking singing lessons since April.",
            "Ты брала уроки вокала с апреля.", "Ты берёшь уроки вокала с апреля.");
    }

    @Test public void preservePastAndNegation() {
        String out = "Он брал уроки танцев с июля.";
        for (String s : new String[]{"He had been taking dance lessons since July.",
                "He has not been taking dance lessons since July.", "He has been taking dance lessons since June.",
                "He took dance lessons from July.", "He has been taking dance lessons since July, but stopped today.",
                "He has been taking dance lessons since July. He quit yesterday."})
            check(EN, RU, s, out, out);
        String s = "He has been taking dance lessons since July.";
        for (String t : new String[]{"Он не брал уроки танцев с июля.", "Он брал уроки танцев с июля по август.",
                "Он брал уроки танцев.", "Он уже берёт уроки танцев с июля.", "Он с июля брал уроки танцев с июля."})
            check(EN, RU, s, t, t);
    }
}
