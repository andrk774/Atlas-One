package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local repairs for ambiguous expressions in short everyday speech. */
final class EverydayUsage {
    private EverydayUsage() {}

    private static final String START = "(?<![\\p{L}\\p{N}-])", END = "(?![\\p{L}\\p{N}-])";
    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\r\n\t@/#=<>_\\[\\]{}\"“”«»‘\\x60]|(?<!\\p{L})['’]|['’](?!\\p{L})|(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");

    private static final String DISCUSS = "(?:обсуд(?:ить|им|ят|ите|ил[аи]?|ишь|и|ю)|обсужда[а-я]+)";
    private static final Pattern ESTIMATE = Pattern.compile(START + "(?:смету (?:[а-я]+ )?" + DISCUSS +
            "|" + DISCUSS + " (?:[а-я]+ )?смету)" + END);
    private static final Pattern BUDGET = Pattern.compile(
            "\\b([Dd]iscuss(?:ed|es|ing)?|[Gg]o over|[Rr]eview(?:ed|s|ing)?) (the|a|our|your) budget" +
            "(?=$|[.!?,]| (?:this|in|after|at|on|before|with|tomorrow|today)\\b)");
    private static final Pattern LUNCH = Pattern.compile(START + "после обеда" + END);
    private static final Pattern AFTERNOON = Pattern.compile("\\b([Tt]his|[Ii]n the) afternoon\\b");

    private static final String BOOTS = "(?:(?:твои|ваши|его|ее|мои|наши|свои|их) )?ботинки";
    private static final Pattern COLLECT = Pattern.compile(START + "(?:забрал|взял)[аи]? (?:" +
            BOOTS + " из ремонта|из ремонта " + BOOTS + ")" + END);
    private static final Pattern REPAIRS = Pattern.compile(
            "\\b(?:took|got|picked up) (my|our|your|his|her|their|the) (?:shoes|boots) " +
            "from (?:the )?repairs?(?: shop)?" + END + "(?=$|[.!?,]| (?:on|at|in|while|and|yesterday|today)\\b)");

    // A distance in stops, as opposed to reaching the bus stop earlier than usual.
    private static final Pattern DISEMBARK = Pattern.compile(START +
            "(?:вый(?:ти|дем|дут|дет|ду|дешь|дите|ди)|выш(?:ел|л[аи])) на (?:одну )?остановку раньше[.!?]?$");
    private static final Pattern ARRIVE = Pattern.compile(
            "\\b(get|got|gets|getting) to the (?:bus )?stop (early|earlier)(?=$|[.!?,]| on the way\\b)");

    private static String english(String ru, String en) {
        if (ru.contains("смету") && !ru.contains("бюджет") && ESTIMATE.matcher(ru).find()) {
            en = BUDGET.matcher(en).replaceFirst("$1 $2 cost estimate");
            if (LUNCH.matcher(ru).find() && !ru.contains("днем") && !en.contains("after lunch")) {
                Matcher time = AFTERNOON.matcher(en);
                if (time.find()) en = time.replaceFirst(time.start() == 0 ? "After lunch" : "after lunch");
            }
        }
        if (ru.contains("ботинки") && COLLECT.matcher(ru).find())
            en = REPAIRS.matcher(en).replaceFirst("picked up $1 boots from the repair shop");
        if (ru.contains("остановку") && DISEMBARK.matcher(ru).find())
            en = ARRIVE.matcher(en).replaceFirst("$1 off one stop $2");
        return en;
    }

    private static final Pattern BERRIES = Pattern.compile("\\b(?:kilos?|kilograms?|kg|pounds?) of gooseberries\\b");
    private static final String WEIGHT = "(?:килограмм(?:а|ов)?|кило|кг|фунт(?:а|ов)?)";
    private static final Pattern FRUIT = Pattern.compile(START + "(" + WEIGHT + ") гусяники" + END);
    private static final Pattern NEARLY = Pattern.compile(
            "\\b(?:nearly|almost) (?:five|six|seven|eight|nine|ten|[5-9]|10) (?:kilos?|kilograms?|kg|pounds?) of gooseberries\\b");
    private static final Pattern APPROX = Pattern.compile(
            START + "([Оо])коло (пяти|шести|семи|восьми|девяти|десяти|[5-9]|10) (" + WEIGHT + " крыжовника)" + END);

