package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Sentence-level checks for the CPU translator. No network or user text retained. */
final class Meaning494 {
    private Meaning494() {}
    private static final String EN="eng_Latn", RU="rus_Cyrl";
    private static final Pattern MERIDIEM=Pattern.compile(
        "(?i)(?<![\\p{L}\\p{N}:])(0?[1-9]|1[012]):([0-5][0-9])\\p{Z}*([ap])\\.?m(\\.?)(?![\\p{L}\\p{N}])");
    // Normalize explicit 12-hour clocks before sentence detection can split at p.m.
    // Leave bare values (especially zero, codes and times without minutes) untouched.
    static String clocks(String input){
        if(input.indexOf(':')<0)return input;
        Matcher m=MERIDIEM.matcher(input);
        if(!m.find())return input;
        StringBuffer out=new StringBuffer();
        do{
            int hour=Integer.parseInt(m.group(1))%12+(m.group(3).equalsIgnoreCase("p")?12:0);
            String dot=m.group(4);
            if(!dot.isEmpty()&&m.end()<input.length()){
                int next=m.end();
                while(next<input.length()&&Character.isSpaceChar(input.charAt(next)))next++;
                if(next<input.length()&&!Character.isUpperCase(input.charAt(next)))dot="";
            }
            m.appendReplacement(out,(hour<10?"0":"")+hour+":"+m.group(2)+dot);
        }while(m.find());
        m.appendTail(out);
        return out.toString();
    }
    private static Pattern terms(String words){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_])(?:"+words+")(?![\\p{L}\\p{M}\\p{N}_])");
    }
    private static final Pattern EN_NEG=terms("not|no|none|never|neither|nor|nothing|nobody|nowhere|without|cannot|[a-z]+n['’]t");
    private static final Pattern RU_NEG=terms("не|нет|без|ни|никак|никак[а-яё]+|никогда|никто|никому|ничего|ничто|нигде|нельзя|невозможно|отсутствует|запрещено");
    private static final Pattern ES_NEG=terms("no|nunca|jamás|nadie|nada|sin|ningun[ao]?|ningún|ni|tampoco");
    private static final Pattern FR_NEG=terms("pas|jamais|sans|aucun[e]?|ni|rien|ne|n['’]|non");
    private static final Pattern DE_NEG=terms("nicht|kein(?:e|en|es|em|er)?|nie|niemals|niemand|nichts|ohne|nein");
    private static final Pattern PT_NEG=terms("não|nem|nunca|ninguém|nada|jamais|sem|nenhum[a]?");
    private static final Pattern IT_NEG=terms("non|mai|nessun[ao]?|senza|niente|nulla|no");
    private static Pattern negative(String lang){
        switch(lang){
            case EN:return EN_NEG;
            case RU:return RU_NEG;
            case "spa_Latn":return ES_NEG;
            case "fra_Latn":return FR_NEG;
            case "deu_Latn":return DE_NEG;
            case "por_Latn":return PT_NEG;
            case "ita_Latn":return IT_NEG;
            default:return null;
        }
    }
    // Only reject an omitted marker for direct, explicit prohibitions. Ordinary negative
    // statements can legitimately use a positive synonym in the target language.
    private static final Pattern EN_BAN=Pattern.compile(
        "^(?:please[, ]+)?(?:do not|don['’]t|you (?:must not|mustn['’]t)|never) (?!forget\\b|fail\\b|mind\\b|give up\\b|worry\\b|stop\\b|be (?:afraid|late)\\b)[a-z]+\\b");
    private static final Pattern RU_BAN=Pattern.compile(
        "^(?:пожалуйста[, ]+)?(?:не (?:откры|закры|приним|отправ|плат|трога|вход|звон|заход|покуп|прода|выключ|включ|нажим|переход|превыш|ввод|передава|использ|смешива|удаля|оставля|пей|кур)[а-яё]*|нельзя|запрещено)(?![\\p{L}\\p{M}])");
    private static final Pattern EN_ALT=terms("avoid|forbidden|prohibited|forbid|refrain|stop|keep|unable|impossible");
    private static final Pattern RU_ALT=terms("избегай(?:те)?|воздержись|воздержитесь|прекратите|остерегай(?:ся|тесь)|запрещается|противопоказано|оставьте|сохраняйте");
    // If both sides express the same action, a changed polarity is not a synonym.
    private static final Pattern[][] ACTIONS={
        {terms("know|knows|knew|known"),terms("знаю|знает|знаешь|знаем|знаете|знают|знал[аи]?")},
        {terms("bought|buy|buys"),terms("купил[аи]?|куплю|купит|покупа\\p{L}*")},
        {terms("sell|sells|sold"),terms("продал[аи]?|продам|прода[еёю]\\p{L}*")},
        {terms("receiv(?:ed|e|es)"),terms("получил[аи]?|получа\\p{L}*")},
        {terms("includ(?:e|ed|es)"),terms("включ[аеё]\\p{L}*|входит|входят")},
        {terms("paid|pay|pays"),terms("оплатил[аи]?|заплатил[аи]?|платил[аи]?|оплачен[оаы]?")},
        {terms("(?:allow|permit)(?:s|ted|ed)?"),terms("разреш[еёа]\\p{L}*")}
    };
    private static final Pattern INDIRECT=terms("only|unless|except|hardly|forbidden|avoid|nobody|without|nothing|nor|только|кроме|никто|без|нельзя|запрещено");
    private static boolean sameAction(String en,String ru){
        if(INDIRECT.matcher(en).find()||INDIRECT.matcher(ru).find()||en.indexOf(',')>=0||ru.indexOf(',')>=0)return false;
        for(Pattern[] action:ACTIONS)if(action[0].matcher(en).find()&&action[1].matcher(ru).find())return true;
        return false;
    }
    // Each row describes two opposite concepts. Refuse only an unambiguous reversal.
    private static final Pattern[][] PAIRS={
        pair("buy|buys|buying|bought","sell|sells|selling|sold","куп(?:и|ил|лю|ит|ят|ит[ье])\\p{L}*|покупа\\p{L}*","прода(?:й|ж|е|ё|л|т|ю|ва|м)\\p{L}*"),
        pair("to the left|on (?:your |the )?left|turn left","to the right|on (?:your |the )?right|turn right","слева|налево|влево|лево","справа|направо|вправо|право"),
        pair("younger","older","младше|моложе","старше"),
        pair("less than|fewer than","more than","меньше|менее","больше|более"),
        pair("increas(?:e|es|ing|ed)|ris(?:e|es|ing)","decreas(?:e|es|ing|ed)|fell|devalued","увелич\\p{L}*|вырос\\p{L}*|повыс\\p{L}*","уменьш\\p{L}*|пониз\\p{L}*|сниз\\p{L}*|упал\\p{L}*")
    };
    private static Pattern[] pair(String a,String b,String c,String d){
        return new Pattern[]{terms(a),terms(b),terms(c),terms(d)};
    }
    private static int direction(Pattern[] pair,int first,String text){
        return (pair[first].matcher(text).find()?1:0)-(pair[first+1].matcher(text).find()?1:0);
    }
    private static final Pattern POSTAL=terms("parcel");
    private static final Pattern DELIVERY=terms("weigh\\p{L}*|kg|grams?|kilograms?|lbs?|pounds?|deliver\\p{L}*|sent|send\\p{L}*|post\\p{L}*|ship\\p{L}*|pickup|collect\\p{L}*|arriv\\p{L}*|tracking|courier|mail\\p{L}*|drop off|pick up|receive\\p{L}*");
    private static final Pattern OTHER=terms("land|plot|estate|acres?|property|field|soil|ground|data|air|package|packet|floor\\p{L}*|parquet|bag");
    private static boolean shipment(String text){
        return POSTAL.matcher(text).find()&&DELIVERY.matcher(text).find()&&!OTHER.matcher(text).find();
    }
    private static final Pattern FLOOR=terms("паркет\\p{L}*");
    private static final Pattern SUBJECT=Pattern.compile("^(?:Пакет|Паркет) ((?:уже |скоро )?)(был |будет )?"+
        "(весит|прибыл|доставлен|отправлен|получен|находится|приш[её]л|готов|должен)(?!\\p{L})");
    private static final Pattern OBJECT=Pattern.compile("(?iu)(?<!\\p{L})(отправ\\p{L}*|пришл\\p{L}*|достав\\p{L}*|забра\\p{L}*|забер\\p{L}*|пошл\\p{L}*|получить|отправить) (?:пакет|пакету|паркет)(?!\\p{L})");
    private static final Pattern STATIC_SIDE=Pattern.compile("(?iu) (?:на)?(лево|право)(?=[.!?]?$)");
    private static final Pattern LOCATION=terms("(?:is|are|was|were) on (?:the |your )?(?:left|right)");
    static String clarify(String from,String to,String input,String output){
        if(RU.equals(from)&&EN.equals(to))return Context494.english(input.toLowerCase(Locale.ROOT),output);
        if(!EN.equals(from)||!RU.equals(to))return output;
        String text=input.toLowerCase(Locale.ROOT);
        output=Context494.russian(text,output);
        if(shipment(text)){
            // Use gender agreement for a single delivery subject, never for land or a data packet.
            Matcher subject=SUBJECT.matcher(output);
            if(subject.find()){
                String verb=subject.group(3);
                switch(verb){
                    case "весит":case "находится":break;
                    case "пришел":case "пришёл":verb="пришла";break;
                    case "должен":verb="должна";break;
                    default:verb+="а";
                }
                String aux=subject.group(2);
                output="Посылка "+subject.group(1)+(aux==null?"":aux.equals("был ")?"была ":aux)
                        +verb+output.substring(subject.end());
            }
            output=OBJECT.matcher(output).replaceAll("$1 посылку");
        }
        if(LOCATION.matcher(text).find()){
            Matcher m=STATIC_SIDE.matcher(output);
            if(m.find())output=output.substring(0,m.start())+(m.group(1).equalsIgnoreCase("лево")?" слева":" справа")+output.substring(m.end());
        }
        return output;
    }
    static boolean reversed(String from,String to,String input,String output){
        String src=input.toLowerCase(Locale.ROOT).trim();
        String dst=output.toLowerCase(Locale.ROOT).trim();
        Pattern dstNeg=negative(to);
        if(dstNeg!=null&&((EN.equals(from)&&EN_BAN.matcher(src).find())||(RU.equals(from)&&RU_BAN.matcher(src).find()))
                &&!dstNeg.matcher(dst).find()&&!EN_ALT.matcher(dst).find()&&!RU_ALT.matcher(dst).find())return true;
        if(!((EN.equals(from)&&RU.equals(to))||(RU.equals(from)&&EN.equals(to))))return false;
        String en=EN.equals(from)?src:dst,ru=EN.equals(from)?dst:src;
        if(EN.equals(from)&&shipment(en)&&FLOOR.matcher(ru).find())return true;
        if(EN_NEG.matcher(en).find()!=RU_NEG.matcher(ru).find())return sameAction(en,ru);
        for(Pattern[] pair:PAIRS)
            if(direction(pair,0,en)*direction(pair,2,ru)<0)return true;
        return false;
    }
}
