package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local verb corrections in short Russian-to-English translations. */
final class Everyday416 {
    private Everyday416() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}|:(?![0-9])");

    private static Pattern words(String alternatives) {
        return Pattern.compile("(?<![\\p{L}\\p{N}_-])(?:" + alternatives + ")(?![\\p{L}\\p{N}_-])");
    }

    private static final Pattern CONTENTS = words("есть|нет|был[аио]?|содержит|содержатся|входят|добавляют");
    private static final Pattern INGREDIENT = words(
            "орех(?:и|ов)|арахиса?|миндал[ья]|фундука?|кешью|фисташ(?:ки|ек)|яйца|яиц|" +
            "молочн(?:ые|ых) продукт(?:ы|ов)|гриб(?:ы|ов)|ягоды?|семена|семян|семеч(?:ки|ек)|" +
            "фасол[ьи]|гороха?|чечевиц[аы]|олив(?:ки|ок)|ингредиент(?:ы|ов)|аллерген(?:ы|ов)|" +
            "консервант(?:ы|ов)|добав(?:ки|ок)");
    // Agree with the first head noun, never a later alternative or a modifier.
    private static final Pattern EXISTENTIAL = Pattern.compile(
            "(?i)(?:^|, +)(is|was)(?:n['’]t)? +there +(?:not +)?(?:(?:any|some|no|many) +)?" +
            "(?:nuts|peanuts|almonds|hazelnuts|walnuts|cashews|pistachios|eggs|(?:dairy|milk) products|" +
            "mushrooms|berries|seeds|beans|peas|lentils|olives|ingredients|allergens|preservatives|additives|traces)" +
            "(?=$|[,?!]| +(?:and|or|in|on|here|there|left|at|from|with|of)\\b)");

    // Keep the watering verb next to its direct object. Pouring a liquid onto a plant is distinct.
    private static final Pattern WATERING = Pattern.compile(
            "(?<![\\p{L}\\p{N}_-])пол(?:ить|ил[аои]?|ей(?:те)?|ь(?:ю|ют|[её](?:шь|т|м|те))|" +
            "ива(?:ть|л[аои]?|ю(?:т)?|е(?:шь|т|м|те)|й(?:те)?))(?:,? +пожалуйста,?)? +" +
            "(?:(?:мо[ийеёю]|тво[ийеёю]|сво[ийеёю]|наш[иеу]?|ваш[иеу]?|его|е[её]|их|эти|этот?|эту|все|" +
            "(?:комнатн|садов|горшечн)(?:ые|ое|ый|ую)) +){0,3}" +
            "(?:цветы|цветок|цветоч(?:ки|ек)|растени[ея]|роз[ыу]|орхиде[ию]|рассаду|саженцы|кактусы?|тюльпаны)" +
            "(?=$|[,.?!]| +(?:пока|если|и|но|а|когда|перед|после|до|в|во|по|на|у|за|ещ[её]|каждый|" +
            "утром|вечером|дн[её]м|сегодня|вчера|завтра|сейчас|позже|водой)(?!\\p{L}))");
    private static final Pattern POUR = Pattern.compile(
            "(?i)(?:^| )(pour)(?:s|ed|ing)? +(?:(?:all|the|my|your|his|her|our|their|a|an|these|those|this|that|" +
            "potted|indoor|outdoor|garden|house) +){0,3}" +
            "(?:flowers?|(?:house)?plants?|roses?|orchids?|seedlings?|saplings?|cactus|cacti|tulips?)" +
            "(?=$|[,.?!]| +(?:while|until|if|when|and|or|but|before|after|during|in|on|at|by|near|every|" +
            "tomorrow|today|yesterday|tonight|now|later|again|daily|once|twice|please)\\b)");

    private static String replaceVerb(String result, Pattern pattern) {
        Matcher verb = pattern.matcher(result);
        if (!verb.find()) return result;
        int start = verb.start(1), end = verb.end(1);
        String original = verb.group(1);
        if (verb.find()) return result;
        String replacement = original.equalsIgnoreCase("is") ? "are" :
                original.equalsIgnoreCase("was") ? "were" : "water";
        if (original.equals(original.toUpperCase(Locale.ROOT))) {
            replacement = replacement.toUpperCase(Locale.ROOT);
        } else if (Character.isUpperCase(original.charAt(0))) {
            replacement = Character.toUpperCase(replacement.charAt(0)) + replacement.substring(1);
        }
        return result.substring(0, start) + replacement + result.substring(end);
    }

    static String fix(String source, String result) {
        if (source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String ru = source.toLowerCase(Locale.ROOT);
        if (ru.contains("?") && CONTENTS.matcher(ru).find() && INGREDIENT.matcher(ru).find())
            result = replaceVerb(result, EXISTENTIAL);
        if (WATERING.matcher(ru).find()) result = replaceVerb(result, POUR);
        return result;
    }
}
