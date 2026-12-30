package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Attach location to the thing watered, retain an existential head noun,
 * and distinguish recurring night-time noise from an evening routine. */
final class Place412 {
    private Place412() {}

    private static final Pattern SKIP=Pattern.compile(
            "[;:/@#<>\\r\\n\"“”«»{}=\\x60]|[.!?].*\\p{L}|ATX46[0-9]+ZX");
    private static final Pattern WATER=Pattern.compile(
            "(?:(?:could|would|can|will) you )?(?:please )?water (?:the |my |our )?"+
            "(?:plants|flowers|herbs|roses|tomatoes) on (the|my|our|your) balcony"+
            "(?:[,.!?]?|,? (?:please|today|tomorrow|while .+|every day)[.!?]?)");
    private static final Pattern BALCONY=Pattern.compile(
            "(?<!\\p{L})(?:полить|поливать|полей|полейте|поливай|поливайте) "+
            "(?:(?:мои|наши) )?(?:растения|цветы|травы|розы|помидоры|томаты) на "+
            "((?:(мой|наш|твой|ваш) )?(балкон))(?=[.!?]?$|, | (?:пока|сегодня|завтра|каждый день))");
    private static final Pattern NEARBY=Pattern.compile(
            "is there a (?:place|spot) (?:nearby|near here|around here|close by) "+
            "where (?:i|we|you) (?:can|could) [a-z0-9 -]+\\??");
    private static final Pattern MISSING=Pattern.compile(
            "^((?:есть ли|есть) )(?:где-нибудь |где-то )?(рядом|поблизости|неподалёку|неподалеку), "+
            "где (?:(?:я|мы|вы|ты) (?:могу|можем|можете|можешь)|можно) ");
    private static final Pattern NIGHT=Pattern.compile(
            "(?<!\\p{L})(?:barks?|howls?|meows?|snores?|cries|cry|wakes? (?:me |us )?up|"+
            "makes? (?:a )?noise|keeps? (?:me|us) awake) (?:every|each) night[.!?]?");
    private static final Pattern SOIR=Pattern.compile(
            "(?<!\\p{L})(?:aboie(?:nt)?|hurle(?:nt)?|miaule(?:nt)?|ronfle(?:nt)?|pleure(?:nt)?|"+
            "réveille(?:nt)?|fait du bruit|font du bruit|empêche(?:nt)? de dormir) "+
            "(tous les soirs|chaque soir)([.!?]?)");
    private static final Pattern OTHER_TIME=Pattern.compile(
            "(?<!\\p{L})(?:evenings?|tonight|mornings?|weekends?|last night|soirée?s?|nuits?|matins?)(?!\\p{L})");

    static String correct(String src,String dst,String input,String out){
        if(!"eng_Latn".equals(src)||!("rus_Cyrl".equals(dst)||"fra_Latn".equals(dst))||
            input.length()>180||out.length()>210||SKIP.matcher(input).find()||SKIP.matcher(out).find())return out;
        String s=input.toLowerCase(Locale.ROOT), t=out.toLowerCase(Locale.ROOT);
        if(t.length()!=out.length())return out;
        if("fra_Latn".equals(dst)){
            Matcher n=NIGHT.matcher(s),m=SOIR.matcher(t);
            if(!n.find()||n.end()!=s.length()||!m.find()||m.end()!=t.length()||
                    OTHER_TIME.matcher(s).find()||OTHER_TIME.matcher(t.substring(0,m.start())).find())return out;
            return out.substring(0,m.start(1))+(m.group(1).startsWith("chaque")?"chaque nuit":"toutes les nuits")+m.group(2);
        }
        Matcher nearby=MISSING.matcher(t);
        if(NEARBY.matcher(s).matches()&&nearby.find()&&t.endsWith("?")){
            return out.substring(0,nearby.end(1))+nearby.group(2)+" место"+out.substring(nearby.end(2));
        }
        Matcher water=WATER.matcher(s),location=BALCONY.matcher(t);
        if(!water.matches()||!location.find()||t.indexOf("балкон")!=location.start(3)||
                t.indexOf("балкон",location.end())!=-1)return out;
        String p=location.group(2),owner=water.group(1),form="";
        if(p==null){if(!"the".equals(owner))return out;}
        else if("my".equals(owner)&&"мой".equals(p))form="моём ";
        else if("our".equals(owner)&&"наш".equals(p))form="нашем ";
        else if("your".equals(owner)&&"ваш".equals(p))form="вашем ";
        else if("your".equals(owner)&&"твой".equals(p))form="твоём ";
        else return out;
        return out.substring(0,location.start(1))+form+"балконе"+out.substring(location.end());
    }
}
