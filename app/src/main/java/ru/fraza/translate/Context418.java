package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recover locally misread senses and modifiers in short Russian to English translations. */
final class Context418 {
    private Context418() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘\\x60]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");
    private static final String START = "(?<![\\p{L}\\p{N}_-])";
    private static final String END = "(?![\\p{L}\\p{N}_-])";

    private static boolean unique(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() && !m.find();
    }

    // A bare first-aid item bought at a pharmacy. Qualified or purpose-specific
    // patches (nicotine, heat, medication, etc.) can have a different sense.
    private static final Pattern PHARMACY = Pattern.compile(START + "аптек[аиуе]" + END);
    private static final Pattern PURCHASE = Pattern.compile(START +
            "(?:купи(?:те|ть|м|шь)?|куплю|возьм(?:и(?:те)?|у|[её]м)|взять) +" +
            "(?:(?:мне|нам|ему|ей|им|себе) +)?(?:один +)?(?:лейко)?пластырь" +
            "(?=$|[.?!]|, +пожалуйста| +(?:в +аптеке|по +дороге|сегодня|завтра|пожалуйста)" + END + ")");
    private static final Pattern PATCH = Pattern.compile("(?i)" + START +
            "(?:buy|get|pick +up|grab|bought|got) +(?:(?:me|us|him|her|them|yourself) +)?" +
            "(a|one) +patch(?=$|[,.?!]| +(?:at|from|on|today|tomorrow|please|for +(?:me|us|him|her|them))\\b)");
    private static final Pattern PATCH_NOUN = Pattern.compile("(?i)\\bpatch(?:es)?\\b");
    private static final Pattern BANDAGE = Pattern.compile(START + "(?:лейко)?пластыр\\p{L}*" + END);

    private static String bandage(String ru, String result) {
        Matcher item = PATCH.matcher(result);
        if (!PHARMACY.matcher(ru).find() || !PURCHASE.matcher(ru).find() || !item.find()
                || !unique(BANDAGE, ru) || !unique(PATCH_NOUN, result)) return result;
        String article = item.group(1).equalsIgnoreCase("one") ? "one" : "an";
        return result.substring(0, item.start(1)) + article + " adhesive bandage" + result.substring(item.end());
    }

    // Another + fixture counts objects. Russian опять/снова modifies the leak.
    private static final String LEAK = "(?:капает|теч[её]т|протекает)";
    private static final String AGAIN = "(?:снова|опять|вновь) +";
    private static final Pattern RECURS = Pattern.compile(START +
            "(?:" + AGAIN + LEAK + " +(?:из +крана|кран)|(?:кран|из +крана) +" + AGAIN + LEAK + ")" + END);
    private static final Pattern UNCLEAR = Pattern.compile(START +
            "(?:друг\\p{L}*|ещ[её]|втор\\p{L}*|не|если|или|бы|ли)" + END + "|[,?]");
    private static final Pattern FIXTURE = Pattern.compile(START + "кран\\p{L}*" + END);
    private static final Pattern COUNTED = Pattern.compile(
            "(?i)^(?:(we|i|they|you)(?: +have|['’]ve +got) +|there(?:['’]s| +is) +)?" +
            "another +((?:(?:kitchen|bathroom|sink) +)?(?:tap|faucet)) +(?:is +)?" +
            "(dripping|leaking)( +in +(?:the|our|my|your|their) +(?:kitchen|bathroom|garage|basement))?" +
            "(?=$|[.!]| +(?:today|now|upstairs|downstairs)\\b)");
    private static final Pattern REPEATED = Pattern.compile("(?i)\\b(?:again|once +more|another +one)\\b");

    private static String recurrence(String ru, String result) {
        Matcher m = COUNTED.matcher(result);
        if (!RECURS.matcher(ru).find() || !unique(FIXTURE, ru) || UNCLEAR.matcher(ru).find()
                || !m.find() || REPEATED.matcher(result).find()) return result;
        String article = "the";
        if (m.group(1) != null) {
            switch (m.group(1).toLowerCase(Locale.ROOT)) {
                case "we": article = "our"; break;
                case "i": article = "my"; break;
                case "you": article = "your"; break;
                case "they": article = "their"; break;
            }
        }
        if (Character.isUpperCase(result.charAt(0)))
            article = Character.toUpperCase(article.charAt(0)) + article.substring(1);
        String location = m.group(4) == null ? "" : m.group(4);
        return article + " " + m.group(2) + location + " is " + m.group(3) + " again" + result.substring(m.end());
    }

    // Require a transport complement and a matching lateness construction.
    private static final Pattern TRAIN = Pattern.compile(START +
            "опозд(?:ать|ал[аи]?|а(?:ю|ешь|ет|ем|ете|ют)) +на +электричку" + END);
    private static final Pattern ENERGY = Pattern.compile(START +
            "(?:электричеств|питан|энерги|мощност|власт)\\p{L}*" + END);
    private static final Pattern LATE = Pattern.compile(
            "(?i)" + START + "(be|was|were) +late +for +(?:the +)?(?:power|electricity)" +
            "(?=$|[,.?!]| +(?:again|tomorrow|today|yesterday|this|tonight)\\b)");
    private static final Pattern POWER = Pattern.compile("(?i)\\b(?:power|electricity|train)\\b");
    private static final Pattern EARLY = Pattern.compile(START + "(?:выйдем|уйд[её]м|выедем) +пораньше" + END);
    private static final Pattern EXIT = Pattern.compile("(?i)\\blet['’]s +(get +out|leave) +early(?=,| +or\\b)");

    private static String transport(String ru, String result) {
        Matcher late = LATE.matcher(result);
        if (!unique(TRAIN, ru) || ENERGY.matcher(ru).find() || !late.find() || !unique(POWER, result))
            return result;
        String verb = late.group(1).equalsIgnoreCase("be") ? "miss" : "missed";
        String lead = result.substring(0, late.start());
        Matcher exit = EXIT.matcher(lead);
        if (EARLY.matcher(ru).find() && exit.find())
            lead = lead.substring(0, exit.start(1)) + "leave a little earlier" + lead.substring(exit.end());
        return lead + verb + " the commuter train" + result.substring(late.end());
    }

    // Dative experiencer + comparative modifier on a past-tense predicate.
    // Do not duplicate a comparison or interpret quantities as preferences.
    private static final Pattern COMPARISON = Pattern.compile(START +
            "(мне|нам|тебе|вам|ему|ей|им) +больше +понравил(?:ся|ась|ось|ись) +" +
            "(?:тот?|та|те|этот|эта|это|эти|перв(?:ый|ая|ое|ые)|втор(?:ой|ая|ое|ые))" + END);
    private static final Pattern LIKED = Pattern.compile("(?i)" + START +
            "(i|we|you|he|she|they) +(liked) +(?:the|this|that|those|these)" + END);
    private static final Pattern EXPRESSED = Pattern.compile(
            "(?i)\\b(?:better|more|most|best|than|preferred|especially|really|much|rather)\\b");
    private static final Pattern AMBIGUOUS = Pattern.compile(START + "(?:не|если|бы|чем|ли|всего)" + END);

    private static String preference(String ru, String result) {
        Matcher source = COMPARISON.matcher(ru), target = LIKED.matcher(result);
        if (!source.find() || !target.find() || AMBIGUOUS.matcher(ru).find() || EXPRESSED.matcher(result).find())
            return result;
        String subject;
        switch (source.group(1)) {
            case "мне": subject = "I"; break;
            case "нам": subject = "we"; break;
            case "ему": subject = "he"; break;
            case "ей": subject = "she"; break;
            case "им": subject = "they"; break;
            default: subject = "you";
        }
        if (!subject.equalsIgnoreCase(target.group(1))) return result;
        int start = target.start(2), end = target.end(2);
        if (source.find() || target.find()) return result;
        return result.substring(0, start) + "preferred" + result.substring(end);
    }

    static String fix(String source, String result) {
        if (source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String ru = source.toLowerCase(Locale.ROOT);
        if (ru.startsWith("если будешь проходить мимо ") || ru.startsWith("если будете проходить мимо "))
            result = result.replaceFirst("^(If|if) you['’]re gonna walk past ", "$1 you walk past ");
        if (ru.contains("пластырь")) return bandage(ru, result);
        if (ru.contains("кран")) return recurrence(ru, result);
        if (ru.contains("электричку")) return transport(ru, result);
        if (ru.contains("понравил")) return preference(ru, result);
        return result;
    }
}
