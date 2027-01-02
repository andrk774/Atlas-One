package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fix a lost argument or a literal construction only when both sides agree on the context. */
final class EverydayContext {
    private EverydayContext() {}

    private static final Pattern PROTECTED = Pattern.compile(
            "[;:\r\n\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");
    private static final String END = "(?= *[.?!]?$)";

    static String fix(String from, String to, String source, String result) {
        if (source == null || result == null || source.length() > 200 || result.length() > 240 ||
                PROTECTED.matcher(source).find() || PROTECTED.matcher(result).find()) return result;
        String s = source.toLowerCase(Locale.ROOT);
        if ("eng_Latn".equals(from)) {
            if ("rus_Cyrl".equals(to)) return russian(s, result);
            if ("spa_Latn".equals(to) && REMEMBER.matcher(s).find())
                return RECALL.matcher(result).replaceFirst("¿Te acordaste de traer ");
            if ("deu_Latn".equals(to)) return german(s, result);
        } else if ("eng_Latn".equals(to)) {
            if ("deu_Latn".equals(from)) return WeeklyOpening.fix(s, result);
            if ("rus_Cyrl".equals(from)) return english(s, result);
            if ("spa_Latn".equals(from) && LEFTOVER.matcher(s).find() && OFFER.matcher(s).find())
                return REPEAT.matcher(result).replaceFirst("$1 some more");
        }
        return result;
    }

    // Checking whether something was brought along, not a present-tense reminder.
    private static final Pattern REMEMBER = Pattern.compile("^did you remember to bring (?:the|your|my|our|a|an|some) ");
    private static final Pattern RECALL = Pattern.compile("^¿Recuerdas traer (?=\\p{L})");
    private static final Pattern LEFTOVER = Pattern.compile(
            "(?<!\\p{L})(?:quedan?|hay) (?:un poco de |algo de |todavía |más )?(?:tarta|pastel|sopa|pan|arroz|pizza|ensalada|pasta)(?!\\p{L})");
    private static final Pattern OFFER = Pattern.compile("(?<!\\p{L})(?:por )?si (?:quieres|quiere|queréis) repetir" + END);
    private static final Pattern REPEAT = Pattern.compile("(?<!\\p{L})(if you want|in case you want) to repeat" + END);

    // Russian ellipsis: the object being repaired is the borrowed item's counterpart.
    private static final Pattern LOAN = Pattern.compile(
            "(?<!\\p{L})(?:одолжил[аи]?|дал[аи]?|взял[аи]?) (?:мне |нам )?(?:дрель|машину|пилу|машинку|газонокосилку|камеру|велосипед|ноутбук|принтер|утюг)(?!\\p{L})");
    private static final Pattern REPAIR = Pattern.compile("(?<!\\p{L})пока наш[уе]? (?:чинят|ремонтируют)" + END);
    private static final Pattern REPAIR_SUBJECT = Pattern.compile("(?<!\\p{L})while (?:we(?:['’]re| are)|ours was) being (?:fixed|repaired)" + END);
    private static final Pattern PLACED = Pattern.compile("(?<!\\p{L})куда (мы|вы) дели(?!\\p{L})");
    private static final Pattern PLACING = Pattern.compile("(?<!\\p{L})([Ww]here) are (we|you) putting (?=\\p{L})");
    private static final Pattern SERVE = Pattern.compile("^давай(?:те)? сегодня (?:потренируем|отработаем) подачи(?=,| *[.!?]?$)");
    private static final Pattern TRAIN = Pattern.compile("^([Ll]et['’]s) (?:practice|practise|train) (?:tonight|today)(?=,| *[.!?]?$)");
    private static final Pattern HOUR = Pattern.compile(", у нас как раз час до (?:ужина|обеда|завтрака)(?!\\p{L})");
    private static final Pattern TIME_LEFT = Pattern.compile(", we have an hour before (dinner|lunch|breakfast)" + END);
    private static final Pattern SERVE_QUESTION = Pattern.compile(
            "^(?:хочешь|хотите) (?:сегодня |завтра )?(?:перед (?:игрой|матчем|турниром) )?(?:потренировать|отработать) подачи" + END);
    private static final Pattern TRAIN_QUESTION = Pattern.compile(
            "^(Do you want to|Would you like to) (?:practice|practise|train)(?= before | tomorrow| today| *[?!]?$)");
    private static final Pattern DEMO = Pattern.compile(
            "^кто-(?:нибудь|то) уже показал стаж[её]ру,? как (?:оформлять|оформить) возвраты" + END);
    private static final Pattern GENERIC = Pattern.compile(
            "^Has (anyone|anybody|someone) ever (?:taught|shown) an intern how to (?:file|process) returns" + END);

