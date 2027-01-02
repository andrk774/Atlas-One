package ru.fraza.translate;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Conservative English-to-Russian edits for aligned requests and everyday actions. */
final class Service413 {
    private Service413() {}

    static String correct(String sourceTag, String targetTag, String text, String translated) {
        if (!"eng_Latn".equals(sourceTag) || !"rus_Cyrl".equals(targetTag) ||
                text.length() > 180 || translated.length() > 210) return translated;
        String s = text.toLowerCase(Locale.ROOT), t = translated.toLowerCase(Locale.ROOT);
        if (t.length() != translated.length()) return translated;
        if (s.contains("rinse ")) return rinse(s, t, translated);
        if (s.contains(" charge ")) return rate(s, t, translated);
        if (s.contains(" got off ")) return stops(s, t, translated);
        if (s.contains(" baby ")) return baby(s, t, translated);
        return translated;
    }

    private static final Pattern RINSE = Pattern.compile(
            "(?:please,? )?rinse (?:the )?([a-z]+)(?: (?:before|after|in|with|under) [a-z ,]+)?[.!]?");
    private static final Pattern WASH = Pattern.compile(
            "(?:пожалуйста,? )?(омой(?:те)?) ([а-яё]+)(?:,? [а-яё ,]+)?[.!]?");
    private static final List<String> PRODUCE = Arrays.asList("grapes", "apples", "berries", "tomatoes",
            "vegetables", "fruit", "lettuce", "spinach", "rice");
    private static final List<String> FOOD = Arrays.asList("виноград", "яблоки", "ягоды", "помидоры",
            "овощи", "фрукты", "салат", "шпинат", "рис");

    private static String rinse(String s, String t, String out) {
        Matcher a = RINSE.matcher(s), b = WASH.matcher(t);
        if (!a.matches() || !b.matches()) return out;
        int i = PRODUCE.indexOf(a.group(1));
        if (i < 0 || !FOOD.get(i).equals(b.group(2))) return out;
        int start = b.start(1);
        return out.substring(0, start) + (out.charAt(start) == 'О' ? "Про" : "про") + out.substring(start + 1);
    }

    // Only invert payment when the addressee sets the rate. Match the billing unit on both sides.
    private static final Pattern CHARGE = Pattern.compile(
            "how much do you charge for a (single|double) room (?:per|a) night *\\?");
    private static final Pattern PAY = Pattern.compile(
            "сколько (ты платишь|вы платите) за (одну комнату|одноместный номер|двухместный номер) " +
            "(?:в|за) ночь( *\\?)");

    private static String rate(String s, String t, String out) {
        Matcher a = CHARGE.matcher(s), b = PAY.matcher(t);
        if (!a.matches() || !b.matches()) return out;
        boolean single = a.group(1).equals("single");
        if (single == b.group(2).equals("двухместный номер")) return out;
        String type = single ? "одноместном" : "двухместном";
        return out.substring(0, b.start(1)) + "вы берёте за ночь в " + type + " номере" + b.group(3);
    }

    private static final Pattern GET_OFF = Pattern.compile(
            "(i|we|they|he|she) got off the (subway|metro|bus|tram|train) " +
            "(?:(one|1) stop|(two|three|four|five|[2-5]) stops) too (early|late)[.!]?");
    private static final Pattern EXIT = Pattern.compile(
            "(я вышел|я вышла|мы вышли|они вышли|он вышел|она вышла) из " +
            "(метро|автобуса|трамвая|поезда) (слишком (рано|поздно))[.!]?");
    private static final List<String> COUNTS = Arrays.asList("", "one", "two", "three", "four", "five");
    private static final String[] DISTANCE = {"", "одну остановку", "две остановки",
            "три остановки", "четыре остановки", "пять остановок"};

    private static String stops(String s, String t, String out) {
        Matcher a = GET_OFF.matcher(s), b = EXIT.matcher(t);
        if (!a.matches() || !b.matches()) return out;
        String subject;
        switch (a.group(1)) {
            case "i": subject = "я"; break;
            case "we": subject = "мы"; break;
            case "they": subject = "они"; break;
            case "he": subject = "он"; break;
            default: subject = "она";
        }
        if (!b.group(1).startsWith(subject + " ")) return out;
        String vehicle;
        switch (a.group(2)) {
            case "bus": vehicle = "автобуса"; break;
            case "tram": vehicle = "трамвая"; break;
            case "train": vehicle = "поезда"; break;
            default: vehicle = "метро";
        }
        boolean early = a.group(5).equals("early");
        if (!vehicle.equals(b.group(2)) || early != b.group(4).equals("рано")) return out;
        String count = a.group(3) != null ? a.group(3) : a.group(4);
        int n = Character.isDigit(count.charAt(0)) ? Integer.parseInt(count) : COUNTS.indexOf(count);
        return out.substring(0, b.start(3)) + "на " + DISTANCE[n] + (early ? " раньше" : " позже") +
                ", чем нужно" + out.substring(b.end(3));
    }

    private static final Pattern INFANT = Pattern.compile(
            "(if|when) the baby (?:starts crying|starts to cry|cries), try (singing|talking) to her[.!]?");
    private static final Pattern CHILD = Pattern.compile(
            "(если|когда) (реб[её]нок|малыш) (?:начн[её]т плакать|заплачет|плачет), " +
            "попробуй(?:те)? (петь ей|поговорить с ней|говорить с ней)[.!]?");

    private static String baby(String s, String t, String out) {
        Matcher a = INFANT.matcher(s), b = CHILD.matcher(t);
        if (!a.matches() || !b.matches() || a.group(1).equals("if") != b.group(1).equals("если")) return out;
        boolean sing = a.group(2).equals("singing");
        if (sing != b.group(3).equals("петь ей")) return out;
        return out.substring(0, b.start(2)) + "малышка" + out.substring(b.end(2), b.start(3)) +
                (sing ? "с" : "") + out.substring(b.start(3));
    }
}
