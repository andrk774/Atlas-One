package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Arrivals415Test {
    private static void check(String en, String before, String after) {
        assertEquals(after, Arrivals415.fix(en, before));
        assertEquals(after, Arrivals415.fix(en, after));
    }

    private static void unchanged(String en, String ru) {
        check(en, ru, ru);
    }

    @Test public void futureAgreementAndMeals() {
        check("Will you be home in time for dinner?", "Ты будешь дома вовремя к ужину?",
                "Ты успеешь домой к ужину?");
        check("I'll be home in time for breakfast.", "Я буду дома вовремя к завтраку.",
                "Я успею домой к завтраку.");
        check("Will you get home in time for lunch?", "Будете ли дома вовремя к обеду?",
                "Успеете ли домой к обеду?");
        check("They will come home in time for supper.", "Они будут дома вовремя к ужину.",
                "Они успеют домой к ужину.");
    }

    @Test public void retainNegationNamesTimesAndOtherClauses() {
        check("Ivan won't be back home in time for dinner at 18:30, but Anna will.",
                "Иван не будет дома вовремя к ужину в 18:30, а Анна будет.",
                "Иван не успеет домой к ужину в 18:30, а Анна будет.");
        check("If we leave now, we'll be home in time for lunch.",
                "Если выйдем сейчас, мы будем дома вовремя к обеду.",
                "Если выйдем сейчас, мы успеем домой к обеду.");
    }

    @Test public void otherDeadlinesAndAlreadyNaturalWording() {
        unchanged("Will you be home on time?", "Ты будешь дома вовремя?");
        unchanged("Will you be home in time for dinner?", "Ты будешь дома к ужину?");
        unchanged("Will you be home in time for lunch?", "Ты будешь дома вовремя к ужину?");
        unchanged("Will you be at work in time for dinner?", "Ты будешь дома вовремя к ужину?");
        unchanged("Will you be home in time for dinner?", "Ты будешь дома вовремя к ужину или он будет дома вовремя к ужину?");
    }

    @Test public void inTimeForScheduledEvents() {
        check("Will you be home in time for the movie?", "Ты будешь дома вовремя к фильму?",
                "Ты успеешь домой к началу фильма?");
        check("They won't get home in time for the match at 20:15.",
                "Они не будут дома вовремя к матчу в 20:15.", "Они не успеют домой к началу матча в 20:15.");
        check("Will we be home in time for the concert?", "Будем ли мы дома вовремя к концерту?",
                "Успеем ли мы домой к началу концерта?");
        check("We'll be home in time for the show.", "Мы будем дома вовремя к передаче.",
                "Мы успеем домой к началу передачи.");
        unchanged("Will you be home in time for the movie?", "Ты будешь дома вовремя к концерту?");
        unchanged("Will you be home in time for the film?", "Ты успеешь домой к началу фильма?");
    }

    @Test public void specificStreetLocation() {
        check("That café across the street makes great sandwiches.",
                "В кафе напротив делают отличные сэндвичи.",
                "В кафе через дорогу делают отличные сэндвичи.");
        check("The bakery across the road opens at 8:15.", "Пекарня напротив открыта с 8:15.",
                "Пекарня через дорогу открыта с 8:15.");
        check("The hotel is right across the street, but Anna isn't there.",
                "Отель прямо напротив, но Анны там нет.",
                "Отель прямо через дорогу, но Анны там нет.");
        check("Anna, meet me at the cafe across the street.", "Анна, встретимся в кафе напротив.",
                "Анна, встретимся в кафе через дорогу.");
        check("The pharmacy across the road is open all night.", "Аптека напротив дороги открыта всю ночь.",
                "Аптека через дорогу открыта всю ночь.");
        check("My parents live across the street.", "Мои родители живут напротив улицы.",
                "Мои родители живут через дорогу.");
    }

    @Test public void keepLandmarksAndAmbiguousReferences() {
        unchanged("The bank across the street from the park is open.", "Банк напротив парка открыт.");
        unchanged("The bank across the street is open.", "Банк напротив школы открыт.");
        unchanged("The bank across the street is open.", "Банк напротив улицы Гагарина открыт.");
        unchanged("The café opposite is closed.", "Кафе напротив закрыто.");
        unchanged("She ran across the street.", "Она побежала напротив.");
        unchanged("The shop across the street is open.", "Магазин через дорогу открыт.");
        unchanged("The bank across the street is opposite the hotel.", "Банк напротив находится напротив отеля.");
        unchanged("The bakery across the street and the café across the road are open.",
                "Пекарня напротив и кафе напротив открыты.");
    }

    @Test public void skipQuotesMultipleSentencesAndTechnicalInput() {
        unchanged("Will you be home in time for the movie? Call me.",
                "Ты будешь дома вовремя к фильму? Позвони мне.");
        unchanged("The bank across the street is open.", "Там банк. Банк напротив открыт.");
        unchanged("She said 'the bank across the road is open'.", "Она сказала, что банк напротив открыт.");
        unchanged("The hotel across the street is open.", "Отель «Маяк» напротив открыт.");
        unchanged("label=The pharmacy across the road is open.", "Аптека напротив дороги открыта.");
        unchanged("ATX4612ZX will be home in time for dinner.", "Он будет дома вовремя к ужину.");
    }
}
