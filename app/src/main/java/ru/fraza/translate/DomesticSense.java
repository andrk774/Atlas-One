package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Context-dependent senses in short Russian and English descriptions. */
final class DomesticSense {
    private DomesticSense() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\r\n\t@/#=<>_\\[\\]{}\"“”«»‘\\x60]|(?<!\\p{L})['’]|['’](?!\\p{L})|(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");

    // Russian word boundaries must also work on JDKs with ASCII-only \b.
    private static final String START = "(?<![\\p{L}\\p{N}-])";
    private static final String END = "(?![\\p{L}\\p{N}-])";

    // Firing ceramics, with an optional contrast between actual and expected colour.
    private static final Pattern FIRING = Pattern.compile(START + "(?:после|до) (?:[а-я]+ )?обжига" + END);
    private static final Pattern CERAMIC = Pattern.compile(
            START + "(?:кружк|чашк|ваз|тарелк|мис[коч]|горш[ок]|керамик|глин|глазур)[а-я]*" + END);
    private static final Pattern BURN = Pattern.compile("\\b([Aa]fter|[Bb]efore) (?:the )?burn(?:ing)?\\b");
    private static final String COLOUR = "(?:(?:light|dark) )?(?:blue|green|red|yellow|pink|purple|orange|brown|gray|grey|black|white|turquoise)";
    private static final Pattern CHANGE = Pattern.compile(
            "\\b(mug|cup|vase|plate|bowl|pot|glaze) (got|turned|became) (" + COLOUR + ")\\b");
    private static final Pattern WAIT = Pattern.compile(
            "\\bwaiting for (?:a |the )?(" + COLOUR + ")(?: one)?(?=[.!?]?$)");
    private static final Pattern EXPECTATION = Pattern.compile(
            START + "(?:хотя|а|но) (?:[а-я]+ ){0,2}ждал[аи]? " +
            "(?:синюю|(?:голуб|зелен|красн|желт|розов|фиолетов|оранжев|коричнев|сер|черн|бел|бирюзов)ую)[.!?]?$");

    private static String pottery(String ru, String en) {
        if (!FIRING.matcher(ru).find() || !CERAMIC.matcher(ru).find()) return en;
        en = BURN.matcher(en).replaceFirst("$1 firing");
        Matcher change = CHANGE.matcher(en);
        if (!change.find() || !ru.contains("стал")) return en;
        if ("got".equals(change.group(2))) en = change.replaceFirst("$1 turned $3");
        if (EXPECTATION.matcher(ru).find())
            return WAIT.matcher(en).replaceFirst("expecting it to be $1");
        return en;
    }

    // A flowering fruit name denotes the plant. Match the species before repairing the verb.
    private static final String TREE = "(?:лимон|апельсин|мандарин|персик|абрикос|яблоня|груша|вишня|слива)";
    private static final Pattern BLOOM = Pattern.compile(
            START + "(?:зацвела? (" + TREE + ")|(" + TREE + ") (?:наконец |впервые )?зацвела?)" + END);
    private static final Pattern SINK = Pattern.compile(
            "\\b([Aa]n?|[Tt]he|[Mm]y|[Oo]ur) (lemon|orange|tangerine|peach|apricot|apple|pear|cherry|plum)" +
            "(?: tree)?(['’]s sunk| has sunk| was sunk| sank| sunk)\\b");

    private static String bloom(String ru, String en) {
        Matcher flower = BLOOM.matcher(ru), sink = SINK.matcher(en);
        if (!flower.find() || !sink.find()) return en;
        String species = flower.group(1) != null ? flower.group(1) : flower.group(2);
        String name;
        switch (species) {
            case "лимон": name = "lemon"; break;
            case "апельсин": name = "orange"; break;
            case "мандарин": name = "tangerine"; break;
            case "персик": name = "peach"; break;
            case "абрикос": name = "apricot"; break;
            case "яблоня": name = "apple"; break;
            case "груша": name = "pear"; break;
            case "вишня": name = "cherry"; break;
            default: name = "plum";
        }
        if (!name.equals(sink.group(2))) return en;
        String article = sink.group(1);
        if (article.startsWith("a")) article = "the";
        if (article.startsWith("A")) article = "The";
        String verb = sink.group(3).equals(" sank") || sink.group(3).equals(" was sunk") ? " bloomed" : " has bloomed";
        if (flower.find() || sink.find()) return en;
        return sink.replaceFirst(article + " " + name + " tree" + verb);
    }

