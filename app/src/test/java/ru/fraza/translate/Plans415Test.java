package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Plans415Test {
    private static void check(String source, String result, String expected) {
        String actual = Plans415.fix(source, result);
        assertEquals(source, expected, actual);
        assertEquals(source, actual, Plans415.fix(source, actual));
    }

    private static void keep(String source, String result) {
        check(source, result, result);
    }

    @Test public void lunchDoesNotImplyToday() {
        check("Давай встретимся у входа в парк после обеда.",
                "Let's meet at the park entrance this afternoon.",
                "Let's meet at the park entrance after lunch.");
        check("После обеда я позвоню Анне.", "This afternoon, I'll call Anna.", "After lunch, I'll call Anna.");
        check("Вы придёте после обеда?", "Will you come in the afternoon?", "Will you come after lunch?");
        check("Вернусь после обеда.", "I'll be back after lunch today.", "I'll be back after lunch.");
        check("Встреча завтра после обеда.", "The meeting is tomorrow afternoon.",
                "The meeting is tomorrow after lunch.");
        check("Завтра после обеда мы уедем.", "Tomorrow afternoon, we'll leave.",
                "Tomorrow after lunch, we'll leave.");
    }

    @Test public void keepExplicitDatesAndOtherMeanings() {
        keep("Сегодня после обеда я зайду.", "I'll come by this afternoon.");
        keep("Встреча завтра днём.", "The meeting is tomorrow afternoon.");
        keep("Встреча завтра после обеда.", "The meeting is tomorrow after lunch.");
        keep("Увидимся днём.", "See you this afternoon.");
        keep("Встреча после обеда.", "This afternoon's meeting.");
        keep("Через час после обеда я уеду.", "I'll leave an hour later this afternoon.");
        keep("Приду не после обеда.", "I won't come this afternoon.");
        keep("После обеда я уйду, а он вернётся днём.", "I'll leave after lunch and he'll be back this afternoon.");
        keep("После обеда мы обсудим «Сегодня».", "We'll discuss Today this afternoon.");
    }

    @Test public void distinguishVisitsFromMeetingUp() {
        check("Я зайду к тебе завтра после обеда.", "I'll see you tomorrow afternoon.",
                "I'll stop by to see you tomorrow after lunch.");
        check("Загляну к вам вечером.", "I’ll see you tonight.", "I’ll stop by to see you tonight.");
        check("Давай увидимся сегодня днём у магазина.", "Let's see you at the store this afternoon.",
                "Let's meet at the store this afternoon.");
        check("Давайте встретимся после обеда.", "Let’s see you this afternoon.", "Let’s meet after lunch.");
        check("Давай увидимся завтра.", "Let's see you tomorrow.", "Let's meet tomorrow.");
        keep("Я увижу тебя завтра.", "I'll see you tomorrow.");
        keep("Давай я посмотрю на тебя.", "Let's see you.");
        keep("Я зайду к тебе завтра.", "I'll stop by tomorrow.");
        keep("Я зайду к тебе завтра.", "I'll see you off tomorrow.");
        keep("Давай увидимся у метро.", "Let's meet by the subway.");
        keep("Давай увидимся у метро.", "Let's see you drive.");
    }

    @Test public void restoreParticipantsWithAgreement() {
        check("В воскресенье мы всей семьёй поедем к бабушке.",
                "We'll go to Grandma's house on Sunday.", "Our whole family will go to Grandma's house on Sunday.");
        check("В пятницу мы едем всей семьей в Прагу.", "On Friday, we’re going to Prague.",
                "On Friday, our whole family is going to Prague.");
        check("Мы всей семьёй летим в Лондон в семь.", "We are flying to London at seven.",
                "Our whole family is flying to London at seven.");
        check("Мы всей семьей пошли в кино.", "We went to the movies.", "Our whole family went to the movies.");
        check("Мы поедем в Рим всей семьёй после обеда.", "We will go to Rome this afternoon.",
                "Our whole family will go to Rome after lunch.");
        check("В субботу мы всей семьёй пойдём в театр.", "We're all going to the theater on Saturday.",
                "Our whole family is going to the theater on Saturday.");
        check("Мы всей семьёй поедем к морю в июле.", "We're all going to the sea in July.",
                "Our whole family is going to the sea in July.");
        check("Мы всей семьёй поедем к бабушке.", "We'll all go to Grandma's.",
                "Our whole family will go to Grandma's.");
    }

    @Test public void preserveScopeAndExistingParticipants() {
        String trip = "Мы всей семьёй поедем к бабушке.";
        keep(trip, "We'll go to Grandma's as a family.");
        keep(trip, "We'll all go to Grandma's as a family.");
        keep("Мы все поедем к бабушке.", "We'll all go to Grandma's.");
        keep("Вчера мы всей семьей ездили за город.", "Yesterday, my family and I went out of town.");
        keep(trip, "We'll go to see our grandma.");
        keep("Мы поедем к бабушке.", "We'll go to Grandma's.");
        keep("Мы не поедем всей семьёй.", "We're not going.");
        keep("Они всей семьёй поехали в Рим.", "We went to Rome.");
        keep("Мы всей семьёй поедем в Рим и останемся там.", "We'll go to Rome and stay there.");
        keep("Мы всей семьёй поедем в Рим. Мы вернёмся в мае.", "We'll go to Rome. We'll return in May.");
        keep("Мы видели, как они всей семьёй поехали в Рим.", "We saw them go to Rome.");
    }
}
