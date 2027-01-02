package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recover the pickup location, evening duration and mode of travel in short RU to EN clauses. */
final class PostTime415 {
    private PostTime415() {}

    private static Pattern words(String alternatives) {
        return Pattern.compile("(?<![\\p{L}\\p{N}_])(?:" + alternatives + ")(?![\\p{L}\\p{N}_])");
    }

    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>{}\\[\\]\"“”«»`]|:(?!\\d)|[.?!].*\\p{L}|atx46[0-9]+zx");
    private static final Pattern COMPLEX = words(
            "а|и|или|но|если|когда|чтобы|не|ни|без|and|or|but|if|when|not|never|without|\\p{L}+n['’]t");

    private static final Pattern PICKUP = words(
            "забрать|забрал[аи]?|забер(?:у|[её]шь|[её]т|[её]м|[её]те|ут|и|ите)|забира(?:ть|ю|й|йте|л[аи]?)|" +
            "получ(?:ить|ил[аи]?|у|ишь|ит|им|ите|ат)");
    private static final Pattern PARCEL = words("посылку|посылки|посылок");
    private static final Pattern OFFICE = words("с почты|на почте|из почтового отделения|в почтовом отделении");
    private static final Pattern HAS_LOCATION = words(
            "post[ -]?office|mailbox|postmaster|postal service|mail cent(?:er|re)|depot|locker|from|at the post|usps");
    private static final Pattern COLLECT = Pattern.compile(
            "\\b(?:pick(?:s|ing|ed)? up|collect(?:s|ing|ed)?|retriev(?:e[ds]?|ing)) " +
            "(?:(?:my|your|his|her|our|their|a|the|this|that|these|those) )?" +
            "((?:mail |postal )?)(packages?|parcels?)" +
            "(?=[.!?]?$| (?:after|before|today|tomorrow|yesterday|tonight|this|next|last|on|by|please)\\b)");

    private static final Pattern EVENING = words("весь вечер|целый вечер|в течение всего вечера");
    private static final Pattern NIGHT = words("ночь|ночи|ночью|ночей|ночн\\p{L}*|полночь|полуночи");
    // Restrict 'all night' to a duration, not a modifier as in 'all night buses'.
    private static final Pattern DURATION = Pattern.compile(
            "\\b(?:all|the whole|the entire|throughout the) (night)" +
            "(?=[.,!?]|$| (?:long|yesterday|because|due|on|in|at|with|after|before|from|\\p{L}+ing)\\b)");
    private static final Pattern OTHER_PERIOD = words("night|evening|tonight|overnight|midnight");

    private static final Pattern JOURNEY = Pattern.compile(
            "^(?:сколько (?:времени |минут |часов )?|как долго )(?:обычно )?(?:занимает|длится|займ[её]т) " +
            "(?:обычно )?поездка на автобусе (?:до|в|к|на) [\\p{L}\\d -]+[?]?$");
    private static final Pattern BOARD = Pattern.compile(
            "^how (?:long|many minutes|many hours) does it (?:usually )?take to " +
            "((?:get|catch|board) (?:a|the) bus to )([\\p{L}\\d'’ -]+?)([?]?)$");
    private static final Pattern EXTRA_LEG = words("by bus|from|via|then|transfer|wait|before|after|until");

    static String fix(String source, String result) {
        if (source.length() > 180 || result.length() > 210) return result;
        String ru = source.toLowerCase(Locale.ROOT);
        if (!ru.contains("посыл") && !ru.contains("вечер") && !ru.contains("поездка на автобусе")) return result;
        String en = result.toLowerCase(Locale.ROOT);
        if (en.length() != result.length() || UNSAFE.matcher(ru).find() || UNSAFE.matcher(en).find()
                || ru.contains(",") || COMPLEX.matcher(ru).find() || COMPLEX.matcher(en).find()) return result;

        if (PARCEL.matcher(ru).find() && PICKUP.matcher(ru).find() && OFFICE.matcher(ru).find()
                && !HAS_LOCATION.matcher(en).find() && !en.contains(",")) {
            Matcher pickup = COLLECT.matcher(en);
            if (pickup.find()) {
                result = result.substring(0, pickup.start(1)) + result.substring(pickup.start(2), pickup.end(2))
                        + " from the post office" + result.substring(pickup.end());
                en = result.toLowerCase(Locale.ROOT);
            }
        }

        if (EVENING.matcher(ru).find() && !NIGHT.matcher(ru).find()) {
            Matcher span = DURATION.matcher(en);
            if (span.find() && result.startsWith("night", span.start(1))
                    && !OTHER_PERIOD.matcher(en.substring(0, span.start()) + en.substring(span.end())).find())
                return result.substring(0, span.start(1)) + "evening" + result.substring(span.end(1));
        }

        if (JOURNEY.matcher(ru).matches()) {
            Matcher bus = BOARD.matcher(en);
            if (bus.matches() && !EXTRA_LEG.matcher(bus.group(2)).find())
                return result.substring(0, bus.start(1)) + "get to " + result.substring(bus.start(2), bus.end(2))
                        + " by bus" + bus.group(3);
        }
        return result;
    }
}
