package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local repairs for reflexive verbs, temporal modifiers and omitted discourse markers. */
final class Idiom416 {
    private Idiom416() {}

    private static final Pattern COMPLEX = Pattern.compile("[;:\r\n]|[.!?].|[\"«»“”`{}]");
    private static final Pattern ELASTIC = Pattern.compile(
            "(?i)\\b(?:shoes|boots|sneakers|trainers|gloves|jeans|pants|trousers|socks) " +
            "(?:(?:will|can|might|should|may) )?stretch(?= |[.!?]|$)(?! (?:across|from|to|as far|along|up|down)\\b)");
    private static final Pattern CLOTHES = Pattern.compile(
            "\\b(?:\\p{L}*schuhe|Schuhe|Stiefel|Sneaker|Jeans|Hosen|Socken)\\b");
    private static final Pattern EXTEND = Pattern.compile("\\berstrecken(?= *[.!?]?$)");

    private static final Pattern ARRIVAL = Pattern.compile(
            "(?iu)\\b(?:komme|kommen|kommst|kommt) erst morgen (?:früh|Morgen)(?: an)? *[.!]?$");
    private static final Pattern LATE = Pattern.compile(
            "(?i)\\b(?:won['’]t|will not) (?:be back|come|arrive|get there) (?:till|until) morning(?= *[.!]?$)");

    // Align the same venue on each side before changing its preposition.
    private static final String[][] PLACES = {
            {"le cinéma", "movies|cinema|movie theat(?:er|re)"},
            {"le théâtre", "theat(?:er|re)"}, {"la gare", "(?:train |railway )?station"},
            {"le musée", "museum"}, {"le restaurant", "restaurant"}, {"le café", "caf[ée]"},
            {"l['’]hôtel", "hotel"}, {"la bibliothèque", "library"}, {"le parc", "park"}
    };
    private static final Pattern RENDEZVOUS = Pattern.compile(
            "(?iu)^(?:on se retrouve|nous nous retrouvons|on se rejoint) devant ");
    private static final Pattern PROPOSAL = Pattern.compile(
            "(?i)^(?:I(?:['’]ll| will) meet you|we(?:['’]ll| will)? meet|(?:shall|can|should) we meet|" +
            "let['’]s meet|are we meeting) (?:at|in|by) the ");

    private static String meeting(String source, String result) {
        Matcher fr = RENDEZVOUS.matcher(source), en = PROPOSAL.matcher(result);
        if (!fr.find() || !en.find() || !source.endsWith("?") || !result.endsWith("?")) return result;
        String place = source.substring(fr.end()).toLowerCase(Locale.ROOT);
        String output = result.substring(en.end());
        for (String[] venue : PLACES) {
            if (!place.matches(venue[0] + "(?: (?:après|avant|demain|ce|cet|à|vers|pour|lundi|samedi)(?: .+)?)? *\\?")) continue;
            Matcher noun = Pattern.compile("(?i)^(?:" + venue[1] + ")(?= |\\?)").matcher(output);
            if (noun.find()) {
                String name = noun.group().equalsIgnoreCase("movies") ? "movie theater" : noun.group();
                return "Shall we meet in front of the " + name + output.substring(noun.end());
            }
        }
        return result;
    }

    private static final Pattern TRY = Pattern.compile(
            "(?iu)^(j['’]ai|tu as|nous avons|vous avez) beau essayer *, *(je|tu|nous|vous) n(?:e |['’])");
    private static final Pattern CANNOT = Pattern.compile(
            "(?i)^(I|you|we) (?:still )?(?:can['’]t|cannot|can not|can never) ");

    private static String concession(String source, String result) {
        Matcher fr = TRY.matcher(source), en = CANNOT.matcher(result);
        if (!fr.find() || !en.find() || result.contains(",")) return result;
        String speaker = fr.group(1).toLowerCase(Locale.ROOT);
        if (!fr.group(2).equalsIgnoreCase(speaker.startsWith("j") ? "je" : speaker.split(" ")[0])) return result;
        String person = speaker.startsWith("j") ? "I" : speaker.startsWith("nous") ? "we" : "you";
        if (!person.equalsIgnoreCase(en.group(1))) return result;
        return "No matter how hard " + person + " try, " + person + result.substring(en.end(1));
    }

    static String fix(String src, String dst, String text, String result) {
        if (text == null || result == null || text.length() > 220 || result.length() > 240
                || COMPLEX.matcher(text).find() || COMPLEX.matcher(result).find()) return result;
        if ("eng_Latn".equals(src) && "deu_Latn".equals(dst)
                && ELASTIC.matcher(text).find() && CLOTHES.matcher(result).find()
                && result.contains(" sich ") && !text.contains(",") && !result.contains(","))
            return EXTEND.matcher(result).replaceFirst("weiten");
        if (!"eng_Latn".equals(dst)) return result;
        if ("deu_Latn".equals(src) && ARRIVAL.matcher(text).find())
            return LATE.matcher(result).replaceFirst("won't arrive until tomorrow morning");
        if ("fra_Latn".equals(src)) return meeting(text, concession(text, result));
        return result;
    }
}
