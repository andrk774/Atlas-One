package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Distinguish scheduled visits from sight and shopping receipts from other proofs of payment. */
final class Appointments415 {
    private Appointments415() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;\\r\\n\\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|" +
            "ATX46[0-9]+ZX|[.?!].*\\p{L}|(?<![0-9]):|:(?![0-9])");

    private static final String CLINICIAN = "(?:(?:a|the|my|your|our|his|her|their) )?" +
            "(?:dentist|doctor|physician|orthodontist|pa?ediatrician|surgeon|cardiologist|dermatologist|therapist)";
    private static final String CAN = "(?:can(?:not|'t| not)?|could(?:n't| not)?)";
    private static final String MINUTES = "(?::[0-5][0-9])?";
    private static final String CLOCK_24 = "(?:[01]?[0-9]|2[0-3])" + MINUTES;
    private static final String CLOCK_12 = "(?:0?[1-9]|1[0-2])" + MINUTES;
    private static final String CLOCK = "(?:" + CLOCK_24 + "|noon|midnight|(?:" + CLOCK_12 +
            "|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)(?: (?:am|pm|o'clock))?)";
    private static final String TIME = "(?:at " + CLOCK + "|(?:on |next |this )?" +
            "(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)|today|tomorrow|next week|" +
            "(?:this )?(?:morning|afternoon|evening))";
    // Require a schedule, not just a clinician and 'see'. Do not allow a visual qualifier.
    private static final Pattern VISIT = Pattern.compile(
            "(?:" + CLINICIAN + " " + CAN + "|" + CAN + " " + CLINICIAN + ")" +
            " see (?:me|you|us|him|her|them)(?: " + TIME + "){1,3}[.?!]?");
    private static final String WHO = "(?:(?:мой|ваш|наш|твой|его|её|ее|их) )?" +
            "(?:стоматолог|дантист|зубной врач|врач|доктор|ортодонт|педиатр|хирург|кардиолог|дерматолог|терапевт)";
    private static final String PATIENT = "(?:меня|вас|тебя|нас|его|е[её]|их)";
    private static final String WHEN = "(?:сегодня|завтра|утром|вечером|дн[её]м|на следующей неделе|" +
            "в(?:о)? (?:" + CLOCK_24 + "|час|два|три|четыре|пять|шесть|семь|восемь|" +
            "девять|десять|одиннадцать|двенадцать|полдень|полночь|понедельник|вторник|среду|" +
            "четверг|пятницу|субботу|воскресенье)(?: час(?:а|ов)?)?(?: утра| дня| вечера)?)";
    private static final Pattern SEE = Pattern.compile(
            "(?:" + WHO + " (?:не )?(?:может|сможет|мог бы)|(?:может|сможет) ли " + WHO + ") " +
            "(?:(увидеть) " + PATIENT + "|" + PATIENT + " (увидеть))(?: " + WHEN + "){1,3}[.?!]?");

    private static final Pattern NON_RETAIL = Pattern.compile(
            "\\b(?:bank|transfers?|payments?|deposit|loan|insurance|rent(?:al)?|repairs?|services?|delivery|" +
            "shipping|cash|wire|money|tax|fee|laundry|cleaning|storage|refund|invoice|utilities)\\b");
    private static final Pattern PURCHASE = Pattern.compile(
            "\\b(?:find|found|lost|lose|misplaced|keep|kept|save|saved|show|give|get|got|need|have|bring|where's|where is)" +
            "(?: me| us)? (?:the |a |my |your |our |his |her |their )?receipt for " +
            "(?:(?:a|an|the|these|those|this|that|my|our|your|his|her|their) )?(?:new )?" +
            "(?:(shoes|boots|sneakers|trainers|sandals)|(dress|coat|jacket|shirt|sweater|jeans|pants|trousers|suit)|" +
            "(phone|smartphone|laptop|tablet)|(bag|book|item|purchase))[.?!]?$");
    // Check the case assigned by the preceding word. An adjective or relative clause may depend
    // on the gender of квитанция, so only handle an unmodified receipt and a final item.
    private static final Pattern RECEIPT = Pattern.compile(
            "(?<![\\p{L}\\p{N}_])(?:(?:найти|наш[её]л|нашл[аи]|потеря(?:ть|л[аи]?)|сохран(?:ить|ил[аи]?|и(?:те)?)|" +
            "остав(?:ить|ил[аи]?|ь(?:те)?)|покажи(?:те)?|дай(?:те)?|получи(?:ть|л[аи]?))" +
            "(?: мне| нам)? (?=квитанцию)|(?:есть|где) (?=квитанция)|нет (?=квитанции))" +
            "(квитанци[юяи]) (?:на|за) " +
            "(?:(?:эти|эту|это|этот|те|тот|ту|то|мои|мой|мою|свои|свою|свой|ваш|вашу|ваши) )?" +
            "(?:нов(?:ые|ую|ый|ое) )?(?:(обувь|туфли|ботинки|сапоги|кроссовки|сандалии)|" +
            "(платье|пальто|куртку|рубашку|свитер|джинсы|брюки|штаны|костюм)|" +
            "(телефон|смартфон|ноутбук|планшет)|(сумку|книгу|товар|покупку))[.?!]?$");

    static String fix(String source, String result) {
        if (source.length() > 160 || result.length() > 190 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String en = source.toLowerCase(Locale.ROOT).replace('’', '\'');
        String ru = result.toLowerCase(Locale.ROOT);
        if (ru.length() != result.length()) return result;
        if (ru.contains("увидеть") && VISIT.matcher(en).matches()) {
            Matcher see = SEE.matcher(ru);
            if (!see.matches()) return result;
            int verb = see.group(1) == null ? 2 : 1;
            return result.substring(0, see.start(verb)) + "принять" + result.substring(see.end(verb));
        }
        if (!ru.contains("квитанци") || NON_RETAIL.matcher(en).find() ||
                en.indexOf("receipt") != en.lastIndexOf("receipt") ||
                ru.indexOf("квитанц") != ru.lastIndexOf("квитанц")) return result;
        Matcher purchase = PURCHASE.matcher(en), receipt = RECEIPT.matcher(ru);
        if (!purchase.find() || !receipt.find()) return result;
        for (int group = 1; group <= purchase.groupCount(); group++) {
            if (purchase.group(group) != null && receipt.group(group + 1) != null)
                return result.substring(0, receipt.start(1)) + (receipt.group(1).endsWith("и") ? "чека" : "чек")
                        + result.substring(receipt.end(1));
        }
        return result;
    }
}
