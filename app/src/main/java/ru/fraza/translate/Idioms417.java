package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repairs for specific senses lost in short translated requests. */
final class Idioms417 {
    private Idioms417() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\r\n\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|"
            + "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");

    private static final Pattern NOTIFY = Pattern.compile(
            "\\b(?:can|could|would|will) you (?:please )?let (me|us) know (?:when|once|if|whether|as soon as)\\b");
    private static final Pattern INFORM = Pattern.compile(
            "(?i)\\b((?:kannst|könntest|würdest|wirst) du |(?:können|könnten|würden|werden) Sie |"
            + "(?:könnt|könntet|würdet|werdet) ihr )(mich|uns) (bitte )?wissen lassen(?=,? (?:wenn|wann|ob|sobald)\\b)");

    // Passing by to collect groceries on the way back need not involve
    // visiting the person making the request.
    private static final Pattern SHOP = Pattern.compile(
            "\\b(?:peux|pourrais|pouvez|pourriez) (?:tu |vous )?passer (?:prendre|acheter|chercher) "
            + "(?:du |des |de la |de l['’])\\p{L}+[^,!?]* en rentrant(?= *[?.!]? *$)");
    private static final Pattern VISIT = Pattern.compile(
            "(?i)\\b(?:can|could|would|will) you (?:please )?((?:come|stop|drop) by and (?:get|buy|grab)) "
            + "(?=(?:some )?[a-z][a-z -]* on (?:the|your) way (?:home|back)\\b)");

    private static final Pattern RETURN_CALL = Pattern.compile(
            "^i(?:['’]ll| will) call you back as soon as i \\p{L}");
    private static final Pattern PHONE = Pattern.compile("^(Te|te) llamaré (cuando|en cuanto|tan pronto como) ");

    private static final Pattern CONVENIENCE = Pattern.compile(
            "^¿?te viene mejor (?:por|en) la (?:mañana|tarde|noche)\\b");
    private static final Pattern HEALTH = Pattern.compile(
            "(?i)^do you feel better in (the (?:morning|afternoon|evening))"
            + "(?: or (?:in )?(the (?:morning|afternoon|evening)))?(?=\\?$)");

    static String fix(String sourceTag, String targetTag, String source, String result) {
        if (source.length() > 200 || result.length() > 240 || UNSAFE.matcher(source).find()
                || UNSAFE.matcher(result).find()) return result;
        String lower = source.toLowerCase(Locale.ROOT);
        if ("eng_Latn".equals(sourceTag) && "deu_Latn".equals(targetTag)) {
            Matcher request = NOTIFY.matcher(lower), reply = INFORM.matcher(result);
            if (request.find() && reply.find()) {
                boolean singular = request.group(1).equals("me");
                if (reply.group(2).equalsIgnoreCase(singular ? "mich" : "uns"))
                    return reply.replaceFirst("$1" + (singular ? "mir" : "uns") + " $3Bescheid sagen");
            }
        } else if ("fra_Latn".equals(sourceTag) && "eng_Latn".equals(targetTag)) {
            Matcher visit = VISIT.matcher(result);
            if (SHOP.matcher(lower).find() && visit.find())
                return result.substring(0, visit.start(1)) + "pick up" + result.substring(visit.end(1));
        } else if ("eng_Latn".equals(sourceTag) && "spa_Latn".equals(targetTag)) {
            Matcher call = PHONE.matcher(result);
            if (RETURN_CALL.matcher(lower).find() && call.find())
                return call.replaceFirst("$1 devolveré la llamada en cuanto ");
        } else if ("spa_Latn".equals(sourceTag) && "eng_Latn".equals(targetTag)) {
            Matcher time = HEALTH.matcher(result);
            if (CONVENIENCE.matcher(lower).find() && time.find()) {
                String other = time.group(2) == null ? "" : " or " + time.group(2);
                return "Would " + time.group(1) + other + " work better for you?";
            }
        }
        return result;
    }
}