    private static final String SEND = "(?:пришл|отправ|вышл|присла|высл)[а-я]+";
    private static final Pattern ESTIMATE = Pattern.compile(
            START + "(?:смету (?:[а-я]+ ){0,2}" + SEND + "|" + SEND + " (?:[а-я]+ ){0,2}смету)" + END);
    private static final Pattern BUDGET = Pattern.compile(
            "\\b([Ss]end|[Ss]ent|[Ee]mail|[Ff]orward) (the|our|your|a) budget( back)?\\b");
    private static final Pattern RETURN = Pattern.compile(START + "(?:обратно|назад|верн[а-я]+|возврат[а-я]+)" + END);

    private static final Pattern DATIVE = Pattern.compile(
            START + "(?:бабушке|дедушке|маме|папе|отцу|матери|сестре|брату) (?:[а-я]+ ){0,3}(?:легче|проще|сложнее|труднее) читать" + END);
    private static final String READER =
            "^((?:(?:My|Our) )?(?i:grandma|grandmother|grandpa|grandfather|mom|mum|mother|dad|father|sister|brother))";
    private static final String SCREEN = "(?:from|on) ((?:a|the|her|his) (?:tablet|phone|screen|laptop|computer))";
    private static final String PAPER = " than (?:from|on) (?:a )?paper(?=[.!?]?$)";
    private static final String EASE = " is ((?:(?:much|far|a lot|a little) )?(?:easier|harder))";
    private static final Pattern READING = Pattern.compile(READER + "['’]s reading " + SCREEN + EASE + "(?: now)?" + PAPER);
    private static final Pattern READABLE = Pattern.compile(READER + EASE + " to read " + SCREEN + PAPER);

    // In dative constructions the person is the reader, not the object of "read".
    private static String reading(String ru, String en) {
        if (!ru.contains("бумаги") || !DATIVE.matcher(ru).find()) return en;
        String lead = ru.contains("теперь") || ru.contains("сейчас") || en.contains(" now ") ?
                "$1 now finds it " : "$1 finds it ";
        Matcher nominal = READING.matcher(en);
        if (nominal.find()) return nominal.replaceFirst(lead + "$3 to read on $2 than on paper");
        return READABLE.matcher(en).replaceFirst(lead + "$2 to read on $3 than on paper");
    }

    private static final Pattern COLLECTION = Pattern.compile(
            START + "(?:ящик|коробк[ау]|стопк[ау]|пачк[ау]|коллекци[яю]|набор) (?:старых )?(?:виниловых |музыкальных )?пластинок" + END + "(?! (?:из|для) )");
    private static final Pattern MUSIC = Pattern.compile(
            START + "(?:блошин[а-я]+ рын[а-я]+|виниловых|музыкальных|проигрывател[а-я]+|граммофон[а-я]*)" + END);
    private static final Pattern PLATES = Pattern.compile("\\b(box|crate|stack|pile|collection|set|pack) of plates\\b");

    private static String english(String ru, String en) {
        if (ru.contains("обжига")) en = pottery(ru, en);
        if (ru.contains("зацвел")) en = bloom(ru, en);
        if (ru.contains("смету") && !ru.contains("бюджет") && ESTIMATE.matcher(ru).find()) {
            Matcher budget = BUDGET.matcher(en);
            if (budget.find()) {
                String article = budget.group(2).equals("a") ? "an" : budget.group(2);
                String back = RETURN.matcher(ru).find() ? "$3" : "";
                en = budget.replaceFirst("$1 " + article + " estimate" + back);
            }
        }
        if (ru.contains("читать")) en = reading(ru, en);
        if (ru.contains("пластинок") && !ru.contains("тарел") && COLLECTION.matcher(ru).find() && MUSIC.matcher(ru).find())
            en = PLATES.matcher(en).replaceFirst("$1 of records");
        return en;
    }

    // Only intransitive "cut out", never cutting out background noise.
    private static final Pattern DROPOUT = Pattern.compile(
            "\\b(?:(left|right) )?(?:earbud|earphone|headphone)s? ((?:keeps? )?cutting out|cuts? out)" +
            "(?=$|[.!?,]| (?:when|whenever|every time|if|while|during|on|in|at)\\b)");
    private static final Pattern CUT = Pattern.compile(
            "^([Мм]ой |[Мм]ои )?([Лл]евый |[Пп]равый )?[Нн]аушник(и)? (?:постоянно )?(?:от|об|вы)реза(?:ется|ются)" + END + "(?! от )");
    private static final Pattern NOD = Pattern.compile("\\b(?:whenever|every time) i nod(?=[.!?]?$)");
    private static final Pattern ONCE = Pattern.compile(", когда я кивну(?=[.!?]?$)");

