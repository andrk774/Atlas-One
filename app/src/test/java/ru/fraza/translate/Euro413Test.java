package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Euro413Test {
    private static final String EN = "eng_Latn", DE = "deu_Latn", FR = "fra_Latn";
    private static void check(String from, String to, String source, String raw, String expected) {
        assertEquals(expected, Euro413.correct(from, to, source, raw));
        assertEquals(expected, Euro413.correct(from, to, source, expected));
        assertEquals(raw, Euro413.correct(to, from, source, raw));
    }

    @Test public void servesDressingSeparately() {
        String raw = "Puis-je avoir la salade sur le côté, s'il vous plaît ?";
        check(EN, FR, "Could I have the salad dressing on the side, please?", raw,
                "Puis-je avoir la vinaigrette à part, s'il vous plaît ?");
        check(EN, FR, "Please serve my salad dressing separately.", "Servez la salade à part.",
                "Servez la vinaigrette à part.");
        check(EN, FR, "Can I get the chocolate sauce on the side?", "Je peux avoir le chocolat sur le côté ?",
                "Je peux avoir la sauce au chocolat à part ?");
        check(EN, FR, "Could I have the salad on the side, please?", raw, raw);
        check(EN, FR, "Could I have the tomato sauce on the side?", raw, raw);
        check(EN, FR, "Can I have a salad and get the salad dressing separately?", raw, raw);
    }

    @Test public void sortsMatchingWaste() {
        String raw = "Können Sie mir sagen, in welchem Müll die Flaschen gehen?";
        check(EN, DE, "Could you tell me which bin the bottles go in?", raw,
                "Können Sie mir sagen, in welche Tonne die Flaschen gehören?");
        check(EN, DE, "Which bin does this can go in?", "In welchen Müll geht diese Dose?",
                "In welche Tonne gehört diese Dose?");
        check(EN, DE, "What bin do newspapers go in?", "In welchem Abfall gehen Zeitungen?",
                "In welche Tonne gehören Zeitungen?");
        check(EN, DE, "Which bin do cans go in?", raw, raw);
        check(EN, DE, "Which bag do the bottles go in?", raw, raw);
        check(EN, DE, "Which bin do bottles go in?", "In welche Tonne gehören Flaschen?",
                "In welche Tonne gehören Flaschen?");
    }

    @Test public void preservesOrderTiming() {
        String source = "Hast du die Blumen für Mama schon bestellt?";
        String raw = "Have you ordered the flowers for Mom?";
        check(DE, EN, source, raw, "Have you ordered the flowers for Mom yet?");
        check(DE, EN, "Hat er sein Essen schon bestellt?", "Has he ordered his meal ?",
                "Has he ordered his meal yet ?");
        check(DE, EN, "Hast du die Blumen bestellt?", raw, raw);
        check(DE, EN, "Hast du die Blumen schon mal bestellt?", raw, raw);
        check(DE, EN, "Hast du die Blumen nicht schon bestellt?", raw, raw);
        check(DE, EN, source, "Have you already ordered them?", "Have you already ordered them?");
        check(DE, EN, source, "Did you buy the flowers?", "Did you buy the flowers?");
    }
}
