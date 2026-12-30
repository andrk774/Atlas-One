package ru.fraza.translate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extra checks for information lost when comparing the sorted numbers alone. */
final class Quantity494 {
    // Only standalone amounts with an explicit unit. Avoid rewriting a number
    // inside a larger compound, range, identifier or decimal expression.
    private static final String[] EN_NUM={"ten","eleven","twelve","thirteen","fourteen","fifteen","sixteen","seventeen","eighteen","nineteen","twenty"};
    private static final String[] RU_NUM={"десять","одиннадцать","двенадцать","тринадцать","четырнадцать","пятнадцать","шестнадцать","семнадцать","восемнадцать","девятнадцать","двадцать"};
    private static final String[] EVENING={"пяти","шести","семи","восьми","девяти","десяти","одиннадцати"};
    private static final String LEFT="(?iu)(?<![\\p{L}\\p{M}\\p{N}_+./–—-])";
    private static final String WORD_END="(?![\\p{L}\\p{M}\\p{N}_-])";
    private static final Pattern EN_AMOUNT=Pattern.compile(LEFT+"("+String.join("|",EN_NUM)+")(?= (?:seconds|minutes|hours|days|dollars|euros|pounds)"+WORD_END+")");
    private static final Pattern RU_AMOUNT=Pattern.compile(LEFT+"("+String.join("|",RU_NUM)+")(?= (?:секунд|минут|часов|дней|долларов|евро|фунтов|рублей)"+WORD_END+")");
    private static final Pattern RU_EVENING=Pattern.compile(LEFT+"(к|до|после|около|с) ("+String.join("|",EVENING)+") вечера"+WORD_END);
    private static final Pattern COMPOUND=Pattern.compile(LEFT+"(?:hundred|thousand|million|billion|point|minus|negative|and|to|or|сто|двести|триста|четыреста|\\p{L}*(?:сот|тысяч[аи]?|миллион(?:а|ов)?|целых)|минус|или|и)\\s++$|[\\p{N}+–—-]\\s++$");
    private static final Pattern DURATION=Pattern.compile("(?iu) (?:seconds|minutes|hours|days|секунд|минут|часов|дней)"+WORD_END);
    private static final Pattern BANKNOTE=Pattern.compile(LEFT+"(купюр[ауыое]|банкнот[ауыое]) в ([0-9]++) фунтов"+WORD_END);
    static String evening(String text,String tag){
        if("rus_Cyrl".equals(tag)){
            Matcher clock=RU_EVENING.matcher(text);
            StringBuffer out=new StringBuffer();
            while(clock.find()){
                for(int i=0;i<EVENING.length;i++)if(EVENING[i].equalsIgnoreCase(clock.group(2)))
                    clock.appendReplacement(out,"$1 "+(17+i)+":00");
            }
            text=clock.appendTail(out).toString();
        }
        return text;
    }
    static String spoken(String text,String tag,String target){
        boolean ru="rus_Cyrl".equals(tag);
        if(!ru&&!"eng_Latn".equals(tag))return text;
        text=evening(text,tag);
        boolean bilingual=(ru?"eng_Latn":"rus_Cyrl").equals(target);
        Matcher amount=(ru?RU_AMOUNT:EN_AMOUNT).matcher(text);
        if(!amount.find())return text;
        String[] names=ru?RU_NUM:EN_NUM;
        StringBuffer result=new StringBuffer();
        do{
            if(!bilingual&&!DURATION.matcher(text).region(amount.end(),text.length()).lookingAt())continue;
            if(COMPOUND.matcher(text).region(Math.max(0,amount.start()-48),amount.start()).find())continue;
            for(int i=0;i<names.length;i++)if(names[i].equalsIgnoreCase(amount.group(1)))
                amount.appendReplacement(result,Integer.toString(10+i));
        }while(amount.find());
        text=amount.appendTail(result).toString();
        // A note has a denomination. An isolated pound can be a unit of weight.
        return ru&&bilingual?BANKNOTE.matcher(text).replaceAll("$1 в £$2"):text;
    }

    private static final String SPACE="[\\p{Zs}\\t]*+";
    private static final String NUMBER="\\p{Nd}++(?:[.,٫]\\p{Nd}++)*+";
    private static final String PERCENT="[%％٪‰؉]";
    private static final Pattern DASH=Pattern.compile("(\\p{Nd}"+PERCENT+"?"+SPACE+")[–—](?="+SPACE+"[+−-]?\\p{Nd})");

    // These two dashes are unknown to the bundled NLLB tokenizer. Leave prose and unary minus alone.
    static String ranges(String text){
        return text.indexOf('–')<0&&text.indexOf('—')<0?text:DASH.matcher(text).replaceAll("$1-");
    }