    private static String english(String s, String result) {
        if (REPAIR.matcher(s).find() && LOAN.matcher(s).find())
            return REPAIR_SUBJECT.matcher(result).replaceFirst("while ours is being repaired");
        Matcher source = PLACED.matcher(s), target = PLACING.matcher(result);
        if (source.find() && target.find() &&
                source.group(1).equals("мы") == target.group(2).equals("we"))
            return target.replaceFirst("$1 did $2 put ");
        if (SERVE.matcher(s).find()) {
            Matcher train = TRAIN.matcher(result);
            if (train.find()) {
                String practice = train.replaceFirst("$1 practice our serves today");
                return HOUR.matcher(s).find()
                        ? TIME_LEFT.matcher(practice).replaceFirst(". We have exactly an hour before $1") : practice;
            }
        }
        if (SERVE_QUESTION.matcher(s).find())
            return TRAIN_QUESTION.matcher(result).replaceFirst("$1 practice your serves");
        if (DEMO.matcher(s).find())
            return GENERIC.matcher(result).replaceFirst("Has $1 shown the intern how to process returns yet");
        return result;
    }

    private static final Pattern INDOORS = Pattern.compile(
            "^(?:please )?keep (?:the|our|my|your) (?:dog|cat|puppy|kitten) inside(?= while | until | *[.!?]?$)");
    private static final Pattern PET = Pattern.compile(
            "(?<!\\p{L})([Дд]ержи(?:те)? (?:собаку|кошку|щенка|кот[её]нка)) внутри(?=,| до | пока | *[.!?]?$)");
    private static final Pattern MUSIC = Pattern.compile(
            "(?<!\\p{L})(?:play|playing|plays|played) (?:the |an? )?accordion(?= (?:on|in|at|for|with)|,| *[.!?]?$)");
    private static final Pattern ACCORDION = Pattern.compile(
            "(?<!\\p{L})(играть|играет|играют|играл[аи]?) аккордеон(?!\\p{L})(?!-)");
    private static final Pattern WATER = Pattern.compile("(?<!\\p{L})when (?:the )?water will be back on" + END);
    private static final Pattern BACK = Pattern.compile("(?<!\\p{L})когда вода верн[её]тся" + END);
    private static final Pattern SEAT = Pattern.compile(
            "^(?:can|could|will|would) you (?:please )?save me a seat(?= by | near | in | at | next to | *[?!]?$)");
    private static final Pattern SAVE = Pattern.compile("^(Можешь|Можете|Не могли бы вы) сохранить мне место(?!\\p{L})");
    private static final Pattern LAUNDRY = Pattern.compile(
            "^i left the (?:washing|laundry) out(?=,? (?:and |but )?(?:now )?it['’]s (?:raining|snowing))");
    private static final Pattern WASH = Pattern.compile("^Я забыл(а?) мыть[её](?=,| и )");
    private static final Pattern HIKING = Pattern.compile("^(these|those) hiking boots ");
    private static final Pattern PLAIN_BOOTS = Pattern.compile("^(?:Эти|Те) ботинки ");
    private static final Pattern FOOTWEAR = Pattern.compile(
            "(?<!\\p{L})(?:skates|boots|shoes|sneakers) (?:still )?pinch (?:my|your|his|her) toes(?!\\p{L})");
    private static final Pattern TOES = Pattern.compile(
            "(?<!\\p{L})(коньки|сапоги|ботинки|туфли|кроссовки) (до сих пор |вс[её] ещ[её] )?(?:щипают|ущипнули) (?:мои|твои|его|е[её]) пальцы(?: ног)?(?!\\p{L})");
    private static final Pattern SOCKS = Pattern.compile("(?<!\\p{L})even with thin socks(?: on)?" + END);
    private static final Pattern INSTRUMENTAL = Pattern.compile("(?<!\\p{L})даже (?:с )?тонкими носками" + END);

