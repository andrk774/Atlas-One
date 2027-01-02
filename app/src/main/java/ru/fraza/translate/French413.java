package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local repairs for condensation on glass and matching spoken clock times. */
final class French413 {
    private French413() {}
    private static final String EN="eng_Latn",FR="fra_Latn";
    private static final Pattern SKIP=Pattern.compile(
            "[;\\r\\n\\t@/\\\\=#{}\\[\\]<>\\x60«»\"“”„‘「」]|[.?!].*\\p{L}|(?<!\\p{L})['’]|['’](?!\\p{L})");
    private static final String START="(?<![\\p{L}\\p{M}\\p{N}_-])";

    // Only intransitive fogging. In particular "brouiller la vue" takes an object.
    private static final Pattern FOG=Pattern.compile(START+
            "((?:eye|sun)?glasses|spectacles|goggles|lenses|mirrors?|windows?|windscreens?|windshields?|visors?) "+
            "(?:fogs?|(?:keeps?|are|is) fogging) up"+
            "(?= *[.?!]?$| (?:when|whenever|while|if|because|after|before|in|on|during|outside|indoors|again|every (?:day|morning|night|time))\\b)");
    private static final Pattern BLUR=Pattern.compile(START+
            "(lunettes|lentilles|verres|miroirs?|vitres?|fenêtres?|pare-brises?|visières?) "+
            "(?:(?:ne cesse(?:nt)? de |n'arrête(?:nt)? pas de |continue(?:nt)? (?:de|à) )((?:se )?brouiller|s'obscurcir|s'estomper|s'embou(?:voir|iller)|s'enfoncer)"+
            "|((?:se )?brouille(?:nt)?|s'estompe(?:nt)?|(?:est|sont) brouillée?s?))"+
            "(?= *[.?!]?$| (?:quand|lorsque|si|parce|après|avant|en|au|à|dans|sur|sous|pendant|dehors|encore|chaque (?:jour|matin|nuit|fois))(?![\\p{L}\\p{M}\\p{N}_])| lorsqu')");
    private static boolean sameSurface(String en,String fr){
        switch(en){
            case "glasses":case "sunglasses":case "eyeglasses":case "spectacles":case "goggles":
                return fr.equals("lunettes");
            case "lenses":return fr.equals("lentilles")||fr.equals("verres");
            case "mirror":case "mirrors":return fr.startsWith("miroir");
            case "window":case "windows":return fr.startsWith("vitre")||fr.startsWith("fenêtre");
            case "visor":case "visors":return fr.startsWith("visière");
            default:return fr.startsWith("pare-brise");
        }
    }
    private static String condensation(String s,String t,String out){
        Matcher fog=FOG.matcher(s),blur=BLUR.matcher(t);
        if(!fog.find()||!blur.find()||!sameSurface(fog.group(1),blur.group(1)))return out;
        int verb=blur.group(2)!=null?2:3;
        String stem=out.indexOf('’')<0?"s'embu":"s’embu";
        String ending=verb==2?"er":blur.group(3).endsWith("nt")||blur.group(3).startsWith("sont ")?"ent":"e";
        int start=blur.start(verb),end=blur.end(verb);
        if(fog.find()||blur.find())return out;
        return out.substring(0,start)+stem+ending+out.substring(end);
    }

    // The digit guard treats e.g. an English "6: 00" as invented if the source
    // spells out the hour. Only re-spell a matching, isolated whole clock hour.
    private static final String[] FR_HOUR={"une","deux","trois","quatre","cinq","six","sept","huit","neuf","dix","onze","douze"};
    private static final String[] EN_HOUR={"one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve"};
    private static final String END="\\p{Zs}*+[.!?]?$";
    private static final Pattern CLOCK=Pattern.compile("(?<!\\P{Zs})(à|vers)\\p{Zs}++("+String.join("|",FR_HOUR)+")\\p{Zs}++(heures?)"+END);
    private static final Pattern TIME=Pattern.compile("(?<!\\P{Zs})(at|around|about|approximately)\\p{Zs}++"+
            "(0?[1-9]|1[0-2])(?:(\\p{Zs}*+:\\p{Zs}*+00)|\\p{Zs}++o'clock)?"+END);
    private static final Pattern FR_OTHER=Pattern.compile("\\p{N}|\\b(?:midi|minuit|heures?|minutes?|demie?|quart|entre|ou|"+
            String.join("|",FR_HOUR)+")\\b");
    private static final Pattern EN_OTHER=Pattern.compile("\\p{N}|\\b(?:noon|midnight|hours?|minutes?|half|quarter|between|or|"+
            String.join("|",EN_HOUR)+")\\b");

    private static String clock(String s,String t,String out){
        Matcher from=CLOCK.matcher(s),to=TIME.matcher(t);
        if(!from.find()||!to.find()||from.group(1).equals("à")!=to.group(1).equals("at")||
                FR_OTHER.matcher(s.substring(0,from.start())).find()||
                EN_OTHER.matcher(t.substring(0,to.start())).find())return out;
        int hour=Integer.parseInt(to.group(2));
        if(!FR_HOUR[hour-1].equals(from.group(2))||(hour==1)!=from.group(3).equals("heure"))return out;
        int end=to.group(3)==null?to.end(2):to.end(3);
        String corrected=out.substring(0,to.start(2))+EN_HOUR[hour-1]+out.substring(end);
        // Normalize the colloquial question only for an explicit second-person request.
        if(s.startsWith("tu veux que je ")&&s.endsWith("?")&&out.startsWith("You want me to ")&&out.endsWith("?")
                &&s.indexOf(',')<0&&out.indexOf(',')<0)return "Do you"+corrected.substring(3);
        return corrected;
    }

    static String correct(String src,String dst,String input,String out){
        boolean fr=FR.equals(src)&&EN.equals(dst);
        if(!(fr||EN.equals(src)&&FR.equals(dst))||input.length()>180||out.length()>220||
                SKIP.matcher(input).find()||SKIP.matcher(out).find())return out;
        String s=input.toLowerCase(Locale.ROOT),t=out.toLowerCase(Locale.ROOT).replace('’','\'');
        if(t.length()!=out.length())return out;
        return fr?clock(s,t,out):condensation(s,t,out);
    }
}
