package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local corrections for explicit meanings lost in otherwise usable translations.
 * Require compatible phrases on both sides and leave occupied slots untouched. */
final class Cross410 {
    private Cross410(){}

    private static Pattern phrase(String expression){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_-])(?:"+expression+")(?![\\p{L}\\p{M}\\p{N}_-])");
    }
    private static MatchResult only(Pattern pattern,String value){
        Matcher m=pattern.matcher(value);
        if(!m.find())return null;
        MatchResult first=m.toMatchResult();
        return m.find()?null:first;
    }
    private static String replace(String output,int start,int end,String words){
        if(end>start&&Character.isUpperCase(output.charAt(start)))
            words=Character.toUpperCase(words.charAt(0))+words.substring(1);
        return output.substring(0,start)+words+output.substring(end);
    }
    private static final String STOP="(?=[.!?]?$)";
    private static final Pattern UNSAFE=Pattern.compile("[@`{}<>/#=]|[.!?;] +\\p{L}");

    // German bei + personal pronoun identifies the recipient of a delivery.
    private static final Pattern HANDOVER=phrase("(?:paket|päckchen|sendung|brief|umschlag) bei (uns|mir|dir|euch) (?:abgegeben|abgeliefert|hinterlegt)");
    private static final String PARCEL="(?:the|a|my|your|our|his|her|their) (?:parcel|package|shipment|letter|envelope)";
    private static final Pattern DROP=phrase("(?:(?:left|dropped off) "+PARCEL+"|dropped "+PARCEL+" off)"+
            "(?=[.!?]?$|,? (?:because|since|when|while) )");
    private static final Pattern PLACE=phrase("with (?:me|you|us|them|her|him)|at (?:my|our|your|their|his|her) (?:house|place|home)|here");
    private static String recipient(String s,String t,String output){
        MatchResult handover=only(HANDOVER,s);
        if(handover==null||PLACE.matcher(t).find())return output;
        MatchResult drop=only(DROP,t);
        if(drop==null)return output;
        String person=handover.group(1);
        String word=person.equals("uns")?"us":person.equals("mir")?"me":"you";
        return replace(output,drop.end(),drop.end()," with "+word);
    }

    // A business opening or closing on a schedule, not football pressing.
    private static final Pattern CLEANERS=phrase("(?:le|ce|notre|mon) pressing (?:ouvre|ferme|ouvrira|fermera|est ouvert|est fermé) "+
            "(?:plus tôt|plus tard|tôt|tard|à|le|les|demain|aujourd'hui|tous les jours)");
    private static final Pattern PRESS=phrase("(?:the|this|our|my) (press)(?= (?:opens|closes|will open|will close|is open|is closed) "+
            "(?:earlier|later|early|late|at|on|today|tomorrow|every|from)\\b)");
    private static final Pattern GARMENT=phrase("(?:manteau|costume|pantalon|veste|robe|chemise|vêtements) (?:au|du) pressing");
    private static final Pattern SHOP=phrase("(?:at|to|from) the (pressing|press)(?=[.!?]?$| (?:on|today|tomorrow|yesterday|before|after)\\b)");
    // A bare rallonge may also extend a table, a deadline or a budget.
    private static final Pattern EXTENSION=phrase("(?:ma|ta|sa|notre|votre|la|une) rallonge( électrique)?(?=$|[,.!?;]| (?:mais|et|ou) )");
    private static final Pattern CORD=phrase("(?:my|your|our|his|her|the|an) extension(?=$|[,.!?;]| (?:but|and|or) )");
    private static final Pattern ELECTRIC_FR=phrase("chargeur|multiprise|prise électrique");
    private static final Pattern ELECTRIC_EN=phrase("charger|power strip|power outlet|electrical outlet");
    private static final Pattern OTHER=phrase("table|budget|délai|cheveux|logiciel|fichier");
    private static String french(String s,String t,String output){
        if(only(CLEANERS,s)!=null&&!t.contains("dry clean")){
            MatchResult press=only(PRESS,t);
            if(press!=null)return replace(output,press.start(1),press.end(1),"dry cleaner's");
        }
        if(only(GARMENT,s)!=null&&!t.contains("dry clean")){
            MatchResult shop=only(SHOP,t);
            if(shop!=null)return replace(output,shop.start(1),shop.end(1),"dry cleaner's");
        }
        MatchResult extension=only(EXTENSION,s);
        if(extension==null||OTHER.matcher(s).find()||t.contains("cord")||t.contains("lead"))return output;
        if(extension.group(1)==null&&!(ELECTRIC_FR.matcher(s).find()&&ELECTRIC_EN.matcher(t).find()))return output;
        MatchResult cord=only(CORD,t);
        return cord==null?output:replace(output,cord.end(),cord.end()," cord");
    }

    private static final Pattern EVEN=phrase("(?:split|divide|share|divided|shared|splitting|dividing) "+
            "(?:the|our|a) (?:bill|check|cost) (?:evenly|equally|in equal (?:shares|parts))");
    private static final Pattern ACCOUNT=phrase("(?:dividir|dividimos|dividamos|repartir|repartimos|partir|compartir) (?:la cuenta|el cost[oe])"+
            "(?= entre |[.!?]?$)");
    private static final Pattern EXCEPTION=phrase("not|never|don['’]t|without|rather|instead|except|unevenly|unequally");
    private static final Pattern SHARE=phrase("no|nunca|sin|(?:des)?igual(?:es|mente)?|equitativ\\p{L}*|partes|medias|mitad|mitades|cada|proporcional\\p{L}*|por persona");
    private static final Pattern DOORBELL=phrase("(?:ring|rings|rang|ringing|rung) the doorbell"+
            "(?=[,.!?]?$|, | (?:again|twice|once|before|after|when|at|and)\\b)");
    private static final Pattern BELL=phrase("(?:(?:alguien|nadie|ella|él|usted) (suena)|(?:toca|tocan|tocar|tocó|tocaron|tocado|tocando|toco|tocas)) "+
            "(la campana)(?=[,.!?]?$|, | (?:otra vez|dos veces|una vez|antes|después|cuando|a las|y)\\b)");
    private static final Pattern OTHER_BELL=phrase("bell|bells|doorbells|chime|church|campanas|iglesia|timbre");
    private static final Pattern METHOD=phrase("with|using|sponge|towel|tissue|cloth|rag|brush|con|esponja|toalla|papel|paño|trapo|cepillo");
    private static final Pattern WIPE=phrase("give (?:the|my|our|your|his|her|their) "+
            "(?:suitcase|table|desk|counter|mirror|window|tray|shelf) a (?:quick|brief) wipe"+STOP);
    private static final Pattern CLEAN=phrase("(limpiar) (?:mi|tu|su|nuestr[oa]|la|el) "+
            "(?:maleta|mesa|escritorio|encimera|mostrador|espejo|ventana|bandeja|estante) "+
            "(?:rápidamente|rápido|deprisa|un momento)"+STOP);
    private static String spanish(String s,String t,String output){
        if(only(EVEN,s)!=null&&!EXCEPTION.matcher(s).find()&&!SHARE.matcher(t).find()){
            MatchResult account=only(ACCOUNT,t);
            if(account!=null)return replace(output,account.end(),account.end()," a partes iguales");
        }
        if(only(DOORBELL,s)!=null&&!OTHER_BELL.matcher(s).find()&&!OTHER_BELL.matcher(t).find()){
            MatchResult bell=only(BELL,t);
            if(bell!=null){
                if(bell.group(1)!=null)return replace(output,bell.start(1),bell.end(),"toca el timbre");
                return replace(output,bell.start(2),bell.end(2),"el timbre");
            }
        }
        if(only(WIPE,s)!=null&&!METHOD.matcher(s).find()&&!METHOD.matcher(t).find()){
            MatchResult clean=only(CLEAN,t);
            if(clean!=null)return replace(output,clean.start(1),clean.end(1),"pasar un paño por");
        }
        return output;
    }

    static String clarify(String src,String dst,String text,String translated){
        boolean german="deu_Latn".equals(src)&&"eng_Latn".equals(dst);
        boolean french="fra_Latn".equals(src)&&"eng_Latn".equals(dst);
        boolean spanish="eng_Latn".equals(src)&&"spa_Latn".equals(dst);
        if(!(german||french||spanish)||text.length()>220||translated.length()>320||
                UNSAFE.matcher(text).find()||UNSAFE.matcher(translated).find()||
                Inference48.LITERAL.matcher(text).find()||Inference48.LITERAL.matcher(translated).find())return translated;
        String s=text.toLowerCase(Locale.ROOT),t=translated.toLowerCase(Locale.ROOT);
        if(s.length()!=text.length()||t.length()!=translated.length())return translated;
        if(german)return recipient(s,t,translated);
        if(french)return french(s,t,translated);
        return spanish(s,t,translated);
    }
}