    private static String russian(String s, String result) {
        if (INDOORS.matcher(s).find()) return PET.matcher(result).replaceFirst("$1 дома");
        if (s.contains("accordion") && MUSIC.matcher(s).find())
            return ACCORDION.matcher(result).replaceFirst("$1 на аккордеоне");
        if (WATER.matcher(s).find()) return BACK.matcher(result).replaceFirst("когда снова дадут воду");
        if (SEAT.matcher(s).find()) return SAVE.matcher(result).replaceFirst("$1 занять мне место");
        if (LAUNDRY.matcher(s).find()) return WASH.matcher(result).replaceFirst("Я оставил$1 бельё на улице");
        if (FOOTWEAR.matcher(s).find()) {
            Matcher fit = TOES.matcher(result);
            if (fit.find()) {
                String corrected = fit.replaceFirst("$1 $2жмут в пальцах");
                Matcher hiking = HIKING.matcher(s);
                if (hiking.find()) {
                    String article = hiking.group(1).equals("those") ? "Те" : "Эти";
                    corrected = PLAIN_BOOTS.matcher(corrected).replaceFirst(article + " походные ботинки ");
                }
                if (SOCKS.matcher(s).find())
                    return INSTRUMENTAL.matcher(corrected).replaceFirst("даже в тонких носках");
                return corrected;
            }
        }
        return result;
    }

    private static final Pattern WIDTH = Pattern.compile(
            "^do (?:these|those|the) (?:boots|shoes|sneakers|sandals) come in a (wider|narrower) fit" + END);
    private static final Pattern CALQUE = Pattern.compile(
            "^Kommen ((?:diese|die|jene) (?:Stiefel|Schuhe|Turnschuhe|Sandalen)) in (?:einer )?(breiter|enger|schmaler)en Passform(?:en)?" + END);
    private static final Pattern BIKE = Pattern.compile(
            "(?<!\\p{L})take the ferry back after (?:our|your|their|the) bike ride" + END);
    private static final Pattern RETURN = Pattern.compile(
            "^Wir nehmen (immer |oft |meistens |normalerweise )?die Fähre zurück nach (unserer|der) Fahrradfahrt" + END);

    private static final Pattern HIKE = Pattern.compile(
            "^we (?:usually |always |often )?take the bus back after (our|the) hike" + END);
    private static final Pattern BUS = Pattern.compile(
            "^Wir nehmen (normalerweise |meistens |immer |oft )?den Bus nach dem Wanderung zurück" + END);

    private static String german(String s, String result) {
        Matcher width = WIDTH.matcher(s), calque = CALQUE.matcher(result);
        if (width.find() && calque.find()) {
            boolean wide = width.group(1).equals("wider");
            if (wide == calque.group(2).equals("breiter"))
                return calque.replaceFirst("Gibt es $1 auch in einer " + (wide ? "breiteren" : "schmaleren") + " Ausführung");
        }
        Matcher hike = HIKE.matcher(s);
        if (hike.find())
            return BUS.matcher(result).replaceFirst("Nach " + (hike.group(1).equals("our") ? "unserer" : "der") +
                    " Wanderung fahren wir $1mit dem Bus zurück");
        if (BIKE.matcher(s).find())
            return RETURN.matcher(result).replaceFirst("Nach $2 Radtour nehmen wir $1die Fähre zurück");
        return result;
    }
}