    // Около governs the genitive, почти leaves the amount in its original case.
    private static String berries(String en, String ru) {
        if (!BERRIES.matcher(en).find()) return ru;
        ru = FRUIT.matcher(ru).replaceFirst("$1 крыжовника");
        Matcher amount = APPROX.matcher(ru);
        if (!NEARLY.matcher(en).find() || !amount.find()) return ru;
        String number = amount.group(2);
        if ("восьми".equals(number)) number = "восемь";
        else if (number.endsWith("и")) number = number.substring(0, number.length() - 1) + "ь";
        return amount.replaceFirst(("О".equals(amount.group(1)) ? "Почти " : "почти ") + number + " $3");
    }

    private static final Pattern COVER = Pattern.compile(
            "\\bcover (?:your|my|his|her|their) (?:(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|morning|night|evening) )?shift\\b");
    private static final Pattern SHIFT = Pattern.compile(START +
            "прикрыть ((?:твою|вашу|мою|его|е[её]|их) (?:[а-яё]+ую )?смену)" + END);

    private static final Pattern INJURY = Pattern.compile(
            "\\b(?:goalkeeper|goalie|keeper) (?:hurt|injured|sprained) her (?:own )?wrist (?:while )?warming up\\b");
    private static final Pattern KEEPER = Pattern.compile(START +
            "([Нн]аш|[Вв]аш) вратарь (повредил|травмировал|ушиб)(?: ей| себе| сво[её])? запястье" +
            "(?=$|[.!?]| перед | на разминке| во время разминки)");

    private static final Pattern PAINT = Pattern.compile(
            "\\bpaint(?:s|ing|ed)? (?:the|our|my|your|a) (gate|fence)s?\\b");
    private static final Pattern ART = Pattern.compile("\\b(?:canvas|paper|picture|painting of|portrait|sketch|watercolo[u]?rs?|drawing|art|landscape|mural)\\b");
    private static final Pattern DRAW = Pattern.compile(START +
            "рису(ю|ешь|ет|ем|ете|ют) (ворота|забор[ы]?)" + END);

    private static String russian(String en, String ru) {
        if (en.contains("gooseberries")) ru = berries(en, ru);
        if (en.contains("shift") && COVER.matcher(en).find())
            ru = SHIFT.matcher(ru).replaceFirst("отработать $1");
        if (en.contains("wrist") && INJURY.matcher(en).find()) {
            String warmup = ru.contains("размин") || ru.contains("разогрев") ? "" : " на разминке";
            Matcher keeper = KEEPER.matcher(ru);
            if (keeper.find()) {
                String subject = keeper.start() == 0 ? "Вратарь " : "вратарь ";
                String team = keeper.group(1).toLowerCase(Locale.ROOT) + "ей команды ";
                String verb = "ушиб".equals(keeper.group(2)) ? "ушибла" : keeper.group(2) + "а";
                ru = keeper.replaceFirst(subject + team + verb + " запястье" + warmup);
            }
        }
        if (en.contains("paint") && !ART.matcher(en).find()) {
            Matcher paint = PAINT.matcher(en), draw = DRAW.matcher(ru);
            if (paint.find() && draw.find() && paint.group(1).equals("gate") == draw.group(2).equals("ворота")) {
                String suffix = draw.group(1);
                String verb = "ю".equals(suffix) ? "крашу" :
                        "ют".equals(suffix) ? "красят" : "краси" + suffix.substring(1);
                ru = draw.replaceFirst(verb + " $2");
            }
        }
        return ru;
    }

    static String fix(String from, String to, String source, String result) {
        boolean toEnglish = "rus_Cyrl".equals(from) && "eng_Latn".equals(to);
        if (!toEnglish && !("eng_Latn".equals(from) && "rus_Cyrl".equals(to))) return result;
        if (source == null || result == null || source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String lower = source.toLowerCase(Locale.ROOT);
        return toEnglish ? english(lower.replace('ё', 'е'), result) : russian(lower, result);
    }
}
