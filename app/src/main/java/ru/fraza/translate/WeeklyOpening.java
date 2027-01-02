package ru.fraza.translate;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** German weekday adverbs describe recurring hours, unlike "am Montag". */
final class WeeklyOpening {
    private WeeklyOpening() {}

    private static final String[] DAYS = {
        "montags", "dienstags", "mittwochs", "donnerstags", "freitags", "samstags", "sonntags"
    };
    private static final String[] EN = {
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };
    private static final Pattern SOURCE = Pattern.compile(
        "(der bäcker|die bäckerei|der laden|das geschäft|die apotheke|das café|das restaurant|" +
        "das museum|die bibliothek|der supermarkt)( um die ecke)? (?:hat|ist) ([a-z]+) geschlossen[.!]?");
    private static final Pattern OUTPUT = Pattern.compile(
        "(?iu)(the )([a-zé]+)((?: (?:around|round|on) the corner)?) " +
        "(?:(?:is|was) )?closed (?:on )?([a-z]+)([.!]?)");

    static String fix(String source, String result) {
        Matcher de = SOURCE.matcher(source), en = OUTPUT.matcher(result);
        if (!de.matches() || !en.matches() || (de.group(2) == null) != en.group(3).isEmpty())
            return result;
        String venue = en.group(2);
        if (!matchesVenue(de.group(1), venue)) return result;
        if (venue.equalsIgnoreCase("baker")) venue = "bakery";
        for (int i = 0; i < DAYS.length; i++) {
            if (DAYS[i].equals(de.group(3)) && EN[i].equalsIgnoreCase(en.group(4)))
                return en.group(1) + venue + en.group(3) + " is closed on " + EN[i] + "s" + en.group(5);
        }
        return result;
    }

    private static boolean matchesVenue(String de, String en) {
        switch (de) {
            case "der bäcker": case "die bäckerei": return en.equalsIgnoreCase("baker") || en.equalsIgnoreCase("bakery");
            case "der laden": case "das geschäft": return en.equalsIgnoreCase("shop") || en.equalsIgnoreCase("store");
            case "die apotheke": return en.equalsIgnoreCase("pharmacy") || en.equalsIgnoreCase("drugstore");
            case "das café": return en.equalsIgnoreCase("cafe") || en.equalsIgnoreCase("café");
            case "das restaurant": return en.equalsIgnoreCase("restaurant");
            case "das museum": return en.equalsIgnoreCase("museum");
            case "die bibliothek": return en.equalsIgnoreCase("library");
            case "der supermarkt": return en.equalsIgnoreCase("supermarket");
            default: return false;
        }
    }
}
