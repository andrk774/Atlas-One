package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Align a transit action and a spoken time with the source before repairing the local phrase. */
final class Transit416 {
    private Transit416() {}

    private static final Pattern ALIGHT = Pattern.compile(
            "^(?:давай(?:те)? |мы |нам (?:нужно|надо|пора) |(?:я|ты|вы) (?:должен|должна|должны) )?" +
            "(?:сойд[её]м|выйдем|выйти|сойти|выходим|сходим|выйди(?:те)?|сойди(?:те)?) " +
            "на (следующей|первой|второй|третьей|последней|этой) (остановке|станции)(?=$|[,.?!]| и )");
    private static final Pattern TRIP = Pattern.compile(
            "(?i)^((?:let['’]s|we(?:['’]ll| will)?|(?:we|i|you) (?:need to|must|have to|should)) )?" +
            "go to (the next|the first|the second|the third|the last|this) ((?:bus )?stop|station)(?=$|[,.?!]| and )");
    private static final String[] STOPS = {"следующей","первой","второй","третьей","последней","этой"};
    private static final String[] ORDINALS = {"the next","the first","the second","the third","the last","this"};

    private static boolean matchPair(String a, String b, String[] from, String[] to) {
        for (int i = 0; i < from.length; i++) if (a.equals(from[i])) return b.equalsIgnoreCase(to[i]);
        return false;
    }

    private static String alight(String source, String result) {
        Matcher ru = ALIGHT.matcher(source), en = TRIP.matcher(result);
        if (!ru.find() || !en.find() || !matchPair(ru.group(1), en.group(2), STOPS, ORDINALS)
                || ru.group(2).equals("станции") != en.group(3).equalsIgnoreCase("station")) return result;
        String subject = en.group(1);
        String prefix = subject == null ? (result.startsWith("G") ? "Get" : "get") : subject + "get";
        return prefix + " off at " + result.substring(en.start(2));
    }

    private static final String[] HOURS = {"une","deux","trois","quatre","cinq","six","sept","huit","neuf","dix","onze"};
    private static final String[] CLOCK = {"one","two","three","four","five","six","seven","eight","nine","ten","eleven"};
    private static final Pattern TIMETABLE = Pattern.compile(
            "^(?:le|un|ce) (?:(?:premier|dernier|prochain) )?(bus|autobus|train|tram|tramway)" +
            "(?: du (?:lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche))? passe (à|vers) " +
            "(" + String.join("|", HOURS) + ") (heures?) du (soir|matin)[.!]?$");
    private static final Pattern SCHEDULE = Pattern.compile(
            "(?i)\\b(bus|train|tram|streetcar) (leaves|departs|passes|comes by|passes by) " +
            "(at|around|about|approximately) (" + String.join("|", CLOCK) + ")(?: o['’]clock)?([.!]?)$");

    private static String schedule(String source, String result) {
        Matcher fr = TIMETABLE.matcher(source), en = SCHEDULE.matcher(result);
        if (!fr.matches() || !en.find() || fr.group(3).equals("une") != fr.group(4).equals("heure")
                || fr.group(2).equals("à") != en.group(3).equalsIgnoreCase("at")
                || !matchPair(fr.group(3), en.group(4), HOURS, CLOCK)) return result;
        String vehicle = fr.group(1), noun = en.group(1).toLowerCase(Locale.ROOT);
        if (!(vehicle.equals(noun) || vehicle.equals("autobus") && noun.equals("bus")
                || vehicle.startsWith("tram") && (noun.equals("tram") || noun.equals("streetcar")))) return result;
        String prefix = result.substring(0, en.start(2));
        if (prefix.contains(",") || prefix.matches("(?i).*(?:morning|evening|night|afternoon|\\d).*")) return result;
        return prefix + "comes by " + en.group(3) + " " + en.group(4)
                + (fr.group(5).equals("soir") ? " in the evening" : " in the morning") + en.group(5);
    }

    static String fix(String src, String dst, String text, String result) {
        if (!"eng_Latn".equals(dst) || text.length() > 180 || result.length() > 210) return result;
        if ("rus_Cyrl".equals(src)) return alight(text.toLowerCase(Locale.ROOT), result);
        if ("fra_Latn".equals(src)) return schedule(text.toLowerCase(Locale.ROOT), result);
        return result;
    }
}
