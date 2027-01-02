package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small RU to EN repairs for time and participation in a single plan. */
final class Plans415 {
    private Plans415() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\\r\\n\\t@/#=<>{}\\[\\]\"“”«»`]|[.?!].*\\p{L}|ATX46[0-9]+ZX");
    private static Pattern words(String alternatives) {
        return Pattern.compile("(?<![\\p{L}\\p{N}_])(?:" + alternatives + ")(?![\\p{L}\\p{N}_])");
    }

    private static final Pattern OTHER_CLAUSE = words(
            "а|но|или|и|если|что|чтобы|когда|пока|не|ни|без|and|but|or|if|when|while|that|not|never|without|\\p{L}+n['’]t");
    private static final Pattern LUNCH = words("после обеда");
    private static final Pattern TOMORROW = words("завтра");
    private static final Pattern DAY_OR_PERIOD = words(
            "сегодня\\p{L}*|вчера|ныне|дн[её]м|полдень|пополудни|сразу|час\\p{L}*|минут\\p{L}*");
    // Only replace a free-standing adverbial. 'This afternoon’s meeting'
    // and 'by this afternoon' have a different syntactic role.
    private static final Pattern AFTERNOON = Pattern.compile(
            "(?i)\\b(?:(tomorrow) afternoon|this afternoon|in the afternoon|today after lunch|after lunch today)(?=[.!?]?$|, )");
    private static final Pattern QUALIFIED = Pattern.compile(
            "\\b(?:early|late|later|by|until|till|before|after|for|during|from|since|through|of|at|on|to|all) $");
    private static final Pattern INVITATION = Pattern.compile("^давай(?:те)? (?:увидимся|встретимся)(?= |[.?!]|$)");
    private static final Pattern RECIPROCAL = Pattern.compile(
            "^let(?:['’]s| us) (see you)(?= (?:at|in|by|near|outside|on|after|this|tomorrow|tonight|next)\\b|[.?!]?$)");
    private static final Pattern VISIT = words("(?:зайду|загляну|заеду) к (?:тебе|вам)");
    private static final Pattern SEE = Pattern.compile(
            "^i(?:['’]ll| will) (see you)(?=(?: (?:tomorrow|today|tonight|after lunch|this afternoon))*[.?!]?$)");
    private static final Pattern FAMILY = words("всей семь[её]й");
    private static final Pattern FIRST_PERSON = words("мы");
    private static final Pattern TRIP = words(
            "поедем|едем|поехали|ездили|пойд[её]м|ид[её]м|пошли|летим|полетим|отправимся|съездим");
    private static final Pattern PARTICIPANTS = Pattern.compile(
            "\\b(?:family|families|household|clan|everyone|everybody|all|together|we|us|our|ours|ourselves)\\b");
    // Restrict the subject change to verb forms with known singular agreement.
    private static final Pattern WE = Pattern.compile(
            "^(?:(?:(?:on |next |this )?(?:mon|tues|wednes|thurs|fri|satur|sun)day|tomorrow|today|yesterday|tonight),? )?" +
            "(we(?:(['’]ll| will) (?:all )?(?=(?:go|come|travel|visit|drive|fly|leave|head|take|see)\\b)" +
            "|(['’]re| are) (?:all )?(?=(?:going|coming|travell?ing|visiting|driving|flying|leaving|heading|taking|seeing)\\b)" +
            "| (?:all )?(?=(?:went|came|travell?ed|visited|drove|flew|left|headed|took|saw)\\b)))");

    static String fix(String source, String result) {
        if (source.length() > 160 || result.length() > 190) return result;
        String ru = source.toLowerCase(Locale.ROOT);
        if (!ru.contains("после обеда") && !ru.contains("всей семь")
                && !INVITATION.matcher(ru).find() && !VISIT.matcher(ru).find()) return result;
        String en = result.toLowerCase(Locale.ROOT);
        if (en.length() != result.length() || UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()
                || ru.contains(",") || OTHER_CLAUSE.matcher(ru).find() || OTHER_CLAUSE.matcher(en).find())
            return result;

        Matcher lunch = LUNCH.matcher(ru);
        Matcher time = AFTERNOON.matcher(result);
        if (lunch.find() && !lunch.find() && !DAY_OR_PERIOD.matcher(ru).find() && time.find()
                && TOMORROW.matcher(ru).find() == (time.group(1) != null)
                && (time.start() == 0 || !en.contains(","))
                && !QUALIFIED.matcher(en.substring(0, time.start())).find()) {
            String rest = en.substring(0, time.start()) + en.substring(time.end());
            if (!rest.contains("lunch") && !rest.contains("afternoon") && !rest.contains("today")) {
                String phrase = time.start() == 0 ? "After lunch" : "after lunch";
                if (time.group(1) != null) phrase = time.group(1) + " after lunch";
                result = result.substring(0, time.start()) + phrase + result.substring(time.end());
                en = result.toLowerCase(Locale.ROOT);
            }
        }

        Matcher invitation = RECIPROCAL.matcher(en), visit = SEE.matcher(en);
        if (invitation.find() && INVITATION.matcher(ru).find())
            return result.substring(0, invitation.start(1)) + "meet" + result.substring(invitation.end(1));
        if (visit.find() && VISIT.matcher(ru).find())
            return result.substring(0, visit.start(1)) + "stop by to see you" + result.substring(visit.end(1));

        Matcher subject = WE.matcher(en);
        if (!FAMILY.matcher(ru).find() || !FIRST_PERSON.matcher(ru).find() || !TRIP.matcher(ru).find()
                || !subject.find() || en.indexOf(',', subject.end()) >= 0
                || PARTICIPANTS.matcher(en.substring(subject.end())).find()) return result;
        String who = subject.start(1) == 0 ? "Our whole family" : "our whole family";
        String aux = subject.group(2) != null ? " will " : subject.group(3) != null ? " is " : " ";
        return result.substring(0, subject.start(1)) + who + aux + result.substring(subject.end());
    }
}
