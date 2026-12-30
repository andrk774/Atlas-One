package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Preserve information explicitly present or absent in short Russian requests. */
final class Precision411 {
    private Precision411(){}
    private static Pattern term(String body){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_-])(?:"+body+")(?![\\p{L}\\p{M}\\p{N}_-])");
    }
    private static MatchResult one(Pattern p,String s){
        Matcher m=p.matcher(s);
        if(!m.find())return null;
        MatchResult match=m.toMatchResult();
        return m.find()?null:match;
    }

    private static final Pattern LITERAL=Pattern.compile(
            "[\\p{N}\\r\\n\\t;:@#=/{}<>\\x60«»„“”‘「」\"\\\\]|[.!?].*\\p{L}|(?<!\\p{L})['’]|['’](?!\\p{L})");
    private static final Pattern AMBIGUOUS=term("не|нет|вместо|раньше|позже|или|либо|ни|без|кроме|до|после|между|"+
            "полночь|полдень|никогда|not|never|no|without|or|instead|between|except|[a-z]+n't");
    static String correct(String src,String dst,String input,String out){
        if(!"rus_Cyrl".equals(src)||!"eng_Latn".equals(dst)||input.length()>190||out.length()>240||
                LITERAL.matcher(input).find()||LITERAL.matcher(out).find())return out;
        String s=input.toLowerCase(Locale.ROOT).replace('ё','е');
        String t=out.toLowerCase(Locale.ROOT).replace('’','\'');
        if(s.length()!=input.length()||t.length()!=out.length()||AMBIGUOUS.matcher(s).find()||
                AMBIGUOUS.matcher(t).find())return out;
        if(s.contains("ребен")&&t.contains("baby"))return child(s,t,out);
        return clock(s,t,out);
    }

    // No digits are injected. A bare English number must end a clause to be eligible.
    private static final String[] RU={"один","два","три","четыре","пять","шесть","семь","восемь","девять",
            "десять","одиннадцать","двенадцать"};
    private static final String HOUR=String.join("|",RU);
    private static final String[] EN={"one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve"};
    private static final String NUMBER=String.join("|",EN);
    private static final Pattern TIME_RU=term("в (?:("+HOUR+")(?: (час|часа|часов))?|час) (утра|дня|вечера|ночи)");
    private static final Pattern COUNT_RU=term("в (?:"+HOUR+"|час)");
    private static final Pattern COUNT_EN=term("at (?:"+NUMBER+")");
    private static final Pattern SPECIFIED=term("a\\.?m|p\\.?m|morning|evening|afternoon|night|noon|midnight|"+
            "tonight|dawn|dusk|quarter|half|minutes?|часов? спустя|минут\\p{L}*|полчаса");
    private static final Pattern TIME_EN=term("at (("+NUMBER+")(?: o'clock)?)(?=[.!?,]?$|, | (?:on|every|each|today|tomorrow|yesterday)\\b)");
    private static String clock(String s,String t,String out){
        MatchResult source=one(TIME_RU,s),target=one(TIME_EN,t);
        if(source==null||target==null||one(COUNT_RU,s)==null||one(COUNT_EN,t)==null||
                SPECIFIED.matcher(s).find()||SPECIFIED.matcher(t).find())return out;
        int hour=1;
        if(source.group(1)!=null){
            while(hour<=12&&!RU[hour-1].equals(source.group(1)))hour++;
            if(hour>12)return out;
            String form=hour==1?"час":hour<5?"часа":"часов";
            if(source.group(2)!=null&&!form.equals(source.group(2)))return out;
        }
        String english=EN[hour-1];
        if(!english.equals(target.group(2)))return out;
        String corrected;
        switch(source.group(3)){
            case "утра":
                if(hour<3||hour>11)return out;
                corrected=english+" in the morning";break;
            case "дня":
                if(hour>5&&hour!=12)return out;
                corrected=hour==12?"noon":english+" in the afternoon";break;
            case "вечера":
                if(hour<4||hour>11)return out;
                corrected=english+" in the evening";break;
            case "ночи":
                if(hour>4&&hour<10)return out;
                corrected=hour==12?"midnight":hour<=4?english+" in the morning":english+" at night";break;
            default:return out;
        }
        return out.substring(0,target.start(1))+corrected+out.substring(target.end(1));
    }

    // A matching human beneficiary must be the head noun. A baby blanket, for example,
    // describes a type of blanket and need not imply the age of the recipient.
    private static final Pattern FAMILY=term("ребен\\p{L}*|дети|детей|детям|младен\\p{L}*|малыш\\p{L}*|доч\\p{L}*|сын\\p{L}*");
    private static final Pattern INFANCY=term("(?:новорожден|грудн|крох|подгузник|памперс|коляск|соск|молочн|"+
            "пелен|бутылоч|люльк|месяц|груднич|маленьк|роддом|пустышк)\\p{L}*|diapers?|infants?|newborns?|stroller|months?|young|little");
    private static final Pattern FOR_CHILD=term("для (?:(?:моего|вашего|нашего|своего|этого|их|его|ее) )?"+
            "ребенка(?=[.!?,]?$|, | (?:пожалуйста|сегодня|завтра|тоже|нужно|это)(?!\\p{L}))");
    private static final Pattern FOR_BABY=term("for (?:the|a|my|our|your|his|her|their|this) "+
            "(baby)(?=[.!?,]?$|, | (?:please|today|tomorrow|too)\\b)");
    private static final Pattern GIVE=term("^(?:дай|дайте|принеси|принесите|покажи|покажите) ребенку");
    private static final Pattern RECIPIENT=term("^(?:please )?(?:give|bring|show) (?:the|a) (baby)"+
            "(?= (?:a|an|the|some|this|that|these|those)\\b)");
    private static final Pattern PERSON=term("baby|babies|child|children|kid|kids|infant|boy|girl");
    private static String child(String s,String t,String out){
        if(one(FAMILY,s)==null||one(PERSON,t)==null||INFANCY.matcher(s).find()||INFANCY.matcher(t).find())return out;
        MatchResult target;
        if(one(FOR_CHILD,s)!=null)target=one(FOR_BABY,t);
        else if(GIVE.matcher(s).find())target=one(RECIPIENT,t);
        else return out;
        if(target==null)return out;
        return out.substring(0,target.start(1))+"child"+out.substring(target.end(1));
    }
}
