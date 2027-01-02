package ru.fraza.translate;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Disambiguate state versus transition and arrival versus return.
 * Only edit spans when the source and generated sentence agree on the context. */
final class Nuance418 {
    private Nuance418() {}
    private static Pattern words(String s) {
        return Pattern.compile("(?iu)(?<![\\p{L}\\p{N}_-])(?:" + s + ")(?![\\p{L}\\p{N}_-])");
    }
    private static final Pattern UNSAFE = Pattern.compile("[@:/#=<>_\\[\\]{}\"“”«»\u0060]|[.?!].*\\p{L}|(?i:ATX46\\d+ZX)");
    private static final Pattern OUTAGE = words("while (?:the |our |this )?(?:lift|elevator|printer|escalator|terminal|scanner|phone|server)(?:['’]s| is) (?:out of (?:order|service)|broken)(?=$|[.,?!])");
    private static final Pattern EVENT = words("(пока (?:лифт|принтер|эскалатор|терминал|сканер|телефон|сервер)) (?:не вышел из строя|сломался)(?=$|[.,?!])");
    private static final Pattern STAIRS = words("let['’]s (?:take|use) the stairs while");
    private static final Pattern HUE = words("brings? out the colou?r of (?:my|your|her|his|their) eyes");
    private static final Pattern SHOW = words("показыва(ет|ют) цвет ((?:твоих|ваших|его|е[ёе]|моих|их) глаз)");
    private static final Pattern LAND = words("(?:as soon as|when|after|once) (?:I|we|you|they) land(?=$|[.,?!])");
    private static final Pattern WATER = words("boat|coast|ferry|sea|sail\\p{L}*|ship|shore|island|beach|port|fish\\p{L}*");
    private static final Pattern ASHORE = words("(ich|wir|sie|du|ihr) an(land(?:e|en|est|et))");
    private static final Pattern LATER = words("komm(?:e|en|st|t) (?:heute |morgen |wohl |etwa )?(?:(?:\\p{L}+|\\d+) (?:minuten?|stunden?) )?später");
    private static final Pattern RETURN = words("zurück\\p{L}*|wieder\\p{L}*|heim\\p{L}*|nach hause|rück\\p{L}*|früher");
    private static final Pattern BACK = words("(be|arrive|come) back(?= (?:(?:about )?(?:\\p{L}+|\\d+) (?:minutes?|hours?) )?(?:later|late))");

    static String fix(String from, String to, String source, String result) {
        if (source.length() > 240 || result.length() > 320 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        if ("eng_Latn".equals(from) && "rus_Cyrl".equals(to)) {
            Matcher event = EVENT.matcher(result);
            if (event.find() && OUTAGE.matcher(source).find()) {
                String out = event.replaceFirst("$1 не работает");
                if (STAIRS.matcher(source).find())
                    out = out.replaceFirst("^(Давай(?:те)?) (?:поднимемся|спустимся) по лестнице, пока ", "$1 воспользуемся лестницей, пока ");
                return out;
            }
            if (HUE.matcher(source).find()) return SHOW.matcher(result).replaceFirst("подчёркива$1 цвет $2");
        }
        if ("eng_Latn".equals(from) && "deu_Latn".equals(to) &&
                LAND.matcher(source).find() && !WATER.matcher(source).find())
            return ASHORE.matcher(result).replaceFirst("$1 $2");
        if ("deu_Latn".equals(from) && "eng_Latn".equals(to) && !RETURN.matcher(source).find()
                && LATER.matcher(source).find()) {
            Matcher m = BACK.matcher(result);
            if (m.find()) return m.replaceFirst(m.group(1).equalsIgnoreCase("be") ? "$1 there" : "$1");
        }
        return result;
    }
}
