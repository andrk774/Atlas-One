package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local sense repairs for short Russian requests and descriptions. */
final class Russian418 {
    private Russian418() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘\\x60]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");
    private static final String START = "(?<![\\p{L}\\p{N}_-])";
    private static final String END = "(?=$|[.!?]$)";

    // Indirect questions about getting off, with a dative subject.
    private static final Pattern EXIT = Pattern.compile(
            START + "на какой (?:остановке|станции) (мне|нам|им) (?:нужно |надо )?вы(?:ходить|йти)" + END);
    private static final Pattern DESTINATION = Pattern.compile(
            "(?i)\\b((?:which|what) (?:bus stop|stop|station)) (we|i|they)(?:['’](?:re|m)| (?:are|am)) going to" + END);
    private static final Pattern RECALL = Pattern.compile("^(?:ты не помнишь|вы не помните),? на какой ");

    private static String exit(String ru, String en) {
        Matcher dative = EXIT.matcher(ru), trip = DESTINATION.matcher(en);
        if (!dative.find() || !trip.find()) return en;
        String who = dative.group(1).equals("нам") ? "we" : dative.group(1).equals("мне") ? "I" : "they";
        if (!who.equalsIgnoreCase(trip.group(2))) return en;
        String lead = en.substring(0, trip.start());
        if (RECALL.matcher(ru).find() && ru.endsWith("?"))
            lead = lead.replaceFirst("^Don['’]t you remember ", "Do you remember ");
        return lead + trip.group(1) + " " + who + " should get off at" + en.substring(trip.end());
    }

    // A time proposal uses удобно in the sense of availability.
    private static final Pattern PROPOSAL = Pattern.compile(
            START + "(?:перенес[её]м|перенести|назначим|назначить|запланируем|запланировать) " +
            "(?:нашу )?(?:встречу|звонок|совещание|урок|занятие|интервью|собеседование) на ");
    private static final Pattern AVAILABLE = Pattern.compile(", если (?:тебе|вам) (?:так )?удобно" + END);
    private static final Pattern COMFORT = Pattern.compile(",? if you(?:['’]re| are) comfortable" + END);

    // In a handoff to a neighbour the floor identifies the person.
    private static final Pattern RESIDENT = Pattern.compile(
            START + "у (?:соседа|соседки) (?:с|со) (?:[а-яё]+го|[0-9]+-го) этажа" + END);
    private static final Pattern POSSESSION = Pattern.compile(
            "(?i)(\\b(?:left|leave|leaving) [^,!?]+?) (?:at|with) ((?:the|my|our) neighbou?r)['’]s " +
            "((?:first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|[0-9]+(?:st|nd|rd|th)) floor)" + END);

    // An elliptical order for a haircut can lose the object entirely.
    private static final Pattern FRINGE = Pattern.compile(
            "^(?:пожалуйста, |а )?мне (?:в этот раз |сегодня )?ч[её]лку (по)?короче(?:,? пожалуйста)?" + END);
    private static final Pattern CHECK = Pattern.compile(
            "^I(?:['’]m (?:gonna|going to) need| need|['’]d like| want) a shorter check" +
            "(?=(?: this time| today)?(?:,? please)?" + END + ")");

    static String fix(String source, String result) {
        if (source == null || result == null || source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String ru = source.toLowerCase(Locale.ROOT);
        if (ru.contains("на какой ")) return exit(ru, result);
        if (AVAILABLE.matcher(ru).find() && PROPOSAL.matcher(ru).find())
            return COMFORT.matcher(result).replaceFirst(", if that works for you");
        if (RESIDENT.matcher(ru).find())
            return POSSESSION.matcher(result).replaceFirst("$1 with $2 on the $3");
        Matcher fringe = FRINGE.matcher(ru);
        if (fringe.find())
            return CHECK.matcher(result).replaceFirst("I'd like my bangs " +
                    (fringe.group(1) == null ? "" : "a bit ") + "shorter");
        return result;
    }
}
