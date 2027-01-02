package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local English-to-Russian repairs for moving house, replies and dwindling supplies. */
final class Everyday417 {
    private Everyday417() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}|(?<![0-9]):|:(?![0-9])");
    private static final String START = "(?<![\\p{L}\\p{N}_-])";
    private static final String END = "(?![\\p{L}\\p{N}_-])";

    // Limit "out" to intransitive use. Moving out of the way, moving out
    // furniture and moving outdoors are different actions.
    private static final Pattern MOVE = Pattern.compile(START +
            "(?:(downstairs|upstairs) )?(neighbou?rs?)(?: (downstairs|upstairs))?" +
            "(?:'s|'re|'ve| (?:is|are|was|were|has|have|will|won't|isn't|aren't|didn't))?" +
            "(?: (?:not|already|finally|soon|just|also|probably)){0,2} mov(?:e[ds]?|ing) out" +
            "(?=$|[.?!]| (?:today|tomorrow|yesterday|tonight|soon|last|next|this|in|on|at|by|before|after|until)\\b)");
    private static final Pattern LEAVE = Pattern.compile(START +
            "(сосед(?:и|ка)?) (?:(внизу|наверху|снизу|сверху) )?" +
            "(?:(?:не|уже|наконец|наконец-то|скоро|только что|тоже|вероятно) ){0,2}" +
            "(у)(?:езжа(?:ет|ют)|ед(?:ет|ут)|ехал[аи]?)" + END);

    private static final Pattern NEIGHBOR = Pattern.compile(START + "neighbou?rs?" + END);
    private static final Pattern RESIDENT = Pattern.compile(START + "сосед(?:и|ка)?" + END);
    private static boolean unique(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() && !m.find();
    }

    private static String move(String en, String ru, String result) {
        Matcher source = MOVE.matcher(en), target = LEAVE.matcher(ru);
        if (!source.find() || !target.find() ||
                source.group(2).endsWith("s") != target.group(1).equals("соседи")) return result;
        boolean negative = source.group().contains(" not ") || source.group().contains("n't ");
        if (negative != target.group().contains(" не ")) return result;
        String floor = source.group(1) != null ? source.group(1) : source.group(3);
        StringBuilder out = new StringBuilder(result);
        out.replace(target.start(3), target.end(3), "съ");
        if ("downstairs".equals(floor) && "внизу".equals(target.group(2)))
            out.replace(target.start(2), target.end(2), "снизу");
        if ("upstairs".equals(floor) && "наверху".equals(target.group(2)))
            out.replace(target.start(2), target.end(2), "сверху");
        return source.find() || target.find() ? result : out.toString();
    }

    private static final Pattern REPLY = Pattern.compile(START +
            "(?:did (?:i|you|we|he|she|they) (ever |finally |already )?hear|" +
            "(?:have|has) (?:i|you|we|he|she|they) (?:ever |finally |already )?heard) back from " +
            "(?:(?:the|that|a|this|my|your|our) )?(guy|man|woman|girl|person|people|seller|dealer|agent|" +
            "landlord|landlady|doctor|friend|company|shop|store|bank|school|office|hotel|him|her|them)" + END +
            "( selling )?");
    private static final Pattern HEARD = Pattern.compile(START +
            "(?:ты|вы|мы|я|он|она|они) (когда-нибудь |наконец |уже |в итоге )?(слышал([аи]?)) от " +
            "(?:(?:того|этого|моего|твоего|вашего|нашего|той|этой|моей|твоей|вашей|нашей) )?" +
            "(?:парня|мужчины|женщины|девушки|человека|людей|продавца|дилера|агента|арендодателя|хозяина|" +
            "хозяйки|врача|друга|компании|магазина|банка|школы|офиса|отеля|него|не[её]|них)" + END +
            "(?:, (продавш)(его|ей|их)" + END + ")?");

    private static String reply(String en, String ru, String result) {
        // Avoid attaching a reply to a different clause. A following
        // participial phrase may itself begin with a comma in Russian.
        Matcher source = REPLY.matcher(en), target = HEARD.matcher(ru);
        if (!source.lookingAt() || !target.lookingAt()) return result;
        StringBuilder out = new StringBuilder(result);
        // Only a present participle licenses changing completed sale to ongoing offer.
        if (source.group(3) != null && target.group(4) != null)
            out.replace(target.start(4), target.end(4), "продающ");
        out.replace(target.start(2), target.end(2), "получил" + target.group(3) + " ответ");
        if ("ever ".equals(source.group(1)) && "когда-нибудь ".equals(target.group(1)))
            out.replace(target.start(1), target.end(1), "в итоге ");
        return source.find() || target.find() ? result : out.toString();
    }

    private static final Pattern STOCK = Pattern.compile(START +
            "(i|we|you|they|he|she)( am| are| is|'m|'re|'s| was| were| will be|'ll be) " +
            "(?:now |already )?down to (my|our|your|their|his|her|the) last roll of " +
            "(paper towels|toilet paper|kitchen paper|foil|aluminum foil|aluminium foil)" + END +
            "(?=$|[.?!,]| (?:now|today|again)\\b)");
    private static final Pattern UNIT = Pattern.compile(START +
            "(я|мы|ты|вы|они|он|она) ((?:(?:уже|теперь|сейчас) )?)(?:дош(?:ли|ла|[её]л)|добра(?:лся|лись|лась)) " +
            "до (?:своего )?последнего (?:сбора|рулона|ролика) " +
            "(бумажных полотен(?:цев|ец)|туалетной бумаги|кухонной бумаги|(?:алюминиевой )?фольги)" +
            "(?=$|[.?!,]| (?:сейчас|сегодня|снова)\\b)");

    private static boolean sameMaterial(String en, String ru) {
        switch (en) {
            case "paper towels": return ru.equals("бумажных полотенец");
            case "toilet paper": return ru.equals("туалетной бумаги");
            case "kitchen paper": return ru.equals("кухонной бумаги") || ru.equals("бумажных полотенец");
            case "foil": return ru.equals("фольги");
            default: return ru.equals("алюминиевой фольги");
        }
    }

    private static String stock(String en, String ru, String result) {
        Matcher source = STOCK.matcher(en), target = UNIT.matcher(ru);
        if (!source.find() || !target.find()) return result;
        String holder, owner;
        switch (target.group(1)) {
            case "я": holder = "меня"; owner = "i my"; break;
            case "ты": holder = "тебя"; owner = "you your"; break;
            case "вы": holder = "вас"; owner = "you your"; break;
            case "мы": holder = "нас"; owner = "we our"; break;
            case "они": holder = "них"; owner = "they their"; break;
            case "он": holder = "него"; owner = "he his"; break;
            default: holder = "неё"; owner = "she her";
        }
        if (!owner.startsWith(source.group(1) + " ") ||
                !("the".equals(source.group(3)) || owner.endsWith(" " + source.group(3)))) return result;
        String material = target.group(3).replace("полотенцев", "полотенец");
        if (!sameMaterial(source.group(4), material)) return result;
        String tense = source.group(2);
        String verb = tense.endsWith(" be") ? "останется" :
                tense.equals(" was") || tense.equals(" were") ? "оставался" : "остался";
        String replacement = (Character.isUpperCase(result.charAt(target.start())) ? "У " : "у ") +
                holder + " " + target.group(2) + verb + " последний рулон " + material;
        String out = result.substring(0, target.start()) + replacement + result.substring(target.end());
        return source.find() || target.find() ? result : out;
    }

    static String fix(String source, String result) {
        if (source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String en = source.toLowerCase(Locale.ROOT).replace('’', '\'');
        String ru = result.toLowerCase(Locale.ROOT);
        if (ru.length() != result.length()) return result;
        if (unique(NEIGHBOR, en) && unique(RESIDENT, ru) && MOVE.matcher(en).find()) return move(en, ru, result);
        if (en.contains("back from ")) return reply(en, ru, result);
        if (en.contains("last roll of ")) return stock(en, ru, result);
        return result;
    }
}
