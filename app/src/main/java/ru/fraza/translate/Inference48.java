package ru.fraza.translate;

import java.nio.ByteBuffer;
import java.text.BreakIterator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The same CPU inference pipeline runs in the Android worker and the offline host test. */
final class Inference48 {
    private static final int LIMIT=128;
    private static final Pattern LITERAL=Pattern.compile(
            "(?i:https?://|www\\.)\\S+|[\\p{L}0-9_.+%-]+@[\\p{L}0-9.-]+\\.[\\p{L}]{2,}"+
            "|ATX46[0-9]+ZX|[\\r\\n\\t]+|[a-z]{3}_[A-Z][a-z]{3}|</?s>|<pad>|<unk>|<mask>|<2[a-zA-Z_]+>|>>[a-zA-Z_]+<<"+
            "|[\\p{So}\\x{200d}\\x{fe0f}\\x{1F3FB}-\\x{1F3FF}]+");
    static final class Unreliable extends IllegalStateException {}
    private static final Pattern DIGITS=Pattern.compile("[-−]?\\p{Nd}+(?:[:.,٫]\\p{Nd}+)*");
    private static final Pattern CLOCK=Pattern.compile("(?<![\\p{Nd}:])([01]?\\d|2[0-3]):([0-5]\\d)(?![\\p{Nd}:])");
    // A single unqualified 12-hour clock at the end can lose the afternoon.
    // Restore only a matching time. Other numeric changes go through the rejection path.
    static String preserveTime(String input,String output){
        if(input.indexOf(':')<0||output.indexOf(':')<0)return output;
        Matcher src=CLOCK.matcher(input),dst=CLOCK.matcher(output);
        if(!src.find()||!dst.find())return output;
        int hour=Integer.parseInt(src.group(1)),start=dst.start(),end=dst.end();
        String time=src.group();
        if(hour<13||hour-12!=Integer.parseInt(dst.group(1))||!src.group(2).equals(dst.group(2))
                ||!output.substring(end).matches("[\\s.!?。…]*")||src.find()||dst.find())return output;
        return output.substring(0,start)+time+output.substring(end);
    }
    private static final Pattern SEPARATORS=Pattern.compile("[^\\p{L}\\p{M}]+");
    private static java.util.List<String> numbers(String text){
        java.util.List<String> result=new java.util.ArrayList<>();
        Matcher m=DIGITS.matcher(text);
        while(m.find()){
            StringBuilder value=new StringBuilder();
            m.group().codePoints().forEach(ch->{
                if(Character.isDigit(ch))value.append(Character.digit(ch,10));
                else value.append(ch==':'?':':ch=='−'||ch=='-'?'-':'.');
            });
            result.add(value.toString());
        }
        java.util.Collections.sort(result);
        return result;
    }
    private static boolean repeated(String text){
        String[] words=SEPARATORS.split(text.toLowerCase(Locale.ROOT));
        for(int size=1;size<=4;size++)for(int i=0;i+3*size<=words.length;i++){
            if(words[i].isEmpty())continue;
            int k=0;
            while(k<2*size&&words[i+k].equals(words[i+k+size]))k++;
            if(k==2*size)return true;
        }
        return false;
    }
    // Reject missing, invented or changed numeric groups even on pivot routes.
    static boolean distorted(String input,String output){
        return !numbers(input).equals(numbers(output))||(repeated(output)&&!repeated(input));
    }
    static boolean unreliable(String input,String output){
        if(output.contains("<0x")||output.contains(">>")||output.indexOf('\ufffd')>=0||distorted(input,output))return true;
        String src=letters(input),dst=letters(output);
        return dst.isEmpty()||src.equals(dst);
    }
    static boolean wrongScript(String prefix,String output){
        Character.UnicodeScript expected;
        switch(prefix){
            case "<2dv> ":expected=Character.UnicodeScript.THAANA;break;
            case "<2iu> ":expected=Character.UnicodeScript.CANADIAN_ABORIGINAL;break;
            case "<2ms_Arab> ":expected=Character.UnicodeScript.ARABIC;break;
            case "<2bua> ":case "<2ce> ":expected=Character.UnicodeScript.CYRILLIC;break;
            case "<2new> ":case "<2doi> ":case "<2gom> ":expected=Character.UnicodeScript.DEVANAGARI;break;
            default:expected=Character.UnicodeScript.LATIN;
        }
        return output.codePoints().noneMatch(ch->Character.isLetter(ch)&&Character.UnicodeScript.of(ch)==expected);
    }
    private static String letters(String text){
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}]","");
    }
    private final ByteBuffer data;
    private final Tokenizer48 nllb;
    private final Opus48 opus;
    private final int language,destination;
    private final MadTokenizer49 mad;
    private final String prefix;

    Inference48(ByteBuffer data,Tokenizer48 tok,String source,String target) {
        this.data=data;nllb=tok;opus=null;mad=null;prefix="";
        language=tok.id(source);destination=tok.id(target);
        if(language<256001||destination<256001||language==destination)throw new IllegalArgumentException();
    }
    Inference48(ByteBuffer data,Opus48 tok,String target) {
        this.data=data;opus=tok;nllb=null;mad=null;prefix="";
        // OPUS mul-en detects its source, en-mul requires the language as a prefix.
        language=target==null?-1:tok.id(target);
        if(target!=null&&language<2)throw new IllegalArgumentException();
        destination=-tok.vocabulary();
    }

    Inference48(ByteBuffer data,MadTokenizer49 tok,String target){
        if(tok.id(target)<0)throw new IllegalArgumentException();
        this.data=data;mad=tok;opus=null;nllb=null;
        prefix="<2"+target+"> ";language=-1;destination=0;
    }

    String translate(String input,Locale locale)throws InterruptedException {
        StringBuilder out=new StringBuilder();
        Matcher raw=LITERAL.matcher(input);
        BreakIterator sentences=BreakIterator.getSentenceInstance(locale);
        int pos=0;
        while(raw.find()){
            text(input.substring(pos,raw.start()),sentences,out);
            out.append(raw.group());
            pos=raw.end();
        }
        text(input.substring(pos),sentences,out);
        if(out.length()>14000)throw new IllegalStateException();
        return out.toString();
    }
    private void text(String text,BreakIterator sentences,StringBuilder out)throws InterruptedException {
        sentences.setText(text);
        int start=sentences.first();
        for(int i=sentences.next();i!=BreakIterator.DONE;i=sentences.next()){
            segment(text.substring(start,i),out);
            start=i;
        }
    }
    static int[] nllbPieces(Tokenizer48 tokenizer,String text){
        int[] ids=tokenizer.encode(text);
        if(text.indexOf('’')<0&&text.indexOf('‘')<0)return ids;
        for(int id:ids)if(id==3){
            // Retry only unknown curly apostrophes inside words. Never change the user's source.
            String normalized=text.replaceAll("(?<=[\\p{L}\\p{M}])[’‘](?=[\\p{L}\\p{M}])","'");
            return normalized.equals(text)?ids:tokenizer.encode(normalized);
        }
        return ids;
    }
    private void segment(String part,StringBuilder result)throws InterruptedException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        if(part.codePoints().noneMatch(Character::isLetter)){
            result.append(part);return;
        }
        int start=0,end=part.length();
        while(start<end&&Character.isWhitespace(part.charAt(start)))start++;
        while(end>start&&Character.isWhitespace(part.charAt(end-1)))end--;
        String text=part.substring(start,end);
        result.append(part,0,start);
        int[] pieces=mad!=null?mad.encode(prefix+text):opus!=null?opus.encode(text):nllbPieces(nllb,text);
        if(pieces.length>LIMIT){
            int mid=text.length()/2;
            BreakIterator breaks=BreakIterator.getLineInstance(Locale.ROOT);
            breaks.setText(text);
            int left=breaks.preceding(mid+1),right=breaks.following(mid);
            int cut=left>0&&(right>=text.length()||mid-left<=right-mid)?left:right;
            if(cut<=0||cut>=text.length()){
                breaks=BreakIterator.getCharacterInstance(Locale.ROOT);
                breaks.setText(text);
                cut=breaks.preceding(mid+1);
            }
            if(cut<=0||cut>=text.length())throw new IllegalStateException();
            segment(text.substring(0,cut),result);
            segment(text.substring(cut),result);
        }else{
            for(int token:pieces){
                if(opus!=null ? token==opus.unknown()||token==opus.eos() :
                        mad!=null ? token==0||token==2 : token<4||token>256000)
                    throw new UnsupportedOperationException();
            }
            if(pieces.length==0)throw new UnsupportedOperationException();
            int offset=language<0?0:1;
            int[] sequence=new int[offset+pieces.length+1];
            if(offset==1)sequence[0]=language;
            System.arraycopy(pieces,0,sequence,offset,pieces.length);
            sequence[sequence.length-1]=opus==null?2:opus.eos();
            int[] generated=Native48.generate(data,sequence,destination,Thread.currentThread());
            if(opus!=null&&opus.eos()==524){
                for(int token:generated)if(token>=802&&token<=6467)throw new IllegalStateException();
            }
            String translated=(mad!=null?mad.decode(generated):opus!=null?opus.decode(generated):nllb.decode(generated)).trim();
            translated=preserveTime(text,translated);
            if((nllb==null?unreliable(text,translated):distorted(text,translated))||(mad!=null&&wrongScript(prefix,translated)))throw new Unreliable();
            if(translated.isEmpty()||translated.contains("\ufffd"))throw new IllegalStateException();
            result.append(translated);
        }
        result.append(part,end,part.length());
    }
}
