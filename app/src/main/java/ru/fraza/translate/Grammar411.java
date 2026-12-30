package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Constrained inflection in three unambiguous English → Russian constructions. */
final class Grammar411 {
    private Grammar411(){}
    private static final Pattern UNSAFE=Pattern.compile("[;:\"/«»“”<>#\\r\\n]|[.!?].*\\p{L}|ATX46[0-9]+ZX");
    private static final Pattern COUNT=Pattern.compile("(?<!\\p{L})(?:два|три|четыре|[234]) (стульев|столов|билетов|стаканов|часов|дней|мест|яблок|окон|кресел)(?![\\p{L}-])");
    private static final Pattern NEED=Pattern.compile("^(?:i|we|they|you) need (?:two|three|four|[234]) (?:more |extra )?\\p{L}+");
    private static final Pattern KEEP=Pattern.compile("^(?:i|we|they|you) (?:keep|store) [\\p{L} ]{1,75} in (?:a|the) (?:jar|box|basket|bag)(?![\\p{L}-])");
    private static final Pattern STORAGE=Pattern.compile("(?<!\\p{L})хран(?:ю|им|ят|ите|ишь) [\\p{L} ]{1,80}? в (банку|коробку|сумку|корзину)(?![\\p{L}-])");
    private static final Pattern IMP=Pattern.compile("^((?:[Пп]ожалуйста,? )?)([Нн]е )положи(те)? ");
    private static final Pattern DONT=Pattern.compile("^(?:please,? )?(?:do not|don't) put (?:a |an |the |your |my |those |these |it |them )");
    private static String few(String form){
        switch(form){
            case "стульев":return "стула";
            case "столов":return "стола";
            case "билетов":return "билета";
            case "стаканов":return "стакана";
            case "часов":return "часа";
            case "дней":return "дня";
            case "мест":return "места";
            case "яблок":return "яблока";
            case "окон":return "окна";
            case "кресел":return "кресла";
            default:return form;
        }
    }
    static String correct(String src,String dst,String input,String out){
        if(!"eng_Latn".equals(src)||!"rus_Cyrl".equals(dst)||input.length()>180||out.length()>200||
                UNSAFE.matcher(input).find()||UNSAFE.matcher(out).find())return out;
        String text=input.toLowerCase(Locale.ROOT).replace('’','\'');
        if(NEED.matcher(text).find()){
            Matcher n=COUNT.matcher(out);
            if(n.find()&&out.substring(0,n.start()).matches("(?:Мне|Нам|Им|Вам|Тебе) нужн[ыо] (?:ещ[её] )?"))
                return out.substring(0,n.start(1))+few(n.group(1))+out.substring(n.end(1));
        }
        if(KEEP.matcher(text).find()){
            Matcher m=STORAGE.matcher(out);
            if(m.find()&&out.substring(0,m.start()).matches("(?:Я|Мы|Они|Вы|Ты) "))
                return out.substring(0,m.end(1)-1)+"е"+out.substring(m.end(1));
        }
        if(DONT.matcher(text).find()){
            Matcher m=IMP.matcher(out);
            if(m.find())return out.substring(0,m.end(2))+(m.group(3)==null?"клади ":"кладите ")+out.substring(m.end());
        }
        return out;
    }
}
