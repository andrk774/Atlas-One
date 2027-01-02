package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local RU to EN repairs for purchasing near a landmark and asking for a charging point. */
final class Places414 {
    private Places414() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\r\n\t@/#=<>\\[\\]{}\"“”«»]|ATX46[0-9]+ZX|[.?!].*\\p{L}");
    private static final Pattern PURCHASE = Pattern.compile(
            "(?<!\\p{L})(?:куп(?:ить|ил[аи]?|лю|ишь|ит|им|ите|ят)|покупа(?:ть|л[аи]?|ю|ешь|ет|ем|ете|ют))(?!\\p{L})");
    private static final Pattern LANDMARK = Pattern.compile(
            "(?<!\\p{L})у ((?:станции )?метро|вокзала|автобусной остановки)(?=$|[,.?! ])");
    private static final Pattern OTHER_SOURCE = Pattern.compile(
            "(?<!\\p{L})(?:у|из|от|с) |(?:билет|проездн|жетон|абонемент|перевозчик|компани)");
    private static final Pattern BOUGHT = Pattern.compile("\\b(?:buy|buys|buying|bought|purchase[ds]?)\\b");
    private static final Pattern FROM = Pattern.compile(
            " from the ((?:subway|metro)(?: station)?|(?:train|railway) station|bus stop)(?=$|[,.?!]| (?:on|in|after|before|every) )");
    private static final Pattern DEVICE = Pattern.compile(
            "(?<!\\p{L})где (?:(?:здесь|тут|поблизости|рядом) )?можно (?:под)?зарядить " +
            "(?:телефон|смартфон|ноутбук|планшет|мобильник)(?= *[?!.]?$)");
    private static final Pattern ASK = Pattern.compile(
            "\\b(tell me |show me )?(where )(you can|can you) ((?:re)?charge) the " +
            "((?:mobile |cell )?phone|smartphone|laptop|tablet)( here| around here| nearby)?\\s*\\?$",
            Pattern.CASE_INSENSITIVE);

    static String fix(String source, String result) {
        if (source.length() > 180 || result.length() > 210 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String s = source.toLowerCase(Locale.ROOT);
        if (DEVICE.matcher(s).find()) {
            Matcher q = ASK.matcher(result);
            if (!q.find()) return result;
            boolean direct = q.group(1) == null;
            if ((direct && q.start() != 0) || direct != "can you".equalsIgnoreCase(q.group(3)))
                return result;
            String place = q.group(6);
            return result.substring(0, q.start(3)) + (direct ? "can I " : "I can ") +
                    q.group(4) + " my " + q.group(5) +
                    (place == null ? "" : " here".equalsIgnoreCase(place) ? " around here" : place) + "?";
        }
        Matcher landmark = LANDMARK.matcher(s), from = FROM.matcher(result);
        if (!landmark.find() || !from.find() || !PURCHASE.matcher(s).find() ||
                result.indexOf(" from ") != result.lastIndexOf(" from ") ||
                !BOUGHT.matcher(result.substring(0, from.start()).toLowerCase(Locale.ROOT)).find() ||
                OTHER_SOURCE.matcher(s.substring(0, landmark.start()) + " " + s.substring(landmark.end())).find())
            return result;
        String ru = landmark.group(1), en = from.group(1);
        if (ru.endsWith("метро")) {
            if (!en.startsWith("subway") && !en.startsWith("metro")) return result;
            if (!en.endsWith(" station")) en += " station";
        } else if (ru.equals("вокзала") ? !(en.startsWith("train ") || en.startsWith("railway "))
                : !en.equals("bus stop")) return result;
        return result.substring(0, from.start()) + " near the " + en + result.substring(from.end());
    }
}
