package ru.fraza.translate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Bounded second opinion for short, plain English statements on weak routes.
 * The reverse model provides evidence for ranking, never the text to display.
 * A weak score alone does not prove the translation is wrong. */
final class Refine499 {
    private Refine499(){}
    private static final Pattern SIMPLE=Pattern.compile("[A-Za-z]+(?: [a-z]+){2,12}\\.?");
    private static final Pattern RISK=Pattern.compile(
        "(?i)\\b(?:not|never|none|no|neither|nor|nothing|without|except|unless|only|cannot|must|may|might|could|should|would|before|after|under|above|more|less|than|if|until|or|but|and|from|to)\\b|n['’]t\\b");
    private static final Pattern FILLER=Pattern.compile(
        "a|an|the|is|am|are|was|were|be|been|being|do|does|did|in|of|at|on|for|with|by");
    private static final Pattern PERSON=Pattern.compile(
        "\\b(i|me|mine|my|we|our|us|you|your|he|she|her|his|him)\\b");
    private static final Pattern TRUNCATED=Pattern.compile("(?i).*\\b(?:of|in|on|with|from|to) (?:the|a|an)\\s*");
    // Tongan fakauʻa is a letter (U+02BB), not the opening quote that
    // the multilingual tokenizer sometimes inserts as a standalone token.
    private static final Pattern STOP=Pattern.compile("(?<!\\S)‘ +(?=[aeiouāēīōūAEIOUĀĒĪŌŪ])");
    static String tongan(String s){
        if(s.indexOf('‘')<0||s.indexOf('’')>=0||s.indexOf((char)96)>=0||s.contains("://")||s.indexOf('@')>=0)return s;
        java.util.regex.Matcher m=STOP.matcher(s);
        return m.find()&&m.find()?m.replaceAll("ʻ"):s;
    }
    static String english(String source,String translated){
        if(source.indexOf('ʻ')>=0&&source.indexOf('‘')<0&&translated.startsWith("‘ ")&&
                translated.indexOf('’')<0&&translated.indexOf('‘',1)<0)return translated.substring(2);
        return translated;
    }
    static boolean enabled(String tag,String input,String mode){
        switch(tag){
            case "+abk":
            case "+b:cos":case "+b:yua":
            case "dik_Latn":case "nus_Latn":case "ibo_Latn":case "shn_Mymr":
                return "auto".equals(mode)&&input.length()<=108&&SIMPLE.matcher(input).matches()
                        &&!RISK.matcher(input).find()&&!PERSON.matcher(input.toLowerCase(Locale.ROOT)).find()
                        &&content(input).size()>=3;
            default:return false;
        }
    }
    static boolean alternateDecoder(String tag){
        return tag.startsWith("+")||tag.equals("dik_Latn");
    }
    private static String stem(String w){
        switch(w){
            case "children":case "child":case "kid":case "kids":return "child";
            case "men":return "man";
            case "women":return "woman";
            case "people":return "person";
        }
        if(w.length()>4&&w.endsWith("ies"))return w.substring(0,w.length()-3)+"y";
        if(w.length()>5&&w.endsWith("ing")){
            int n=w.length()-3;
            if(n>2&&w.charAt(n-2)==w.charAt(n-1)&&"bdgmnprt".indexOf(w.charAt(n-1))>=0)n--;
            return w.substring(0,n);
        }
        if(w.length()>3&&w.endsWith("s")&&!w.endsWith("ss")&&!w.endsWith("us")&&!w.endsWith("is"))
            return w.substring(0,w.length()-1);
        return w;
    }
    private static List<String> content(String s){
        List<String> a=new ArrayList<>();
        for(String w:s.toLowerCase(Locale.ROOT).split("[^a-z]+")){
            if(!w.isEmpty()&&!FILLER.matcher(w).matches())a.add(stem(w));
        }
        return a;
    }
    // Longest common subsequence: a subject/object swap cannot earn full marks.
    static double score(String input,String reverse){
        if(reverse.isEmpty()||reverse.length()>300||RISK.matcher(reverse).find())return 0;
        List<String> a=content(input),b=content(reverse);
        if(a.isEmpty()||b.isEmpty())return 0;
        int[] row=new int[b.size()+1];
        for(String token:a){
            int diagonal=0;
            for(int j=1;j<row.length;j++){
                int old=row[j];
                row[j]=token.equals(b.get(j-1))?diagonal+1:Math.max(old,row[j-1]);
                diagonal=old;
            }
        }
        return 2.0*row[b.size()]/(a.size()+b.size());
    }
    // Stemming should not reward replacing an explicitly retained plural
    // with a singular (or a changed irregular count such as children/child).
    static boolean losesPlural(String input,String current,String alternative){
        List<String> before=java.util.Arrays.asList(current.toLowerCase(Locale.ROOT).split("[^a-z]+"));
        List<String> after=java.util.Arrays.asList(alternative.toLowerCase(Locale.ROOT).split("[^a-z]+"));
        for(String w:input.toLowerCase(Locale.ROOT).split("[^a-z]+")){
            if(!before.contains(w)||after.contains(w))continue;
            String singular=stem(w);
            if(!singular.equals(w)&&!w.endsWith("ing")&&after.contains(singular))return true;
        }
        return false;
    }
    interface Decode {String run(String text,boolean greedy)throws InterruptedException;}
    static String select(String text,boolean greedyRoute,Decode forward,Decode backward)throws InterruptedException{
        String first=forward.run(text,false);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        String back;
        try{back=backward.run(first,false);}
        catch(IllegalStateException|UnsupportedOperationException e){return first;}
        double best=score(text,back);
        if(best>=.94)return first;
        // At most one alternative: the default beam versus greedy, or
        // retokenizing a terminal full stop for NLLB with its usual beam.
        String variant=greedyRoute?text:text.endsWith(".")?text.substring(0,text.length()-1):text+".";
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        try{
            String next=forward.run(variant,greedyRoute);
            if(!next.equals(first)&&!Inference48.unreliable(text,next)){
                // A single fragment from a long input is a special case. A
                // much longer alternative otherwise risks inventing a clause.
                boolean fragment=first.length()*4<text.length()&&content(back).size()<=1;
                if(!fragment&&next.length()>Math.max(12,first.length()*7/4))return first;
                String check=backward.run(next,false);
                if(losesPlural(text,back,check))return first;
                double candidate=score(text,check);
                if(fragment&&best==0&&next.length()>first.length()*2&&next.length()<text.length()*2&&check.length()<=text.length()*2){
                    List<String> src=content(text),out=content(check.replaceFirst("(?i)^(?:our|their) +",""));
                    if(src.size()>2&&out.size()>1&&out.get(0).equals(src.get(0))&&out.get(1).equals(src.get(1))
                            &&!check.matches("(?i).*\\b(?:not|never|no|without|cannot|none|nobody|nothing|unless)\\b.*"))return next;
                }
                if(candidate>=.65&&candidate>=best+.13&&
                        !PERSON.matcher(check.toLowerCase(Locale.ROOT)).find()&&
                        !TRUNCATED.matcher(check).matches()){
                    if(!greedyRoute&&text.endsWith(".")&&
                            (Character.isLetterOrDigit(next.codePointBefore(next.length()))||
                            Character.getType(next.codePointBefore(next.length()))==Character.NON_SPACING_MARK))
                        return next+(next.codePoints().anyMatch(c->c>=0x1000&&c<=0x109f)?"။":".");
                    if(!greedyRoute&&!text.endsWith(".")&&next.endsWith("."))return next.substring(0,next.length()-1);
                    return next;
                }
            }
        }catch(IllegalStateException|UnsupportedOperationException ignored){
            // Failure of a supplementary probe must not hide a valid primary.
        }
        return first;
    }
    static String translate(String text,boolean greedyRoute,Inference48 forward,Inference48 reverse,Locale locale)
            throws InterruptedException{
        return select(text,greedyRoute,(s,greedy)->{
            try{return forward.strategy(greedy?"alternate":"auto").translate(s,Locale.ENGLISH);}
            finally{forward.strategy("auto");}
        },(s,ignored)->reverse.translate(s,locale));
    }
}
