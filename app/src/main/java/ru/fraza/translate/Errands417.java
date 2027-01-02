package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local repairs for ambiguous Russian modifiers in short everyday requests. */
final class Errands417 {
    private Errands417() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\r\n\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");
    private static final String START = "(?<![\\p{L}\\p{N}-])";
    private static final String END = "(?![\\p{L}\\p{N}-])";

    // A locative clause after a proposed meeting or change of place gives
    // a reason for the choice. Standalone calls for quiet are ambiguous.
    private static final Pattern MOVE = Pattern.compile(START +
            "(?:встретимся|увидимся|сядем|пересядем|пойд[её]м|перейд[её]м|поговорим|посидим)" + END);
    private static final Pattern PLACE = Pattern.compile(", +(там|тут|здесь) +(?:по)?тише[.!]?$");
    private static final Pattern COMMAND = Pattern.compile(
            "(?i), +(?:keep +it +down|be +quiet(?:er)?|quiet +down)(?: +(?:there|here))?(?=[.!]?$)");

    private static String quiet(String ru, String result) {
        Matcher place = PLACE.matcher(ru);
        Matcher command = COMMAND.matcher(result);
        if (!place.find() || !command.find() || !MOVE.matcher(ru).find()) return result;
        return command.replaceFirst(" because it's quieter " + (place.group(1).equals("там") ? "there" : "here"));
    }

    private static final String[] DAYS = {
            "понедельнику", "вторнику", "среде", "четвергу", "пятнице", "субботе", "воскресенью"
    };
    private static final String[] WEEK = {
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };
    private static final Pattern DEADLINE = Pattern.compile(START +
            "(?:починят|отремонтируют|закончат|закончится|завершат|сделают|подготовят|доставят|" +
            "готов[аоы]?|готов[аоы]? +буд(?:ет|ут)|буд(?:ет|ут) +готов[аоы]?) +" +
            "(?:только|лишь) +к +([а-яё]+)(?=$|[,.!])");
    private static final Pattern ONLY_BY = Pattern.compile(
            "(?i)(?:(?:['’](?:s|re|m)| +(?:is|are|am)) +only +(?:gonna|going +to)|" +
            "(?:['’]ll| +will) +only) +be +(fixed|repaired|finished|done|completed|delivered|ready) +" +
            "by +([a-z]+)(?=$|[,.!])");

    private static String deadline(String ru, String result) {
        Matcher day = DEADLINE.matcher(ru);
        Matcher by = ONLY_BY.matcher(result);
        if (!day.find() || !by.find() || ru.contains("не только") || ru.contains("если")) return result;
        String name = day.group(1), weekday = by.group(2), predicate = by.group(1);
        int start = by.start(), end = by.end();
        if (day.find() || by.find()) return result;
        for (int i = 0; i < DAYS.length; i++) {
            if (DAYS[i].equals(name) && WEEK[i].equalsIgnoreCase(weekday))
                return result.substring(0, start) + " won't be " + predicate + " until " +
                        WEEK[i] + result.substring(end);
        }
        return result;
    }

    // Only interpret "с собой" as takeaway in a service request. Carrying
    // one's own drink into a venue uses the same words in Russian.
    private static final Pattern ORDER = Pattern.compile(
            "^(?:пожалуйста, +)?(?:можно +(?:мне|нам)|дайте +(?:мне|нам)|мне|нам) +" +
            "(?:(?:один|одну|одно|большой|маленький) +)?(кофе|чай|латте|капучино|эспрессо) +с +собой" +
            "(?=$|[,.?!]| +(?:и|пожалуйста)" + END + ")");
    private static final Pattern DRINK = Pattern.compile(
            "(?i)^(?:(?:can|could|may) +(?:I|we) +(?:have|get|order)|I['’]d +like|we['’]d +like|give +(?:me|us)) +" +
            "(?:(?:a|an|one|some|large|small|big) +){0,2}(coffee|tea|latte|cappuccino|espresso)" +
            "( +with +(?:me|us))?(?=$|[,.?!]| +(?:and|please|to +go)\\b)");
    private static final Pattern EXTRA = Pattern.compile(
            "^ +и +ещ[её] +(?:одну +такую +|один +такой +|одно +такое +)" +
            "(булочку|булку|плюшку|круассан|кекс|печенье|пирожное)(?=[.?!]?$)");
    private static final Pattern OMITTED = Pattern.compile(
            "(?i)^(?: +to +go)? +and +(?:one +more|another +one) +of +(?:these|those)(?=[.?!]?$)");

