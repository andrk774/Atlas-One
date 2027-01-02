package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Disambiguate a shopping receipt, preserving bank cheques, bills and the verb "check". */
final class Retail414 {
    private Retail414() {}
    private static final Pattern RECEIPT = Pattern.compile("(?<![\\p{L}\\p{N}_])чек(?:а|ом|у|е)?(?![\\p{L}\\p{N}_])");
    private static final Pattern POS = Pattern.compile("(?<![\\p{L}\\p{N}_])(?:кассов|товарн)[а-яё]* чек[а-яё]*(?![\\p{L}\\p{N}_])");
    private static final Pattern RETAIL = Pattern.compile(
            "(?<![\\p{L}\\p{N}_])(?:обменять|поменять|вернуть|возврат[ау]?|обмен[ау]?|сдать|магазин[ае]?|покупк(?:[аиуе]|ами|ах)|кассир[а-яё]*|купил[аи]?|примерить|касс[аеуы])(?![\\p{L}\\p{N}_])");
    private static final Pattern NON_RETAIL = Pattern.compile(
            "(?<![\\p{L}\\p{N}_])(?:банк[а-яё]*|чеков[а-яё]*|денежн[а-яё]*|обналич[а-яё]*|выписа[а-яё]*|дорожн[а-яё]*|" +
            "сч[её]т[а-яё]*|оплат[а-яё]*|ресторан[а-яё]*|ужин[а-яё]*|чаевы[а-яё]*|кафе|обед[а-яё]*|вклад[а-яё]*|перевод[а-яё]*|зарплат[а-яё]*|доллар[а-яё]*|кредит[а-яё]*)(?![\\p{L}\\p{N}_])");
    private static final Pattern CHECK = Pattern.compile(
            "\\b(?:the|a|your|my|our|this|that|their|his|her|its) ((?:cashier['’]s |cash |sales )?che(?:ck|que))(?=$|[ ,.?!])");
    private static final Pattern COMPOUND = Pattern.compile(
            " (?:book|card|number|list|balance|out|in(?!(?: case| the | a | my | your | our | this ))|engine|box|mark|up|account|desk|point)\\b");
    private static final Pattern BANK = Pattern.compile("\\b(?:bank|banker|money|wrote|writ(?:e|ten|ing)|issued|payroll|pay|cash(?:ed|ing)? (?:my|the|a)|deposit|credit|bill|restaurant|travell?er)\\b");
    private static final Pattern GOODS = Pattern.compile(
            "(?<![\\p{L}\\p{N}_])(?:туфли|ботинки|кроссовки|сапоги|обувь|платье|брюки|пальто|костюм|рубашку|куртку|товар|покупку|вещь|свитер|джинсы|телефон|сумку|книгу)(?![\\p{L}\\p{N}_])");
    private static final String OBJECT = "((?:this|that|these|those|my|the|a|an) (?:shoes|boots|sneakers|trainers|dress|pants|trousers|coat|suit|shirt|jacket|goods|item|purchase|sweater|jeans|phone|bag|book))";
    private static final Pattern TRADE = Pattern.compile("\\btrade (?="+OBJECT+" )");
    private static final Pattern BACK = Pattern.compile("\\b(get|want) "+OBJECT+" back(?= |,|[.?])");
    private static final Pattern RETURN_REASON = Pattern.compile("\\bin case (?:you|we|i) come back(?=$|[.!?])");
    private static final Pattern RESIZE = Pattern.compile(
            "для обмена на (?:другой|больший|меньший) размер[.?!]?$");
    private static final Pattern OTHER_SIZE = Pattern.compile(
            " for (?:a |another )(?:different |larger |smaller )?size[.?!]?$");
    private static final Pattern EXCHANGE = Pattern.compile("(?<![\\p{L}\\p{N}_])(?:обменять|поменять)(?![\\p{L}\\p{N}_])");

    static String correct(String source,String target,String text,String out) {
        if (!"rus_Cyrl".equals(source) || !"eng_Latn".equals(target) || text.length()>190 || out.length()>225)
            return out;
        String s=text.toLowerCase(Locale.ROOT), t=out.toLowerCase(Locale.ROOT);
        if (!s.contains("чек") || t.length()!=out.length() || s.contains("чек-") || s.contains("чек лист")
                || NON_RETAIL.matcher(s).find() || BANK.matcher(t).find()
                || t.contains("receipt") || s.contains("«") || s.contains("\"") || s.contains("\n")) return out;
        Matcher a=RECEIPT.matcher(s), b=CHECK.matcher(t);
        if (!a.find() || a.find() || !b.find()) return out;
        int i=b.start(1), j=b.end(1);
        boolean explicit=POS.matcher(s).find();
        if (b.find() || COMPOUND.matcher(t.substring(j)).lookingAt() ||
                (!explicit && (!RETAIL.matcher(s).find() || t.startsWith("cashier",i)))) return out;
        String edit=out.substring(0,i)+"receipt"+out.substring(j);
        if (RESIZE.matcher(s).find() && OTHER_SIZE.matcher(t.substring(j)).matches()
                && !t.contains("exchange") && !t.contains("return"))
            return out.substring(0,i)+"receipt to exchange it"+out.substring(j);
        if (s.contains("на случай возврата")) {
            Matcher reason=RETURN_REASON.matcher(t);
            if (reason.find() && reason.start()>j)
                return out.substring(0,i)+"receipt"+out.substring(j,reason.start())+
                        "in case of a return"+out.substring(reason.end());
        }
        if (!GOODS.matcher(s).find()) return edit;
        if (EXCHANGE.matcher(s).find()) {
            Matcher trade=TRADE.matcher(t);
            if (trade.find() && trade.start()<i && !t.contains("trade in "))
                return edit.substring(0,trade.start())+(Character.isUpperCase(out.charAt(trade.start()))?"Exchange":"exchange")+edit.substring(trade.end()-1);
        } else if (s.contains("вернуть")) {
            Matcher back=BACK.matcher(t);
            if (back.find() && back.end()<i && (back.group(1).equals("get") || s.contains("хочу"))
                    && !s.contains("обратно") && !s.contains("себе") && !s.contains("мне")) {
                String verb=back.group(1).equals("get") ? "return " : "want to return ";
                if (back.start()==0) verb=Character.toUpperCase(verb.charAt(0))+verb.substring(1);
                return edit.substring(0,back.start())+verb+edit.substring(back.start(2),back.end(2))+edit.substring(back.end());
            }
        }
        return edit;
    }
}
