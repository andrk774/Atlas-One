package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local English-to-Russian repairs for orders, changed plans and travel. */
final class Service416 {
    private Service416() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "ATX46[0-9]+ZX|[.?!].*\\p{L}|(?<![0-9]):|:(?![0-9])");
    private static final String START = "(?<![\\p{L}\\p{N}_-])";
    private static final String END = "(?![\\p{L}\\p{N}_-])";

    // Only an objectless order at the end of the clause.
    private static final Pattern ORDER = Pattern.compile(START + "while (i|we) order[.?!]?$");
    private static final Pattern ORDER_RU = Pattern.compile(
            START + "([Пп]ока )((?:я заказываю)|(?:мы заказываем))(?=[.?!]?$)");

    // A final "after all" can reverse an expectation. Leave explanations
    // ("After all, ...") and translations already carrying this nuance alone.
    private static final Pattern CHANGE = Pattern.compile(
            START + "(?:won't|will not) need [a-z0-9' -]+,? after all[.!]?$");
    private static final Pattern ALREADY = Pattern.compile(
            "(?iu)" + START + "(?:вс[её](?:-таки)?|таки|же|в итоге|в конце концов|вопреки|оказывается|" +
            "оказалось|выяснилось|теперь|уже|ведь|на самом деле|как ни странно)" + END);
    private static final Pattern NEED = Pattern.compile(
            START + "([Нн]е понадоб(?:ится|ятся))" + END);

    private static final Pattern TRAIN = Pattern.compile(
            START + "(?:nearly|almost) missed (?:the|a|my|your|his|her|our|their) (?:last |first |next )?train" + END +
            "(?=[,.?!]|$| (?:to|from|for|because|when|as|after|due|yesterday|today|this|last)\\b)");
    private static final Pattern TRAIN_RU = Pattern.compile(
            START + "([Чч]уть|[Ее]два) не пропустил([аи]?) " +
            "((?:(?:мой|твой|наш|ваш|свой|его|е[её]|их|первый|последний|следующий) ){0,2}поезд)" + END +
            "(?=[,.?!]|$| (?:до|в|из|из-за|на|утром|вчера|сегодня)" + END + ")");

    private static final Pattern DESK = Pattern.compile(
            START + "leave [a-z0-9' -]+ with whoever(?:'s| is) at the front desk[.?!]?$");
    private static final Pattern DESK_RU = Pattern.compile(
            START + "([Оо]ставь(?:те)? [а-яёА-ЯЁ0-9 -]+ )с тем, кто на стойке(?=[.?!]?$)");

    static String fix(String source, String result) {
        if (source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String en = source.toLowerCase(Locale.ROOT).replace('’', '\'');
        Matcher order = ORDER.matcher(en);
        if (order.find()) {
            Matcher ru = ORDER_RU.matcher(result);
            boolean singular = order.group(1).equals("i");
            if (ru.find() && singular == ru.group(2).startsWith("я "))
                return ru.replaceFirst(singular ? "$1я делаю заказ" : "$1мы делаем заказ");
        }
        if (CHANGE.matcher(en).find() && !ALREADY.matcher(result).find()) {
            Matcher need = NEED.matcher(result);
            if (need.find()) {
                int start = need.start();
                if (need.find()) return result;
                return result.substring(0, start) + (result.charAt(start) == 'Н' ? "Всё-таки н" : "всё-таки н")
                        + result.substring(start + 1);
            }
        }
        if (TRAIN.matcher(en).find()) {
            Matcher train = TRAIN_RU.matcher(result);
            if (train.find() && !train.find()) return train.replaceFirst("$1 не опоздал$2 на $3");
        }
        if (DESK.matcher(en).find() && !result.contains("вместе с тем"))
            return DESK_RU.matcher(result).replaceFirst("$1тому, кто будет за стойкой регистрации");
        return result;
    }
}
