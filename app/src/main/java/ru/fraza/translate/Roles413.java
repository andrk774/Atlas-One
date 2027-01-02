package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local corrections where both clauses identify the participant in an action. */
final class Roles413 {
    private Roles413() {}

    private static final Pattern SKIP = Pattern.compile(
            "[;:\\r\\n\\t@/\\\\=#{}\\[\\]<>\\x60«»\"“”„‘「」]|ATX46[0-9]+ZX|[.?!].*\\p{L}|(?<!\\p{L})['’]|['’](?!\\p{L})");

    static String correct(String src, String dst, String input, String out) {
        boolean ru = "rus_Cyrl".equals(dst);
        if (!"eng_Latn".equals(src) || !(ru || "deu_Latn".equals(dst)) ||
                input.length() > 180 || out.length() > 220 ||
                SKIP.matcher(input).find() || SKIP.matcher(out).find()) return out;
        String s = input.toLowerCase(Locale.ROOT), t = out.toLowerCase(Locale.ROOT);
        if (t.length() != out.length()) return out;
        return ru ? borrowing(s, t, out) : connection(s, t, out);
    }

    // The listener borrows the speaker's property and has to return it.
    // "Lend", third-party recipients and unrelated conditions stay untouched.
    private static final Pattern BORROW = Pattern.compile(
            "you (?:may|can) borrow (my|our) (?:[a-z-]+ ){0,2}[a-z-]+,? " +
            "(?:as long as|if|provided(?: that)?) you (?:bring (it|them) back|return (it|them))" +
            "(?: (?:today|tonight|tomorrow|this|next|on|by|before|after|in|at|later|soon)(?: [a-z0-9]+){0,3})?[.!]?");
    private static final Pattern TAKE = Pattern.compile(
            "(?:(?:ты )?можешь|(?:вы )?можете) (одолжить|взять) (мой|мою|мо[еёи]|наш[уеи]?) " +
            "(?:[а-яё-]+ ){0,2}[а-яё-]+, (?:если|при условии, что) (?:ты |вы )?" +
            "(?:сегодня |завтра |потом )?(привез|принес|верн)([её]шь|[её]те) (его|е[её]|их)" +
            "(?: (?:сегодня|завтра|в|на|к|до|после|через|позже|скоро|вечером|утром)(?: [а-яё0-9]+){0,3})?[.!]?");

    private static String borrowing(String s, String t, String out) {
        Matcher a = BORROW.matcher(s), b = TAKE.matcher(t);
        if (!a.matches() || !b.matches() ||
                a.group(1).equals("our") != b.group(2).startsWith("наш") ||
                t.contains("можешь ") != b.group(4).endsWith("шь")) return out;
        String pronoun = a.group(2) != null ? a.group(2) : a.group(3);
        String owner = b.group(2);
        String object = owner.endsWith("и") ? "их" : owner.endsWith("ю") || owner.endsWith("у") ? "её" : "его";
        if (pronoun.equals("them") != object.equals("их") || !object.equals(b.group(5).replace("ее", "её"))) return out;
        String verb = b.group(3).equals("верн") ? out.substring(b.start(3), b.end(4)) :
                b.group(4).endsWith("шь") ? "вернёшь" : "вернёте";
        return out.substring(0, b.start(1)) + "взять" + out.substring(b.end(1), b.start(3)) +
                verb + out.substring(b.end(4));
    }

    // Missing reflexive only in an intransitive "how ... connect to" clause.
    private static final String WIFI = "(?:wi[-‑ ]?fi|wlan)";
    private static final Pattern CONNECT = Pattern.compile(
            "(?:^| )how (?:to|(?:can|could|do) (i|we)|(i|we) (?:can|could)) connect to " +
            "(?:(?:the|a|our|this) )?(" + WIFI + "|internet|network|vpn|server) *[.?!]?$");
    private static final Pattern VERBINDEN = Pattern.compile(
            "(?:^| )wie (?:(?:kann|können|könnte|könnten) )?(ich|wir|man) mit " +
            "(?:(?:dem|einem|diesem|unserem) )?(" + WIFI + "|internet|netzwerk|netz|vpn|server) " +
            "verbinden(?: (?:kann|können|könnte|könnten))? *[.?!]?$");

    private static String connection(String s, String t, String out) {
        Matcher a = CONNECT.matcher(s), b = VERBINDEN.matcher(t);
        if (!a.find() || !b.find()) return out;
        String person = b.group(1);
        String subject = a.group(1) != null ? a.group(1) : a.group(2);
        if (subject != null && !person.equals(subject.equals("i") ? "ich" : "wir")) return out;
        String network = a.group(3), target = b.group(2);
        if (network.equals("network") ? !target.matches("netz|netzwerk") :
                network.matches(WIFI) ? !target.matches(WIFI) : !network.equals(target)) return out;
        String reflexive = person.equals("ich") ? " mich" : person.equals("wir") ? " uns" : " sich";
        return out.substring(0, b.end(1)) + reflexive + out.substring(b.end(1));
    }
}
