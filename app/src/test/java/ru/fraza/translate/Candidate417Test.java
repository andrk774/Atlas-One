package ru.fraza.translate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.io.IOException;
import static org.junit.Assert.*;
import org.junit.Test;

public final class Candidate417Test {
    private static final String SOURCE = "The hotel has a parking garage.";
    private static final String LOSS = "В отеле есть парковка.";
    private static final String FULL = "В отеле есть гараж для парковки.";

    @Test public void generalFirstAndOneDirectRetry() throws Exception {
        List<Boolean> attempts = new ArrayList<>();
        String answer = Bilingual495.translate(SOURCE, "auto", (direct, input) -> {
            assertEquals(SOURCE, input);
            attempts.add(direct);
            return direct ? FULL : LOSS;
        }, new Bilingual495.Usage());
        assertEquals(Arrays.asList(false, true), attempts);
        assertEquals(FULL, answer);
    }
    @Test public void manualModeIsRespected() throws Exception {
        for (String mode : new String[]{"opus", "nllb"}) {
            List<Boolean> attempts = new ArrayList<>();
            assertEquals(LOSS, Bilingual495.translate(SOURCE, mode, (direct, input) -> {
                attempts.add(direct);
                return LOSS;
            }, new Bilingual495.Usage()));
            assertEquals(Arrays.asList(mode.equals("opus")), attempts);
        }
    }
    @Test public void failedDirectRetryKeepsFirstAnswer() throws Exception {
        assertEquals(LOSS, Bilingual495.translate(SOURCE, "auto", (direct, input) -> {
            if (direct) throw new IOException();
            return LOSS;
        }, new Bilingual495.Usage()));
    }
    @Test public void preserveMeaningAndQuestion() {
        String src = "Где мои запасные ключи от офиса?";
        String out = "Where are my spare keys?";
        Details411 missing = Details411.missing(src, out);
        assertNotNull(missing);
        assertTrue(missing.prefer(src, out, "Where are my spare office keys?"));
        assertFalse(missing.prefer(src, out, "Where are my spare garage keys?"));
        assertFalse(missing.prefer(src, out, "My spare keys are in the office."));
        assertFalse(missing.prefer(src, out, "Where are my spare office keys and glasses?"));
        assertNull(Details411.missing(src, "Where are my spare office keys?"));
        assertNull(Details411.missing(src, "Где my keys?"));
        assertNull(Details411.missing("Где 2 запасных ключа от офиса?", out));
    }
    @Test public void doNotConflatePeopleOrClauses() {
        String target = "Соседи съезжают сегодня, а соседи сверху уезжают завтра.";
        assertEquals(target, Everyday417.fix("The neighbors are moving out today, but the upstairs neighbors are leaving tomorrow.", target));
        target = "Я получил ответ от банка, а ты слышал от друга?";
        assertEquals(target, Everyday417.fix("Did you hear back from the bank, and what did you hear from your friend?", target));
        assertEquals("Ты получил ответ от продавца в нашем районе?", Everyday417.fix(
                "Did you hear back from the seller in our neighborhood?", "Ты слышал от продавца в нашем районе?"));
    }
    @Test public void nurseryIsNotAnOmittedChild() throws Exception {
        String src = "Окно детской выходит на реку.";
        String answer = "The nursery window faces the river.";
        assertNull(Details411.missing(src, answer));
        assertNull(Details411.missing("В детском саду открыли окно.", "They opened a window at the kindergarten."));
        assertEquals(answer, Bilingual495.translate(src, "auto", (direct, input) -> {
            assertTrue(direct);
            return answer;
        }, new Bilingual495.Usage()));
        assertNull(Details411.missing("Does this bus stop near the children's hospital?",
                "Этот автобус останавливается рядом с детской больницей?"));
    }
}
