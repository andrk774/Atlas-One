package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Require both source context and a contradictory rendering. Leave ambiguous
 * multi-action clauses and quoted / protected spans to the decoder. */
final class Instructions410 {
    private Instructions410(){}
    private static Pattern word(String body){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_-])(?:"+body+")(?![\\p{L}\\p{M}\\p{N}_-])");
    }
    private static final Pattern COMPLEX=Pattern.compile(
            "[,;:?!].+|[\\n\\r@/«»\"\\x60<>]|\\.(?=\\s+\\p{L})");
    private static final Pattern DOWN=word("(?:please )?turn (?:down (?:the |your )?(?:heating|heat|radiator)|"+
            "(?:the |your )?(?:heating|heat|radiator) down)");
    private static final Pattern OFF=word("off|stop|not|never|don['’]t|and|or|but|except|before|after|up");
    private static final Pattern HEAT_DE=Pattern.compile(
            "^((?:bitte )?)(schalten sie|schalte|schalt|schaltet|drehen sie|dreh|drehe|dreht) "+
            "((?:die heizung|den heizkörper)(?: (?:im|in|am|auf|für|um) [\\p{L} -]{1,48}?)?) (ab|aus)([.!]?)$");
    private static final Pattern TIGHTEN=word("(?:zieh|ziehe|zieht|ziehen sie) (?:die |diese |eine |alle )?"+
            "(?:schrauben?|muttern?)(?: (?:am|an|im|in|auf|des|der|vom|von) [\\p{L} -]{1,55}?)? nach[.!]?$");
    private static final Pattern FASTENER=word("(?:please )?(pull|draw|drag) (?:the |a |these |all )?(?:screws?|nuts?)");
    private static final Pattern BLOCK=word("no (?:tapes|tape|tapéis|tapen|cubras|cubra|cubran) "+
            "(?:la|las|el|los) (?:salidas?|entradas?|rejillas?|orificios?|conductos?) (?:de|del) (?:aire|ventilación)");
    private static final Pattern TAP=word("(?:do not|don['’]t|never) (tap|tape|hit) "+
            "(?:the |an? )?(?:air (?:outlets?|vents?|intakes?|inlets?|ducts?)|ventilation (?:slots?|grilles?)|vents?)");
    private static final Pattern TOOLS=word("bo[iî]te (?:à|d['’]) ?outils|caisse à outils|trousse à outils");
    private static final Pattern PLIERS=word("les pinces|des pinces|une pince|la pince");
    private static final Pattern CLAMP=word("clamps?");
    private static final Pattern OTHER=word("serre-joints?|[ée]taux?|pince[s]? (?:à|de|pour|en|sur)|crabe|homard|souder|soudage|serrage");
    private static String swap(String text,Matcher m,int group,String term){
        int start=m.start(group);
        if(Character.isUpperCase(text.charAt(start)))term=Character.toUpperCase(term.charAt(0))+term.substring(1);
        return text.substring(0,start)+term+text.substring(m.end(group));
    }
    static String clarify(String src,String dst,String source,String out){
        boolean heating=src.equals("eng_Latn")&&dst.equals("deu_Latn");
        if(!heating&&!(dst.equals("eng_Latn")&&(src.equals("fra_Latn")||
                src.equals("deu_Latn")||src.equals("spa_Latn"))))return out;
        if(source.length()>155||out.length()>190||COMPLEX.matcher(source).find()||
                COMPLEX.matcher(out).find()||Inference48.LITERAL.matcher(source).find()||
                Inference48.LITERAL.matcher(out).find())return out;
        String s=source.toLowerCase(Locale.ROOT),t=out.toLowerCase(Locale.ROOT);
        if(s.length()!=source.length()||t.length()!=out.length())return out;
        if(heating){
            Matcher m=HEAT_DE.matcher(t);
            if(!DOWN.matcher(s).lookingAt()||OFF.matcher(s).find()||!m.matches()||
                    t.contains(" nicht ")||t.contains(" und ")||t.contains(" oder "))return out;
            String verb=m.group(2).endsWith(" sie")?"drehen Sie":m.group(2).endsWith("t")&&
                    !m.group(2).equals("schalt")?"dreht":"drehe";
            if(m.start(2)==0)verb=Character.toUpperCase(verb.charAt(0))+verb.substring(1);
            return out.substring(0,m.start(2))+verb+" "+out.substring(m.start(3),m.end(3))+" herunter"+m.group(5);
        }
        if(src.equals("deu_Latn")&&TIGHTEN.matcher(s).lookingAt()&&!s.contains(" nicht ")&&!s.contains(" und ")){
            Matcher m=FASTENER.matcher(t);
            if(m.lookingAt()&&!t.contains(" out")&&!t.contains(" and ")&&!t.contains(" off")){
                String result=swap(out,m,1,"tighten");
                if(s.contains(" am "))result=result.replaceFirst("(?i)(screws?|nuts?) to the ","$1 on the ");
                return result;
            }
        }
        if(src.equals("spa_Latn")&&BLOCK.matcher(s).lookingAt()&&!s.contains(" y ")&&!s.contains(" ni ")){
            Matcher m=TAP.matcher(t);
            if(m.lookingAt())return swap(out,m,1,"cover");
        }
        if(src.equals("fra_Latn")&&PLIERS.matcher(s).find()&&!t.contains("pliers")&&!t.contains(" and ")){
            if(s.contains("pinces à linge"))return out.replaceFirst("(?i)\\blaundry pads\\b","clothespins");
            if(TOOLS.matcher(s).find()&&!OTHER.matcher(s).find()&&!s.contains(" et ")){
                Matcher m=CLAMP.matcher(t);
                if(m.find()&&!t.substring(0,m.start()).endsWith("a ")){
                    String changed=swap(out,m,0,"pliers");
                    if(!m.find())return changed;
                }
            }
        }
        return out;
    }
}
