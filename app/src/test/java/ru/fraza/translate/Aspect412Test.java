package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Aspect412Test {
    private String sleep(String s, String t) { return Aspect412.correct("rus_Cyrl","eng_Latn",s,t); }
    private String state(String s, String t) { return Aspect412.correct("eng_Latn","rus_Cyrl",s,t); }

    @Test public void keepsAlready() {
        String s = "Дети уже спят, говори тихо.";
        String result = sleep(s,"The children are sleeping, speak softly.");
        assertEquals("The children are already sleeping, speak softly.", result);
        assertEquals(result, sleep(s,result));
        assertEquals("My daughter is already asleep.", sleep("Дочь уже уснула.", "My daughter is asleep."));
    }
    @Test public void noFalseOnset() {
        String t = "He is sleeping.";
        for (String s : new String[]{"Он спит.", "Он уже не спит.", "Он уже спит?", "Он уже спит плохо."})
            assertEquals(t, sleep(s,t));
        assertEquals("He is not sleeping.", sleep("Он уже спит.", "He is not sleeping."));
    }
    @Test public void keepsContinuation() {
        String s = "If she still has a cough tomorrow, call us.";
        String result = state(s,"Если у неё завтра будет кашель, позвоните нам.");
        assertEquals("Если у неё завтра всё ещё будет кашель, позвоните нам.",result);
        assertEquals(result,state(s,result));
    }
    @Test public void rejectsDifferentCondition() {
        String t = "Если у тебя будет жар, позвони.";
        for (String s : new String[]{"If you have a fever, call.", "If he still has a fever, call.",
                "If you still have a cough, call.", "If you still have a fever or chills, call."})
            assertEquals(t, state(s,t));
    }
}
