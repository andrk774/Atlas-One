package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recover the weather sense of "die down" and the sun protection sense of "sombrilla". */
final class Weather414 {
    private Weather414() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[^\\p{L}\\p{M}\\p{N} ,.!?¿¡'’-]|[.!?].*\\p{L}|(?<!\\p{L})['’]|['’](?!\\p{L})|ATX46[0-9]+ZX");
    private static final Pattern WIND = Pattern.compile(
            "\\bwinds?(?:['’]s)? (?:(?:[a-z]+ly|often|sometimes|always|never|soon|now|already|not|" +
            "will|should|might|may|can|could|would|did|does|is|was|are|were|has|have|had|to) ){0,3}" +
            "(?:dies?|died|dying) down\\b");
    private static final Pattern LITERAL = Pattern.compile(
            "(?<!\\p{L})(?:ветер|ветры|ветерок) (?:(?:обычно|часто|иногда|всегда|никогда|скоро|" +
            "уже|сейчас|наконец|постепенно|медленно|быстро|внезапно|не|должен|может|будет) ){0,3}" +
            "(умирает|умирают|умирал|умирали|умер|умерли|умр[её]т|умрут|умереть|умирать)(?!\\p{L})");

    private static String wind(String source, String target, String out) {
        Matcher en = WIND.matcher(source), ru = LITERAL.matcher(target);
        if (!en.find() || en.find() || !ru.find()) return out;
        String verb;
        switch (ru.group(1)) {
            case "умирает": verb = "стихает"; break;
            case "умирают": verb = "стихают"; break;
            case "умирал": verb = "стихал"; break;
            case "умирали": verb = "стихали"; break;
            case "умер": verb = "стих"; break;
            case "умерли": verb = "стихли"; break;
            case "умрет": case "умрёт": verb = "стихнет"; break;
            case "умрут": verb = "стихнут"; break;
            case "умереть": verb = "стихнуть"; break;
            case "умирать": verb = "стихать"; break;
            default: return out;
        }
        int start = ru.start(1), end = ru.end(1);
        return ru.find() ? out : out.substring(0, start) + verb + out.substring(end);
    }

    private static final Pattern PARASOL = Pattern.compile("\\bsombrilla(s?)\\b");
    private static final Pattern SUNNY = Pattern.compile(
            "\\b(?:alquil\\p{L}*|rent(?:ar|amos|an|a)|playas?|piscinas?|sol|sombra|tumbonas?|hamacas?|terraza)\\b");
    private static final Pattern RAIN = Pattern.compile("\\b(?:paraguas|lluvia\\p{L}*|llov\\p{L}*|lluev\\p{L}*|aguacero)\\b");
    private static final Pattern UMBRELLA = Pattern.compile("\\bumbrella(s?)\\b");
    private static final Pattern BARE = Pattern.compile(
            "\\b(an|the|my|our|your|their|his|her|this|that|these|those|some|two|three|four|rent|hire) umbrellas?(?=$|[ ,.!?])");

    private static String umbrella(String source, String t, String out) {
        if (!SUNNY.matcher(source).find() || RAIN.matcher(source).find()) return out;
        Matcher es = PARASOL.matcher(source), en = UMBRELLA.matcher(t), bare = BARE.matcher(t);
        if (!es.find() || !en.find() || !es.group(1).equals(en.group(1)) || es.find() || en.find()
                || !bare.find() || t.contains("parasol") || t.contains("from the sun")
                || t.contains("for the sun") || t.contains("rain")) return out;
        int start = bare.end(1);
        // Change the article only when it immediately precedes the noun.
        if ("an".equals(bare.group(1))) start--;
        return out.substring(0, start) + " sun" + out.substring(bare.end(1));
    }

    static String fix(String from, String to, String source, String result) {
        boolean wind = "eng_Latn".equals(from) && "rus_Cyrl".equals(to);
        if ((!wind && !("spa_Latn".equals(from) && "eng_Latn".equals(to))) || source == null || result == null
                || source.length() > 200 || result.length() > 240 || UNSAFE.matcher(source).find()
                || UNSAFE.matcher(result).find())
            return result;
        String s = source.toLowerCase(Locale.ROOT), t = result.toLowerCase(Locale.ROOT);
        if (t.length() != result.length()) return result;
        return wind ? wind(s, t, result) : umbrella(s, t, result);
    }
}
