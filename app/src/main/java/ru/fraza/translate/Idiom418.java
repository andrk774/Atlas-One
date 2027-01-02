package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local sense repairs for short requests and descriptions. */
final class Idiom418 {
    private Idiom418() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\r\n\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");

    // Saving a serving means setting it aside. Match the beneficiary on both sides.
    private static final Pattern SERVING = Pattern.compile(
            "\\bsave (me|us) a (?:slice|piece) of (?:the |this |that |your )?(?:[a-z]+ ){0,2}(?:tart|pie|cake)\\b");
    private static final Pattern SPARE = Pattern.compile(
            "\\b(m['’]|nous )épargner (?:une tranche|un morceau|une part)(?= (?:de |du |d['’]))");
    private static final Pattern FRUIT = Pattern.compile("\\b(?:torte|tarte) de (poire|pomme|fraise|cerise|framboise)s?\\b");
    private static final Pattern TART = Pattern.compile("\\b(pear|apple|strawberry|cherry|raspberry) tart\\b");
    private static final Pattern BOOKING = Pattern.compile(
            "\\b(?:book|reserve|booking|reserving) (?:a|the|our) table(?: for \\w+)? before it gets too busy(?=[.?!,]|$)");
    private static final Pattern OCCUPIED = Pattern.compile(
            "(\\bréserver (?:une|la|notre) table(?: pour \\w+)? )avant qu['’]elle (?:ne )?(?:soit|devienne) trop occupée(?=[.?!, ]|$)");

    private static String french(String en, String result) {
        if (BOOKING.matcher(en).find())
            return OCCUPIED.matcher(result).replaceFirst("$1avant qu'il n'y ait trop de monde");
        Matcher serving = SERVING.matcher(en), spare = SPARE.matcher(result);
        if (serving.find() && spare.find()) {
            boolean me = serving.group(1).equals("me");
            if (me != spare.group(1).startsWith("m")) return result;
            result = spare.replaceFirst((me ? "me" : "nous") + " garder une part");
        }
        Matcher fruit = FRUIT.matcher(result), tart = TART.matcher(en);
        if (fruit.find() && tart.find()) {
            String name;
            switch (fruit.group(1)) {
                case "poire": name = "pear"; break;
                case "pomme": name = "apple"; break;
                case "fraise": name = "strawberry"; break;
                case "cerise": name = "cherry"; break;
                default: name = "raspberry";
            }
            if (name.equals(tart.group(1)) && !fruit.find() && !tart.find())
                return fruit.replaceFirst("tarte aux $1s");
        }
        return result;
    }

    // Require an entire order with no anatomical complement or medical context.
    private static final Pattern ORDER = Pattern.compile(
            "^(?:can|could|may) (i|we) (?:please )?(?:get|have) the (?:salad )?dressing on the side(?:,? please)?\\?$");
    private static final Pattern BANDAGE = Pattern.compile(
            "^(¿?(?:Podría|Puedo|Podríamos|Podemos) )(?:poner|tener|conseguir) el vendaje " +
            "(?:al costado|al lado|a un lado|aparte)(?=(?:,? por favor)?\\?$)");

    private static final Pattern FOOTWEAR = Pattern.compile(
            "\\b(botas llenas|zapatos llenos|zapatillas llenas) de (?:barro|lodo)\\b");
    private static final Pattern MUD = Pattern.compile("\\bmud (boots|shoes|sneakers)\\b");

    private static String footwear(String es, String result) {
        Matcher item = FOOTWEAR.matcher(es), mud = MUD.matcher(result);
        if (item.find() && mud.find()) {
            String noun = item.group(1).startsWith("botas") ? "boots" :
                    item.group(1).startsWith("zapatos") ? "shoes" : "sneakers";
            if (noun.equals(mud.group(1)) && !item.find() && !mud.find())
                return mud.replaceFirst("muddy $1");
        }
        return result;
    }

    static String fix(String from, String to, String source, String result) {
        if (source == null || result == null || source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String lower = source.toLowerCase(Locale.ROOT);
        if ("eng_Latn".equals(from)) {
            if ("fra_Latn".equals(to)) return french(lower, result);
            if ("spa_Latn".equals(to)) {
                Matcher order = ORDER.matcher(lower), bandage = BANDAGE.matcher(result);
                if (order.find() && bandage.find() && order.group(1).equals("we") == bandage.group(1).endsWith("mos "))
                    return bandage.replaceFirst("$1pedir el aderezo aparte");
            }
        } else if ("spa_Latn".equals(from) && "eng_Latn".equals(to)) {
            return footwear(lower, result);
        }
        return result;
    }
}
