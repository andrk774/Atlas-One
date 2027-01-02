package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repairs limited to a missing choice, a member of a pair, or opening hours. */
final class Plans417 {
    private Plans417() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");

    // The infinitive has no expressed subject or object. Recover "some"
    // only when the model has already supplied a quantity in the first clause.
    private static final Pattern STOCK = Pattern.compile(
            "(?<![\\p{L}\\p{N}-])у +нас +(?:ещ[её] +)?(?:есть|остал(?:ось|ись|ся|ась)) +[а-яё-]+(?: +[а-яё-]+){0,2},? +" +
            "или +(?:мне +)?(?:взять|купить|докупить|захватить) +по +(?:дороге|пути)\\?$");
    private static final Pattern GAP = Pattern.compile(
            "(?i)\\bdo +we +(?:still +)?have +(?:any(?: +more)?|some|enough) +[a-z-]+(?: +[a-z-]+){0,2}" +
            "(,? +or +)(?=on +(?:the|my) +way\\?$)");

    // Distinguish a missing half of a pair from a request for an additional item.
    private static final Pattern MISSING = Pattern.compile(
            "(?<![\\p{L}\\p{N}-])(?:не +могу|не +можем|не +получается) +найти +втор(?:ой|ую) +" +
            "(наушник|носок|ботинок|перчатку|варежку|туфлю)(?![\\p{L}\\p{N}-])");
    private static final Pattern SECOND = Pattern.compile(
            "(?i)\\bfind +(?:a|the) +second +(headphone|earphone|earbud|sock|boot|glove|mitten|shoe)" +
            "(?=$|[.!?]| +(?:in|on|under|anywhere)\\b)");
    private static final Pattern STRUGGLE = Pattern.compile("(?i)^there(?:['’]s| +is) +no +way +I +can +find +");

    private static String pair(String ru, String result) {
        Matcher source = MISSING.matcher(ru), second = SECOND.matcher(result);
        if (!source.find() || !second.find()) return result;
        String noun;
        switch (source.group(1)) {
            case "наушник": noun = "earbud"; break;
            case "носок": noun = "sock"; break;
            case "ботинок": noun = "boot"; break;
            case "перчатку": noun = "glove"; break;
            case "варежку": noun = "mitten"; break;
            case "туфлю": noun = "shoe"; break;
            default: return result;
        }
        String word = second.group(1).toLowerCase(Locale.ROOT);
        if (!word.equals(noun) && !(noun.equals("earbud") &&
                (word.equals("headphone") || word.equals("earphone")))) return result;
        if (source.find() || second.find()) return result;
        String repaired = second.replaceFirst("find the other " + noun);
        return ru.contains("никак не могу") ? STRUGGLE.matcher(repaired).replaceFirst("I can't seem to find ") : repaired;
    }

    private static final Pattern HOURS = Pattern.compile(
            "(?<![\\p{L}\\p{N}-])(?:во +сколько|когда) +(?:(?:сегодня|завтра|обычно) +)?" +
            "(?:почта +(открывается|закрывается)|(открывается|закрывается) +почта)(?![\\p{L}\\p{N}-])");
    private static final Pattern MAIL = Pattern.compile(
            "(?i)\\b(?:what +time|when) +(?:does +)?(?:the +)?(mail|post) +(opens?|closes?)\\b");

    static String fix(String source, String result) {
        if (source == null || result == null || source.length() > 200 || result.length() > 240
                || UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String ru = source.toLowerCase(Locale.ROOT);
        if (ru.contains("найти")) return pair(ru, result);
        if (STOCK.matcher(ru).find()) {
            Matcher gap = GAP.matcher(result);
            if (gap.find()) return result.substring(0, gap.start(1)) + ", or should I pick some up "
                    + result.substring(gap.end());
        }
        Matcher hours = HOURS.matcher(ru), mail = MAIL.matcher(result);
        if (hours.find() && mail.find() && !ru.contains("электронн") && !ru.contains("приложени")) {
            boolean opens = hours.group().contains("открывается");
            if (opens == mail.group(2).toLowerCase(Locale.ROOT).startsWith("open")) {
                int start = mail.start(1), end = mail.end(1);
                if (!mail.group().toLowerCase(Locale.ROOT).contains("the ")) {
                    return result.substring(0, start) + "the post office" + result.substring(end);
                }
                return result.substring(0, start) + "post office" + result.substring(end);
            }
        }
        return result;
    }
}
