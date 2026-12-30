package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recover a change of seat, a route origin or a shared activity in short questions. */
final class Choices412 {
    private Choices412() {}
    private static final Pattern UNSAFE=Pattern.compile(
            "[;\\r\\n\\t:@/\\\\=#{}\\[\\]<>\\x60«»\"“”„‘「」\\p{N}]|[.?!].*\\p{L}|"+
            "(?<!\\p{L})['’]|['’](?!\\p{L})");
    private static final Pattern MOVE=Pattern.compile(
            "^(?:можно(?: ли)?(?: (мне|нам))?|можем (мы)|могу (я)) пересесть за "+
            "(?:(этот|тот|другой|соседний) )?стол(?:ик)?(?: у окна| у стены| в углу| на террасе| у двери| на улице| у камина)? *\\?$");
    private static final Pattern SEAT=Pattern.compile(
            "^(?:may|can|could) (i|we) (sit (?:at|by)|take a seat at) "+
            "(this|that|another|the other|the next|the|a) table(?: (?:by|at|near|next to) the (?:window|wall|door|fireplace)| in the corner| on the terrace| outside)? *\\?$");
    private static final Pattern WALK=Pattern.compile(
            "^how long does it take to walk (from here )?to (?:the )?"+
            "(castle|palace|museum|church|station|train station|hotel|airport|university|beach|park|bridge|library|market|cathedral|hospital|harbor|harbour|lake|river|city center|city centre)( from here)? *\\?$");
    private static final Pattern ROUTE=Pattern.compile(
            "^wie lange dauert es, ((?:bis )?(?:zum|zur|in den|ins|an den) (\\p{L}+)) (zu fuß|zu fuss)( zu gehen)? *\\?$");
    private static final Pattern PREFERENCE=Pattern.compile(
            "^(?:tu préfères|préfères-tu|vous préférez|préférez-vous) (?:qu'on (mange|déjeune|dîne|reste|attende|se retrouve|s'assoie|parte)"+
            "|que nous (mangions|déjeunions|dînions|restions|attendions|nous retrouvions|nous asseyions|partions)) "+
            "([\\p{L}' -]{1,42}) ou ([\\p{L}' -]{1,42}) *\\?$");
    private static final Pattern INFINITIVE=Pattern.compile(
            "^(?:do|would) you prefer (to (eat|have lunch|have dinner|stay|wait|meet|sit|leave) )"+
            "([a-z -]{1,48}) or ([a-z -]{1,48}) *\\?$");
    private static final Pattern FR_COMPLEX=Pattern.compile(
            "(?<!\\p{L})(?:pas|jamais|sans|non|ne|plutôt|vous|nous|je|il|elle|tu|on|ni|seul|seuls|séparément)(?!\\p{L})");
    private static final Pattern EN_COMPLEX=Pattern.compile(
            "(?<!\\p{L})(?:not|never|without|instead|i|we|they|you|he|she|alone|separately)(?!\\p{L})");

    static String correct(String src,String dst,String input,String out){
        boolean move="rus_Cyrl".equals(src)&&"eng_Latn".equals(dst);
        boolean walk="eng_Latn".equals(src)&&"deu_Latn".equals(dst);
        boolean joint="fra_Latn".equals(src)&&"eng_Latn".equals(dst);
        if(!(move||walk||joint)||input.length()>180||out.length()>210||
                UNSAFE.matcher(input).find()||UNSAFE.matcher(out).find())return out;
        String s=input.toLowerCase(Locale.ROOT).replace('’','\''),t=out.toLowerCase(Locale.ROOT).replace('’','\'');
        if(s.length()!=input.length()||t.length()!=out.length())return out;
        if(move)return seat(s,t,out);
        if(walk)return route(s,t,out);
        return activity(s,t,out);
    }
    private static String seat(String s,String t,String out){
        Matcher src=MOVE.matcher(s),dst=SEAT.matcher(t);
        if(!src.matches()||!dst.matches())return out;
        if(("нам".equals(src.group(1))||src.group(2)!=null)&&!dst.group(1).equals("we"))return out;
        if(("мне".equals(src.group(1))||src.group(3)!=null)&&!dst.group(1).equals("i"))return out;
        String det=src.group(4),article=dst.group(3);
        if("тот".equals(det)&&!"that".equals(article)||"этот".equals(det)&&!"this".equals(article))return out;
        return out.substring(0,dst.start(2))+"move to"+out.substring(dst.end(2));
    }
    private static String route(String s,String t,String out){
        Matcher src=WALK.matcher(s),dst=ROUTE.matcher(t);
        if(!src.matches()||!dst.matches()||(src.group(1)==null)==(src.group(3)==null))return out;
        String place;
        switch(src.group(2)){
            case "castle":place="schloss|schloß|burg";break;
            case "palace":place="schloss|schloß|palast";break;
            case "station":case "train station":place="bahnhof|station";break;
            case "church":place="kirche";break;
            case "airport":place="flughafen";break;
            case "university":place="universität";break;
            case "beach":place="strand";break;
            case "bridge":place="brücke";break;
            case "library":place="bibliothek";break;
            case "market":place="markt";break;
            case "cathedral":place="dom|kathedrale";break;
            case "hospital":place="krankenhaus|klinik";break;
            case "harbor":case "harbour":place="hafen";break;
            case "lake":place="see";break;
            case "river":place="fluss|fluß";break;
            case "city center":case "city centre":place="zentrum|stadtzentrum";break;
            default:place=src.group(2);
        }
        if(!dst.group(2).matches(place))return out;
        return out.substring(0,dst.start(1))+"von hier zu Fuß "+out.substring(dst.start(1),dst.end(1))+
                (dst.group(4)==null?" zu gehen":"")+out.substring(dst.end(3));
    }
    private static String activity(String s,String t,String out){
        Matcher src=PREFERENCE.matcher(s),dst=INFINITIVE.matcher(t);
        if(!src.matches()||!dst.matches())return out;
        for(int k=3;k<=4;k++){
            if(FR_COMPLEX.matcher(src.group(k)).find()||EN_COMPLEX.matcher(dst.group(k)).find())return out;
        }
        String action=src.group(1)!=null?src.group(1):src.group(2),verb=dst.group(2);
        switch(action){
            case "mange":case "mangions":if(!verb.equals("eat"))return out;break;
            case "déjeune":case "déjeunions":if(!verb.equals("have lunch"))return out;break;
            case "dîne":case "dînions":if(!verb.equals("have dinner"))return out;break;
            case "reste":case "restions":if(!verb.equals("stay"))return out;break;
            case "attende":case "attendions":if(!verb.equals("wait"))return out;break;
            case "se retrouve":case "nous retrouvions":if(!verb.equals("meet"))return out;break;
            case "s'assoie":case "nous asseyions":if(!verb.equals("sit"))return out;break;
            default:if(!verb.equals("leave"))return out;
        }
        return out.substring(0,dst.start(1))+"that we "+out.substring(dst.start(2));
    }
}
