package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Normalize an inverted Russian duration and disambiguate transfers from moving house. */
final class Journey416 {
    private Journey416() {}
    private static final String[] MINUTES = {"пять", "шесть", "семь", "восемь", "девять", "десять", "одиннадцать",
            "двенадцать", "тринадцать", "четырнадцать", "пятнадцать", "шестнадцать", "семнадцать",
            "восемнадцать", "девятнадцать", "двадцать", "тридцать", "сорок", "пятьдесят"};
    private static final Pattern DURATION = Pattern.compile(
            "(?iu)(?<!\\S)(?:минут через|через минут) (" + String.join("|", MINUTES) + ")(?=(?:, (?:ладно|хорошо|договорились|идёт|идет|окей))?[.!?]?$)");
    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘’\\x60:]|[.?!].*\\p{L}|(?i:ATX46[0-9]+ZX)");
    private static final Pattern CONFLICT = Pattern.compile(
            "(?iu)(?<!\\p{L})(?:не|ровно|точно|минут\\p{L}*|час\\p{L}*|примерно|где-то|или|полчаса|плюс|минус)(?!\\p{L})|\\d");
    private static final Pattern TRANSFER = Pattern.compile(
            "(?<!\\p{L})(?:автобус|трамвай|поезд|метро|электричка|маршрутка|троллейбус)" +
            " [\\p{L} -]{1,85} или (?:нам |мне )?(?:нужно|надо|прид[её]тся) (?:пересаживаться|пересесть)\\?$");
    private static final Pattern VEHICLE = Pattern.compile(
            "(?i)\\b(?:bus|tram|streetcar|train|subway|metro|minibus|trolleybus)\\b");
    private static final Pattern WRONG = Pattern.compile(
            "(?i)\\bor (?:do (?:we|you|i) (?:need|have) to |(?:should|must) (?:i|we|you) )(move in|move house|change seats|relocate)\\?$");

    // Keep the numeric checks active by canonicalizing the approximate duration before routing.
    static String prepare(String text) {
        if (text.length() > 190 || UNSAFE.matcher(text).find()) return text;
        Matcher duration = DURATION.matcher(text);
        if (!duration.find() || CONFLICT.matcher(text.substring(0, duration.start())).find()) return text;
        String word = duration.group(1).toLowerCase(Locale.ROOT);
        for (int i = 0; i < MINUTES.length; i++) {
            if (!MINUTES[i].equals(word)) continue;
            int n = i <= 15 ? 5 + i : 20 + 10 * (i - 15);
            String start = Character.isUpperCase(text.charAt(duration.start())) ? "Примерно" : "примерно";
            return duration.replaceFirst(start + " через " + n + " минут");
        }
        return text;
    }

    static String fix(String text, String result) {
        if (text.length() > 190 || result.length() > 210 ||
                UNSAFE.matcher(text).find() || UNSAFE.matcher(result).find()) return result;
        if (!TRANSFER.matcher(text.toLowerCase(Locale.ROOT)).find() || !VEHICLE.matcher(result).find()) return result;
        Matcher wrong = WRONG.matcher(result);
        return wrong.find() ? result.substring(0, wrong.start(1)) + "transfer?" : result;
    }
}
