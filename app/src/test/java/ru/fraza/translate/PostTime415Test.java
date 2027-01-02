package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class PostTime415Test {
    private static void check(String source, String result, String expected) {
        String actual = PostTime415.fix(source, result);
        assertEquals(source, expected, actual);
        assertEquals(source, actual, PostTime415.fix(source, actual));
    }

    private static void keep(String source, String result) {
        check(source, result, result);
    }

    @Test public void recoverPickupLocation() {
        check("Ты можешь забрать мою посылку с почты после работы?",
                "Can you pick up my mail package after work?",
                "Can you pick up my package from the post office after work?");
        check("Анна вчера забрала посылки на почте.", "Anna picked up the parcels yesterday.",
                "Anna picked up the parcels from the post office yesterday.");
        check("Забери нашу посылку из почтового отделения до 17:30.", "Collect our postal parcel before 17:30.",
                "Collect our parcel from the post office before 17:30.");
        check("Я получил посылку в почтовом отделении.", "I collected a package.",
                "I collected a package from the post office.");
    }

    @Test public void avoidInventedOrDuplicateLocations() {
        String request = "Забери посылку с почты.";
        keep(request, "Pick up the package at the post office.");
        keep(request, "Collect the package from the post office.");
        keep(request, "Pick up the parcel from the sorting center.");
        keep("Забери посылку после работы.", "Pick up my mail package after work.");
        keep("Не забирай посылку с почты.", "Don't pick up the parcel.");
        keep("Забери посылку с почты и письмо в банке.", "Pick up the package and the letter.");
        keep("Забери посылку у почты.", "Pick up the parcel.");
        keep("Отправь посылку с почты.", "Send the package.");
    }

    @Test public void alignEveningDuration() {
        check("Вчера из-за сильного дождя мы весь вечер играли в карты.",
                "Yesterday, because of the heavy rain, we played cards all night.",
                "Yesterday, because of the heavy rain, we played cards all evening.");
        check("Они пели целый вечер.", "They sang all night long.", "They sang all evening long.");
        check("Я весь вечер читал.", "I spent the whole night reading.", "I spent the whole evening reading.");
        check("Весь вечер шёл дождь.", "It rained throughout the night.", "It rained throughout the evening.");
    }

    @Test public void preserveNightAndOtherMeanings() {
        keep("Все ночные автобусы весь вечер опаздывали.", "All night buses were late.");
        keep("Вчера мы всю ночь играли в карты.", "We played cards all night yesterday.");
        keep("Мы не спали весь вечер.", "We didn't sleep all night.");
        keep("Я весь вечер работал, а всю ночь спал.", "I worked all evening and slept all night.");
        keep("Мы весь вечер смотрели «Всю ночь».", "We watched All Night.");
        keep("Мы весь вечер смотрели сериал.", "We watched All Night.");
        keep("Я весь вечер читал.", "I read all evening.");
        keep("Я весь вечер читал.", "I read at night.");
        keep("Весь вечер шёл дождь. Ночью был снег.", "It rained all night. Then it snowed.");
    }

    @Test public void distinguishTravelTimeFromBoarding() {
        check("Сколько времени занимает поездка на автобусе до вокзала?",
                "How long does it take to get a bus to the train station?",
                "How long does it take to get to the train station by bus?");
        check("Как долго обычно длится поездка на автобусе в Оксфорд?",
                "How long does it usually take to catch the bus to Oxford?",
                "How long does it usually take to get to Oxford by bus?");
        check("Сколько минут займёт поездка на автобусе до Терминала 2?",
                "How many minutes does it take to board a bus to Terminal 2?",
                "How many minutes does it take to get to Terminal 2 by bus?");
        String route = "How long does it take to get a bus to the airport?";
        keep("Сколько времени нужно ждать автобуса в аэропорт?", route);
        keep("Сколько времени занимает посадка на автобус до аэропорта?", route);
        keep("Сколько времени занимает поездка на поезде до аэропорта?", route);
        keep("Сколько времени занимает поездка на автобусе до аэропорта?",
                "How long does it take to get to the airport by bus?");
        keep("Сколько времени занимает поездка на автобусе до аэропорта?",
                "How long does it take to get a bus to the airport from Brighton?");
    }
}
