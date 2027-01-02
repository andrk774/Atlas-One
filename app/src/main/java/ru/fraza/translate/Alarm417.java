package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Distinguish a missed alarm from simply falling asleep. Do not
 * infer oversleeping when a place, activity or duration follows. */
final class Alarm417 {
    private Alarm417() {}
    private static final Pattern COMPLEX = Pattern.compile(
            "[;:\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»\\x600-9?¿]|[.!].*\\p{L}");
    private static final Pattern FORGOT = Pattern.compile(
            "\\b(?:se me olvidó|olvidé|me olvidé de) (?:poner|programar|activar) (?:el despertador|la alarma|mi alarma)\\b");
    private static final Pattern SET = Pattern.compile(
            "(?i)\\bi forgot to (put|set|turn on) (?:the|my) alarm(?: clock)?\\b");
    private static final Pattern OVERSLEPT = Pattern.compile(
            "^,? (?:y|así que|y por eso|por eso|con lo que) me quedé dormid[oa][.!]?$");
    private static final Pattern SLEPT = Pattern.compile(
            "(?i)^,? (?:and|so|and so|and therefore) (?:i )?(fell asleep|went to sleep)(?=[.!]?$)");
    private static final Pattern ABSENT = Pattern.compile(
            "\\b(?:no|si|cuando|aunque|antes|mientras|porque|nunca|tampoco|apenas|sin)\\b");

    static String fix(String source, String output) {
        if (source.length() > 155 || output.length() > 200 ||
                COMPLEX.matcher(source).find() || COMPLEX.matcher(output).find()) return output;
        String es = source.toLowerCase(Locale.ROOT);
        Matcher forgot = FORGOT.matcher(es), set = SET.matcher(output);
        if (!forgot.find() || !set.find() || ABSENT.matcher(es).find()) return output;
        String tail = es.substring(forgot.end());
        if (!(tail.isEmpty() || tail.matches("[.!]") || tail.startsWith(" y ") ||
                tail.startsWith(", ") || tail.startsWith(" así que "))) return output;
        StringBuilder result = new StringBuilder(output);
        Matcher slept = SLEPT.matcher(output.substring(set.end()));
        if (OVERSLEPT.matcher(tail).matches() && slept.find())
            result.replace(set.end() + slept.start(1), set.end() + slept.end(1), "overslept");
        if (set.group(1).equalsIgnoreCase("put")) result.replace(set.start(1), set.end(1), "set");
        return forgot.find() || set.find() ? output : result.toString();
    }
}