    private static final Pattern GROUP=Pattern.compile("(?<![\\p{Nd}\\p{L}_])(\\p{Nd}{1,3})([.,٬’'\\p{Zs}])"+
            "(\\p{Nd}{3}(?:\\2\\p{Nd}{3})*+)(?:([.,٫])(\\p{Nd}++))?(?!\\p{Nd}|[.,٫]\\p{Nd})");
    // A single comma or dot followed by three digits may be a decimal point.
    static String groups(String text){
        Matcher m=GROUP.matcher(text);
        StringBuffer out=null;
        while(m.find()){
            int i=m.start();
            if(i>1&&".,٫".indexOf(text.charAt(i-1))>=0&&Character.isDigit(text.charAt(i-2)))continue;
            String sep=m.group(2);
            // Keep dotted addresses, international phone numbers and hyphenated IDs unchanged.
            if(sep.equals(".")&&m.group(3).indexOf('.')!=m.group(3).lastIndexOf('.')&&m.group(4)==null)continue;
            if(i>1&&text.charAt(i-1)=='-'&&Character.isLetterOrDigit(text.charAt(i-2)))continue;
            if(i>0&&text.charAt(i-1)=='+'&&Character.isSpaceChar(sep.charAt(0)))continue;
            if(sep.equals(m.group(4))||(".,".contains(sep)&&m.group(4)==null&&m.group(3).length()==3))continue;
            String value=m.group(1)+m.group(3).replace(sep,"");
            if(m.group(4)!=null)value+="."+m.group(5);
            if(out==null)out=new StringBuffer();
            m.appendReplacement(out,value);
        }
        return out==null?text:m.appendTail(out).toString();
    }

    private static final String CURRENCY="(?:\\p{Sc}|USD|EUR|RUB|GBP|JPY|CNY|INR|"+
            "dollars?|доллар(?:а|ов)?|euros?|евро|руб(?:ль|ля|лей)?)";
    private static final String SCALE="°"+SPACE+"[CСF]";
    private static final String UNIT="(?:"+SCALE+"|kg|кг|mg|мг|m[lL]|мл|[lL]|л|g|г|km|км|cm|см|mm|мм|m|м|"+
            "kW|кВт|W|Вт|MB|МБ|GB|ГБ|TB|ТБ|KB|КБ)(?:"+SPACE+"/"+SPACE+"(?:s|с|h|ч|min|мин|kg|кг))?";
    private static final String END="(?![\\p{L}\\p{M}])";
    private static final String PERIOD="(?:[aApP]\\.?"+SPACE+"[mM]\\.?|утра|вечера|дня)";
    private static final String OP="(?:[<>]=?|[≤≥≠])";
    private static final Pattern AMOUNT=Pattern.compile("("+OP+SPACE+")?([+±−-]"+SPACE+")?"+
            "("+CURRENCY+SPACE+")?("+NUMBER+")(?:"+SPACE+"("+CURRENCY+"|"+UNIT+")"+END+")?");
    private static final Pattern TIME=Pattern.compile("(?<![\\p{Nd}:])([01]?[0-9]|2[0-3]):([0-5][0-9])(?![\\p{Nd}:])"+
            "(?:"+SPACE+"("+PERIOD+")"+END+")?");
    private static final Pattern DATE=Pattern.compile("(?<!\\p{Nd})\\p{Nd}{1,4}([./-])\\p{Nd}{1,2}\\1\\p{Nd}{1,4}(?!\\p{Nd})");
    private static final Pattern PAIR=Pattern.compile("(?<!\\p{Nd})(?<!\\p{Nd}[.,٫])"+NUMBER+PERCENT+"?"+SPACE+"[/±×–—-]"+SPACE+NUMBER);
    private static final Pattern MALFORMED=Pattern.compile("([.,])\\p{Nd}{3}\\1\\p{Nd}{1,2}(?!\\p{Nd})");
    private static final Pattern BETWEEN=Pattern.compile("(?iu)(?<!\\p{L})(?:between|между)[\\p{Zs}\\t]++$");
    private static final Pattern MONEY=Pattern.compile(CURRENCY);
    private static final Pattern ENDING=Pattern.compile("[\\p{Zs}.,;:!?。]*+");
    private static final Pattern BLANKS=Pattern.compile("[\\p{Zs}\\t]++");

    // Overlap spans so that e.g. the range and the unit in "3–5 km" stay together.
    static void protect(String text,boolean[] inside){
        for(Pattern pattern:new Pattern[]{GROUP,AMOUNT,TIME,DATE,PAIR}){
            Matcher m=pattern.matcher(text);
            while(m.find())Arrays.fill(inside,m.start()+1,m.end(),true);
        }
    }

