package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Preserve unmarked direction on stairs and distinguish volume from tempo.
 * Require a single, recognised action in the original and its conflicting rendering. */
final class Direction411 {
    private Direction411() {}

    private static final Pattern STAIRS = Pattern.compile(
            "(?:(?:the|our|this) (?:lift|elevator) (?:is|was) "+
            "(?:broken|out of (?:order|service)|not working),? (?:so )?)?"+
            "(?:(?:(?:i|you|we|they|she|he)(?:'ll| will)? (?:have to|has to|had to|need to|needs to|"+
            "will|must|can|could|should|may|might|want to|decided to)|(?:can|could|shall|should) we|let's|please) )?"+
            "(?:take|use) (?:the|these) stairs(?: (?:instead|today|again|this time))?[.!?]?");
    private static final Pattern WAY = Pattern.compile(
            "(?<![\\p{L}\\p{N}_-])(подняться|спуститься|подниматься|спускаться) по (?:этой )?лестнице[.!?]?$");
    private static final Pattern UNSAFE = Pattern.compile(
            "[;:/@#<>\\r\\n\"“”«»‘’'=\\x60\\p{N}]|[.?!].*\\p{L}|(?<!\\p{L})(?:не|нельзя|никогда|"+
            "сверху|снизу|наверх|вверх|вниз|выше|ниже|этаж\\p{L}*)(?!\\p{L})");
    private static final Pattern LOWER = Pattern.compile(
            "(?:(?:can|could|will|would) you )?(?:please )?turn "+
            "(?:(?:the|your) (music|radio) down|down (?:the|your) (music|radio))"+
            "(?: (a little|a bit|a little bit|slightly))?(?:,? please)?[.?!]?");
    private static final Pattern TEMPO = Pattern.compile(
            "(?:(?:pouvez-vous|pourriez-vous|peux-tu|pourrais-tu|vous pouvez|tu peux) )?"+
            "(ralentir|ralentis|ralentissez) (?:(un peu|légèrement) )?la (musique|radio)"+
            "(?: (un peu|légèrement))?((?:,? s['’]il (?:te|vous) pla[iî]t)? ?[.?!]?)");

    static String correct(String src, String dst, String input, String out) {
        if (!"eng_Latn".equals(src) || !("rus_Cyrl".equals(dst) || "fra_Latn".equals(dst))
                || input.length() > 160 || out.length() > 190) return out;
        String s=input.toLowerCase(Locale.ROOT).replace('’','\'');
        String t=out.toLowerCase(Locale.ROOT);
        if (t.length()!=out.length()) return out;
        if ("rus_Cyrl".equals(dst)) {
            if (!STAIRS.matcher(s).matches() || UNSAFE.matcher(t).find()) return out;
            Matcher way=WAY.matcher(t);
            if (!way.find() || t.indexOf("лестниц")<way.start()) return out;
            String verb=Character.isUpperCase(out.charAt(way.start())) ? "Идти" : "идти";
            return out.substring(0,way.start()) + verb + out.substring(way.end(1));
        }
        Matcher source=LOWER.matcher(s), target=TEMPO.matcher(t);
        if (!source.matches() || !target.matches() || (target.group(2)!=null && target.group(4)!=null))
            return out;
        String noun=source.group(1)!=null ? source.group(1) : source.group(2);
        if (noun.equals("music") != target.group(3).equals("musique")) return out;
        String amount=target.group(2)!=null ? target.group(2) : target.group(4);
        if (amount==null && source.group(3)!=null) amount="un peu";
        String verb=target.group(1).equals("ralentissez") ? "baissez" :
                target.group(1).equals("ralentis") ? "baisse" : "baisser";
        if (Character.isUpperCase(out.charAt(target.start(1)))) verb="B"+verb.substring(1);
        return out.substring(0,target.start(1)) + verb + (amount==null ? "" : " "+amount)
                + " le volume de la " + target.group(3) + out.substring(target.start(5));
    }
}
