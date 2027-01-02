package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A German admission price can apply to a group without that group naming the venue. */
final class Admission416 {
    private Admission416() {}

    private static final String WHEN = "(?:today|tomorrow|on [a-z]+|(?:at|on) the weekend|at weekends)";
    private static final String AMOUNT = "[0-9]+(?:[.,][0-9]{1,2})?";
    private static final Pattern ENGLISH = Pattern.compile(
            "(?:(" + WHEN + "),? )?((?:admission|entry) to the )?" +
            "(children['’]s|(?:kids|students|seniors|adults)['’]) (museum|zoo|aquarium)( admission| entry)? " +
            "(is free(?: of charge)?|costs (?:€ ?" + AMOUNT + "|" + AMOUNT + " (?:euros?|€)))" +
            "(?: (" + WHEN + "))? *[.!]?");
    private static final Pattern GROUP = Pattern.compile(
            "(?<!\\S)für (kinder|studenten|studierende|senioren|erwachsene) ");
    private static final Pattern TIME = Pattern.compile(
            "(?<!\\S)(heute|morgen|am wochenende|an wochenenden|wochenends|am [a-z]+|[a-z]+(?:tag|woch)s) ");
    private static final String VENUE = "(museum|zoo|aquarium)";
    private static final Pattern GERMAN = Pattern.compile(
            "(?:(ist|kostet) )?(?:der )?(?:eintritt (?:ins|in das|in den|zum|im) " + VENUE +
            "|" + VENUE + "s?eintritt)(?: (ist|kostet))? " +
            "(kostenlos|kostenfrei|gratis|frei|" + AMOUNT + " ?(?:euro|€)) ");
    private static final String[] DAYS = {"monday","tuesday","wednesday","thursday","friday","saturday","sunday"};
    private static final String[] TAGE = {"montag","dienstag","mittwoch","donnerstag","freitag","samstag","sonntag"};

    private static boolean sameTime(String de, String en) {
        if (de == null || en == null) return de == en;
        switch (de) {
            case "heute": return en.equals("today");
            case "morgen": return en.equals("tomorrow");
            case "am wochenende": case "an wochenenden": case "wochenends":
                // A recurring offer can also use the singular in German.
                return en.equals("on weekends") || en.equals("at weekends") ||
                        (de.equals("am wochenende") && (en.equals("on the weekend") || en.equals("at the weekend")));
        }
        for (int i = 0; i < DAYS.length; i++) {
            if (de.equals("am " + TAGE[i])) return en.equals("on " + DAYS[i]);
            if (de.equals(TAGE[i] + "s")) return en.equals("on " + DAYS[i] + "s");
        }
        return false;
    }

    private static boolean sameGroup(String de, String en) {
        switch (de) {
            case "kinder": return en.equals("children") || en.equals("kids");
            case "studenten": case "studierende": return en.equals("students");
            case "senioren": return en.equals("seniors");
            case "erwachsene": return en.equals("adults");
            default: return false;
        }
    }

    private static boolean samePrice(Matcher de, String price) {
        if ((de.group(1) == null) == (de.group(4) == null)) return false;
        String verb = de.group(1) != null ? de.group(1) : de.group(4);
        String amount = de.group(5);
        if (!Character.isDigit(amount.charAt(0))) return verb.equals("ist") && price.startsWith("is free");
        return verb.equals("kostet") && price.startsWith("costs ") &&
                amount.replaceAll("[^0-9,.]", "").replace(',', '.')
                        .equals(price.replaceAll("[^0-9,.]", "").replace(',', '.'));
    }

    static String fix(String source, String result) {
        if (source == null || result == null || source.length() > 180 || result.length() > 210) return result;
        Matcher en = ENGLISH.matcher(result.toLowerCase(Locale.ROOT));
        if (!en.matches() || (en.group(2) == null) == (en.group(5) == null)
                || (en.group(1) != null && en.group(7) != null)) return result;

        // Remove exactly one beneficiary and, if present, one matching time expression.
        // Any extra modifier, condition, negation or second clause prevents a match.
        String text = source.toLowerCase(Locale.ROOT).replaceFirst(" *[.!]$", "") + " ";
        if (text.startsWith("ist ") || text.startsWith("kostet ")) return result;
        Matcher group = GROUP.matcher(text);
        String recipient = en.group(3).replaceFirst("['’]s?$", "");
        if (!group.find() || !sameGroup(group.group(1), recipient)) return result;
        Matcher time = TIME.matcher(group.replaceFirst(""));
        String when = time.find() ? time.group(1) : null;
        if (!sameTime(when, en.group(1) != null ? en.group(1) : en.group(7))) return result;
        Matcher de = GERMAN.matcher(time.replaceFirst(""));
        if (!de.matches() || !en.group(4).equals(de.group(2) != null ? de.group(2) : de.group(3))
                || !samePrice(de, en.group(6))) return result;

        String venue = en.group(4);
        if (en.start(3) == 0 && Character.isUpperCase(result.charAt(0)))
            venue = Character.toUpperCase(venue.charAt(0)) + venue.substring(1);
        return result.substring(0, en.start(3)) + venue + result.substring(en.end(4), en.end(6))
                + " for " + recipient + result.substring(en.end(6));
    }
}
