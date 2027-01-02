package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Paths416Test {
    private static void check(String source, String result, String expected) {
        assertEquals(source, expected, Paths416.fix(source, result));
        assertEquals(source, expected, Paths416.fix(source, expected));
    }

    private static void unchanged(String source, String result) {
        check(source, result, result);
    }

    @Test public void keepNeighborCaseAndNumber() {
        check("Please leave the package with the neighbors across the hall.",
                "Пожалуйста, оставьте посылку соседям через коридор.",
                "Пожалуйста, оставьте посылку соседям напротив.");
        check("Ask the neighbour across the hall!", "Спроси соседку через коридор!",
                "Спроси соседку напротив!");
        check("Have you met the neighbours across the hall?", "Вы знакомы с соседями через коридор?",
                "Вы знакомы с соседями напротив?");
        unchanged("Do you know the neighbors across the hall?", "Вы знаете соседа через коридор?");
        unchanged("She led her neighbors across the hall.", "Она провела соседей через коридор.");
        unchanged("Ask the neighbor across the hall.", "Спроси соседа из квартиры напротив.");
    }

    @Test public void agreeWithTrailAndKeepTense() {
        check("We had to turn back because the trail was closed.",
                "Нам пришлось вернуться, потому что след был закрыт.",
                "Нам пришлось вернуться, потому что тропа была закрыта.");
        check("The trail is closed!", "След закрыт!", "Тропа закрыта!");
        check("They say the trail will be closed.", "Говорят, что след будет закрыт.",
                "Говорят, что тропа будет закрыта.");
        unchanged("The paper trail was closed.", "След был закрыт.");
        unchanged("The trail was closed.", "Старый след был закрыт.");
        unchanged("The trail was closed.", "След закрыт.");
        unchanged("The trail was not closed.", "След был закрыт.");
        unchanged("The trail was closed.", "Тропа была перекрыта.");
    }

    @Test public void skipQuotedProtectedAndMultipleSentences() {
        unchanged("The trail was closed.", "«След был закрыт».");
        unchanged("ATX461ZX says the trail was closed.", "След был закрыт.");
        unchanged("Go back. The trail is closed.", "След закрыт.");
    }
}
