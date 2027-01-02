package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Preserve the action in a question about stops or a description of sleep onset. */
final class German414 {
    private German414() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[^\\p{L}\\p{M} ,.!?'’-]|[.!?].|(?<!\\p{L})['’]|['’](?!\\p{L})");
    private static final Pattern STOP = Pattern.compile(
            "(?:(?:(?:can|could|would|will) you )?(?:please )?(?:tell|show) (me|us) )?" +
            "where (?:to|(?:do|should|must|can) (i|we)(?: have to| need to)?|" +
            "(i|we) (?:should|must|can|need to|have to)) get off " +
            "(?:the (?:train|bus|tram|subway|metro) )?(?:for|to get to) the ([a-z ]+?) *[?.]?");
    private static final String GOAL = "((?:zum|zur) \\p{L}+)";
    private static final Pattern INDIRECT = Pattern.compile(
            "(?:(?:können|könnten|würden) Sie|(?:kannst|könntest|würdest) du|(?:könnt|könntet|würdet) ihr) " +
            "(mir|uns) (?:bitte )?(?:sagen|zeigen), (?:wo|wie) (ich|wir) " + GOAL +
            " ((?:herunter|hinunter|runter)?kommen?|gelangen?)( *[?.]?)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern DIRECT = Pattern.compile(
            "(?:Wo|Wie|wo|wie) ((?:herunter|hinunter|runter)?kommen?|gelangen?) (ich|wir) " + GOAL + "( *[?.]?)");

    // Check both the preposition and the destination before reusing the original German phrase.
    private static boolean destination(String english, String german) {
        switch (english) {
            case "airport": return german.equals("zum Flughafen");
            case "station": case "train station": case "railway station": return german.equals("zum Bahnhof");
            case "city center": case "city centre":
                return german.equals("zum Stadtzentrum") || german.equals("zur Innenstadt");
            case "hospital": return german.equals("zum Krankenhaus");
            case "university": return german.equals("zur Universität");
            case "library": return german.equals("zur Bibliothek");
            case "beach": return german.equals("zum Strand");
            case "castle": return german.equals("zum Schloss") || german.equals("zur Burg");
            case "cathedral": return german.equals("zum Dom") || german.equals("zur Kathedrale");
            case "stadium": return german.equals("zum Stadion");
            case "park": case "zoo": case "museum": case "theater": case "hotel":
                return german.equals("zum " + Character.toUpperCase(english.charAt(0)) + english.substring(1));
            default: return false;
        }
    }

    private static String stop(Matcher source, String out) {
        boolean request = source.group(1) != null;
        Matcher target = (request ? INDIRECT : DIRECT).matcher(out);
        if (!target.matches() || !destination(source.group(4), target.group(3))) return out;
        if (request && !("me".equals(source.group(1)) ? "mir" : "uns").equals(target.group(1))) return out;
        String actor = source.group(2) != null ? source.group(2) : source.group(3);
        if (!request && actor == null) return out;
        boolean plural = actor == null ? "us".equals(source.group(1)) : "we".equals(actor);
        if (!(plural ? "wir" : "ich").equals(target.group(2))
                || plural != target.group(request ? 4 : 1).endsWith("n")) return out;

        String modal = source.group().contains(" should ") ? (plural ? "sollen" : "soll")
                : source.group().contains(" can ") ? (plural ? "können" : "kann")
                : (plural ? "müssen" : "muss");
        String beginning = request
                ? out.substring(0, out.indexOf(", ") + 2) + "wo " + target.group(2) + " aussteigen " + modal
                : (Character.isUpperCase(out.charAt(0)) ? "Wo " : "wo ") + modal + " " + target.group(2) + " aussteigen";
        return beginning + ", um " + target.group(3) + " zu kommen" + target.group(request ? 5 : 4);
    }

    private static final Pattern WHICH = Pattern.compile(
            "(?:(?:at )?(?:what|which) (?:bus |tram )?stop|where) (?:should|must|can|do) (i|we) get off " +
            "(?:at )?(?:for|to get to) the ([a-z ]+?) *[?.]?");
    private static final Pattern DISMOUNT = Pattern.compile(
            "(?:An welcher (?:Haltestelle|Station)|Wo) (soll|sollen|kann|können|muss|müssen) (ich|wir) " +
            GOAL + " (?:absteigen|runtersteigen|heruntersteigen)( *[?.]?)");

    private static String dismount(Matcher en, String out) {
        Matcher de = DISMOUNT.matcher(out);
        if (!de.matches() || !destination(en.group(2), de.group(3))) return out;
        boolean plural = en.group(1).equals("we");
        if (!(plural ? "wir" : "ich").equals(de.group(2)) || plural != de.group(1).endsWith("n")) return out;
        return out.substring(0, de.start(3)) + "aussteigen, um " + de.group(3) + " zu kommen" + de.group(4);
    }

    // A plural weekday at the end of a work-hours question denotes a routine.
    private static final String[] DAYS = {"monday","tuesday","wednesday","thursday","friday","saturday","sunday"};
    private static final String[] TAGE = {"Montag","Dienstag","Mittwoch","Donnerstag","Freitag","Samstag","Sonntag"};
    private static final Pattern ROUTINE = Pattern.compile(
            "(?:what time|when) (?:do|does) (?:you|i|we|he|she|they) (?:usually )?" +
            "(?:get off|leave|finish|start|begin) work on ([a-z]+)s *\\?");
    private static final Pattern DAY = Pattern.compile(" am (" + String.join("|", TAGE) + ")(?= | *\\?$)");
    private static final Pattern OTHER_DAY = Pattern.compile(
            "(?iu)\\b(?:" + String.join("|", TAGE) + ")s?\\b|\\b(?:heute|gestern|morgen|nächste[nr]?|jede[nr]?)\\b");
    // A question about finishing a shift is not a question about the journey home.
    private static final Pattern HOME = Pattern.compile(
            "(Wann|Um wie viel Uhr) (kommst du|kommt ihr|kommen Sie|komme ich|kommen wir|kommt er|kommt sie|kommen sie) " +
            "([a-z]+s) von der Arbeit( *\\?)");
    private static String endOfShift(String en,String out) {
        if (!en.contains(" get off work ") && !en.contains(" finish work ")) return out;
        Matcher home=HOME.matcher(out);
        if (!home.matches()) return out;
        String actor, verb;
        switch (home.group(2)) {
            case "kommst du": actor="you"; verb="hast du"; break;
            case "kommt ihr": actor="you"; verb="habt ihr"; break;
            case "kommen Sie": actor="you"; verb="haben Sie"; break;
            case "komme ich": actor="i"; verb="habe ich"; break;
            case "kommen wir": actor="we"; verb="haben wir"; break;
            case "kommt er": actor="he"; verb="hat er"; break;
            case "kommt sie": actor="she"; verb="hat sie"; break;
            default: actor="they"; verb="haben sie";
        }
        if (!en.contains(" "+actor+" ")) return out;
        return home.group(1)+" "+verb+" "+home.group(3)+" Feierabend"+home.group(4);
    }
    private static String weekly(Matcher en, String out) {
        Matcher day = DAY.matcher(out);
        if (!day.find() || !(out.startsWith("Wann ") || out.startsWith("Um wie viel Uhr "))
                || !out.endsWith("?") || out.contains(",") || !(out.contains("Arbeit") || out.contains("Feierabend"))
                || OTHER_DAY.matcher(out.substring(0, day.start()) + out.substring(day.end())).find()) return out;
        for (int i = 0; i < DAYS.length; i++) {
            if (en.group(1).equals(DAYS[i]) && day.group(1).equals(TAGE[i]))
                return endOfShift(en.group(),out.substring(0, day.start()) + " " + TAGE[i].toLowerCase(Locale.ROOT) + "s" + out.substring(day.end()));
        }
        return out;
    }

    private static final String PERSON = "(i|you|he|she|we|they|(?:my|our|your|his|her|the|their) [a-z]+) ";
    private static final Pattern STAY = Pattern.compile(
            PERSON + "(?:falls? asleep (?:easily|quickly|fine),? but )?(?:have|has) " +
            "(?:trouble|difficulty|a hard time) (?:staying asleep|sleeping through the night) *[.!]?");
    private static final Pattern ONSET = Pattern.compile(
            "^" + PERSON +
            "(?:(?:have|has|had|am having|are having|is having) (?:trouble|difficulty|a hard time) " +
            "(?:falling asleep|getting to sleep)|(?:struggle|struggles|struggled|" +
            "(?:find|finds|found) it (?:hard|difficult)) to fall asleep)\\b");
    private static final String SUBJECT =
            "(Ich|Du|Er|Sie|Wir|Ihr|(?:Mein|Dein|Sein|Ihr|Unser|Euer|Eur)e? \\p{L}+|D(?:ie|er|as) \\p{L}+)";

    private static boolean sameSubject(String en, String de) {
        switch (en) {
            case "i": return de.equals("Ich");
            case "we": return de.equals("Wir");
            case "he": return de.equals("Er");
            case "she": case "they": return de.equals("Sie");
            case "you": return de.equals("Sie") || de.equals("Du") || de.equals("Ihr");
        }
        String[] left = en.split(" "), right = de.split(" ");
        if (right.length != 2) return false;
        switch (left[0] + "/" + right[0]) {
            case "my/Mein": case "my/Meine": case "your/Dein": case "your/Deine":
            case "your/Ihr": case "your/Ihre": case "your/Euer": case "your/Eure":
            case "her/Ihr": case "her/Ihre": case "his/Sein": case "his/Seine":
            case "their/Ihr": case "their/Ihre": case "our/Unser": case "our/Unsere":
            case "the/Der": case "the/Die": case "the/Das": break;
            default: return false;
        }
        switch (left[1] + "/" + right[1]) {
            case "son/Sohn": case "daughter/Tochter": case "child/Kind": case "kid/Kind":
            case "sons/Söhne": case "daughters/Töchter": case "kids/Kinder": case "children/Kinder":
            case "baby/Baby": case "mother/Mutter": case "father/Vater": case "parents/Eltern":
            case "brother/Bruder": case "sister/Schwester": case "wife/Frau": case "husband/Mann":
                return true;
            default: return false;
        }
    }

    private static final String END = "(?=,| *[.?!]?$)";
    private static final Pattern SEPARABLE = Pattern.compile(
            "^" + SUBJECT + " (?:schlafe|schläfst|schläft|schlafen|schlaft|schlief(?:st|en|t)?) " +
            "(?:(?:nachts|oft|manchmal|abends|immer|sehr) )?(schwierig) ein\\b");
    private static final Pattern INFINITIVE = Pattern.compile(
            "^" + SUBJECT + " (?:habe|hast|hat|haben|habt|hatte(?:st|n|t)?) (?:Schwierigkeiten|Probleme|Mühe)" +
            "(,? ((?:(?:nachts|abends|oft|allein|(?:in|nach|vor|ohne|bei) (?:(?:der|dem|den|die|das) )?\\p{Lu}\\p{L}+) )?)" +
            "(?:ins Schlafengehen zu fallen|zu schlafen))" + END);

    private static final Pattern MAINTENANCE = Pattern.compile(
            SUBJECT + " (?:schlaf(?:e|en|t)|schläfst|schläft) (?:leicht|schnell|gut|problemlos) ein, " +
            "(?:habe|hast|hat|haben|habt) aber (?:Schwierigkeiten|Probleme|Mühe)(,? zu schlafen)( *[.!]?)");

    private static String stay(Matcher en, String out) {
        boolean contrast = en.group().contains(" but ");
        Matcher de = (contrast ? MAINTENANCE : INFINITIVE).matcher(out);
        if (!(contrast ? de.matches() : de.find()) || !sameSubject(en.group(1), de.group(1))
                || !de.group(2).endsWith("zu schlafen")) return out;
        return out.substring(0, de.start(2)) + ", " + (contrast ? "" : de.group(3))
                + "durchzuschlafen" + out.substring(de.end(2));
    }

    private static final Pattern SLEEP_QUESTION = Pattern.compile(
            "(?:do|did) you have (?:trouble|difficulty|a hard time) (?:falling asleep|getting to sleep)(?: [a-z '’-]+)? *\\?");
    private static final Pattern YOU_SLEEP = Pattern.compile(
            "(?:Haben Sie|Hast du|Habt ihr|Hatten Sie|Hattest du|Hattet ihr) (?:Probleme|Schwierigkeiten|Mühe), " +
            "(?:[\\p{L} -]+ )?einschlafen zu können *\\?");
    private static final Pattern MODAL = Pattern.compile("einschlafen zu können(?= *[.?!]?$)");
    private static final Pattern EXCESS = Pattern.compile(
            "^" + SUBJECT + " (?:habe|hast|hat|haben|habt|hatte(?:st|n|t)?) (?:Probleme|Schwierigkeiten|Mühe), " +
            "(?:[\\p{L} -]+ )?einschlafen zu können *[.!]?$");

    static String correct(String sourceTag, String targetTag, String text, String translated) {
        if (!"eng_Latn".equals(sourceTag) || !"deu_Latn".equals(targetTag)
                || text == null || translated == null || text.length() > 200 || translated.length() > 240
                || UNSAFE.matcher(text).find() || UNSAFE.matcher(translated).find()) return translated;
        String source = text.toLowerCase(Locale.ROOT);
        Matcher routine = ROUTINE.matcher(source);
        if (routine.matches()) return weekly(routine, translated);
        Matcher which = WHICH.matcher(source);
        if (which.matches() && DISMOUNT.matcher(translated).matches()) return dismount(which, translated);
        Matcher maintenance = STAY.matcher(source);
        if (maintenance.matches()) return stay(maintenance, translated);
        Matcher travel = STOP.matcher(source);
        if (travel.matches()) return stop(travel, translated);
        if (SLEEP_QUESTION.matcher(source).matches() && YOU_SLEEP.matcher(translated).matches()
                && !source.contains(" staying asleep") && !source.contains(" able to "))
            return MODAL.matcher(translated).replaceFirst("einzuschlafen");
        Matcher onset = ONSET.matcher(source);
        if (!onset.find() || source.contains(" staying asleep") || source.contains(" sleeping")) return translated;
        Matcher excess=EXCESS.matcher(translated);
        if (excess.matches() && sameSubject(onset.group(1),excess.group(1)))
            return MODAL.matcher(translated).replaceFirst("einzuschlafen");
        Matcher adverb = SEPARABLE.matcher(translated);
        if (adverb.find() && sameSubject(onset.group(1), adverb.group(1)))
            return translated.substring(0, adverb.start(2)) + "schwer" + translated.substring(adverb.end(2));
        Matcher verb = INFINITIVE.matcher(translated);
        if (verb.find() && sameSubject(onset.group(1), verb.group(1)))
            return translated.substring(0, verb.start(2)) + ", " + verb.group(3)
                    + "einzuschlafen" + translated.substring(verb.end());
        return translated;
    }
}
