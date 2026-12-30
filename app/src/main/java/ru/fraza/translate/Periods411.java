package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Restore a comparable period or missing head noun only on a single matched pair. */
final class Periods411 {
    private Periods411(){}
    private static Pattern term(String body){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_-])(?:"+body+")(?![\\p{L}\\p{M}\\p{N}_-])");
    }
    private static MatchResult single(Pattern p,String s){
        Matcher m=p.matcher(s);
        if(!m.find())return null;
        MatchResult r=m.toMatchResult();
        return m.find()?null:r;
    }
    private static final Pattern RAW=Pattern.compile(
            "[;\\r\\n\\t:@/\\\\=#{}\\[\\]<>\\x60«»\"“”„‘「」]|[.?!].*\\p{L}|"+
            "(?<!\\p{L})['’]|['’](?!\\p{L})|ATX46[0-9]+ZX");
    private static final Pattern NEG=term("не|ни|нет|никогда|без|not|never|no|[a-z]+n't|without");
    static String correct(String src,String dst,String text,String out){
        boolean period="rus_Cyrl".equals(src)&&"eng_Latn".equals(dst);
        if(!period&&!("eng_Latn".equals(src)&&"rus_Cyrl".equals(dst)))return out;
        if(text.length()>210||out.length()>260||RAW.matcher(text).find()||RAW.matcher(out).find())return out;
        String s=text.toLowerCase(Locale.ROOT).replace('’','\''),t=out.toLowerCase(Locale.ROOT).replace('’','\'');
        if(s.length()!=text.length()||t.length()!=out.length()||NEG.matcher(s).find()||NEG.matcher(t).find())return out;
        return period?compare(s,t,out):office(s,t,out);
    }

    // Case and preposition must agree with the period omitted in the second clause.
    private static final Pattern NOW=term("(в этом|за этот|на этой|за эту) "+
            "(месяце?|году?|квартале?|семестре?|сезоне?|недел[ею])");
    private static final Pattern THEN=term("чем (в (?:прошлом|предыдущем)|на (?:прошлой|предыдущей)|"+
            "за (?:прошлый|предыдущий|прошлую|предыдущую))(?=[.!?]?$)");
    private static final Pattern EN_NOW=term("(?:this|the current) (month|year|week|quarter|semester|season)");
    private static final Pattern PAST=term("than (?:(?:i|you|we|they|he|she|it|there) (?:did|was|were|had) )?"+
            "(in the past|previously|before)(?=[.!?]?$)");
    private static final Pattern COMPARISON=term("меньше|больше|более|выше|ниже|лучше|хуже|дороже|дешевле|дольше|чаще|реже|раньше|позже");
    private static String compare(String s,String t,String out){
        MatchResult now=single(NOW,s),then=single(THEN,s),anchor=single(EN_NOW,t),past=single(PAST,t);
        if(now==null||then==null||anchor==null||past==null||now.end()>then.start()||anchor.end()>past.start()||
                !COMPARISON.matcher(s).find())return out;
        String omitted=then.group(1);
        switch(now.group(1)){
            case "в этом":if(!omitted.startsWith("в "))return out;break;
            case "на этой":if(!omitted.startsWith("на "))return out;break;
            case "за этот":if(!omitted.startsWith("за ")||!omitted.endsWith("й"))return out;break;
            case "за эту":if(!omitted.startsWith("за ")||!omitted.endsWith("ю"))return out;break;
            default:return out;
        }
        String unit;
        switch(now.group(2)){
            case "месяце":case "месяц":unit="month";break;
            case "году":case "год":unit="year";break;
            case "неделе":case "неделю":unit="week";break;
            case "квартале":case "квартал":unit="quarter";break;
            case "семестре":case "семестр":unit="semester";break;
            case "сезоне":case "сезон":unit="season";break;
            default:return out;
        }
        if(!unit.equals(anchor.group(1)))return out;
        return out.substring(0,past.start(1))+"last "+unit+out.substring(past.end(1));
    }

    private static final Pattern CLINICIAN=term("dentist|doctor|pediatrician|paediatrician|surgeon|cardiologist|therapist");
    private static final Pattern OFFICE=term("(dentist|doctor|pediatrician|paediatrician|surgeon|cardiologist|therapist)'s office "+
            "(?:is|was|used to be) (?:located )?(?:at|on|in|next to|across from|opposite|near|by|beside|down)");
    private static final Pattern WHO=term("зубной врач|стоматолог|врач|доктор|педиатр|хирург|кардиолог|терапевт");
    private static final Pattern LOCATED=term("(?:находится|находился|расположен|был расположен|был) "+
            "(?:в конце|в начале|на [а-яё0-9-]+ этаже|у лифта|рядом с|напротив|около|возле|в здании|в коридоре)");
    private static final Pattern ALREADY=term("кабинет\\p{L}*|офис\\p{L}*|клиник\\p{L}*|при[её]мн\\p{L}*|стоматология|больниц\\p{L}*");
    private static String office(String s,String t,String out){
        MatchResult office=single(OFFICE,s),person=single(WHO,t),location=single(LOCATED,t);
        if(office==null||person==null||location==null||single(CLINICIAN,s)==null||
                location.start()!=person.end()+1||ALREADY.matcher(t).find())return out;
        if(person.start()!=0&&!t.substring(0,person.start()).endsWith(", ")&&!t.substring(0,person.start()).endsWith("что "))return out;
        String owner;
        switch(office.group(1)){
            case "dentist":owner=person.group().equals("зубной врач")?"зубного врача":"стоматолога";break;
            case "doctor":owner=person.group().equals("доктор")?"доктора":"врача";break;
            case "pediatrician":case "paediatrician":owner="педиатра";break;
            case "surgeon":owner="хирурга";break;
            case "cardiologist":owner="кардиолога";break;
            case "therapist":owner="терапевта";break;
            default:return out;
        }
        String expected=person.group().equals("зубной врач")?"зубного врача":person.group()+"а";
        if(!owner.equals(expected))return out;
        String tail=out.substring(person.end());
        if((s.contains("this hallway")||s.contains("this corridor"))&&tail.contains(" конце коридора"))
            tail=tail.replaceFirst(" конце коридора"," конце этого коридора");
        return out.substring(0,person.start())+(person.start()==0?"Кабинет ":"кабинет ")+owner+tail;
    }
}
