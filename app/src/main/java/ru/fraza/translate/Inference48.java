package ru.fraza.translate;

import java.nio.ByteBuffer;
import java.text.BreakIterator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The same CPU inference pipeline runs in the Android worker and the offline host test. */
final class Inference48 {
    private static final int LIMIT=128;
    private static final String MAIL_CHAR="[\\p{L}\\p{M}0-9_.+%'’!#$&*=/^{|}~-]";
    static final String PROTECTED="\\x60[^\\x60\\r\\n]++\\x60|\\{[a-zA-Z_][a-zA-Z_0-9.]*+\\}|%[1-9][0-9]*+\\$[sdf]";
    static final Pattern LITERAL=Pattern.compile(
            PROTECTED+"|"+
            "(?i:https?://|www\\.)[^\\s\\p{Z}<>\"«»“”「」『』。！？、，；]+"+
            "|(?<!"+MAIL_CHAR+")"+MAIL_CHAR+"++@[\\p{L}\\p{M}0-9.-]+\\.(?:(?i:xn--[a-z0-9-]+)|[\\p{L}\\p{M}]{2,})"+
            "|[«»“”„\"「」『』]|(?<![\\p{L}\\p{M}])‘|’(?![\\p{L}\\p{M}])"+
            "|ATX46[0-9]+ZX|[\\r\\n\\t\\x{85}\\x{2028}\\x{2029}]+|[a-z]{3}_[A-Z][a-z]{3}|</?s>|<pad>|<unk>|<mask>|<2[a-zA-Z_]+>|>>[a-zA-Z_]+<<"+
            "|[\\p{So}\\x{200d}\\x{fe0f}\\x{1F3FB}-\\x{1F3FF}&&[^°]]+");
    static final class Unreliable extends IllegalStateException {}
    // Some languages place the percent sign before its number. Normalize position and script.
    private static final String NUMBER="(?:−[\\p{Z}]*|-|(?<!\\p{Nd})\\+)?\\p{Nd}+(?:[:.,٫]\\p{Nd}+)*+";
    private static final String UNIT="[%％٪‰؉]";
    private static final Pattern DIGITS=Pattern.compile(
            "("+UNIT+")[\\s\\p{Z}]*("+NUMBER+")|("+NUMBER+")(?:[\\s\\p{Z}]*("+UNIT+"))?");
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
                ||!output.substring(end).matches("(?i)(?: (?:today|tomorrow|yesterday|tonight|this evening))?[\\s.!?。…]*")||src.find()||dst.find())return output;
        return output.substring(0,start)+time+output.substring(end);
    }
    // Leave identifiers in the sentence so the model can inflect and reorder the other words.
    // A unique numeric signature lets us undo transliterations such as B12 -> Б12.
    private static final Pattern CODE=Pattern.compile("(?<![\\p{L}\\p{N}_])"+
            "(?:\\p{Lu}{1,6}[-_]?\\d{1,12}\\p{Lu}?|\\d{1,8}\\p{Lu})(?:[-_]\\d{1,12})*+(?![\\p{L}\\p{N}_])");
    private static final Pattern CAPITAL=Pattern.compile("\\p{Lu}");
    private static final Pattern INLINE=Pattern.compile("\\x60[^\\x60\\r\\n]+\\x60");
    static String preserveCodes(String input,String output){
        Matcher source=CODE.matcher(input);
        if(!source.find())return output;
        java.util.Map<String,String> originals=new java.util.HashMap<>();
        do{
            String code=source.group();
            String key=CAPITAL.matcher(code).replaceAll("#");
            originals.merge(key,code,(a,b)->a.equals(b)?a:"");
        }while(source.find());
        Matcher target=CODE.matcher(output);
        StringBuffer restored=new StringBuffer();
        while(target.find()){
            String code=target.group();
            String original=originals.get(CAPITAL.matcher(code).replaceAll("#"));
            if(original!=null&&!original.isEmpty()&&!original.equals(code))target.appendReplacement(restored,original);
        }
        target.appendTail(restored);
        String result=restored.toString();
        source.reset();
        while(source.find())if(!result.contains(source.group()))throw new Unreliable();
        return result;
    }
    static String punctuation(String input,String output,boolean continues){
        if(input.isEmpty()||output.isEmpty())return output;
        char last=input.charAt(input.length()-1),actual=output.charAt(output.length()-1);
        if("?!？！؟".indexOf(last)>=0&&"?!？！؟".indexOf(actual)<0){
            return output.replaceFirst("[\\s.。]+$","")+last;
        }
        // A model often treats text before an address or a quote as a complete sentence.
        if(continues&&Character.isLetterOrDigit(last)&&(actual=='.'||actual=='。'))
            return output.substring(0,output.length()-1).trim();
        return output;
    }
    private static final Pattern SEPARATORS=Pattern.compile("[^\\p{L}\\p{M}]+");
    private static final Pattern MEASURE=Pattern.compile("[\\p{Z}\\t]*(°[CСF]|kg|кг|mg|мг|ml|мл|km|км|cm|см|mm|мм|MB|МБ|GB|ГБ|TB|ТБ|g|г)(?![\\p{L}\\p{M}])");
    private static final Pattern TEMPERATURE=Pattern.compile("("+NUMBER+")\\p{Z}*(°[CСF])(?!\\p{L})");
    private static final Pattern DEGREES=Pattern.compile("("+NUMBER+")\\p{Z}*(?:degrees?|градус(?:а|ов)?|°)"+
            "(?!\\p{L}|\\p{Z}+(?:[CСF](?!\\p{L})|[Cc]elsius|[Ff]ahrenheit|Цельсия|Фаренгейта))");
    // Only restore a missing scale when a single matching value was rendered as bare degrees.
    static String preserveScale(String input,String output){
        if(input.indexOf('°')<0)return output;
        Matcher src=TEMPERATURE.matcher(input),dst=DEGREES.matcher(output);
        if(!src.find()||!dst.find()||!src.group(1).replace(',','.').equals(dst.group(1).replace(',','.')))return output;
        String fixed=output.substring(0,dst.end(1))+" "+src.group(2)+output.substring(dst.end());
        return src.find()||dst.find()?output:fixed;
    }
    private static String unitName(String unit){
        switch(unit){
            case "°С":return "°C";
            case "кг":return "kg";case "мг":return "mg";case "г":return "g";case "мл":return "ml";
            case "км":return "km";case "см":return "cm";case "мм":return "mm";
            case "МБ":return "MB";case "ГБ":return "GB";case "ТБ":return "TB";
            default:return unit;
        }
    }
    private static java.util.List<String> numbers(String text,java.util.List<String> measured){
        java.util.List<String> result=new java.util.ArrayList<>();
        Matcher m=DIGITS.matcher(text),suffix=MEASURE.matcher(text);
        while(m.find()){
            StringBuilder value=new StringBuilder();
            boolean prefix=m.group(1)!=null;
            String unit=m.group(prefix?1:4);
            m.group(prefix?2:3).codePoints().forEach(ch->{
                if(Character.isDigit(ch))value.append(Character.digit(ch,10));
                else if(!Character.isSpaceChar(ch))
                    value.append(ch==':'||ch=='+'?(char)ch:ch=='−'||ch=='-'?'-':'.');
            });
            if(unit!=null)value.append("‰؉".contains(unit)?'‰':'%');
            result.add(value.toString());
            if(unit==null&&suffix.region(m.end(),text.length()).lookingAt())
                measured.add(value.toString()+unitName(suffix.group(1)));
        }
        java.util.Collections.sort(measured);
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
    private static final Pattern VERSION=Pattern.compile("(?<![\\p{L}\\p{N}_])[vV]\\d+(?:\\.\\d+){1,5}(?![\\p{L}\\p{N}_])");
    // Reject missing, invented or changed numeric groups even on pivot routes.
    static boolean distorted(String input,String output){
        if(input.codePoints().anyMatch(Character::isLetter)&&output.codePoints().noneMatch(Character::isLetter))return true;
        Matcher version=VERSION.matcher(input);
        while(version.find())if(!output.contains(version.group()))return true;
        Matcher inline=INLINE.matcher(input);
        while(inline.find())if(!output.contains(inline.group()))return true;
        java.util.List<String> src=new java.util.ArrayList<>(),dst=new java.util.ArrayList<>();
        if(Quantity494.changed(input,output))return true;
        if(!numbers(Quantity494.groups(Meaning494.clocks(input)),src)
                .equals(numbers(Quantity494.groups(Meaning494.clocks(output)),dst)))return true;
        // Reject a changed, recognized unit. A translated unit can also be spelled out.
        return (src.size()==dst.size()&&!src.equals(dst))||(repeated(output)&&!repeated(input));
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
            case "<2brx> ":case "<2new> ":case "<2doi> ":case "<2gom> ":expected=Character.UnicodeScript.DEVANAGARI;break;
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
    private final String sourceTag,targetTag;
    private String strategy="auto";
    // Only used by the bounded second pass. These selectors dispatch to the
    // same vocabulary in native code without the normal OPUS beam.
    private int decodeTarget(){
        if("alternate".equals(strategy)){
            if(destination==-64110)return -1;
            if(destination==-64172)return -2;
            if(destination==-69667)return -3;
        }
        return destination;
    }
    Inference48 strategy(String value){strategy=value;return this;}
    static boolean useBeam(String strategy, boolean toEnglish,int length){
        return length>0&&length<=32&&("beam".equals(strategy)||("auto".equals(strategy)&&toEnglish));
    }
    // Keep the pair-specific EN/RU policy and avoid extra decoding for IDs,
    // quantities and long segments. A rejected beam still falls back to greedy.
    static boolean compare(String strategy,String source,String target,String text,int length){
        return useBeam(strategy,"eng_Latn".equals(target),length)
                ||("auto".equals(strategy)&&"eng_Latn".equals(source)&&!"rus_Cyrl".equals(target)
                &&length>0&&length<=24&&text.indexOf(96)<0&&text.codePoints().noneMatch(Character::isDigit));
    }
    private final MadTokenizer49 mad;
    private final String prefix;

    Inference48(ByteBuffer data,Tokenizer48 tok,String source,String target) {
        this.data=data;nllb=tok;opus=null;mad=null;prefix="";
        sourceTag=source;targetTag=target;
        language=tok.id(source);destination=tok.id(target);
        if(language<256001||destination<256001||language==destination)throw new IllegalArgumentException();
    }
    Inference48(ByteBuffer data,Opus48 tok,String target) {
        sourceTag=targetTag="";this.data=data;opus=tok;nllb=null;mad=null;prefix="";
        // OPUS mul-en detects its source, en-mul requires the language as a prefix.
        language=target==null?-1:tok.id(target);
        if(target!=null&&language<2)throw new IllegalArgumentException();
        destination=-tok.vocabulary();
    }

    // OPUS-MT bilingual checkpoints have a fixed target and no language prefix.
    Inference48(ByteBuffer data,Opus48 tok,String from,String to){
        if(tok.vocabulary()!=62518||!("eng_Latn".equals(from)&&"rus_Cyrl".equals(to)
                ||"rus_Cyrl".equals(from)&&"eng_Latn".equals(to)))throw new IllegalArgumentException();
        sourceTag=from;targetTag=to;this.data=data;opus=tok;nllb=null;mad=null;prefix="";
        language=-1;destination=-tok.vocabulary();
    }
    Inference48(ByteBuffer data,MadTokenizer49 tok,String target){
        if(tok.id(target)<0)throw new IllegalArgumentException();
        sourceTag=targetTag="";this.data=data;mad=tok;opus=null;nllb=null;
        prefix="<2"+target+"> ";language=-1;destination=0;
    }

    // Isolating two-word fragments around code can turn an imperative into
    // a noun. Try the whole sentence with a reversible ID first. Only restore
    // an exact one-to-one mapping; ambiguous input uses the split path.
    private static final Pattern SLOT=Pattern.compile(PROTECTED);
    static final class Slots {
        final java.util.List<String> values=new java.util.ArrayList<>();
        String hide(String input){
            Matcher m=LITERAL.matcher(input);
            StringBuffer text=new StringBuffer();
            while(m.find()){
                if(!SLOT.matcher(m.group()).matches()||values.size()==8)return null;
                String id="Q"+(701+values.size());
                if(input.contains(id.substring(1)))return null;
                values.add(m.group());
                m.appendReplacement(text,id);
            }
            if(values.isEmpty())return null;
            String hidden=m.appendTail(text).toString();
            return CODE.matcher(hidden).replaceAll("").codePoints().anyMatch(Character::isLetter)?hidden:null;
        }
        String restore(String translated){
            Matcher ids=CODE.matcher(translated);
            boolean[] seen=new boolean[values.size()];
            StringBuffer out=new StringBuffer();
            while(ids.find()){
                String id=ids.group();
                if(!id.matches("Q70[1-8]"))continue;
                int pos=id.charAt(3)-'1';
                if(pos>=seen.length||seen[pos])return null;
                seen[pos]=true;
                ids.appendReplacement(out,Matcher.quoteReplacement(values.get(pos)));
            }
            for(boolean found:seen)if(!found)return null;
            return ids.appendTail(out).toString();
        }
    }

    String translate(String input,Locale locale)throws InterruptedException {
        if(input.indexOf(96)>=0||input.indexOf('{')>=0||input.indexOf('$')>=0){
            Slots slots=new Slots();
            String hidden=slots.hide(input);
            if(hidden!=null){
                try{
                    String answer=slots.restore(chunks(hidden,locale));
                    if(answer!=null&&answer.length()<=14000)return answer;
                }catch(IllegalStateException|UnsupportedOperationException rejected){
                    // The tokenizer or model could not preserve the temporary IDs.
                }
            }
        }
        return chunks(input,locale);
    }
    private String chunks(String input,Locale locale)throws InterruptedException {
        StringBuilder out=new StringBuilder();
        Matcher raw=LITERAL.matcher(input);
        BreakIterator sentences=BreakIterator.getSentenceInstance(locale);
        int pos=0;
        while(raw.find()){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            text(input.substring(pos,raw.start()),sentences,out,true);
            out.append(raw.group());
            pos=raw.end();
        }
        text(input.substring(pos),sentences,out,false);
        if(out.length()>14000)throw new IllegalStateException();
        return out.toString();
    }
    private void text(String text,BreakIterator sentences,StringBuilder out,boolean beforeLiteral)throws InterruptedException {
        if(text.indexOf('`')<0){
            text=Measure499.prepare(sourceTag,targetTag,text);
            text=Sense499.prepare(sourceTag,targetTag,text);
            text=Meaning494.clocks(Quantity494.evening(text,sourceTag));
            if(!sourceTag.isEmpty()&&text.codePoints().anyMatch(Character::isLetter))text=Quantity494.groups(Quantity494.ranges(text));
        }
        sentences.setText(text);
        int start=sentences.first();
        for(int i=sentences.next();i!=BreakIterator.DONE;i=sentences.next()){
            segment(text.substring(start,i),out,beforeLiteral&&i==text.length());
            start=i;
        }
    }
    private static final Pattern WORD_DASH=Pattern.compile(
            "(?<=[\\p{L}\\p{M}])(\\p{Zs}++)[–—](?=\\p{Zs}++[\\p{L}\\p{M}])");
    static String normalizeWordDashes(String s) {
        return WORD_DASH.matcher(s).replaceAll("$1-");
    }
    static int[] nllbPieces(Tokenizer48 tokenizer,String text){
        int[] ids=tokenizer.encode(text);
        if(text.indexOf('’')<0&&text.indexOf('‘')<0&&text.indexOf('—')<0&&text.indexOf('–')<0)return ids;
        for(int id:ids)if(id==3){
            // Retry typographic variants only in prose, keeping the source for validation.
            String normalized=text.replaceAll("(?<=[\\p{L}\\p{M}])[’‘](?=[\\p{L}\\p{M}])","'");
            // Unicode dashes are absent from this vocabulary. Only change
            // a standalone separator between words, never a sign or range.
            normalized=normalizeWordDashes(normalized);
            return normalized.equals(text)?ids:tokenizer.encode(normalized);
        }
        return ids;
    }
    private static boolean space(char c){return Character.isWhitespace(c)||Character.isSpaceChar(c);}
    // Prefer a nearby clause boundary. Never divide a value from its unit, an identifier
    // or an inline code span. Use grapheme boundaries only for text without line breaks.
    static int splitPoint(String text){
        boolean[] inside=new boolean[text.length()+1];
        Quantity494.protect(text,inside);
        Matcher suffix=MEASURE.matcher(text);
        for(Pattern pattern:new Pattern[]{DIGITS,CODE,INLINE}){
            Matcher m=pattern.matcher(text);
            while(m.find()){
                int end=m.end();
                if(pattern==DIGITS&&suffix.region(end,text.length()).lookingAt())end=suffix.end();
                java.util.Arrays.fill(inside,m.start()+1,end,true);
            }
        }
        for(int pass=0;pass<2;pass++){
            BreakIterator breaks=pass==0?BreakIterator.getLineInstance(Locale.ROOT):BreakIterator.getCharacterInstance(Locale.ROOT);
            breaks.setText(text);
            int cut=0,best=Integer.MAX_VALUE;
            for(int at=breaks.next();at!=BreakIterator.DONE&&at<text.length();at=breaks.next()){
                if(inside[at])continue;
                int score=Math.abs(text.length()/2-at);
                if(pass==0){
                    int end=at;
                    while(end>0&&space(text.charAt(end-1)))end--;
                    if(end>0&&",;:，；：、—".indexOf(text.charAt(end-1))>=0)score-=text.length()/6;
                }
                if(score<best){best=score;cut=at;}
            }
            if(cut>0)return cut;
        }
        throw new IllegalStateException();
    }
    private void segment(String part,StringBuilder result,boolean continues)throws InterruptedException {
        // Keep grammatical number words when the original decoding worked.
        // A digit/word mismatch gets one retry with unambiguous quantities.
        int mark=result.length();
        try{decode(part,result,continues);}
        catch(Unreliable rejected){
            String normalized=Quantity494.spoken(part,sourceTag,targetTag);
            if(normalized.equals(part))throw rejected;
            result.setLength(mark);
            decode(normalized,result,continues);
        }
    }
    private void decode(String part,StringBuilder result,boolean continues)throws InterruptedException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        if(part.codePoints().noneMatch(Character::isLetter)){
            result.append(part);return;
        }
        int start=0,end=part.length();
        while(start<end&&space(part.charAt(start)))start++;
        while(end>start&&space(part.charAt(end-1)))end--;
        String text=part.substring(start,end);
        if(INLINE.matcher(text).matches()){result.append(part);return;}
        result.append(part,0,start);
        int[] pieces=mad!=null?mad.encode(prefix+text):opus!=null?opus.encode(text):nllbPieces(nllb,text);
        if(pieces.length>LIMIT){
            int cut=splitPoint(text);
            segment(text.substring(0,cut),result,true);
            segment(text.substring(cut),result,continues);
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
            String answer=null;
            boolean compare=nllb!=null&&compare(strategy,sourceTag,targetTag,text,pieces.length);
            boolean georgian="kat_Geor".equals(targetTag)&&"eng_Latn".equals(sourceTag)
                    &&!OLD_GEORGIAN.matcher(text).find();
            boolean labeled=georgian&&compare&&pieces.length<=12
                    &&text.indexOf(96)<0&&text.codePoints().noneMatch(Character::isDigit);
            if(labeled){
                try{
                    answer=georgianTranslation(text,sequence,continues,"ქართული:");
                }catch(IllegalStateException rejected){
                    // A missing or changed label cannot safely be removed. Try the plain input.
                }
            }
            if(compare&&answer==null){
                try{
                    answer=checkedTranslation(text,beam(text,sequence),continues);
                }catch(IllegalStateException rejected){
                    // Retry the same local model with the original decoder if validation fails.
                }
            }
            if(answer==null){
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                try{
                    answer=checkedTranslation(text,Native48.generate(data,sequence,decodeTarget(),Thread.currentThread()),continues);
                }catch(IllegalStateException rejected){
                    // A rejected short greedy answer can be recovered without any online fallback.
                    if(compare||nllb==null||!"auto".equals(strategy)||pieces.length>32)throw rejected;
                    if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                    answer=checkedTranslation(text,beam(text,sequence),continues);
                }
            }
            if(georgian&&OLD_GEORGIAN.matcher(answer).find())
                answer=georgianTranslation(text,sequence,continues,labeled?"ტექსტი:":"ქართული:");
            result.append(answer);
        }
        result.append(part,end,part.length());
    }
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}]++");
    // Back-translation can prefer a generic question, or be dominated by a copied
    // identifier. In these cases retain the original forward-only beam scores.
    static boolean enoughContext(String text){
        if(text.indexOf('?')>=0||text.indexOf('？')>=0||text.indexOf('؟')>=0||
                text.indexOf('¿')>=0||text.indexOf('፧')>=0||text.indexOf('՞')>=0||
                text.indexOf('`')>=0||text.codePoints().anyMatch(Character::isDigit))return false;
        Matcher words=WORD.matcher(text);
        return words.find()&&words.find()&&words.find();
    }
    private int[] beam(String text,int[] sequence)throws InterruptedException{
        return sequence.length<=22&&enoughContext(text)
                ?Native48.generateRanked(data,sequence,destination,Thread.currentThread())
                :Native48.generateBeam(data,sequence,destination,Thread.currentThread());
    }
    // Conversational EN -> KA can produce garbled words, often with obsolete
    // letters (especially ჲ). Condition short phrases on a modern Georgian label
    // and preserve the original language ID, validated source pieces and EOS.
    private static final Pattern OLD_GEORGIAN=Pattern.compile("[ჱ-ჵ]");
    private String georgianTranslation(String text,int[] sequence,boolean continues,String heading)throws InterruptedException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        int[] label=nllb.encode(heading);
        if(sequence.length+label.length>LIMIT+2)throw new Unreliable();
        int[] labeled=new int[sequence.length+label.length];
        labeled[0]=language;
        System.arraycopy(label,0,labeled,1,label.length);
        System.arraycopy(sequence,1,labeled,1+label.length,sequence.length-1);
        int[] generated=Native48.generateBeam(data,labeled,destination,Thread.currentThread());
        return checkedTranslation(text,georgianBody(nllb.decode(generated),heading),continues);
    }
    static String georgianBody(String generated,String heading){
        if(!generated.startsWith(heading+" "))throw new Unreliable();
        String body=generated.substring(heading.length()).trim();
        if(body.contains(heading)||OLD_GEORGIAN.matcher(body).find()
                ||body.codePoints().noneMatch(cp->cp>='ა'&&cp<='ჰ'))throw new Unreliable();
        return body;
    }
    private String checkedTranslation(String text,int[] generated,boolean continues){
        if(opus!=null&&opus.eos()==524){
            for(int token:generated)if(token>=802&&token<=6467)throw new IllegalStateException();
        }
        String translated=mad!=null?mad.decode(generated):opus!=null?opus.decode(generated):nllb.decode(generated);
        return checkedTranslation(text,translated.trim(),continues);
    }
    private String checkedTranslation(String text,String translated,boolean continues){
        if(text.indexOf('`')<0)translated=Meaning494.clocks(translated);
        translated=preserveTime(text,translated);
        translated=preserveScale(text,translated);
        translated=preserveCodes(text,translated);
        if(!sourceTag.isEmpty()&&text.indexOf('`')<0){
            translated=Meaning494.clarify(sourceTag,targetTag,text,translated);
            translated=Sense499.clarify(sourceTag,targetTag,text,translated);
            translated=Everyday410.clarify(sourceTag,targetTag,text,translated);
            translated=Cross410.clarify(sourceTag,targetTag,text,translated);
            translated=Instructions410.clarify(sourceTag,targetTag,text,translated);
            translated=TimeMode410.correct(sourceTag,targetTag,text,translated);
            translated=Context410.correct(sourceTag,targetTag,text,translated);
            translated=Situations411.correct(sourceTag,targetTag,text,translated);
            translated=Periods411.correct(sourceTag,targetTag,text,translated);
            translated=Transit411.correct(sourceTag,targetTag,text,translated);
            translated=Precision411.correct(sourceTag,targetTag,text,translated);
            translated=Direction411.correct(sourceTag,targetTag,text,translated);
            translated=Grammar411.correct(sourceTag,targetTag,text,translated);
            translated=Context412.correct(sourceTag,targetTag,text,translated);
            translated=Weekly412.correct(sourceTag,targetTag,text,translated);
            translated=Usage412.correct(sourceTag,targetTag,text,translated);
            translated=Aspect412.correct(sourceTag,targetTag,text,translated);
            translated=Choices412.correct(sourceTag,targetTag,text,translated);
            translated=Place412.correct(sourceTag,targetTag,text,translated);
            translated=Location413.correct(sourceTag,targetTag,text,translated);
            translated=Slavic413.correct(sourceTag,targetTag,text,translated);
            translated=French413.correct(sourceTag,targetTag,text,translated);
            translated=Gerund413.correct(sourceTag,targetTag,text,translated);
            translated=Roles413.correct(sourceTag,targetTag,text,translated);
            translated=English413.correct(sourceTag,targetTag,text,translated);
            translated=Service413.correct(sourceTag,targetTag,text,translated);
            translated=Euro413.correct(sourceTag,targetTag,text,translated);
            translated=Views414.correct(sourceTag,targetTag,text,translated);
            translated=Retail414.correct(sourceTag,targetTag,text,translated);
            translated=Consistency414.correct(sourceTag,targetTag,text,translated);
            translated=German414.correct(sourceTag,targetTag,text,translated);
            if ("rus_Cyrl".equals(sourceTag) && "eng_Latn".equals(targetTag))
                translated=Places414.fix(text,translated);
            if ("eng_Latn".equals(sourceTag) && "deu_Latn".equals(targetTag))
                translated=Temporal414.fix(text,translated);
            translated=Weather414.fix(sourceTag,targetTag,text,translated);
            if ("rus_Cyrl".equals(sourceTag) && "eng_Latn".equals(targetTag)) {
                translated=Plans415.fix(text,translated);
                translated=PostTime415.fix(text,translated);
                translated=Everyday416.fix(text,translated);
                translated=Requests416.fix(text,translated);
                translated=Journey416.fix(text,translated);
                translated=Details417.fix(text,translated);
                translated=Errands417.fix(text,translated);
                translated=Plans417.fix(text,translated);
                translated=Context418.fix(text,translated);
                translated=Russian418.fix(text,translated);
            } else if ("eng_Latn".equals(sourceTag) && "rus_Cyrl".equals(targetTag)) {
                translated=Arrivals415.fix(text,translated);
                translated=Appointments415.fix(text,translated);
                translated=Household416.fix(text,translated);
                translated=Service416.fix(text,translated);
                translated=Paths416.fix(text,translated);
                translated=Everyday417.fix(text,translated);
                translated=Requests417.fix(text,translated);
                translated=Transit417.fix(text,translated);
            }
            if ("deu_Latn".equals(sourceTag) && "eng_Latn".equals(targetTag))
                translated=Admission416.fix(text,translated);
            translated=Transit416.fix(sourceTag,targetTag,text,translated);
            translated=German416.fix(sourceTag,targetTag,text,translated);
            translated=Idiom416.fix(sourceTag,targetTag,text,translated);
            translated=Idioms417.fix(sourceTag,targetTag,text,translated);
            translated=Usage418.fix(sourceTag,targetTag,text,translated);
            translated=Nuance418.fix(sourceTag,targetTag,text,translated);
            translated=Idiom418.fix(sourceTag,targetTag,text,translated);
            translated=DomesticSense.fix(sourceTag,targetTag,text,translated);
            translated=EverydayUsage.fix(sourceTag,targetTag,text,translated);
            translated=EuropeanSense.fix(sourceTag,targetTag,text,translated);
            translated=EverydayContext.fix(sourceTag,targetTag,text,translated);
            translated=VisitWindow.reconcile(sourceTag,targetTag,text,translated);
            if ("spa_Latn".equals(sourceTag) && "eng_Latn".equals(targetTag))
                translated=Alarm417.fix(text,translated);
            translated=Venues415.fix(sourceTag,targetTag,text,translated);
            translated=Reading499.clarify(sourceTag,targetTag,text,translated);
            if(Meaning494.reversed(sourceTag,targetTag,text,translated)||
                    Sense499.reversed(sourceTag,targetTag,text,translated))throw new Unreliable();
        }
        translated=punctuation(text,translated,continues);
        if((nllb==null?unreliable(text,translated):distorted(text,translated))||(mad!=null&&wrongScript(prefix,translated)))throw new Unreliable();
        if(translated.isEmpty()||translated.contains("\ufffd"))throw new IllegalStateException();
        return translated;
    }
}
