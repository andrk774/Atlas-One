package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Restore dropped aspect markers only in aligned affirmative clauses. */
final class Aspect412 {
    private Aspect412() {}
    private static final Pattern ASLEEP = Pattern.compile(
            "^(?:(?:мой|моя|наш|наша|твой|твоя) )?(?:сын|дочь|ребёнок|ребенок|малыш|мама|папа|он|она|дети|они) уже (?:спит|спят|уснул[аи]?)(?=,|[.!]?$)");
    private static final Pattern REST = Pattern.compile(
            "^(?:(?:my|our|your|the) )?(?:son|daughter|child|baby|mother|father|mom|dad|he|she|they|children) (?:is|are) (asleep|sleeping)(?=,|[.!]?$)");
    private static final Pattern SYMPTOM = Pattern.compile(
            "^if (you|they|he|she) still (?:have|has) (?:a |the )?(fever|headache|cough|sore throat)( tomorrow| tonight| in the morning)?,");
    private static final Pattern STATE = Pattern.compile(
            "^если у (тебя|вас|него|неё|нее|них) (?:завтра |сегодня вечером |утром )?(будет|есть) (жар|температура|высокая температура|головная боль|кашель|боль в горле),");

    static String correct(String src, String dst, String input, String out) {
        boolean sleep = "rus_Cyrl".equals(src) && "eng_Latn".equals(dst);
        boolean symptom = "eng_Latn".equals(src) && "rus_Cyrl".equals(dst);
        if (!(sleep || symptom) || input.length() > 200 || out.length() > 250) return out;
        String s = input.toLowerCase(Locale.ROOT), t = out.toLowerCase(Locale.ROOT);
        if (t.length() != out.length()) return out;
        if (sleep) {
            Matcher rest = REST.matcher(t);
            if (!ASLEEP.matcher(s).find() || !rest.find() || t.contains("already")) return out;
            return out.substring(0, rest.start(1)) + "already " + out.substring(rest.start(1));
        }
        Matcher a = SYMPTOM.matcher(s), b = STATE.matcher(t);
        if (!a.find() || !b.find() || t.contains("всё ещё") || t.contains("все еще")) return out;
        String person = b.group(1), state = b.group(3);
        switch (a.group(1)) {
            case "you": if (!person.equals("тебя") && !person.equals("вас")) return out; break;
            case "he": if (!person.equals("него")) return out; break;
            case "she": if (!person.equals("неё") && !person.equals("нее")) return out; break;
            default: if (!person.equals("них")) return out;
        }
        switch (a.group(2)) {
            case "fever": if (!state.equals("жар") && !state.endsWith("температура")) return out; break;
            case "headache": if (!state.equals("головная боль")) return out; break;
            case "cough": if (!state.equals("кашель")) return out; break;
            default: if (!state.equals("боль в горле")) return out;
        }
        return out.substring(0, b.start(2)) + "всё ещё " + out.substring(b.start(2));
    }
}
