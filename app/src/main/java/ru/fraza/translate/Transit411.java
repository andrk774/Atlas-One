package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Taking the wrong vehicle is distinct from missing a departure. */
final class Transit411 {
    private Transit411() {}
    private static final Pattern SOURCE=Pattern.compile(
        "^(je me suis|tu t'es|il s'est|elle s'est|on s'est|nous nous sommes|vous vous êtes|ils se sont|elles se sont) "+
        "trompée?s? de (bus|train|métro|tramway|tram|autobus)(?= |[.!?]?$)");
    private static final Pattern TARGET=Pattern.compile(
        "^(i|you|he|she|we|they) (?:have |has )?missed (?:the|my|his|her|our|your|their) "+
        "(bus|train|metro|subway|tram|streetcar)(?= |[.!?]?$)");
    private static final Pattern UNSAFE=Pattern.compile(
        "[;:/@#<>\\r\\n\"“”«»]|[.?!].*\\p{L}|atx46[0-9]+zx|(?<!\\p{L})(?:manqué|raté|missed|wrong|pas|jamais|station|stop|platform|ticket|driver|ride)(?!\\p{L})");
    private static String pronoun(String form){
        switch(form.split(" ",2)[0]){
            case "je":return "i";
            case "tu":case "vous":return "you";
            case "il":return "he";
            case "elle":return "she";
            case "on":case "nous":return "we";
            default:return "they";
        }
    }
    private static boolean same(String fr,String en){
        switch(fr){
            case "métro":return en.equals("metro")||en.equals("subway");
            case "tram":case "tramway":return en.equals("tram")||en.equals("streetcar");
            case "autobus":return en.equals("bus");
            default:return en.equals(fr);
        }
    }
    static String correct(String src,String dst,String input,String out){
        if(!"fra_Latn".equals(src)||!"eng_Latn".equals(dst)||input.length()>210||out.length()>260)return out;
        String fr=input.toLowerCase(Locale.ROOT).replace('’','\''), en=out.toLowerCase(Locale.ROOT);
        Matcher a=SOURCE.matcher(fr),b=TARGET.matcher(en);
        if(!a.find()||!b.find()||en.length()!=out.length()||!pronoun(a.group(1)).equals(b.group(1))||
           !same(a.group(2),b.group(2))||UNSAFE.matcher(fr).find()||UNSAFE.matcher(en.substring(b.end())).find())
            return out;
        return out.substring(0,b.end(1))+" took the wrong "+out.substring(b.start(2));
    }
}
