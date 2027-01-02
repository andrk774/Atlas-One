package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class English413Test {
    private static void check(String s,String in,String expected) {
        assertEquals(expected,English413.correct("rus_Cyrl","eng_Latn",s,in));
        assertEquals(expected,English413.correct("rus_Cyrl","eng_Latn",s,expected));
        assertEquals(in,English413.correct("ukr_Cyrl","eng_Latn",s,in));
    }
    @Test public void preserveWalkInConstraint() {
        check("Можно у вас сегодня подстричься без записи?","Can I get a haircut today?",
                "Can I get a haircut here today without an appointment?");
        check("Можно ли попасть к врачу без предварительной записи?","May I see a doctor?",
                "May I see a doctor without an appointment?");
        check("Можно прийти завтра без записи?","Can we come tomorrow?","Can we come tomorrow without an appointment?");
    }
    @Test public void skipUnrelatedOrCompleteConditions() {
        check("Можно подстричься по записи?","Can I get a haircut?","Can I get a haircut?");
        check("Можно прийти без записи?","Can I see a dentist?","Can I see a dentist?");
        check("Можно прийти без записи?","Can I come as a walk-in?","Can I come as a walk-in?");
        check("Можно прийти без записи?","Can I come without booking?","Can I come without booking?");
        check("Можно подстричься без записи звука?","Can I get a haircut?","Can I get a haircut?");
    }
    @Test public void presentSimple() {
        check("В нашем саду яблоки созревают в августе.","In our garden, apples are ripen in August.",
                "In our garden, apples ripen in August.");
        check("Груши поспевают осенью.","Pears are ripen in autumn.","Pears ripen in autumn.");
        check("Груши созревают.","Pears are ripening.","Pears are ripening.");
    }
    @Test public void existentialAgreement() {
        check("Давай поедем вдоль реки, там меньше машин.","Let's go along the river, there's fewer cars.",
                "Let's go along the river. There are fewer cars.");
        check("Здесь больше деревьев.","There is more trees.","There are more trees.");
        check("Там меньше воды.","There's less water.","There's less water.");
        check("Здесь больше места для людей.","There's more space for people.","There's more space for people.");
    }
}
