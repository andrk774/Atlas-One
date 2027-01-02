package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small local EN→RU edits only where the source and a suspect rendering agree. */
final class Requests417 {
    private Requests417() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`:]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");
    private static final String AUDIO = "(?:the |your |my )?(music|sound|volume|radio)";
    private static final Pattern LOWER = Pattern.compile("\\bturn(?:ed|ing|s)? (?:down " + AUDIO +
            "|" + AUDIO + " down)\\b(?!-)");
    private static final Pattern OFF = Pattern.compile(
            "(?<![\\p{L}\\p{N}])выключ(ить|ите|и|ил[аи]?) (музыку|звук|громкость|радио)(?![\\p{L}\\p{N}])( немного(?![\\p{L}\\p{N}]))?");
    private static final Pattern OTHER_ACTION = Pattern.compile("\\b(off|mute|silence|stop|zero|shut)\\b");

    private static String lower(String en, String ru, String original) {
        Matcher a = LOWER.matcher(en), b = OFF.matcher(ru);
        if (!a.find() || !b.find() || OTHER_ACTION.matcher(en).find()) return original;
        String noun = a.group(1) == null ? a.group(2) : a.group(1);
        switch (noun) {
            case "music": if (!b.group(2).equals("музыку")) return original; break;
            case "radio": if (!b.group(2).equals("радио")) return original; break;
            default: if (!b.group(2).matches("звук|громкость")) return original;
        }
        String ending = b.group(1);
        String verb = "убав" + (ending.equals("и") ? "ь" : ending.equals("ите") ? "ьте" : ending);
        String phrase = verb + " " + b.group(2);
        if (b.group(3) != null)
            phrase = ending.equals("ить") && b.start() > 0 ? "немного " + phrase :
                    verb + " немного " + b.group(2);
        if (Character.isUpperCase(original.charAt(b.start())))
            phrase = Character.toUpperCase(phrase.charAt(0)) + phrase.substring(1);
        String out = original.substring(0, b.start()) + phrase + original.substring(b.end());
        return a.find() || b.find() ? original : out;
    }

    // A bare party size is distinct from a time, duration, price or seat count.
    private static final String[] NUM = {"two","three","four","five","six","seven","eight","nine","ten"};
    private static final String[] CARDINAL = {"два","три","четыре","пять","шесть","семь","восемь","девять","десять"};
    private static final String[] PARTY = {"двоих","троих","четверых","пятерых","шестерых","семерых","восьмерых","девятерых","десятерых"};
    private static final Pattern TABLE = Pattern.compile("\\btable for (" + String.join("|", NUM) +
            "|[2-9]|10)(?=$|[?!]|\\.$|, please\\b| (?:people|guests|at|please)\\b)");
    private static final Pattern SEATS = Pattern.compile("(?<![\\p{L}\\p{N}])столик на (" + String.join("|", CARDINAL) +
            "|[2-9]|10)(?=$|[?!]|\\.$|, пожалуйста(?![\\p{L}\\p{N}])| (?:в|к|на|пожалуйста)(?![\\p{L}\\p{N}]))");

    private static String party(String en, String ru, String original) {
        Matcher a = TABLE.matcher(en), b = SEATS.matcher(ru);
        if (!a.find() || !b.find()) return original;
        for (int i = 0; i < NUM.length; i++) {
            String digits = Integer.toString(i + 2);
            if (!(a.group(1).equals(NUM[i]) || a.group(1).equals(digits)) ||
                    !(b.group(1).equals(CARDINAL[i]) || b.group(1).equals(digits))) continue;
            String prefix = original.substring(0, b.start(1));
            if (en.substring(0, a.start()).endsWith("get a ") && prefix.endsWith(" достать столик на "))
                prefix = original.substring(0, b.start() - "достать ".length()) + "найти " +
                        original.substring(b.start(), b.start(1));
            String out = prefix + PARTY[i] + original.substring(b.end(1));
            return a.find() || b.find() ? original : out;
        }
        return original;
    }

    private static final Pattern EASE = Pattern.compile("\\brain (?:finally )?lets? up\\b");
    private static final Pattern RISE = Pattern.compile("(?<![\\p{L}\\p{N}])дождь (?:наконец )?(?:не )?(поднимется|поднялся|поднимается)(?![\\p{L}\\p{N}])");
    private static String rain(String en, String ru, String original) {
        Matcher a = EASE.matcher(en), b = RISE.matcher(ru);
        if (!a.find() || !b.find()) return original;
        String verb = b.group(1).equals("поднимется") ? "утихнет" :
                b.group(1).equals("поднялся") ? "утих" : "стихает";
        String out = original.substring(0, b.start(1)) + verb + original.substring(b.end(1));
        return a.find() || b.find() ? original : out;
    }

    // Move tomorrow next to the future verb only in a simple delivery clause.
    private static final Pattern DROP = Pattern.compile("\\b(?:i'll|i will) drop off (?:your|the|my|our) ");
    private static final Pattern ROUTE = Pattern.compile("\\bon (?:my|the) way (?:home|to (?:work|school)) tomorrow\\b");
    private static final Pattern DELIVERY = Pattern.compile("^я привезу ");
    private static final Pattern WHEN = Pattern.compile("(?<![\\p{L}\\p{N}])по (?:пути|дороге) (?:домой|на работу|в школу)( завтра)(?=[.!]?$)");
    private static String delivery(String en, String ru, String original) {
        Matcher when = WHEN.matcher(ru);
        if (!DROP.matcher(en).lookingAt() || !ROUTE.matcher(en).find() ||
                !DELIVERY.matcher(ru).find() || !when.find() ||
                en.contains(",") || ru.contains(",") || ru.contains(" и ") || en.contains(" and ")) return original;
        return original.substring(0, 1) + " завтра завезу " +
                original.substring("я привезу ".length(), when.start(1)) + original.substring(when.end(1));
    }

    static String fix(String source, String result) {
        if (source == null || result == null || source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String en = source.toLowerCase(Locale.ROOT).replace('’', '\'');
        String ru = result.toLowerCase(Locale.ROOT);
        if (ru.length() != result.length()) return result;
        if (en.contains("turn") && en.contains("down")) return lower(en, ru, result);
        if (en.contains("table for ")) return party(en, ru, result);
        if (en.contains("rain ")) return rain(en, ru, result);
        if (en.contains("drop off ")) return delivery(en, ru, result);
        return result;
    }
}
