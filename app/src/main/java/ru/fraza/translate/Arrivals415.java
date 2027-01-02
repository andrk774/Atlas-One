package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local English-to-Russian repairs for arrival deadlines and relative locations. */
final class Arrivals415 {
    private Arrivals415() {}

    // Avoid moving a phrase across sentence boundaries or into a literal. Keep clock times.
    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "ATX46[0-9]+ZX|[.?!].*\\p{L}|(?<![0-9]):|:(?![0-9])");
    private static final Pattern HOME = Pattern.compile(
            "\\b(?:be(?: back)?|get|come|arrive|return) home in time for (?:the )?" +
            "(breakfast|lunch|dinner|supper|movie|film|concert|game|match|play|show)\\b");
    private static final Pattern DEADLINE = Pattern.compile(
            "(?iu)(?<![\\p{L}\\p{N}_])буд(у|ешь|ет|ем|ете|ут)( ли(?: (?:я|ты|он|она|мы|вы|они))?)? дома вовремя к " +
            "(завтраку|обеду|ужину|фильму|концерту|игре|матчу|спектаклю|шоу|передаче)(?![\\p{L}\\p{N}_-])");

    private static final Pattern ACROSS = Pattern.compile(
            "\\b(?:caf[eé]|bakery|shop|store|restaurant|bar|diner|pharmacy|hotel|market|supermarket|" +
            "school|park|office|bank|house|building|library|hospital|station|is|are|was|were|lives?) " +
            "(?:(?:right|just|directly) )?across the (?:street|road)\\b(?![- ](?:from|to|and back)\\b)");
    private static final Pattern AMBIGUOUS = Pattern.compile(
            "\\b(?:opposite|facing|across from|on the contrary)\\b");
    // A genitive complement can name a landmark. Only consume the literal road or street.
    private static final Pattern OPPOSITE = Pattern.compile(
            " напротив(?: дороги| улицы)?(?=$|[.,!?;:]| (?:дела(?:ет|ют)|готов(?:ит|ят)|пек(?:ут|[её]т)|" +
            "прода(?:ют|[её]т)|пода(?:ют|[её]т)|работа(?:ет|ют)|наход(?:ится|ятся)|" +
            "открыт[аоы]?|закрыт[аоы]?|был[аои]?|есть|стоит|жив[её]т|живут)(?![\\p{L}\\p{N}_]))");

    private static String eventTime(String event, String dative) {
        switch (dative) {
            case "завтраку": return event.equals("breakfast") ? dative : null;
            case "обеду": return event.equals("lunch") ? dative : null;
            case "ужину": return event.equals("dinner") || event.equals("supper") ? dative : null;
            case "фильму": return event.equals("movie") || event.equals("film") ? "началу фильма" : null;
            case "концерту": return event.equals("concert") ? "началу концерта" : null;
            case "игре": return event.equals("game") ? "началу игры" : null;
            case "матчу": return event.equals("match") || event.equals("game") ? "началу матча" : null;
            case "спектаклю": return event.equals("play") || event.equals("show") ? "началу спектакля" : null;
            case "шоу": return event.equals("show") ? "началу шоу" : null;
            case "передаче": return event.equals("show") ? "началу передачи" : null;
            default: return null;
        }
    }

    private static String arrival(String en, String result) {
        Matcher home = HOME.matcher(en), deadline = DEADLINE.matcher(result);
        if (!home.find() || !deadline.find()) return result;
        String when = eventTime(home.group(1), deadline.group(3));
        if (when == null) return result;
        int start = deadline.start(), end = deadline.end();
        String ending = deadline.group(1).toLowerCase(Locale.ROOT);
        String verb = (Character.isUpperCase(result.charAt(start)) ? "Успе" : "успе")
                + (ending.equals("у") ? "ю" : ending.equals("ут") ? "ют" : ending);
        String particle = deadline.group(2) == null ? "" : deadline.group(2);
        if (home.find() || deadline.find()) return result;
        return result.substring(0, start) + verb + particle + " домой к " + when + result.substring(end);
    }

    static String fix(String source, String result) {
        if (source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String en = source.toLowerCase(Locale.ROOT);
        String out = arrival(en, result);
        Matcher across = ACROSS.matcher(en), opposite = OPPOSITE.matcher(out);
        if (!across.find() || across.find() || AMBIGUOUS.matcher(en).find() || !opposite.find()) return out;
        int start = opposite.start() + 1, end = opposite.end();
        if (opposite.find() || out.contains("через дорогу") || out.contains("на другой стороне улицы")) return out;
        return out.substring(0, start) + "через дорогу" + out.substring(end);
    }
}
