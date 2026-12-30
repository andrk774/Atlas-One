package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repair a lost quantifier, a clothing idiom or the mood of a joint suggestion.
 * Use both sides of a single clause and retain the model's nouns and modifiers. */
final class Usage412 {
    private Usage412() {}

    private static final Pattern QUANTITY=Pattern.compile(
            "(?:(?:do (?:we|they|you)|we|they|you) have|is there|are there|there (?:is|are)) "+
            "enough (chairs|seats|plates|tickets|glasses|cups|food|water|room|space) "+
            "for (?:everyone|everybody)(?: (tonight|this evening|today|tomorrow|tomorrow evening))?[.?!]?");
    private static final String WHEN="(heute abend|heute|morgen abend|morgen)";
    private static final Pattern SUPPLY=Pattern.compile(
            "(?:haben wir|haben sie|habt ihr|wir haben|sie haben|ihr habt|gibt es|es gibt) "+
            "(?:"+WHEN+" )?((?:genug|genügend) (stühle|sitzplätze|plätze|teller|karten|tickets|"+
            "eintrittskarten|gläser|tassen|essen|wasser|platz))(?:(?: für)? "+WHEN+")?[.?!]?");
    private static boolean equivalent(String en,String de){
        switch(en){
            case "chairs":return de.equals("stühle");
            case "seats":return de.equals("sitzplätze")||de.equals("plätze");
            case "plates":return de.equals("teller");
            case "tickets":return de.equals("karten")||de.equals("tickets")||de.equals("eintrittskarten");
            case "glasses":return de.equals("gläser");
            case "cups":return de.equals("tassen");
            case "food":return de.equals("essen");
            case "water":return de.equals("wasser");
            default:return de.equals("platz");
        }
    }
    private static String audience(String s,String t,String out){
        Matcher a=QUANTITY.matcher(s), b=SUPPLY.matcher(t);
        if(!a.matches()||!b.matches()||!equivalent(a.group(1),b.group(3)))return out;
        if(b.group(1)!=null&&b.group(4)!=null)return out;
        String when=b.group(1)!=null?b.group(1):b.group(4);
        String expected=a.group(2);
        if(expected!=null){
            switch(expected){
                case "tonight":case "this evening":expected="heute abend";break;
                case "today":expected="heute";break;
                case "tomorrow":expected="morgen";break;
                default:expected="morgen abend";
            }
        }
        if(when==null ? expected!=null : !when.equals(expected))return out;
        // Move a trailing time before genug to avoid doubling "für".
        String moved=b.group(4)==null?"":out.substring(b.start(4),b.end(4))+" ";
        return out.substring(0,b.start(2))+moved+out.substring(b.start(2),b.end(2))+
                " für alle"+out.substring(b.group(4)==null?b.end(2):b.end(4));
    }

    private static final Pattern FIT=Pattern.compile(
            "(?:the|a|this|that|those|these|my|your|her|his) (?:[a-z-]+ ){0,2}"+
            "(?:jackets?|coats?|dress|dresses|suits?|shirts?|t-shirts?|skirts?|sweaters?|shoes|boots|jeans|trousers|pants) "+
            "fits? (me|you|him|her|us|them)(?: (?:well|perfectly|nicely|(?:better|worse)(?: than [a-z -]+)?))?[.!]?");
    private static final Pattern GARMENT=Pattern.compile(
            "(?:el|la|los|las|este|estas?|estos|ese|esas?|esos|mi|mis|tu|tus|sus?|un|una) "+
            "(?:chaquetas?|abrigos?|vestidos?|trajes?|camisas?|camisetas?|faldas?|suéteres|suéter|zapatos|botas|vaqueros|pantalones) "+
            "(?:[a-záéíóúüñ-]+ ){0,2}(me|te|le|nos|os|les) (encajan?)"+
            "(?: (?:bien|muy bien|perfectamente|(?:mejor|peor)(?: que [a-záéíóúüñ -]+)?))?[.!]?");
    private static boolean recipient(String en,String es){
        switch(en){
            case "me":return es.equals("me");
            case "us":return es.equals("nos");
            case "you":return es.equals("te")||es.equals("os")||es.equals("le")||es.equals("les");
            case "them":return es.equals("les");
            default:return es.equals("le");
        }
    }
    private static final Pattern ASK=Pattern.compile(
            "let's ask (?:(?:the|our|your|my) (?:waiters?|waitress(?:es)?|servers?|staff|bartender|"+
            "neighbou?rs?|manager|teacher|driver|receptionist|host|cashier) |(?:him|her|them) )?for [a-z0-9 -]+[.!]?");
    private static final Pattern REQUEST=Pattern.compile(
            "¡?(?:(le|les) )?pedimos ((?:[a-záéíóúüñ0-9-]+ )*[a-záéíóúüñ0-9-]+)[.!]?");
    private static final Pattern PERSON=Pattern.compile(
            "(?:al (?:camarero|mesero|mozo|profesor|conductor|vecino)|"+
            "a la (?:camarera|mesera|moza|profesora|conductora|vecina)|(?:al|a la) (?:recepcionista|gerente))(?!\\p{L})");
    private static final Pattern MULTIPLE=Pattern.compile(
            "(?<!\\p{L})(?:and|but|instead|not|y|pero|no|nunca|ayer|ya|entonces|atx46[0-9]+zx)(?!\\p{L})");
    static String correct(String src,String dst,String input,String out){
        if(!"eng_Latn".equals(src)||!("deu_Latn".equals(dst)||"spa_Latn".equals(dst))||
                input.length()>160||out.length()>190)return out;
        String s=input.toLowerCase(Locale.ROOT).replace('’','\''),t=out.toLowerCase(Locale.ROOT);
        if(t.length()!=out.length())return out;
        if("deu_Latn".equals(dst))return audience(s,t,out);
        if(MULTIPLE.matcher(s).find()||MULTIPLE.matcher(t).find())return out;
        Matcher fit=FIT.matcher(s), garment=GARMENT.matcher(t);
        if(fit.matches()&&garment.matches()&&recipient(fit.group(1),garment.group(1))){
            return out.substring(0,garment.start(2))+(garment.group(2).endsWith("n")?"quedan":"queda")+
                    out.substring(garment.end(2));
        }
        Matcher request=REQUEST.matcher(t);
        if(!ASK.matcher(s).matches()||!request.matches())return out;
        if(request.group(2).contains("pedimos"))return out;
        String pronoun=request.group(1);
        if(pronoun==null&&PERSON.matcher(request.group(2)).lookingAt())pronoun="le";
        return (out.startsWith("¡")?"¡":"")+(pronoun==null?"Pidamos":"Pidámos"+pronoun)+" "+
                out.substring(request.start(2));
    }
}
