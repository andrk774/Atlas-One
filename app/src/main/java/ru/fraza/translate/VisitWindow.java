package ru.fraza.translate;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The numeric integrity check treats written hours and digits differently.
 * Recover the written form only for one aligned, spoken appointment window.
 * The normal validation still checks every other number, unit and code.
 */
final class VisitWindow {
    private VisitWindow() {}

    private static final String[] HOURS = {
        "one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve"
    };
    private static final String[] FR = {
        "une","deux","trois","quatre","cinq","six","sept","huit","neuf","dix","onze","douze"
    };
    private static final String HOUR = "(" + String.join("|", HOURS) + ")";
    private static final Pattern SOURCE = Pattern.compile(
        "(?i)(?<![\\p{L}\\p{N}_])(?:sometime|some time|come(?: by| over)?|stop by|drop by|arrive|meet|call|visit|be (?:here|there))" +
        " between " + HOUR + " and " + HOUR +
        "(?: o['’]clock)?(?: (?:today|tomorrow|tonight|yesterday|this (?:afternoon|morning|evening)))?" +
        "(?=\\s*(?:$|[?.!,;]))");
    private static final Pattern TARGET = Pattern.compile(
        "(?iu)(?<![\\p{L}\\p{N}_])entre[\\p{Zs}]+(1[0-2]|[1-9])(?:[\\p{Zs}]*(?:h|heures?))?" +
        "[\\p{Zs}]+et[\\p{Zs}]+(1[0-2]|[1-9])(?:[\\p{Zs}]*(?:h|heures?))?" +
        "(?=[\\p{Zs}]*(?:$|[?!,;]|\\.(?!\\d)|(?:demain|hier|aujourd'hui|ce soir|ce matin|cet après-midi)(?!\\p{L})))");

    static String reconcile(String source, String target, String text, String output) {
        if (!"eng_Latn".equals(source) || !"fra_Latn".equals(target)) return output;
        Matcher src = SOURCE.matcher(text);
        if (!src.find() || text.codePoints().anyMatch(Character::isDigit)) return output;
        Matcher dst = TARGET.matcher(output);
        if (!dst.find()) return output;
        int a = Integer.parseInt(dst.group(1)) - 1, b = Integer.parseInt(dst.group(2)) - 1;
        if (a == b || !HOURS[a].equalsIgnoreCase(src.group(1)) || !HOURS[b].equalsIgnoreCase(src.group(2)))
            return output;
        int start = dst.start(), end = dst.end();
        if (src.find() || dst.find()) return output;
        return output.substring(0,start+5) + " " + FR[a] + " et " + FR[b]
                + (b == 0 ? " heure" : " heures") + output.substring(end);
    }
}
