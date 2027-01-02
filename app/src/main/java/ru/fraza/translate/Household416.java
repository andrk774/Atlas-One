package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** English-to-Russian word senses in laundry, hiking photos and utility bills. */
final class Household416 {
    private Household416() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "ATX46[0-9]+ZX|[.?!].*\\p{L}|(?<![0-9]):|:(?![0-9])");

    // Explicit boundaries also work on JDKs where \b only recognizes ASCII.
    private static final String START = "(?<![\\p{L}\\p{N}_-])";
    private static final String END = "(?![\\p{L}\\p{N}_-])";
    private static final Pattern WASHER = Pattern.compile(START + "(?:washing machine|washer)s?\\b");
    private static final Pattern SPIN = Pattern.compile(START + "spin[ -]cycle" + END);
    private static final Pattern MACHINE = Pattern.compile("(?iu)" + START + "стиральн[а-яё]+ машин[а-яё]*" + END);
    private static final String CYCLE = "(цикл(?:а|у|е|ом)?)";
    private static final Pattern ROTATION = Pattern.compile(
            "(?iu)" + START + "(во время )?(?:(?:вращ[её]нн|вращательн|спинов)(?:ый|ого|ому|ом|ым) " + CYCLE +
            "|" + CYCLE + " вращения)" + END + "(?! отжима| барабана)");

    private static String spin(String result) {
        Matcher rotation = ROTATION.matcher(result);
        if (!MACHINE.matcher(result).find() || !rotation.find()) return result;
        int start = rotation.start(), end = rotation.end();
        String cycle = rotation.group(2) == null ? rotation.group(3) : rotation.group(2);
        String replacement = rotation.group(1) != null ? rotation.group(1) + "отжима"
                : (Character.isUpperCase(result.charAt(start)) ? "Ц" : "ц") + cycle.substring(1) + " отжима";
        if (rotation.find()) return result;
        return result.substring(0, start) + replacement + result.substring(end);
    }

    // A photo can depict a walk or a price hike. Require an outing and a single
    // genitive complement whose modifiers we can agree with masculine "поход".
    private static final Pattern HIKE = Pattern.compile(
            START + "(?:photos?|photographs?|pictures?|snapshots?|videos?|images?) (?:from|of|taken on) " +
            "(?:(?:the|a|my|our|your|his|her|their|yesterday's|today's|last|first|long|short|morning|" +
            "evening|family|mountain|recent|summer|winter) ){0,4}hike" +
            "(?: in the (?:mountains|hills|woods|forest)| yesterday| today)?(?:,? please)?[.?!]?$");
    private static final Pattern WALK = Pattern.compile(
            "(?iu)" + START + "(?:фото|фотографи(?:и|я|ю|й|ей|ям|ями|ях)|сним(?:ок|ка|ки|ков|ками|ком)|видео) " +
            "((?:(?:с|со|из) )?((?:(?:моей|твоей|нашей|вашей|своей|его|е[её]|их|" +
            "(?:вчерашн|сегодняшн|последн|утренн|вечерн|летн|зимн|пеш)ей|" +
            "(?:прошл|перв|долг|длинн|коротк|семейн|горн|недавн)ой) ){0,4})прогулки)" +
            "(?: в горах| по горам| по холмам| в лесу| по лесу| вчера| сегодня)?(?:,? пожалуйста)?[.?!]?$");

    private static String hike(String result) {
        Matcher walk = WALK.matcher(result);
        if (!walk.find()) return result;
        String modifiers = walk.group(2).replace("ей ", "его ").replace("ой ", "ого ");
        return result.substring(0, walk.start(1)) + "из " + modifiers + "похода" + result.substring(walk.end(1));
    }

    private static final String BILL =
            "((?:(?:also|usually|still|already|now|will|would|not|does|did|doesn't|didn't|won't|wouldn't) ){0,4}" +
            "(?:cover(?:s|ed)?|include[sd]?)) (electricity|heating|gas|(?:hot |cold )?water)";
    private static final Pattern RENT = Pattern.compile(
            START + "rent " + BILL + "(?:,? (?:but|and) " + BILL + ")?" +
            "(?: (?:this|next|last) (?:month|year|winter))?[.?!]?$");
    private static final String CHARGE =
            "((?:(?:также|тоже|обычно|вс[её] ещ[её]|уже|теперь|будет|не) ){0,4}" +
            "(?:покры(?:вает|вала|вать|ла)|покроет|включа(?:ет|ла|ть)(?: в себя)?)) " +
            "(электричество|электроэнергию|отопление|газ|(?:горячую |холодную )?воду)";
    private static final Pattern PAYMENT = Pattern.compile(
            START + "(аренда|арендная плата|квартплата) " + CHARGE + "(?:,? (?:но|и|а) " + CHARGE + ")?" +
            "(?: в (?:этом|следующем|прошлом) (?:месяце|году)| (?:этой|следующей|прошлой) зимой)?[.?!]?$");

    private static boolean sameUtility(String en, String ru) {
        switch (en) {
            case "electricity": return ru.equals("электричество") || ru.equals("электроэнергию");
            case "heating": return ru.equals("отопление");
            case "gas": return ru.equals("газ");
            case "water": return ru.equals("воду");
            case "hot water": return ru.equals("горячую воду");
            case "cold water": return ru.equals("холодную воду");
            default: return false;
        }
    }

    // Work backwards through aligned predicates so tense, negation and adverbs
    // stay in place. Only "cover" needs an explicit object denoting a cost.
    private static String bills(String en, String result) {
        String ru = result.toLowerCase(Locale.ROOT);
        if (ru.length() != result.length()) return result;
        Matcher rent = RENT.matcher(en), payment = PAYMENT.matcher(ru);
        if (!rent.find() || !payment.find() || (rent.group(3) == null) != (payment.group(4) == null)) return result;
        StringBuilder out = new StringBuilder(result);
        boolean repaired = false;
        for (int verb = rent.group(3) == null ? 1 : 3; verb >= 1; verb -= 2) {
            String original = rent.group(verb), translated = payment.group(verb + 1);
            boolean cover = original.contains("cover");
            boolean negative = original.contains("n't ") || original.contains("not ");
            if (!sameUtility(rent.group(verb + 1), payment.group(verb + 2))
                    || negative != translated.contains("не ") || cover != translated.contains("покр")) return result;
            if (cover) {
                out.insert(payment.start(verb + 2), "расходы на ");
                repaired = true;
            } else if (translated.endsWith(" в себя")) {
                int end = payment.end(verb + 1);
                out.delete(end - " в себя".length(), end);
            }
        }
        if (!repaired) return result;
        if (payment.group(1).equals("аренда")) {
            boolean upper = Character.isUpperCase(result.charAt(payment.start(1)));
            out.replace(payment.start(1), payment.end(1), upper ? "Арендная плата" : "арендная плата");
        }
        return out.toString();
    }

    static String fix(String source, String result) {
        if (source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String en = source.toLowerCase(Locale.ROOT).replace('’', '\'');
        if (SPIN.matcher(en).find() && WASHER.matcher(en).find()) return spin(result);
        if (!en.contains("walk") && HIKE.matcher(en).find()) return hike(result);
        if (en.contains("rent") && en.contains("cover")) return bills(en, result);
        return result;
    }
}
