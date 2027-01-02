package ru.fraza.translate;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local edits for short, aligned Russian–English utterances. */
final class Slavic413 {
    private Slavic413() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\\r\\n\\t@/#=<>\\[\\]{}\"“”«»‘\\x60]|ATX46[0-9]+ZX|[.?!].*\\p{L}|(?<!\\p{L})['’]|['’](?!\\p{L})");

    static String correct(String src, String dst, String input, String out) {
        boolean en = "rus_Cyrl".equals(src) && "eng_Latn".equals(dst);
        boolean ru = "eng_Latn".equals(src) && "rus_Cyrl".equals(dst);
        if (!(en || ru) || input.length() > 180 || out.length() > 210 ||
                UNSAFE.matcher(input).find() || UNSAFE.matcher(out).find()) return out;
        String s = input.toLowerCase(Locale.ROOT).replace('’', '\'');
        String t = out.toLowerCase(Locale.ROOT).replace('’', '\'');
        if (t.length() != out.length()) return out;
        if (en) return preference(s, t, out);
        if (s.contains(" been taking ")) return lessons(s, t, out);
        return count(s, t, out);
    }

    private static final Pattern OPINION = Pattern.compile(
            "(?:как )?(?:(?:ты )?думаешь|(?:вы )?думаете), " +
            "(?:([а-яё]+) понравится|понравится ли ([а-яё]+)) так(?:ой|ая|ое) ([а-яё]+) *\\?");
    private static final Pattern REACTION = Pattern.compile(
            "do you think (?:that )?([a-z]+)('s gonna|'s going to| is gonna| is going to| are going to|" +
            "'re gonna|'re going to| will|'ll| would) (?:love|like) (this|that) ([a-z]+) *[.?]?");

    private static String preference(String s, String t, String out) {
        Matcher a = OPINION.matcher(s), b = REACTION.matcher(t);
        if (!a.matches() || !b.matches()) return out;
        String person = a.group(1) != null ? a.group(1) : a.group(2);
        String who = b.group(1), noun = b.group(4);
        switch (person) {
            case "маме": if (!who.matches("mom|mum|mother")) return out; break;
            case "папе": if (!who.matches("dad|father")) return out; break;
            case "бабушке": if (!who.matches("grandma|grandmother|granny")) return out; break;
            case "дедушке": if (!who.matches("grandpa|grandfather|granddad")) return out; break;
            case "ему": if (!who.equals("he")) return out; break;
            case "ей": if (!who.equals("she")) return out; break;
            case "им": if (!who.equals("they")) return out; break;
            default: return out;
        }
        switch (a.group(3)) {
            case "подарок": if (!noun.matches("present|gift")) return out; break;
            case "книга": if (!noun.equals("book")) return out; break;
            case "фильм": if (!noun.matches("film|movie")) return out; break;
            case "музыка": if (!noun.equals("music")) return out; break;
            case "игра": if (!noun.equals("game")) return out; break;
            case "платье": if (!noun.equals("dress")) return out; break;
            case "торт": if (!noun.equals("cake")) return out; break;
            default: return out;
        }
        if (!who.matches("he|she|they")) who = Character.toUpperCase(who.charAt(0)) + who.substring(1);
        String modal = b.group(2).equals(" would") ? " would" : " will";
        return out.substring(0, b.start(1)) + who + modal + " like " + b.group(3) + " kind of " + out.substring(b.start(4));
    }

    private static final List<String> EN_NUM = Arrays.asList(
            "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty".split(" "));
    private static final List<String> RU_NUM = Arrays.asList(
            "ноль один два три четыре пять шесть семь восемь девять десять одиннадцать двенадцать тринадцать четырнадцать пятнадцать шестнадцать семнадцать восемнадцать девятнадцать двадцать".split(" "));
    private static final Pattern PORTIONS = Pattern.compile(
            "(?:^| )(?:for|make|making|made|need|bake|baking|cook|cooking|want|buy|bought|ate) " +
            "([a-z]+|[1-9][0-9]{0,5}) (pancakes?|muffins?|do(?:ugh)?nuts?)[.?!]?$");
    // Only direct-case contexts. E.g. «для 3 блинов» needs the genitive plural.
    private static final Pattern FOOD = Pattern.compile(
            "(?:^| )(?:на|нужно|надо|хочу|сделать|приготовить|испечь|купить|съесть|купил[аи]?|съел[аи]?|сделал[аи]?) " +
            "([а-яё]+|[1-9][0-9]{0,5}) (блинч[ие]к|блин|панкейк|маффин|пончик)(?:и|ы|а|ов)?(?=[.?!]?$)");

