package ru.fraza.translate;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local repairs for a home search, ticket presentation and drinking water. */
final class Usage418 {
    private Usage418() {}

    private static final String START = "(?<![\\p{L}\\p{N}_-])";
    private static final Pattern PROTECTED = Pattern.compile(
            "[;:\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");

    // A place *near* work is a location. Do not infer housing when the
    // speaker describes an activity there (to work, to eat, for lunch...).
    private static final Pattern HOME = Pattern.compile(
            "(?i)\\b(?:found|find(?:s|ing)?|rent(?:s|ed|ing)?|look(?:s|ed|ing)? for) " +
            "a (?:new )?place (?:to live )?(?:close to|near|not far from) work" +
            "(?=(?: (?:yesterday|today|recently|last (?:week|month|year)))?(?:$|[.?!]))");
    private static final Pattern WORKSPACE = Pattern.compile(
            "(?iu)" + START + "(?:наш(?:[её]л|л[аи])|найти|ищ(?:у|ем|ет|ут|ешь|ете)|искал[аи]?|снял[аи]?|снять) " +
            "(?:новое )?((?:близкое |ближайшее )?место для работы)" +
            "(?=(?: (?:вчера|сегодня|недавно|на прошлой неделе|в прошлом (?:месяце|году)))?(?:$|[.?!]))");
    private static final Pattern OTHER_USE = Pattern.compile(
            "(?i)\\b(?:lunch|eat|park(?:ing)?|storage|meeting|business|office|shop|restaurant|cafe|desk|venue)\\b");

    private static final Pattern PRINT = Pattern.compile(
            "(?i)\\bprint(?: out)? (?:(?:the|a|my|your|our|this|that|these|those) )?ticket(s?)(?: out)?,? ");
    private static final Pattern ENOUGH = Pattern.compile(
            "(?i)or is (my|your|our|his|her|their) (?:mobile |cell )?phone enough(?=$|[?!])");
    private static final Pattern PRINT_RU = Pattern.compile(
            "(?iu)" + START + "(напечатать|распечатать) " +
            "(?:(?:мой|мои|наш|наши|твой|твои|ваш|ваши|этот|эти) )?билет(ы?),? ");
    private static final Pattern ENOUGH_RU = Pattern.compile(
            "(?iu)или ((мой|твой|наш|ваш|его|е[её]|их) телефон достаточно)(?=$|[?!])");

    private static String tickets(String source, String result) {
        Matcher print = PRINT.matcher(source), paper = PRINT_RU.matcher(result);
        Matcher enough = ENOUGH.matcher(source), phone = ENOUGH_RU.matcher(result);
        if (!print.find() || !paper.find()
                || !enough.region(print.end(), source.length()).lookingAt()
                || !phone.region(paper.end(), result.length()).lookingAt()
                || print.group(1).isEmpty() != paper.group(2).isEmpty()) return result;

        // With достаточно the owner and device are both in the genitive.
        String owner = phone.group(2), who, genitive;
        switch (owner) {
            case "мой": who = "my"; genitive = "моего"; break;
            case "твой": who = "your"; genitive = "твоего"; break;
            case "наш": who = "our"; genitive = "нашего"; break;
            case "ваш": who = "your"; genitive = "вашего"; break;
            case "его": who = "his"; genitive = owner; break;
            case "её": case "ее": who = "her"; genitive = owner; break;
            case "их": who = "their"; genitive = owner; break;
            default: return result;
        }
        if (!who.equalsIgnoreCase(enough.group(1))) return result;
        StringBuilder out = new StringBuilder(result);
        out.replace(phone.start(1), phone.end(1), "достаточно " + genitive + " телефона");
        if (paper.group(1).equalsIgnoreCase("напечатать"))
            out.replace(paper.start(1), paper.end(1),
                    Character.isUpperCase(result.charAt(paper.start())) ? "Распечатать" : "распечатать");
        return out.toString();
    }

    // The same German wording in a laboratory can literally mean carbonic acid.
    private static final Pattern DRINK = Pattern.compile(
            "(?iu)" + START + "(?:Mineral)?wasser ohne Kohlensäure\\b");
    private static final Pattern ORDER = Pattern.compile(
            "(?iu)" + START + "(?:bitte|gerne?|möchten?|bestell(?:e|en|t)|trink(?:e|en|t)|bringen Sie)\\b");
    private static final Pattern TECHNICAL = Pattern.compile(
            "(?iu)" + START + "(?:labor\\p{L}*|test\\p{L}*|chem\\p{L}*|analys\\p{L}*|experiment\\p{L}*|" +
            "proben?|versuch\\p{L}*|messen|messung|reaktion|pH|lösung|oder|und|mit)(?!\\p{L})");
    private static final Pattern ALREADY_DESCRIBED = Pattern.compile(
            "(?i)\\b(?:still|sparkling|carbonated|non-carbonated|fizzy|distilled|deionized)\\b");
    private static final Pattern ACID = Pattern.compile(
            "\\b([Mm]ineral )?[Ww]ater without carbonic acid(?=(?:,? please)?(?:$|[.?!]))");

    static String fix(String sourceTag, String targetTag, String source, String result) {
        if (source == null || result == null || source.length() > 200 || result.length() > 240
                || PROTECTED.matcher(source).find() || PROTECTED.matcher(result).find()) return result;
        if ("eng_Latn".equals(sourceTag) && "rus_Cyrl".equals(targetTag)) {
            Matcher work = WORKSPACE.matcher(result);
            if (work.find() && HOME.matcher(source).find() && !OTHER_USE.matcher(source).find())
                return result.substring(0, work.start(1)) + "жильё рядом с работой" + result.substring(work.end(1));
            return tickets(source, result);
        }
        if ("deu_Latn".equals(sourceTag) && "eng_Latn".equals(targetTag)) {
            Matcher water = ACID.matcher(result);
            if (water.find() && DRINK.matcher(source).find() && ORDER.matcher(source).find()
                    && !TECHNICAL.matcher(source).find() && !ALREADY_DESCRIBED.matcher(result).find()) {
                String modifier = Character.isUpperCase(result.charAt(water.start())) ? "Still " : "still ";
                return result.substring(0, water.start()) + modifier +
                        (water.group(1) == null ? "water" : "mineral water") + result.substring(water.end());
            }
        }
        return result;
    }
}
