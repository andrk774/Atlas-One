package ru.fraza.translate;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Preserve a schedule direction, a metric quantity, and an unspecified mover. */
final class German416 {
    private German416() {}

    private static final String EVENT = "(?:(?:the|our|your|my|this|their) )?" +
            "(?:appointment|meeting|session|interview|conference)";
    private static final Pattern EARLIER = Pattern.compile(
            "(?i)\\bmove (?:up " + EVENT + "|" + EVENT + " up) (?:by )?" +
            "(?:half an hour|a half hour|an hour|a day|a week|" +
            "(?:one|two|three|four|five|ten|fifteen|twenty|thirty|[0-9]+) (?:minutes?|hours?|days?|weeks?))\\b");
    private static final Pattern SHIFT = Pattern.compile(
            "(?iu)\\b(?:Termin|Treffen|Besprechung|Sitzung|Interview|Konferenz) um " +
            "(?:eine halbe Stunde|eine Stunde|einen Tag|eine Woche|" +
            "(?:eine|zwei|drei|vier|fünf|zehn|fünfzehn|zwanzig|dreißig|[0-9]+) " +
            "(?:Minuten?|Stunden?|Tage?|Wochen?)) (verschieben)\\b");
    private static final Pattern OTHER_SHIFT = Pattern.compile(
            "(?iu)\\b(?:back|later|postpone|and|or|früher|später|vorziehen|vorverlegen|vorne?|hinten|oder|und)\\b");
    private static final Pattern HALF_KILO = Pattern.compile(
            "(?i)\\b(?:ein halbes|einem halben) Kilo(?:gramm)?\\b");
    private static final Pattern POUND = Pattern.compile("(?i)(?<!half )(?<!of )\\b(?:a|one) pound(?= of \\p{L})");
    private static final Pattern MASS = Pattern.compile(
            "(?i)(?<!\\p{L})(?:kilo(?:gramm?e?)?s?|kg|gramm?e?s?|g|pfund|pounds?|lbs?|ounces?|oz)\\b");
    private static final Pattern MOVE = Pattern.compile("(?i)\\bseit dem Umzug\\b");
    private static final Pattern MOVED = Pattern.compile("(?i)(?:^since we moved(?=, )|\\bsince we moved(?=[.!?]?$))");
    private static final Pattern FIRST_PERSON = Pattern.compile("(?i)\\bich\\b");
    private static final Pattern GROUP = Pattern.compile(
            "(?i)\\b(?:wir|uns|unser\\p{L}*|zusammen|gemeinsam|Umzüge|umgezogen|seitdem)\\b");
    private static final Pattern COMPLEX = Pattern.compile("[,;:\\r\\n]|[.!?].");

    private static boolean once(Pattern pattern, String text) {
        Matcher match = pattern.matcher(text);
        return match.find() && !match.find();
    }

    private static String replace(String result, Matcher match, String phrase) {
        if (Character.isUpperCase(result.charAt(match.start())))
            phrase = Character.toUpperCase(phrase.charAt(0)) + phrase.substring(1);
        return result.substring(0, match.start()) + phrase + result.substring(match.end());
    }

    static String fix(String sourceTag, String targetTag, String source, String result) {
        if (source == null || result == null || source.length() > 240 || result.length() > 260
                || COMPLEX.matcher(source).find()) return result;
        if ("eng_Latn".equals(sourceTag) && "deu_Latn".equals(targetTag)) {
            Matcher shift = SHIFT.matcher(result);
            if (shift.find() && once(EARLIER, source) && !COMPLEX.matcher(result).find()
                    && !OTHER_SHIFT.matcher(source + " " + result).find() && once(SHIFT, result))
                return result.substring(0, shift.start(1)) + "vorverlegen" + result.substring(shift.end(1));
        }
        if ("deu_Latn".equals(sourceTag) && "eng_Latn".equals(targetTag)) {
            Matcher pound = POUND.matcher(result);
            // Only one weight on either side. A second quantity could refer to a different item.
            if (pound.find() && HALF_KILO.matcher(source).find() && once(MASS, source) && once(MASS, result)
                    && !COMPLEX.matcher(result).find())
                result = replace(result, pound, "half a kilo");

            Matcher moved = MOVED.matcher(result);
            if (moved.find() && (moved.start() == 0 || !COMPLEX.matcher(result).find())
                    && once(MOVE, source) && once(FIRST_PERSON, source) && !GROUP.matcher(source).find()
                    && once(MOVED, result))
                return replace(result, moved, "since the move");
        }
        return result;
    }
}
