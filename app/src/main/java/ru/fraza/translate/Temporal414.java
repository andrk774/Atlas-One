package ru.fraza.translate;

import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Restore missing time modifiers in short English-to-German translations. */
final class Temporal414 {
    private Temporal414() {}

    private static final Pattern EVENT = Pattern.compile(
            "(?:[a-z]+ )*(?:photos?|pictures?|videos?|recordings?|notes|minutes) from yesterday['’]s " +
            "(?:hike|trip|excursion|walk|meeting|concert|game|match|party|conference|event|tour)[.?!]?");
    // The weak dative adjective has the same ending after both 'von der' and 'vom'.
    private static final Pattern MEDIA = Pattern.compile(
            "(?:\\p{L}+ )*(?:Fotos?|Bild(?:er)?|Videos?|Aufnahmen?|Notizen|Protokoll) " +
            "(?:von der (Wanderung|Besprechung|Sitzung|Feier|Party|Konferenz|Veranstaltung|Tour|Reise)|" +
            "(?:vom|von dem) (Ausflug|Spaziergang|Treffen|Konzert|Spiel|Event))" +
            "(?: (?:schicken|senden|zeigen|teilen|weiterleiten|ansehen|sehen|bekommen))?[.?!]?");
    private static final Pattern HAS_DATE = Pattern.compile(
            "(?iu)\\b(?:vorgestern|gestern|gestrig\\p{L}*|heute|heutig\\p{L}*|morgen|morgig\\p{L}*|letzt\\p{L}*)\\b");

    private static final Pattern HOURS = Pattern.compile(
            "(?:the|our|this) (?:local |new |corner )?\\p{L}+( across the street| next door| nearby)? " +
            "(?:is|stays|remains) (open|closed) (?:on ([a-z]+)s|every ([a-z]+))[.!]?");
    private static final Pattern HOURS_DE = Pattern.compile(
            "(?:Der|Die|Das|Unser[e]?|Diese[rs]?) (?:neue[sr]? |örtliche[sr]? )?\\p{Lu}\\p{L}+" +
            "( gegenüber| nebenan| in der Nähe| auf der anderen Straßenseite)? (?:ist|hat|bleibt) " +
            "(am (\\p{L}+)) (geschlossen|offen|geöffnet)[.!]?");

    static String fix(String source, String result) {
        if (source.length() > 160 || result.length() > 190) return result;
        String en = source.toLowerCase(Locale.ROOT);
        if (EVENT.matcher(en).matches() && !HAS_DATE.matcher(result).find()) {
            Matcher media = MEDIA.matcher(result);
            if (!media.matches()) return result;
            int start = media.start(media.group(1) != null ? 1 : 2);
            return result.substring(0, start) + "gestrigen " + result.substring(start);
        }

        Matcher english = HOURS.matcher(en), german = HOURS_DE.matcher(result);
        if (!english.matches() || !german.matches()
                || "closed".equals(english.group(2)) != "geschlossen".equals(german.group(4))) return result;
        String day = english.group(3) != null ? english.group(3) : english.group(4);
        for (DayOfWeek weekday : DayOfWeek.values()) {
            if (!weekday.name().equalsIgnoreCase(day)
                    || !weekday.getDisplayName(TextStyle.FULL, Locale.GERMAN).equals(german.group(3))) continue;
            String prefix = result.substring(0, german.start(2));
            if (" across the street".equals(english.group(1)) && " gegenüber".equals(german.group(1)))
                prefix = result.substring(0, german.start(1)) + " auf der anderen Straßenseite"
                        + result.substring(german.end(1), german.start(2));
            return prefix + german.group(3).toLowerCase(Locale.ROOT) + "s" + result.substring(german.end(2));
        }
        return result;
    }
}