    private static String order(String ru, String result) {
        Matcher order = ORDER.matcher(ru), drink = DRINK.matcher(result);
        if (!order.find() || !drink.find()) return result;
        String beverage;
        switch (order.group(1)) {
            case "кофе": beverage = "coffee"; break;
            case "чай": beverage = "tea"; break;
            case "латте": beverage = "latte"; break;
            case "капучино": beverage = "cappuccino"; break;
            case "эспрессо": beverage = "espresso"; break;
            default: return result;
        }
        if (!beverage.equalsIgnoreCase(drink.group(1))) return result;
        String tail = result.substring(drink.end());
        Matcher item = EXTRA.matcher(ru.substring(order.end())), missing = OMITTED.matcher(tail);
        if (item.find() && missing.find()) {
            String plural;
            switch (item.group(1)) {
                case "булочку": case "булку": case "плюшку": plural = "buns"; break;
                case "круассан": plural = "croissants"; break;
                case "кекс": plural = "muffins"; break;
                case "печенье": plural = "cookies"; break;
                case "пирожное": plural = "pastries"; break;
                default: return result;
            }
            tail = missing.group() + " " + plural + tail.substring(missing.end());
        }
        return result.substring(0, drink.end(1)) + (drink.group(2) == null ? "" : " to go") + tail;
    }

    // Dative experiencer + ещё + unquantified object + infinitive describes
    // an outstanding obligation. Leave explicit numbers and extra groups alone.
    private static final Pattern OBLIGATION = Pattern.compile(START +
            "(?:мне|нам|тебе|вам|ему|ей|им) +ещ[её] +(?:(?:надо|нужно|предстоит) +)?" +
            "детей +заб(?:ирать|рать)" + END);
    private static final Pattern ADDITIONAL = Pattern.compile(
            "(?i)\\b(I|we|you|they|he|she)(?:['’](?:m|re|s) +(?:gonna|going +to) +have|" +
            " +(have|has|need|needs)) +to +(pick +up|collect|fetch) +(?:some +)?more +(kids|children)" +
            "(?=$|[,.!]| +(?:from|after|at|before|today|tomorrow|tonight)\\b)");

    private static String pickup(String ru, String result) {
        Matcher obligation = OBLIGATION.matcher(ru), extra = ADDITIONAL.matcher(result);
        if (!obligation.find() || obligation.find() || !extra.find() || ru.contains("?")) return result;
        String modal = extra.group(2);
        if (modal == null) modal = extra.group(1).matches("(?i)he|she") ? "has" : "have";
        String fixed = extra.group(1) + " still " + modal + " to " + extra.group(3) + " the " + extra.group(4);
        return extra.find() ? result : extra.replaceFirst(fixed);
    }

    static String fix(String source, String result) {
        if (source.length() > 200 || result.length() > 240 || UNSAFE.matcher(source).find()
                || UNSAFE.matcher(result).find()) return result;
        String ru = source.toLowerCase(Locale.ROOT);
        if (ru.contains("тише")) return quiet(ru, result);
        if (ru.contains("только") || ru.contains("лишь")) return deadline(ru, result);
        if (ru.contains("собой")) return order(ru, result);
        if (ru.contains("детей")) return pickup(ru, result);
        return result;
    }
}
