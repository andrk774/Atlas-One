package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** English-to-Russian edits for suggested journeys and their timing. */
final class Transit417 {
    private Transit417() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`:]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");
    private static final Pattern WAIT = Pattern.compile("^let(?:'s| us) wait (?:until|till) ");
    private static final Pattern THEN = Pattern.compile(
            "^давай(?:те)? подожд([её])м, пока [^,.!?]+(, прежде чем мы )(?=[а-яё]+(?:[её]м|им)(?:ся)?(?![\\p{L}\\p{N}]))");
    private static final Pattern WALK = Pattern.compile(
            "\\b(?:might|may) as well walk(?=$|[,.!?]| (?:home|there|to|since|because|if|while|now|instead)\\b)");
    private static final Pattern GO = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:мог(?:ли|ла|ло)? бы|можно(?: и)?|лучше) (?:пойти|идти|дойти|пройти|отправиться)" +
            "(?=$|[,.!?]| (?:до|в|к|на|домой|туда|обратно|раз|если|поскольку|потому)(?![\\p{L}\\p{N}]))");
    private static final Pattern WEATHER = Pattern.compile("\\bstop(?:ped|s)? (raining|snowing)\\b");
    private static final Pattern INCOMPLETE = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(дождь|снег) (?:уже |наконец |не )?(перестал|перестанет)(?=[,.!?]|$)");

    // A scheduled vehicle runs on certain days. A driver, station or engine works.
    private static final Pattern TIMETABLE = Pattern.compile(
            "\\b(ferry|train|bus|tram) (?:still )?runs? on (?:weekends|weekdays|(?:mon|tues|wednes|thurs|fri|satur|sun)days)\\b");
    private static final Pattern OPERATES = Pattern.compile(
            "(?<![\\p{L}\\p{N}-])(паром|поезд|автобус|трамвай) (?:вс[её] ещ[её] |ещ[её] )?(работает)(?= по (?:выходным|будням|понедельникам|вторникам|средам|четвергам|пятницам|субботам|воскресеньям)(?![\\p{L}\\p{N}-]))");
    private static boolean sameVehicle(String en, String ru) {
        switch (en) {
            case "ferry": return ru.equals("паром");
            case "train": return ru.equals("поезд");
            case "bus": return ru.equals("автобус");
            default: return ru.equals("трамвай");
        }
    }

    static String fix(String source, String result) {
        if (source == null || result == null || source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String en = source.toLowerCase(Locale.ROOT).replace('’', '\'');
        String ru = result.toLowerCase(Locale.ROOT);
        if (ru.length() != result.length()) return result;

        Matcher timetable = TIMETABLE.matcher(en), operates = OPERATES.matcher(ru);
        if (timetable.find() && operates.find() && sameVehicle(timetable.group(1), operates.group(1))) {
            int start = operates.start(2), end = operates.end(2);
            if (!timetable.find() && !operates.find())
                return result.substring(0,start) + "ходит" + result.substring(end);
        }

        // Coordinate only two actions with a shared first-person plural subject.
        if (WAIT.matcher(en).find() && en.contains(" before we ")) {
            Matcher then = THEN.matcher(ru);
            if (then.find()) {
                result = new StringBuilder(result).replace(then.start(2), then.end(2), ", и тогда ")
                        .replace(then.start(1), then.end(1), "ё").toString();
                ru = result.toLowerCase(Locale.ROOT);
            }
        }

        // Bare перестать needs an infinitive. Preserve an existing complement.
        Matcher weather = WEATHER.matcher(en), incomplete = INCOMPLETE.matcher(ru);
        if (weather.find() && incomplete.find() &&
                weather.group(1).equals("raining") == incomplete.group(1).equals("дождь")) {
            String verb = incomplete.group(2).equals("перестал") ? "прекратился" : "прекратится";
            String edited = result.substring(0, incomplete.start(2)) + verb + result.substring(incomplete.end());
            if (!weather.find() && !incomplete.find()) {
                result = edited;
                ru = result.toLowerCase(Locale.ROOT);
            }
        }

        Matcher walk = WALK.matcher(en), go = GO.matcher(ru);
        if (!ru.contains("пешком") && walk.find() && go.find()) {
            int pos = go.end();
            if (!walk.find() && !go.find()) return result.substring(0, pos) + " пешком" + result.substring(pos);
        }
        return result;
    }
}
