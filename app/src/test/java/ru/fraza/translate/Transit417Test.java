package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Transit417Test {
    private static void check(String en, String ru, String expected) {
        String actual = Transit417.fix(en, ru);
        assertEquals(en, expected, actual);
        assertEquals(en, actual, Transit417.fix(en, actual));
    }

    private static void keep(String en, String ru) { check(en, ru, ru); }

    @Test public void waitThenAct() {
        check("Let’s wait till the wind dies down before we go back!",
                "Давайте подождем, пока ветер не стихнет, прежде чем мы вернёмся!",
                "Давайте подождём, пока ветер не стихнет, и тогда вернёмся!");
        check("Let's wait until it gets dark before we turn on the lights.",
                "Давай подождём, пока стемнеет, прежде чем мы включим свет.",
                "Давай подождём, пока стемнеет, и тогда включим свет.");
        keep("Let's wait until he calls before they leave.",
                "Давай подождем, пока он позвонит, прежде чем они уедут.");
        keep("Let's wait until he calls before we have to leave.",
                "Давай подождем, пока он позвонит, прежде чем мы должны будем уйти.");
        keep("Let's wait until it gets dark.", "Давайте подождём, пока стемнеет.");
    }

    @Test public void travelOnFoot() {
        check("We might as well walk because the bus is late.",
                "Мы могли бы пойти, потому что автобус опаздывает.",
                "Мы могли бы пойти пешком, потому что автобус опаздывает.");
        check("I may as well walk home.", "Я мог бы дойти до дома.", "Я мог бы дойти пешком до дома.");
        keep("We might as well walk the dog.", "Мы могли бы пойти с собакой.");
        keep("We might as well walk away.", "Мы могли бы пойти.");
        keep("We might as well walk.", "Мы могли бы пойти туда пешком.");
        keep("We might as well leave.", "Мы могли бы пойти.");
    }

    @Test public void precipitation() {
        check("It stopped snowing!", "Снег перестал!", "Снег прекратился!");
        check("When will it stop raining?", "Когда дождь перестанет?", "Когда дождь прекратится?");
        check("We may as well walk since it has stopped snowing.",
                "Мы могли бы идти, раз снег перестал.", "Мы могли бы идти пешком, раз снег прекратился.");
        keep("It stopped raining.", "Дождь перестал идти.");
        keep("It stopped raining.", "Снег перестал.");
        keep("It started raining.", "Дождь перестал.");
        keep("It stopped raining.", "«Дождь перестал».");
        keep("We may as well walk. Call me.", "Мы могли бы пойти.");
    }

    @Test public void onlyScheduledVehiclesRun() {
        assertEquals("Автобус ещё ходит по понедельникам?",
                Transit417.fix("Does the bus still run on Mondays?", "Автобус ещё работает по понедельникам?"));
        assertEquals("Паром ходит по выходным.",
                Transit417.fix("The ferry runs on weekends.", "Паром работает по выходным."));
        assertEquals("Двигатель работает по выходным.",
                Transit417.fix("The engine runs on weekends.", "Двигатель работает по выходным."));
        assertEquals("Паром работает по выходным?",
                Transit417.fix("Does the train run on weekends?", "Паром работает по выходным?"));
        assertEquals("Автобус работает на газе.",
                Transit417.fix("The bus runs on gas.", "Автобус работает на газе."));
    }
}
