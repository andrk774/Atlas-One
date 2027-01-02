package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recover a missing complement or a misread predicate in short RU -> EN utterances. */
final class Details417 {
    private Details417() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");
    private static final String START = "(?<![\\p{L}\\p{N}_-])";
    private static final String END = "(?![\\p{L}\\p{N}_-])";

    private static boolean unique(Pattern pattern, String input) {
        Matcher match = pattern.matcher(input);
        return match.find() && !match.find();
    }

    // Only insert a complement for a single bare key noun. A premodifier
    // such as "cottage keys" can already encode the Russian genitive.
    private static final Pattern KEY_RU = Pattern.compile(START + "ключ(?:и|ей|а|ом|ами)?" + END);
    private static final Pattern KEY_EN = Pattern.compile("(?i)" + START + "keys?" + END);
    private static final Pattern LOCK = Pattern.compile(
            START + "ключ(?:и|ей|а|ом|ами)? +от +(дачи|гаража|квартиры|дома|машины|офиса)(?=$|[,.?!])");
    private static final Pattern BARE_KEY = Pattern.compile(
            "(?i)" + START + "(?:the|a|my|your|our|his|her|their|these|those) +" +
            "(?:(?:spare|extra|backup) +)?keys?(?=$|[,.?!]| +please\\b)");
    private static final Pattern LOCATION = Pattern.compile(
            "(?i)\\b(?:dacha|cottage|cabin|house|home|car|garage|apartment|flat|office|country|summer|vacation)\\b");

    private static String keys(String ru, String result) {
        Matcher lock = LOCK.matcher(ru), key = BARE_KEY.matcher(result);
        if (!lock.find() || !key.find() || !unique(KEY_RU, ru) || !unique(KEY_EN, result)
                || LOCATION.matcher(result).find()) return result;
        String object;
        switch (lock.group(1)) {
            case "дачи": object = "cottage"; break;
            case "гаража": object = "garage"; break;
            case "квартиры": object = "apartment"; break;
            case "дома": object = "house"; break;
            case "машины": object = "car"; break;
            case "офиса": object = "office"; break;
            default: return result;
        }
        return result.substring(0, key.end()) + " to the " + object + result.substring(key.end());
    }

    // Require collection rather than a trip to drop off clothing.
    private static final Pattern COLLECT = Pattern.compile(
            START + "(?:заб(?:рать|рал[аи]?|ер(?:и(?:те)?|у|[её](?:м|те|шь|т)|ут))|получить) +" +
            "(?:(?:мо[ийеёю]|тво[ийеёю]|сво[ийеёю]|наш[иеу]?|ваш[иеу]?|его|е[её]|их|это[т]?|эти|эту) +)?" +
            "(пиджак|куртку|пальто|костюм|платье|рубашку|брюки) +из +химчистки" + END);
    private static final Pattern GARMENT = Pattern.compile(
            "(?i)" + START + "(?:pick(?:s|ed|ing)? +up|collect(?:s|ed|ing)?|get|got|fetch) +" +
            "(?:(?:my|your|our|his|her|their|the|a|this|that|these|those) +)?" +
            "(dry[ -]cleaning +(jacket|coat|suit|dress|shirt|pants|trousers))" +
            "(?=$|[,.?!]| +(?:on|today|tonight|tomorrow|yesterday|please|before|after|when|while)\\b)");
    private static final Pattern CLEANERS = Pattern.compile("(?i)\\bdry[ -]clean(?:ing|ers?)\\b");

    private static String clothes(String ru, String result) {
        Matcher item = COLLECT.matcher(ru), garment = GARMENT.matcher(result);
        if (!item.find() || !garment.find() || !unique(CLEANERS, result)) return result;
        String noun = garment.group(2);
        switch (item.group(1)) {
            case "пиджак": case "куртку": if (!noun.equalsIgnoreCase("jacket")) return result; break;
            case "пальто": if (!noun.equalsIgnoreCase("coat")) return result; break;
            case "костюм": if (!noun.equalsIgnoreCase("suit")) return result; break;
            case "платье": if (!noun.equalsIgnoreCase("dress")) return result; break;
            case "рубашку": if (!noun.equalsIgnoreCase("shirt")) return result; break;
            case "брюки": if (!noun.matches("(?i)pants|trousers")) return result; break;
            default: return result;
        }
        if (item.find()) return result;
        return result.substring(0, garment.start(1)) + noun + " from the dry cleaner's" +
                result.substring(garment.end(1));
    }

    private static final Pattern DRIP = Pattern.compile(
            START + "(?:(?:капает|теч[её]т|протекает) +кран|кран +(?:(?:опять|снова) +)?(?:капает|теч[её]т|протекает))" + END);
    private static final Pattern FAUCET = Pattern.compile(
            "(?i)^there(?: +is|['’]s) +a +((?:(?:kitchen|bathroom|sink) +)?(?:faucet|tap))" +
            "(?=$|[,.!]| +(?:in|on|by|near|under|above|again|upstairs|downstairs)\\b)");
    private static final Pattern AMBIGUOUS = Pattern.compile(
            START + "(?:не|ни|если|когда|ли|чтобы|будто|бы|или|и|может|перестал|начал|будет)" + END);
    private static final Pattern EXISTING_DRIP = Pattern.compile("(?i)\\b(?:drip\\w*|leak\\w*|running|flowing|broken)\\b");
    private static final Pattern TAP = Pattern.compile("(?i)\\b(?:tap|faucet)\\b");

    private static String drip(String ru, String result) {
        Matcher tap = FAUCET.matcher(result);
        String clause = ru.split(",", 2)[0];
        Matcher verb = DRIP.matcher(clause);
        if (!verb.find() || !tap.find() || AMBIGUOUS.matcher(clause).find() || ru.contains("?")
                || EXISTING_DRIP.matcher(result).find() || !unique(TAP, result)) return result;
        String action = verb.group().contains("капает") ? " is dripping" : " is leaking";
        if (verb.find()) return result;
        String article = Character.isUpperCase(result.charAt(0)) ? "The " : "the ";
        return article + tap.group(1) + action + result.substring(tap.end());
    }

    private static final String TIME = "(?:(?:сегодня|вчера|утром|опять|снова|вдруг|совсем|окончательно) +){0,3}";
    private static final Pattern VOICE = Pattern.compile(
            START + "у +меня +" + TIME + "(?:сел +голос|голос +" + TIME + "сел)" + END);
    private static final Pattern GAIN = Pattern.compile(
            "(?i)" + START + "I(?:['’]ve| +have)? +got +a +voice(?=$|[,.!?]| +(?:today|yesterday|again|this|after|before)\\b)");
    private static final Pattern ONE_VOICE = Pattern.compile("(?i)\\bvoice\\b");

    private static String voice(String ru, String result) {
        Matcher gain = GAIN.matcher(result);
        if (!unique(VOICE, ru) || !gain.find() || !unique(ONE_VOICE, result)) return result;
        String lead = result.substring(0, gain.start());
        if (lead.endsWith(", ") && lead.matches("(?i)let['’]s .+, "))
            lead = lead.substring(0, lead.length() - 2) + " because ";
        return lead + "I lost my voice" + result.substring(gain.end());
    }

    static String fix(String source, String result) {
        if (source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String ru = source.toLowerCase(Locale.ROOT);
        if (KEY_RU.matcher(ru).find()) return keys(ru, result);
        if (ru.contains("химчистки")) return clothes(ru, result);
        if (DRIP.matcher(ru).find()) return drip(ru, result);
        if (ru.contains("голос")) return voice(ru, result);
        return result;
    }
}