    private static int cardinal(String token, List<String> words) {
        return Character.isDigit(token.charAt(0)) ? Integer.parseInt(token) : words.indexOf(token);
    }

    private static String count(String s, String t, String out) {
        Matcher a = PORTIONS.matcher(s), b = FOOD.matcher(t);
        if (!a.find() || !b.find()) return out;
        int n = cardinal(a.group(1), EN_NUM);
        if (n < 1 || n != cardinal(b.group(1), RU_NUM)) return out;
        String base = b.group(2);
        if (a.group(2).startsWith("pancake")) {
            if (!base.startsWith("блин") && !base.equals("панкейк")) return out;
            if (base.equals("блинчек")) base = "блинчик";
        } else if (!base.equals(a.group(2).startsWith("muffin") ? "маффин" : "пончик")) return out;
        int last = n % 10;
        String ending = n % 100 >= 11 && n % 100 <= 14 ? "ов" :
                last == 1 ? "" : last >= 2 && last <= 4 ? "а" : "ов";
        if (!out.regionMatches(b.start(2), b.group(2), 0, b.group(2).length())) return out;
        return out.substring(0, b.start(2)) + base + ending + out.substring(b.end());
    }

    private static final List<String> EN_MONTH = Arrays.asList(
            "january february march april may june july august september october november december".split(" "));
    private static final List<String> RU_MONTH = Arrays.asList(
            "января февраля марта апреля мая июня июля августа сентября октября ноября декабря".split(" "));
    private static final Pattern ONGOING = Pattern.compile(
            "(?:(?:my|our|their|his|her|your|the) )?([a-z]+)(?: has| have|'s|'ve) been taking " +
            "(?:[a-z]+ )?lessons since ([a-z]+|[12][0-9]{3})[.!]?");
    private static final String SINCE = "с ([а-яё]+|[12][0-9]{3}(?: года)?)";
    private static final Pattern PAST = Pattern.compile(
            "(?:" + SINCE + " )?(?:(?:мой|мо[яи]|наш[аи]?|ваш[аи]?|твой|тво[яи]|его|её|ее|их) )?([а-яё]+) " +
            "(?:" + SINCE + " )?(брал[аи]?) уроки(?: (?:игры на |по )?[а-яё]+)?(?: " + SINCE + ")?[.!]?");

    private static String lessons(String s, String t, String out) {
        Matcher a = ONGOING.matcher(s), b = PAST.matcher(t);
        if (!a.matches() || !b.matches()) return out;
        int month = EN_MONTH.indexOf(a.group(2));
        if (month < 0 && !Character.isDigit(a.group(2).charAt(0))) return out;
        String date = month < 0 ? a.group(2) : RU_MONTH.get(month);
        int dates = 0;
        for (int i : new int[]{1, 3, 5}) {
            if (b.group(i) == null) continue;
            if (!date.equals(b.group(i).replace(" года", ""))) return out;
            dates++;
        }
        if (dates != 1) return out;
        String subject = b.group(2), verb;
        switch (a.group(1)) {
            case "i": if (!subject.equals("я")) return out; verb = "беру"; break;
            case "we": if (!subject.equals("мы")) return out; verb = "берём"; break;
            case "you":
                if (!subject.matches("ты|вы")) return out;
                verb = subject.equals("ты") ? "берёшь" : "берёте";
                break;
            default:
                if (subject.matches("я|ты|вы|мы|не|никто")) return out;
                verb = b.group(4).equals("брали") ? "берут" : "берёт";
        }
        return out.substring(0, b.start(4)) + verb + out.substring(b.end(4));
    }
}
