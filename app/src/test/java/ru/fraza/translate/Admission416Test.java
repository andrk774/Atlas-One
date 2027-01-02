package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Admission416Test {
    private static void check(String source, String raw, String expected) {
        String actual = Admission416.fix(source, raw);
        assertEquals(source, expected, actual);
        assertEquals(source, actual, Admission416.fix(source, actual));
    }

    private static void keep(String source, String raw) {
        check(source, raw, raw);
    }

    @Test public void attachBeneficiaryToPrice() {
        check("Am Wochenende ist der Eintritt ins Museum für Kinder kostenlos.",
                "Children's museum admission is free on weekends.",
                "Museum admission is free for children on weekends.");
        check("Der Museumseintritt ist samstags für Kinder frei!",
                "On Saturdays, children’s museum entry is free!",
                "On Saturdays, museum entry is free for children!");
        check("Für Kinder ist der Eintritt in das Museum kostenlos.",
                "Admission to the children's museum is free of charge.",
                "Admission to the museum is free of charge for children.");
        check("Der Eintritt für Kinder ins Museum ist heute gratis.",
                "Today, entry to the kids’ museum is free.",
                "Today, entry to the museum is free for kids.");
        check("An Wochenenden ist der Eintritt ins Museum für Kinder gratis.",
                "At weekends, children's museum admission is free.",
                "At weekends, museum admission is free for children.");
    }

    @Test public void preserveOtherRecipientsAndVenues() {
        check("Für Studenten ist der Eintritt in den Zoo am Montag kostenfrei.",
                "Students' zoo admission is free on Monday.",
                "Zoo admission is free for students on Monday.");
        check("Morgen ist der Eintritt ins Aquarium für Senioren kostenlos.",
                "Tomorrow, admission to the seniors' aquarium is free.",
                "Tomorrow, admission to the aquarium is free for seniors.");
        check("Mittwochs ist der Eintritt ins Museum für Studierende kostenlos.",
                "Students’ museum admission is free on Wednesdays.",
                "Museum admission is free for students on Wednesdays.");
    }

    @Test public void preserveFeeAmountAndCurrency() {
        check("Sonntags kostet der Eintritt ins Museum für Kinder 2,50 Euro.",
                "Children’s museum admission costs €2.50 on Sundays.",
                "Museum admission costs €2.50 for children on Sundays.");
        check("Der Eintritt ins Museum kostet für Erwachsene 10 €.",
                "Adults' museum entry costs 10 euros.",
                "Museum entry costs 10 euros for adults.");
    }

    @Test public void keepRealVenueNamesAndQualifications() {
        String raw = "Children's museum admission is free.";
        keep("Der Eintritt ins Kindermuseum ist kostenlos.", raw);
        keep("Der Eintritt ins Kinder-Museum ist für Kinder kostenlos.", raw);
        keep("Der Eintritt ins Museum für Kinder ist für Erwachsene kostenlos.", raw);
        keep("Der Eintritt ins Museum ist für Kinder unter 12 Jahren kostenlos.", raw);
        keep("Der Eintritt ins Museum ist nur für Kinder kostenlos.", raw);
        keep("Für Kinder und Jugendliche ist der Eintritt ins Museum kostenlos.", raw);
        keep("Der Eintritt ins Museum ist für Kinder nicht kostenlos.", raw);
        keep("Ist der Eintritt ins Museum für Kinder kostenlos?", raw);
        keep("Der Eintritt ins Museum ist für Kinder gratis. Wir gehen hin.", raw);
        keep("Der Eintritt ins Museum ist für Kinder gratis.", raw + " Join us!");
    }

    @Test public void leaveOtherMeaningsAndCorrectOutputAlone() {
        String de = "Am Freitag ist der Eintritt ins Museum für Kinder kostenlos.";
        keep(de, "Children's museum admission is free on Monday.");
        keep(de, "Children's museum admission is free on Fridays.");
        keep(de, "On Friday, children's museum admission is free on Friday.");
        keep(de, "Children's museum admission is free.");
        keep(de, "Students' museum admission is free on Friday.");
        keep(de, "Children's zoo admission is free on Friday.");
        keep(de, "Children's museum admission costs €5 on Friday.");
        keep(de, "Children's museum admission is not free on Friday.");
        keep(de, "Children's museum admission is free for adults on Friday.");
        keep(de, "Museum admission is free for children on Friday.");
        keep(de, "On Friday, children get into the museum for free.");
        keep(de, "Children’s admission to the museum is free on Friday.");
        String fee = "Der Eintritt ins Museum kostet für Kinder 5 Euro.";
        keep(fee, "Children's museum admission is free.");
        keep(fee, "Children's museum admission costs €7.");
        keep(fee, "Children's museum admission costs $5.");
        keep(null, "Children's museum admission is free.");
        keep(de, null);
    }
}
