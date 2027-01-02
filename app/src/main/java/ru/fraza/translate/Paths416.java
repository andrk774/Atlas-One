package ru.fraza.translate;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local English-to-Russian repairs for apartment locations and trail closures. */
final class Paths416 {
    private Paths416() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "ATX46[0-9]+ZX|[.?!].*\\p{L}|(?<![0-9]):|:(?![0-9])");

    // A final location modifying the neighbor, not a direction of travel.
    private static final Pattern NEIGHBOR = Pattern.compile(
            "(?<![\\p{L}\\p{N}_-])(?:with|for|from|to|about|ask|asked|meet|met|know) " +
            "(?:(?:the|my|our|your|his|her|their) )?neighbou?r(s?) across the hall[.?!]?$");
    private static final Pattern HALL = Pattern.compile(
            "(?<![\\p{L}\\p{N}_-])([Сс]осед(?:(и|ей|ям|ями|ях)|а|у|ом|е|ка|ке|ку|кой|ки)?) " +
            "через коридор(?=[.?!]?$)");

    // Limit the noun switch to unmodified subjects so no masculine adjective
    // is left behind. Match the tense before changing predicate agreement.
    private static final Pattern TRAIL = Pattern.compile(
            "(?:^| )(?:the|a|this|that) trail (was|is|will be) closed[.?!]?$");
    private static final Pattern TRACK = Pattern.compile(
            "(?:^|, | (?:что|когда|если|поскольку|ведь|и|а|но|теперь|сегодня|вчера) )" +
            "(([Сс])лед (был |будет )?закрыт)(?=[.?!]?$)");

    static String fix(String source, String result) {
        if (source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String en = source.toLowerCase(Locale.ROOT);
        Matcher neighbor = NEIGHBOR.matcher(en);
        if (neighbor.find()) {
            Matcher hall = HALL.matcher(result);
            if (hall.find() && neighbor.group(1).isEmpty() == (hall.group(2) == null))
                return hall.replaceFirst("$1 напротив");
        }
        Matcher trail = TRAIL.matcher(en);
        if (trail.find()) {
            Matcher track = TRACK.matcher(result);
            if (!track.find()) return result;
            String tense = trail.group(1);
            String verb = tense.equals("was") ? "был " : tense.equals("is") ? null : "будет ";
            if (!Objects.equals(verb, track.group(3))) return result;
            String noun = track.group(2).equals("С") ? "Тропа " : "тропа ";
            String predicate = verb == null ? "" : tense.equals("was") ? "была " : verb;
            return result.substring(0, track.start(1)) + noun + predicate + "закрыта" + result.substring(track.end(1));
        }
        return result;
    }
}