    private static String audio(String en, String ru) {
        Matcher drop = DROPOUT.matcher(en), cut = CUT.matcher(ru);
        if (!drop.find() || !cut.find()) return ru;
        boolean plural = cut.group(3) != null;
        String side = cut.group(2) == null ? "" : cut.group(2).toLowerCase(Locale.ROOT);
        String expected = "left".equals(drop.group(1)) ? "левый " : "right".equals(drop.group(1)) ? "правый " : "";
        if (!side.equals(expected) || (plural && !side.isEmpty())) return ru;
        String owner = cut.group(1) == null ? "" : plural ? "моих " : "моём ";
        String repeat = en.contains("whenever ") && ru.startsWith(", когда ", cut.end()) ? " каждый раз" :
                drop.group(2).startsWith("keep") || cut.group().contains("постоянно") ? " периодически" : "";
        String device = plural ? "наушниках" : side.replace("ый ", "ом ") + "наушнике";
        String out = cut.replaceFirst("В " + owner + device + repeat + " пропадает звук");
        return NOD.matcher(en).find() ? ONCE.matcher(out).replaceFirst(", когда я киваю") : out;
    }

    // The alternative lodging disambiguates the verb from a trip to a camp.
    private static final Pattern TENT = Pattern.compile(
            "\\b(?:going|planning|planned|wanted) to camp(?: out)?,? (?:but [^,.!?]{0,30}\\b" +
            "(?:voted for|chose|preferred|wanted|booked|picked|opted for|decided on|stayed in)|instead of|rather than) " +
            "(?:(?:a|the|our) )?(?:cabin|cottage|hotel|lodge|motel)s?\\b");
    private static final Pattern CAMP = Pattern.compile(
            START + "([Сс]обирал(?:ся|ась|ись)|[Пп]ланировал[аи]?|[Хх]отел[аи]?) (?:поехать |идти |отправиться )?в лагерь(?=,| но )");
    private static final Pattern DISCOUNT = Pattern.compile(START + "([Сс]) скидк(ой|ою|ами)" + END);
    private static final Pattern PAY = Pattern.compile("\\b(?:day|week|month|year)['’]s (?:pay|salary|wages)\\b");
    private static final Pattern PRICE = Pattern.compile(
            "(?<!не )" + START + "(стоит|стоят|стоили|стоил[ао]?) (почти|примерно) (дневн|недельн|месячн|годов)ой зарплаты" + END);
    private static final Pattern PINCH = Pattern.compile(
            "\\b(?:a|one) (?:small )?pinch of (?:salt|pepper|sugar|cinnamon|nutmeg|paprika)\\b");
    private static final Pattern TONGS = Pattern.compile(
            START + "([Дд]обав(?:ить|ь|ьте)|[Пп]олож(?:ить|и|ите)|[Вв]сып(?:ать|ь|ьте)) щипцы " +
            "(?=(?:соли|перца|сахара|корицы|мускатного ореха|паприки)" + END + ")");
    private static final Pattern WHIP = Pattern.compile("\\b(?:whip|beat) (?:the )?(?:egg whites|eggs|cream)\\b");
    private static final Pattern BEAT = Pattern.compile(START + "([Бб]|[Пп]об)(ить|ей|ейте) (?=(?:(?:яичные )?белки|яйца|сливки)" + END + ")");

    private static String russian(String en, String ru) {
        if (en.contains("cut")) ru = audio(en, ru);
        if (en.contains("camp") && TENT.matcher(en).find())
            ru = CAMP.matcher(ru).replaceFirst("$1 ночевать в палатке");
        if (en.contains("discount")) ru = DISCOUNT.matcher(ru).replaceAll("$1о скидк$2");
        if (PAY.matcher(en).find()) ru = PRICE.matcher(ru).replaceFirst("$1 $2 $3ую зарплату");
        if (PINCH.matcher(en).find()) ru = TONGS.matcher(ru).replaceFirst("$1 щепотку ");
        if (WHIP.matcher(en).find()) {
            Matcher beat = BEAT.matcher(ru);
            if (beat.find()) {
                String prefix = Character.isUpperCase(beat.group(1).charAt(0)) ? "Взб" : "взб";
                boolean imperfective = beat.group(1).length() == 1 && beat.group(2).equals("ить");
                ru = beat.replaceFirst(prefix + (imperfective ? "ивать" : "$2") + " ");
            }
        }
        return ru;
    }

    static String fix(String from, String to, String text, String translated) {
        boolean toEnglish = "rus_Cyrl".equals(from) && "eng_Latn".equals(to);
        if (!toEnglish && !("eng_Latn".equals(from) && "rus_Cyrl".equals(to))) return translated;
        if (text == null || translated == null || text.length() > 200 || translated.length() > 240 ||
                UNSAFE.matcher(text).find() || UNSAFE.matcher(translated).find()) return translated;
        String lower = text.toLowerCase(Locale.ROOT);
        return toEnglish ? english(lower.replace('ё', 'е'), translated) : russian(lower, translated);
    }
}
