package ru.fraza.translate;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Some translations treat an explicit print object as implicit in English "read".
 * Restore it only for an unambiguous local verb/object pair and an empty English slot. */
final class Reading499 {
    private Reading499(){}

    private static final Pattern READ=Pattern.compile("(?i)\\bread(?:s|ing)?\\b");
    private static final Pattern OCCUPIED=Pattern.compile(
            "(?i)\\b(?:\\w*books?|\\w*papers?|magazines?|letters?|novels?|stories|story|texts?|articles?|"+
            "comics?|pages?|news|it|them|what|which|that|being|been|and|or|but)\\b|[,:;?]");
    private static final Pattern AFTER=Pattern.compile(
            "(?:[.!]?$| (?i:in|on|at|by|under|near|before|after|during|here|there|"+
            "outside|now|today|tonight|daily|yesterday|tomorrow|(?:every|each) (?:day|morning|evening|night|week|weekend))\\b)");
    private static final Pattern PASSIVE=Pattern.compile("(?i)\\b(?:am|is|are|was|were|be|gets?|got) +$");
    private static final Pattern PROGRESSIVE=Pattern.compile(
            "(?i)(?:\\b(?:am|is|are|was|were|be)|['’](?:m|s|re)) +(?:not +)?$");
    private static final Pattern VI=Pattern.compile(
            "(?<!\\p{L})đọc +(?:(một +(?:cuốn|quyển) +)?sách|(?:tờ +)?(báo))"+
            "(?=[.!]?$| +(?:trong|tại|ở|trên|bên|dưới|vào|mỗi|hằng|hàng|trước|sau|khi)(?!\\p{L}))");
    // Thai has no inter-word spaces. Require a known boundary, e.g. exclude
    // studying for an exam (อ่านหนังสือสอบ) and other longer compounds.
    private static final Pattern TH=Pattern.compile(
            "อ่าน *หนังสือ(?:(พิมพ์)| *(เล่มหนึ่ง|หนึ่งเล่ม))?"+
            "(?= *(?:[.!]?$|ใน|ที่|บน|ใต้|ริม|ก่อน|หลัง|ทุก|ตอน|ระหว่าง|อยู่|เสมอ))");
    private static final Pattern FA=Pattern.compile(
            "(?<!\\p{L})(کتابی|کتاب(?: ها)?|روزنامه) +(?:ن?می *)?"+
            "خوان(?:د(?:م|ی(?:د)?|یم|ند|ه)?|م|ی(?:د)?|یم|ند)(?!\\p{L})");
    private static final Pattern QUALIFIED=Pattern.compile(
            "(?<!\\p{L})(?:از|در|با|به|این|آن|همین|همان|هر|چند|دو|سه|چهار|پنج|شش|هفت|هشت|نه|ده|هیچ) +$");

    private static String object(String from,String input){
        String s=Normalizer.normalize(input,Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        Matcher m;
        String noun;
        switch(from){
            case "vie_Latn":
                m=VI.matcher(s);
                if(!m.find())return null;
                noun=m.group(2)!=null?"the newspaper":m.group(1)!=null?"a book":"books";
                break;
            case "tha_Thai":
                m=TH.matcher(s);
                if(!m.find())return null;
                noun=m.group(1)!=null?"the newspaper":m.group(2)!=null?"a book":"books";
                break;
            case "pes_Arab":case "prs_Arab":
                s=s.replace('ي','ی').replace('ك','ک').replace('\u200c',' ');
                m=FA.matcher(s);
                if(!m.find())return null;
                String before=s.substring(0,m.start());
                if(QUALIFIED.matcher(before).find())return null;
                noun=m.group(1).equals("روزنامه")?"the newspaper":
                        m.group(1).equals("کتابی")||before.endsWith("یک ")?"a book":"books";
                break;
            default:return null;
        }
        return m.find()?null:noun;
    }

    static String clarify(String from,String to,String input,String output){
        if(!"eng_Latn".equals(to)||!("vie_Latn".equals(from)||"tha_Thai".equals(from)
                ||"pes_Arab".equals(from)||"prs_Arab".equals(from)))return output;
        Matcher verb=READ.matcher(output);
        if(!verb.find()||verb.start()==0||output.charAt(verb.start()-1)!=' '||OCCUPIED.matcher(output).find()
                ||!AFTER.matcher(output.substring(verb.end())).lookingAt())return output;
        String before=output.substring(0,verb.start());
        if(verb.group().equalsIgnoreCase("read")&&PASSIVE.matcher(before).find())return output;
        if(verb.group().equalsIgnoreCase("reading")&&!PROGRESSIVE.matcher(before).find())return output;
        int pos=verb.end();
        if(verb.find()||input.length()>180||input.codePoints().anyMatch(Character::isDigit)
                ||Inference48.LITERAL.matcher(input).find()||Inference48.LITERAL.matcher(output).find())return output;
        String noun=object(from,input);
        return noun==null?output:output.substring(0,pos)+" "+noun+output.substring(pos);
    }
}
