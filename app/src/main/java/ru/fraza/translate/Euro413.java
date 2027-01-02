package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repairs for separate servings, disposal questions and completed orders. */
final class Euro413 {
    private Euro413() {}
    private static final String EN = "eng_Latn", DE = "deu_Latn", FR = "fra_Latn";
    private static final Pattern UNSAFE = Pattern.compile(
            "[^\\p{L}\\p{M}\\p{Zs},?!.'’-]|[.?!].|(?<!\\p{L})['’]|['’](?!\\p{L})");

    // A side salad is a different request. Require the complete compound, a
    // serving cue, and a corresponding noun immediately before the side phrase.
    private static final Pattern FOOD = Pattern.compile(
            "\\b(?:have|get|bring|serve|put|like|want)(?: me| us)? (?:the |my |our |some )?" +
            "(salad dressing|tomato sauce|chocolate sauce) (?:on the side|separately)" +
            "(?:,? please)? *[.!?]?$");
    private static final Pattern SIDE = Pattern.compile(
            "\\b(la salade|la vinaigrette|la tomate|le chocolat|la sauce tomate|la sauce au chocolat)" +
            " (sur le côté|à côté|à part|séparément)(?=\\p{Zs}*(?:,?\\p{Zs}*s'il (?:vous|te) plaît)?\\p{Zs}*[.!?]?$)");
    private static final Pattern OTHER_FOOD = Pattern.compile("\\b(?:salad|dressing|sauce|tomato|chocolate|and|or|not)\\b");
    private static final Pattern OTHER_SIDE = Pattern.compile("\\b(?:vinaigrette|sauce|salade|chocolat|tomate|et|ou|pas)\\b");

    private static String serving(String s, String t, String out) {
        Matcher a = FOOD.matcher(s), b = SIDE.matcher(t);
        if (!a.find() || !b.find() || OTHER_FOOD.matcher(s.substring(0, a.start())).find()
                || OTHER_SIDE.matcher(t.substring(0, b.start())).find()) return out;
        String lost, full;
        switch (a.group(1)) {
            case "salad dressing": lost = "la salade"; full = "la vinaigrette"; break;
            case "tomato sauce": lost = "la tomate"; full = "la sauce tomate"; break;
            default: lost = "le chocolat"; full = "la sauce au chocolat";
        }
        if (!b.group(1).equals(lost) && !b.group(1).equals(full)) return out;
        if (Character.isUpperCase(out.charAt(b.start()))) full = "L" + full.substring(1);
        String side = b.group(2).equals("sur le côté") ? "à part" : b.group(2);
        return out.substring(0, b.start()) + full + " " + side + out.substring(b.end());
    }

    private static final Pattern BIN = Pattern.compile(
            "\\b(?:which|what) (?:recycling )?bin (?:do |does )?(?:the |these |those |this |that )?" +
            "(bottles?|cans?|newspapers?|paper|glass|cardboard|plastic) (?:go|goes) (?:in|into) *\\?$");
    private static final Pattern WASTE = Pattern.compile(
            "\\bin (welchem|welchen) (?:müll|abfall) (?:(geht|gehen) )?" +
            "((?:(?:die|das|diese|dieses) )?(flaschen?|dosen?|zeitungen|zeitung|papier|glas|pappe|karton|plastik|kunststoff))" +
            "(?: (geht|gehen))?(?= *\\?$)");

    private static String bin(String s, String t, String out) {
        Matcher a = BIN.matcher(s), b = WASTE.matcher(t);
        if (!a.find() || !b.find() || (b.group(2) == null) == (b.group(5) == null)) return out;
        boolean plural;
        switch (a.group(1) + "/" + b.group(4)) {
            case "bottles/flaschen": case "cans/dosen": case "newspapers/zeitungen":
                plural = true;
                break;
            case "bottle/flasche": case "can/dose": case "newspaper/zeitung":
            case "paper/papier": case "glass/glas": case "cardboard/pappe":
            case "cardboard/karton": case "plastic/plastik": case "plastic/kunststoff":
                plural = false;
                break;
            default: return out;
        }
        if (plural != "gehen".equals(b.group(2) == null ? b.group(5) : b.group(2))) return out;
        String verb = plural ? "gehören" : "gehört";
        String subject = out.substring(b.start(3), b.end(3));
        return out.substring(0, b.start(1)) + "welche Tonne " +
                (b.group(2) == null ? subject + " " + verb : verb + " " + subject) + out.substring(b.end());
    }

    // Limit schon to the temporal particle in a single perfect-tense question.
    private static final Pattern ORDER = Pattern.compile(
            "(?:hast du|habt ihr|haben sie|haben wir|hat (?:er|sie)) (?:[\\p{L}-]+ )+schon bestellt *\\?");
    private static final Pattern ORDERED = Pattern.compile(
            "(?:have (?:you|we|they)|has (?:she|he)) ordered (?:[\\p{L}'-]+ )*[\\p{L}'-]+( *\\?)");
    private static final Pattern QUALIFIED = Pattern.compile(
            "\\b(?:schon|noch|nie|nicht|kein\\p{L}*|erst|oder|aber|mal|wieder|wann|" +
            "yet|already|still|ever|before|again|now|by now|not|never|or|but|today|yesterday|this morning|so far)\\b");

    static String correct(String src, String dst, String text, String translated) {
        boolean order = DE.equals(src) && EN.equals(dst);
        if (!(order || EN.equals(src) && (DE.equals(dst) || FR.equals(dst)))
                || text.length() > 160 || translated.length() > 200
                || UNSAFE.matcher(text).find() || UNSAFE.matcher(translated).find()) return translated;
        String s = text.toLowerCase(Locale.ROOT);
        String t = translated.toLowerCase(Locale.ROOT).replace('’', '\'');
        if (t.length() != translated.length()) return translated;
        if (!order) return FR.equals(dst) ? serving(s, t, translated) : bin(s, t, translated);
        Matcher b = ORDERED.matcher(t);
        if (!ORDER.matcher(s).matches() || !b.matches() ||
                QUALIFIED.matcher(s.substring(0, s.lastIndexOf("schon"))).find() ||
                QUALIFIED.matcher(t).find()) return translated;
        return translated.substring(0, b.start(1)) + " yet" + translated.substring(b.start(1));
    }
}
