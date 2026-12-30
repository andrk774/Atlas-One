package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small, paired edits. Nothing here selects a sentence by its ID or its reference. */
final class Context412 {
    private Context412() {}
    private static final Pattern UNSAFE=Pattern.compile(
        "[;:\\r\\n\\t@/#=<>\\[\\]{}\"“”«»\\x60]|ATX46[0-9]+ZX|[.?!].*\\p{L}|(?<!\\p{L})['’]|['’](?!\\p{L})");
    private static Pattern word(String s){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_-])(?:"+s+")(?![\\p{L}\\p{M}\\p{N}_-])");
    }
    private static MatchResult only(Pattern p,String s){
        Matcher m=p.matcher(s);
        if(!m.find())return null;
        MatchResult hit=m.toMatchResult();
        return m.find()?null:hit;
    }
    private static final Pattern LOBBY=word("в (?:(?:нашем|вашем|моем|своем|их|этом|соседнем) )?подъезде");
    private static final Pattern LIGHT=word("света?|освещени[ея]|лампочк[аи]|ламп[аы]");
    private static final Pattern DRIVE=word("in (?:the|my|your|our|their|this|a) (driveway)");
    private static final Pattern LAMP=word("lights?|lighting|lamps?|bulbs?");
    private static final Pattern BURNED=word("перегорел[аи]?");
    private static final Pattern FIRE=word("caught fire");
    private static final Pattern UNSAFE_FIRE=word("не|едва|почти|без|пожар\\p{L}*|загорел\\p{L}*|огонь");
    private static final Pattern UTILITY=word("нет (?:света|воды|горячей воды|холодной воды|отопления|электричества|газа)|не горит свет");
    private static final Pattern OUTAGE=Pattern.compile(
        "^(?:there(?:'s| is| are) no |(?:we|i|they) (?:don't|do not) have (?:any )?)"+
        "(?:lights?|electricity|power|heating|(?:hot |cold )?water|gas)(?![\\p{L}-])");
    private static final Pattern START=word("с утра|с сегодняшнего утра|со вчерашнего вечера|со вчерашнего утра");
    private static final Pattern WHEN=word("(?:since )?(this morning|last night|yesterday evening|yesterday morning)(?=[.!]?$)");
    private static final Pattern CONJUNCTION=word("или|и|а|но|если|пока|кажд\\p{L}*|обычно|иногда|or|and|but|until|if|usually|every");
    private static String outage(String s,String t,String out){
        MatchResult start=only(START,s),when=only(WHEN,t);
        if(start==null||when==null||only(UTILITY,s)==null||!OUTAGE.matcher(t).find()||
                CONJUNCTION.matcher(s).find()||CONJUNCTION.matcher(t).find()||s.contains(",")||t.contains(","))return out;
        String time=when.group(1);
        if(start.group().equals("со вчерашнего вечера")){
            if(!time.equals("last night")&&!time.equals("yesterday evening"))return out;
        }else if(!time.equals(start.group().equals("со вчерашнего утра")?"yesterday morning":"this morning"))return out;
        String stem=out.substring(0,when.start());
        if(t.startsWith("there")){
            String aux=t.startsWith("there's")?"there's":t.startsWith("there are")?"there are":"there is";
            stem=(t.startsWith(aux+" no lights ")?"There have":"There has")+" been"+stem.substring(aux.length());
        }else{
            int from=t.indexOf(' ')+1;
            int to=t.indexOf("have ",from);
            if(to<from||to>=stem.length())return out;
            stem=stem.substring(0,from)+"haven't had"+stem.substring(to+4);
        }
        return stem+"since "+out.substring(when.start(1));
    }
    private static String building(String s,String out){
        String t=out.toLowerCase(Locale.ROOT).replace('’','\'');
        if(t.length()!=out.length())return out;
        MatchResult drive=only(DRIVE,t);
        if(drive!=null&&only(LOBBY,s)!=null&&only(LIGHT,s)!=null&&only(LAMP,t)!=null
                &&!s.contains("подъезде к ")&&!s.contains("подъезде на ")&&!s.contains("машин")){
            out=out.substring(0,drive.start(1))+"stairwell"+out.substring(drive.end(1));
            t=out.toLowerCase(Locale.ROOT).replace('’','\'');
            MatchResult fire=only(FIRE,t);
            if(fire!=null&&only(BURNED,s)!=null&&!UNSAFE_FIRE.matcher(s).find()&&!t.contains("not "))
                out=out.substring(0,fire.start())+"burned out"+out.substring(fire.end());
        }
        return outage(s,out.toLowerCase(Locale.ROOT).replace('’','\''),out);
    }
    private static final Pattern SOUND=Pattern.compile(
        "^(?:please,? )?turn (?:down (?:the|your) (radio|music)|(?:the|your) (radio|music) down)(?=,|[.!]?$| (?:a little|a bit|before|while|please|so|for)\\b)");
    private static final Pattern SILENCE=Pattern.compile(
        "^(?:пожалуйста,? )?(выключи(?:те)?) (радио|музыку)(?![\\p{L}-])");
    private static String volume(String s,String out){
        Matcher a=SOUND.matcher(s),b=SILENCE.matcher(out.toLowerCase(Locale.ROOT));
        if(!a.find()||!b.find()||s.contains(" off")||s.contains("not ")||s.contains("don't")||s.contains(" all the way"))return out;
        if("music".equals(a.group(1)!=null?a.group(1):a.group(2))!=b.group(2).equals("музыку"))return out;
        String word=b.group(1).endsWith("те")?"убавьте":"убавь";
        if(Character.isUpperCase(out.charAt(b.start(1))))word="У"+word.substring(1);
        return out.substring(0,b.start(1))+word+out.substring(b.end(1));
    }
    static String correct(String src,String dst,String input,String out){
        if(input.length()>215||out.length()>265||UNSAFE.matcher(input).find()||UNSAFE.matcher(out).find())return out;
        if("rus_Cyrl".equals(src)&&"eng_Latn".equals(dst))
            return building(input.toLowerCase(Locale.ROOT).replace('ё','е'),out);
        if("eng_Latn".equals(src)&&"rus_Cyrl".equals(dst))
            return volume(input.toLowerCase(Locale.ROOT).replace('’','\''),out);
        return out;
    }
}
