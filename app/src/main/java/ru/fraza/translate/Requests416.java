package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repair lost modifiers in short Russian-to-English requests and leak reports. */
final class Requests416 {
    private Requests416() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");

    private static final Pattern ORDER = Pattern.compile(
            "(?<![\\p{L}\\p{N}_-])(?:можно|дайте|сделайте|принесите|закажу|хочу) +(?:мне |нам )?" +
            "(кофе|чай|латте|капучино) +(?:с собой|навынос|на вынос) +и +ещ[её] +один +" +
            "(пустой )?стакан(?:чик)?(?=$|[,.?!]| +пожалуйста(?![\\p{L}\\p{N}_-]))");
    private static final Pattern ORDER_EN = Pattern.compile(
            "(?i)\\b(coffee|tea|latte|cappuccino)( to go)?( +and +)" +
            "(another drink|(?:another|an extra) (?:empty )?(?:cup|glass))(?=$|[,.?!]| +please\\b)");
    private static final Pattern TAKEOUT = Pattern.compile("(?i)\\b(?:to go|take[ -]?(?:away|out)|to take)\\b");

    private static String order(String source, String result) {
        Matcher ru = ORDER.matcher(source), en = ORDER_EN.matcher(result);
        if (!ru.find() || !en.find() || (en.group(2) == null && TAKEOUT.matcher(result).find()))
            return result;
        String drink;
        switch (ru.group(1)) {
            case "кофе": drink = "coffee"; break;
            case "чай": drink = "tea"; break;
            case "латте": drink = "latte"; break;
            default: drink = "cappuccino";
        }
        if (!drink.equalsIgnoreCase(en.group(1))) return result;
        String extra = en.group(4);
        if (extra.equalsIgnoreCase("another drink"))
            extra = ru.group(2) == null ? "an extra cup" : "an extra empty cup";
        int start = en.end(1), end = en.end();
        String change = (en.group(2) == null ? " to go" : en.group(2)) + en.group(3) + extra;
        if (ru.find() || en.find()) return result;
        return result.substring(0, start) + change + result.substring(end);
    }

    private static final String LEAK = "(?:опять|снова) +(?:по|про)текла";
    private static final Pattern REPEATED_LEAK = Pattern.compile(
            "(?<![\\p{L}\\p{N}_-])(?:" + LEAK + " +труба|труба +" + LEAK + "|(?:опять|снова) +начала протекать труба|" +
            "(?:опять|снова) +(?:пот[её]к|прот[её]к|начал протекать) +кран)(?![\\p{L}\\p{N}_-])");
    private static final Pattern OTHER_EVENT = Pattern.compile(
            "[,?]|(?<![\\p{L}\\p{N}_-])(?:если|когда|не|другая|другой|ещ[её]|и|или|что|бы|ли|будто|чтобы)(?![\\p{L}\\p{N}_-])");
    private static final Pattern ANOTHER = Pattern.compile(
            "(?i)\\bthere was another (pipe|tap|faucet)(?=$|[.!]| +(?:in|on|at|under|above|near|upstairs|downstairs|yesterday)\\b)");
    private static final Pattern ALREADY_LEAKING = Pattern.compile("(?i)\\b(?:again|leak\\w*|drip\\w*|burst)\\b");

    private static String leak(String source, String result) {
        Matcher ru = REPEATED_LEAK.matcher(source), en = ANOTHER.matcher(result);
        if (!ru.find() || !en.find() || OTHER_EVENT.matcher(source).find() ||
                ALREADY_LEAKING.matcher(result).find() ||
                ru.group().contains("труба") != en.group(1).equalsIgnoreCase("pipe")) return result;
        int start = en.start(), end = en.end();
        String article = Character.isUpperCase(result.charAt(start)) ? "A " : "a ";
        String noun = en.group(1);
        if (ru.find() || en.find()) return result;
        return result.substring(0, start) + article + noun + " started leaking again" + result.substring(end);
    }

    // Verify the destination day in both languages. The current booking may also use 'for'.
    private static final Pattern MOVE = Pattern.compile(
            "(?<![\\p{L}\\p{N}_-])перенести +(?:при[её]м|запись|встречу|визит) +на +" +
            "(понедельник|вторник|среду|четверг|пятницу|субботу|воскресенье)(?![\\p{L}\\p{N}_-])");
    private static final Pattern POSTPONE = Pattern.compile(
            "(?i)\\bpostpone +(?:the|my|our|your|his|her|their|an|a) +(?:appointment|meeting|visit) +" +
            "(for) +((?:mon|tues|wednes|thurs|fri|satur|sun)day)(?=$|[,.?!]| +(?:at|please)\\b)");
    private static final String[] DAYS = {"понедельник", "вторник", "среду", "четверг", "пятницу", "субботу", "воскресенье"};
    private static final String[] EN_DAYS = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};

    static String fix(String source, String result) {
        if (source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String ru = source.toLowerCase(Locale.ROOT);
        if (ru.contains("стакан")) return order(ru, result);
        if (ru.contains("труба") || ru.contains("кран")) return leak(ru, result);
        Matcher move = MOVE.matcher(ru), destination = POSTPONE.matcher(result);
        if (!move.find() || !destination.find()) return result;
        for (int i = 0; i < DAYS.length; i++) {
            if (DAYS[i].equals(move.group(1)) && EN_DAYS[i].equalsIgnoreCase(destination.group(2))) {
                int start = destination.start(1), end = destination.end(1);
                if (move.find() || destination.find()) return result;
                return result.substring(0, start) + "to" + result.substring(end);
            }
        }
        return result;
    }
}
