package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Preserve the location covered by a German permission question. */
final class Location413 {
    private Location413() {}

    private static final String MODAL = "(?:darf|dürfen|kann|können)";
    private static final String PERSON = "(?:man|ich|wir|sie)";
    private static final String OBJECT = "(?:(?:mein|dein|sein|unser|ihr|das|den|ein)(?:en)? )?" +
            "(?:auto|wagen|fahrzeug|motorrad|fahrrad|rad|koffer|gepäck)";
    private static final Pattern REQUEST = Pattern.compile(
            "(?:(?:weißt du|weisst du|wissen sie),? ob " + PERSON + " |" + MODAL + " " + PERSON + " )" +
            "(?:(" + OBJECT + ") )?(hier|dort) (?:(" + OBJECT + ") )?" +
            "(?:über nacht |bis morgen |heute |morgen )?" +
            "(parken|stehen lassen|abstellen|lassen|warten|rauchen|schwimmen|übernachten|zelten)" +
            "(?: " + MODAL + ")? *\\?");
    private static final String WHO = "(?:i|you|we|one|they)";
    private static final Pattern RESPONSE = Pattern.compile(
            "(?:(?:do you know (?:if|whether) )?(?:" +
            WHO + "(?:'re| are| am|'m| is) (?:allowed|permitted) to |" + WHO + " (?:can|may) |" +
            "it(?:'s| is) (?:ok|okay|allowed|permitted) to )|(?:can|may|could) " + WHO +
            " |(?:are you|are we|am i|are they) allowed to |is it (?:ok|okay|allowed|permitted) to )" +
            "(park|leave|wait|smoke|swim|stay|camp)" +
            "(?: (?:(?:my|your|our|their|one's|the|a|an) )?" +
            "(car|vehicle|motorcycle|bike|bicycle|suitcase|luggage|baggage))?" +
            "( overnight| for the night| until tomorrow| today| tomorrow)? *\\?");

    static String correct(String src, String dst, String input, String out) {
        if (!"deu_Latn".equals(src) || !"eng_Latn".equals(dst)
                || input.length() > 144 || out.length() > 180) return out;
        String s = input.toLowerCase(Locale.ROOT);
        String t = out.toLowerCase(Locale.ROOT).replace('’', '\'');
        if (t.length() != out.length()) return out;
        Matcher a = REQUEST.matcher(s), b = RESPONSE.matcher(t);
        if (!a.matches() || !b.matches() || a.group(1) != null && a.group(3) != null) return out;
        String noun = a.group(1) != null ? a.group(1) : a.group(3);
        String verb = b.group(1);
        switch (a.group(4)) {
            case "rauchen": if (!verb.equals("smoke")) return out; break;
            case "schwimmen": if (!verb.equals("swim")) return out; break;
            case "warten": if (!verb.equals("wait")) return out; break;
            case "zelten": if (!verb.equals("camp")) return out; break;
            case "übernachten":
                if (!verb.equals("stay") || b.group(3) == null) return out;
                break;
            default:
                if (!(verb.equals("park") || verb.equals("leave") && b.group(2) != null)) return out;
        }
        if (noun == null && b.group(2) != null) return out;
        if (noun != null && b.group(2) != null) {
            String en = b.group(2);
            if (noun.endsWith("gepäck") || noun.endsWith("koffer")) {
                if (!en.matches("luggage|baggage|suitcase") || !verb.equals("leave")) return out;
            } else if (noun.endsWith("rad") && !en.matches("bike|bicycle|motorcycle")) return out;
            else if (!noun.endsWith("rad") && !en.matches("car|vehicle")) return out;
        }
        int pos = b.group(2) == null ? b.end(1) : b.end(2);
        return out.substring(0, pos) + (a.group(2).equals("hier") ? " here" : " there") + out.substring(pos);
    }
}
