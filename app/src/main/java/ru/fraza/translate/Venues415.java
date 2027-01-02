package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recover a missing meeting place and distinguish a rear table from a lower one. */
final class Venues415 {
    private Venues415() {}

    private static final String EN = "eng_Latn", DE = "deu_Latn", ES = "spa_Latn";
    private static final Pattern MEETING = Pattern.compile(
            "(?:let(?:['’]s| us)|(?:can|could|shall|should) we|we(?:['’]ll| will| can| should)?) meet " +
            "(?:outside|in front of) the (?:cinema|movie theat(?:er|re)) " +
            "((?:half an hour|a quarter of an hour|an hour|[a-z0-9-]+ (?:minutes?|hours?)) )?" +
            "before the (?:film|movie)( starts| begins)? *[.!?]?", Pattern.CASE_INSENSITIVE);
    private static final Pattern GERMAN = Pattern.compile(
            "(Treffen wir uns|Wir treffen uns|Lasst? uns|(?:Können|Könnten|Sollen|Wollen) wir uns|Wir (?:können|sollten|werden) uns)" +
            "( eine (?:halbe Stunde|Viertelstunde|Stunde)| (?:[0-9]+|[a-zäöüß]+) (?:Minuten?|Stunden?))?" +
            "( vor (?:dem Film|Filmbeginn|Beginn des Films))?( treffen)?" +
            "(, bevor der Film (?:beginnt|startet|anfängt))?( *[.!?]?)");

    // German "vor" may express time or place. Accept only a single temporal
    // complement so a location already supplied by the model is never doubled.
    private static String cinema(String source, String result) {
        Matcher en = MEETING.matcher(source), de = GERMAN.matcher(result);
        if (!en.matches() || !de.matches() || (en.group(1) == null) != (de.group(2) == null)
                || (de.group(3) == null) == (de.group(5) == null)) return result;
        boolean finite = de.group(1).equals("Treffen wir uns") || de.group(1).equals("Wir treffen uns");
        if (finite != (de.group(4) == null)) return result;
        if (de.group(5) != null) {
            String offset = de.group(2) == null ? "" : de.group(2);
            return de.group(1) + " vor dem Kino" + (finite ? "" : de.group(4)) + "," +
                    offset + result.substring(de.start(5) + 1);
        }
        String time = de.group(3);
        if (en.group(2) != null && time.equals(" vor dem Film")) time = " vor Filmbeginn";
        return result.substring(0, de.start(3)) + time + " vor dem Kino" + result.substring(de.end(3));
    }

    private static final Pattern UNSAFE = Pattern.compile("[^\\p{L}0-9 ,.!?¿¡'’-]|[.?!].|(?<!\\p{L})['’]|['’](?!\\p{L})");
    private static final Pattern REAR = Pattern.compile(
            "\\bmesa(s?) del fondo(?= |[,.?!]|$)(?! de(?:l)? )");
    private static final Pattern BOTTOM = Pattern.compile(
            "\\b[Bb]ottom table(s?)(?= |[,.?!]|$)(?! (?:of|at|in|near|by|on) )");
    private static final Pattern DINING = Pattern.compile(
            "\\b(?:reserv\\p{L}*|ocupadas?|libres?|disponibles?|sentar\\p{L}*|comensales|camarer[oa]s?|restaurante)\\b");
    private static final Pattern TABLE = Pattern.compile("\\b(?:mesas?|tables?)\\b", Pattern.CASE_INSENSITIVE);

    private static String restaurant(String source, String result) {
        if (UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String s = source.toLowerCase(Locale.ROOT);
        Matcher es = REAR.matcher(s), en = BOTTOM.matcher(result);
        if (!es.find() || !en.find() || !es.group(1).equals(en.group(1)) || !DINING.matcher(s).find()
                || TABLE.matcher(s.substring(0, es.start()) + " " + s.substring(es.end())).find()
                || TABLE.matcher(result.substring(0, en.start()) + " " + result.substring(en.end())).find())
            return result;
        return result.substring(0, en.start()) + (result.charAt(en.start()) == 'B' ? "Table" : "table") +
                en.group(1) + " at the back" + result.substring(en.end());
    }

    static String fix(String from, String to, String source, String result) {
        if (source.length() > 180 || result.length() > 210) return result;
        if (EN.equals(from) && DE.equals(to)) return cinema(source, result);
        if (ES.equals(from) && EN.equals(to)) return restaurant(source, result);
        return result;
    }
}