    private static String canonical(String value){
        switch(value){
            case "$":case "dollar":case "dollars":case "доллар":case "доллара":case "долларов":return "USD";
            case "€":case "euro":case "euros":case "евро":return "EUR";
            case "₽":case "руб":case "рубль":case "рубля":case "рублей":return "RUB";
            case "£":return "GBP";case "₹":return "INR";
            case "кг":return "kg";case "мг":return "mg";case "г":return "g";
            case "мл":case "mL":return "ml";case "л":case "L":return "l";
            case "км":return "km";case "см":return "cm";case "мм":return "mm";case "м":return "m";
            case "КБ":return "KB";case "МБ":return "MB";case "ГБ":return "GB";case "ТБ":return "TB";
            case "Вт":return "W";case "кВт":return "kW";case "°С":return "°C";
            case "ч":return "h";case "с":return "s";case "мин":return "min";
            case "<=":return "≤";case ">=":return "≥";case "−":return "-";
            default:return value;
        }
    }

    private static String compact(String s){
        return BLANKS.matcher(s).replaceAll("").replace(',','.').replace('٫','.');
    }
    private static String digits(String text){
        StringBuilder result=null;
        for(int i=0;i<text.length();i++){
            char c=text.charAt(i);
            if(c>'9'&&Character.isDigit(c)){
                if(result==null)result=new StringBuilder(text);
                result.setCharAt(i,Character.forDigit(Character.digit(c,10),10));
            }
        }
        return result==null?text:result.toString();
    }

    private final List<String> facts=new ArrayList<>();
    private final Map<String,List<String>> units=new HashMap<>();

    private Quantity494(String text){
        text=digits(groups(ranges(text)));
        for(Pattern p:new Pattern[]{DATE,PAIR,MALFORMED}){
            Matcher m=p.matcher(text);
            while(m.find())facts.add(compact(m.group()));
        }
        Matcher clock=TIME.matcher(text);
        while(clock.find()){
            int h=Integer.parseInt(clock.group(1));
            String suffix=clock.group(3);
            if(suffix!=null&&h>=1&&h<=12){
                boolean pm=suffix.startsWith("p")||suffix.startsWith("P")||suffix.equals("вечера")||suffix.equals("дня");
                h=h%12+(pm?12:0);
            }
            facts.add(h+":"+clock.group(2));
        }
        Matcher m=AMOUNT.matcher(text);
        String previous=null;
        int end=0;
        boolean betweenAmounts=false;
        while(m.find()){
            String n=compact(m.group(4));
            if(m.group(1)!=null)facts.add(canonical(compact(m.group(1)))+n);
            if(m.group(2)!=null){
                int i=m.start(2);
                while(i>0&&Character.isSpaceChar(text.charAt(i-1)))i--;
                // In "2 + 3" the operator can be translated as a word.
                int next=m.end();
                while(next<text.length()&&Character.isSpaceChar(text.charAt(next)))next++;
                boolean proseDash=m.group(2).startsWith("-")&&m.group(2).length()>1&&i>0&&
                        m.group(5)==null&&next<text.length()&&"%％٪‰؉".indexOf(text.charAt(next))<0;
                if(!proseDash&&(i==0||!Character.isDigit(text.charAt(i-1))))facts.add(canonical(compact(m.group(2)))+n);
            }
            if(m.group(3)!=null)facts.add(canonical(compact(m.group(3)))+n);
            String suffix=m.group(5);
            if(suffix==null){
                if(m.group(3)==null&&ENDING.matcher(text).region(m.end(),text.length()).matches())
                    units.computeIfAbsent(n,key->new ArrayList<>()).add("");
            }else if(MONEY.matcher(suffix).matches()){
                facts.add(canonical(suffix)+n);
                // "$5 to $7" can have only one currency marker: "с 5 до 7 долларов".
                if(previous!=null){
                    String between=compact(text.substring(end,m.start()));
                    if(between.equals("to")||between.equals("до")||
                            (betweenAmounts&&(between.equals("and")||between.equals("и"))))
                        facts.add(canonical(suffix)+previous);
                }
            }else if(!suffix.equals("г")||n.length()!=4){
                String[] parts=compact(suffix).split("/");
                String unit=canonical(parts[0])+(parts.length==2?"/"+canonical(parts[1]):"");
                units.computeIfAbsent(n,key->new ArrayList<>()).add(unit);
            }
            previous=suffix==null&&m.group(3)==null?n:null;
            betweenAmounts=previous!=null&&BETWEEN.matcher(text).region(Math.max(0,m.start()-40),m.start()).find();
            end=m.end();
        }
        Collections.sort(facts);
        for(List<String> values:units.values())Collections.sort(values);
    }

    static boolean changed(String input,String output){
        if(input.equals(output)||input.codePoints().noneMatch(Character::isDigit))return false;
        Quantity494 a=new Quantity494(input),b=new Quantity494(output);
        if(!a.facts.equals(b.facts))return true;
        // A unit can be written out in any language. Compare recognized pairs per value,
        // so a spelled-out unit elsewhere does not disable a check for a different value.
        for(Map.Entry<String,List<String>> e:a.units.entrySet()){
            List<String> other=b.units.get(e.getKey());
            if(other!=null&&other.size()==e.getValue().size()&&!other.equals(e.getValue()))return true;
        }
        return false;
    }
}
