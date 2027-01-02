package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A French gérondif refers to the subject of the main clause. A bare English
 * participle after an object can make that object the actor instead. */
final class Gerund413 {
    private Gerund413() {}

    // Only simple discoveries in the past. Do not guess a subject across a
    // relative clause, coordinated action or second temporal expression.
    private static final String OBJECT = "([\\p{L}]++(?:[ '-][\\p{L}]++){0,10}) *[.!]?";
    private static final Pattern EVENT_FR = Pattern.compile(
            "(j'ai|tu as|il a|elle a|on a|nous avons|vous avez|ils ont|elles ont) " +
            "(?:retrouvé|trouvé|découvert|déniché|repéré|remarqué|aperçu) " + OBJECT);
    private static final Pattern EVENT_EN = Pattern.compile(
            "(i|you|he|she|we|they)(?: have| has|'ve|'s)? " +
            "(?:found|discovered|uncovered|noticed|spotted|came across|stumbled upon) " + OBJECT);
    private static final Pattern COMPLEX = Pattern.compile(
            "\\b(?:en|dans|sur|et|ou|mais|qui|qu|que|dont|où|pendant|quand|lorsque|lorsqu|" +
            "and|or|but|who|that|which|where|with|while|when|as|by|before|after|during|" +
            "not|never|was|were|am|is|are|he|she|they|i|we)\\b");

    private static final String EDGE = "(?=, | *[.!]?$)";
    private static final Pattern ACTIVITY_FR = Pattern.compile(
            "(?:^|(?<= ))(?:tout )?en (rangeant|nettoyant|triant|vidant) ([a-z]+) ([\\p{L}]+)" + EDGE);
    private static final Pattern ACTIVITY_EN = Pattern.compile(
            "(?:^|(?<= ))(?:(while|when) (?:(i|you|he|she|we|they) (?:(?:was|were) )?)?)?" +
            "(in|on|at|inside|(?:putting|put|packing|packed|setting|set|tidying|cleaning|sorting|" +
            "organizing|organising|emptying)(?: up| away| out| through)?) ([a-z]+) ([a-z]+)" + EDGE);

    private static String event(String text, Matcher activity) {
        if (activity.start() == 0)
            return text.startsWith(", ", activity.end()) ? text.substring(activity.end() + 2) : "";
        // An internal match belongs to a longer sentence. Also reject a
        // sentence break in front of a trailing activity.
        if (text.startsWith(", ", activity.end())) return "";
        int end = activity.start() - 1;
        if (end == 0 || ".!".indexOf(text.charAt(end - 1)) >= 0) return "";
        return text.substring(0, text.charAt(end - 1) == ',' ? end - 1 : end);
    }

    private static String subject(String auxiliary) {
        switch (auxiliary) {
            case "j'ai": return "i";
            case "tu as": case "vous avez": return "you";
            case "il a": return "he";
            case "elle a": return "she";
            case "nous avons": case "on a": return "we";
            default: return "they";
        }
    }

    private static boolean sameDeterminer(String fr, String en) {
        switch (fr) {
            case "mon": case "ma": case "mes": return en.equals("my");
            case "ton": case "ta": case "tes": case "votre": case "vos": return en.equals("your");
            case "son": case "sa": case "ses": return en.equals("his") || en.equals("her");
            case "notre": case "nos": return en.equals("our");
            case "leur": case "leurs": return en.equals("their");
            case "le": case "la": case "les": return en.equals("the");
            default: return false;
        }
    }

    private static boolean sameNoun(String fr, String en) {
        switch (fr) {
            case "bureau": return en.equals("desk") || en.equals("office");
            case "chambre": return en.equals("room") || en.equals("bedroom");
            case "cuisine": return en.equals("kitchen");
            case "grenier": return en.equals("attic");
            case "maison": return en.equals("house");
            case "placard": return en.equals("closet") || en.equals("cupboard");
            case "tiroir": return en.equals("drawer");
            case "papiers": return en.equals("papers");
            case "dossiers": return en.equals("files") || en.equals("folders");
            case "affaires": return en.equals("things") || en.equals("belongings");
            case "garage": case "documents": case "photos": return fr.equals(en);
            default: return false;
        }
    }

    private static String action(String fr, String object, String en) {
        boolean location = en.matches("in|on|at|inside");
        switch (fr) {
            case "rangeant":
                if (en.matches("tidying( up)?|organi[sz]ing|cleaning( up)?")) return en;
                // Putting things away can be literal. Restrict this sense
                // correction to a work surface, a room or storage space.
                if (object.matches("papiers|dossiers|affaires|documents|photos")) return null;
                return location || en.matches("(putting|put|packing|packed|setting|set)( up| away)?")
                        ? "tidying up" : null;
            case "nettoyant":
                if (location) return "cleaning";
                return en.matches("cleaning( up| out)?") ? en : null;
            case "triant":
                if (location) return "sorting through";
                return en.matches("sorting( out| through)?") ? en : null;
            default:
                if (location) return "emptying";
                return en.equals("emptying") ? en : null;
        }
    }

    static String correct(String src, String dst, String input, String out) {
        if (!"fra_Latn".equals(src) || !"eng_Latn".equals(dst) ||
                input.length() > 180 || out.length() > 220) return out;
        String s = input.toLowerCase(Locale.ROOT).replace('’', '\'');
        Matcher a = ACTIVITY_FR.matcher(s);
        if (!a.find()) return out;
        String t = out.toLowerCase(Locale.ROOT).replace('’', '\'');
        Matcher b = ACTIVITY_EN.matcher(t);
        if (t.length() != out.length() || !b.find() ||
                !sameDeterminer(a.group(2), b.group(4)) || !sameNoun(a.group(3), b.group(5))) return out;
        Matcher from = EVENT_FR.matcher(event(s, a)), to = EVENT_EN.matcher(event(t, b));
        if (!from.matches() || !to.matches() || COMPLEX.matcher(from.group(2)).find() ||
                COMPLEX.matcher(to.group(2)).find()) return out;
        String who = subject(from.group(1));
        if (!who.equals(to.group(1)) || b.group(2) != null && !who.equals(b.group(2))) return out;
        String verb = action(a.group(1), a.group(3), b.group(3));
        if (verb == null || verb.equals(b.group(3)) && (b.group(1) != null || b.start() == 0)) return out;
        String link = b.start() == 0 ? "While " : "while ";
        String past = who.matches("you|we|they") ? " were " : " was ";
        return out.substring(0, b.start()) + link + (who.equals("i") ? "I" : who) +
                past + verb + out.substring(b.end(3));
    }
}
