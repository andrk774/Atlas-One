package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repair a shifted half hour or a lost phone setting only when both sides agree on the context. */
final class TimeMode410 {
    private TimeMode410(){}

    private static Pattern words(String body){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_-])(?:"+body+")(?![\\p{L}\\p{M}\\p{N}_-])");
    }
    private static MatchResult single(Pattern p,String text){
        Matcher m=p.matcher(text);
        if(!m.find())return null;
        MatchResult first=m.toMatchResult();
        return m.find()?null:first;
    }
    private static final Pattern PROTECTED=Pattern.compile("[@`{}<>/#=]|[.!?;] +\\p{L}");

    // In German the named hour is still ahead. English "half past" names
    // the hour that has already begun. Keep word times in words for the digit guard.
    private static final String[] DE={"eins","zwei","drei","vier","fünf","sechs","sieben","acht","neun","zehn","elf","zwölf"};
    private static final String[] EN={"one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve"};
    private static final String HOUR=String.join("|",EN);
    private static final Pattern HALF=words("halb +("+String.join("|",DE)+")");
    private static final Pattern NAMED_DE=words(String.join("|",DE));
    private static final Pattern NAMED_EN=words(HOUR);
    private static final Pattern CONTEXT=words("(?:um|gegen|auf|ab|seit|es ist|es war|es wird|schon|erst|kurz vor|kurz nach) +$");
    private static final Pattern AMBIGUOUS=words("nicht|kein|statt|oder|zwischen|bis|sondern|uhrzeit|stunden?|"+
            "minuten?|sekunden?|tage?|jahre?|euro|prozent|viertel|später|früher");
    private static final Pattern EN_CLOCK=words("half +(?:past +)?("+HOUR+")|("+HOUR+") +thirty");
    private static final Pattern NON_CLOCK=words("hours?|minutes?|seconds?|days?|years?|percent|dollars?|euros?|"+
            "not|instead|between|until|quarter|a\\.m|p\\.m");
    private static final Pattern ALARM=words("(?:put|set) ((?:the|my|your|our|his|her|their) alarm(?: clock)?) on $");
    private static final Pattern SET=words("(?:wecker|alarm) auf halb");
    private static final Pattern SETTING=words("eingestellt|gestellt|stellen|einstellen|stelle|stellt|stellst|stell");

    private static String clock(String s,String t,String output){
        MatchResult from=single(HALF,s);
        if(from==null||single(NAMED_DE,s)==null||single(NAMED_EN,t)==null)return output;
        boolean bare=from.start()==0&&s.substring(from.end()).matches("[.!?]?");
        if((!bare&&!CONTEXT.matcher(s.substring(0,from.start())).find())||
                AMBIGUOUS.matcher(s).find()||NON_CLOCK.matcher(t).find()||
                s.codePoints().anyMatch(Character::isDigit)||t.codePoints().anyMatch(Character::isDigit))return output;
        MatchResult to=single(EN_CLOCK,t);
        if(to==null||t.substring(to.end()).matches(" (?:am|pm|thirty)(?:[.!?, ](.*))?"))return output;
        int hour=0;
        while(!from.group(1).equals(DE[hour]))hour++;
        String named=to.group(1)!=null?to.group(1):to.group(2);
        if(!EN[hour].equals(named))return output;
        String previous=EN[(hour+11)%12];
        String corrected=to.group(1)!=null?"half past "+previous:previous+" thirty";
        if(Character.isUpperCase(output.charAt(to.start())))
            corrected=Character.toUpperCase(corrected.charAt(0))+corrected.substring(1);
        String before=output.substring(0,to.start());
        // A German alarm is set "auf" a time. Only fix the literal English
        // preposition when the alarm directly governs this same clock expression.
        Matcher alarm=ALARM.matcher(t.substring(0,to.start()));
        if(alarm.find()&&SET.matcher(s).find()&&SETTING.matcher(s).find()){
            String verb=Character.isUpperCase(output.charAt(alarm.start()))?"Set ":"set ";
            before=output.substring(0,alarm.start())+verb+output.substring(alarm.start(1),alarm.end(1))+" for ";
        }
        return before+corrected+output.substring(to.end());
    }

    // "On silent" and "on" describe different states. Require a phone as
    // subject and an explicit mode, never merely silence or a phone not ringing.
    private static final Pattern PHONE=words("(?:cell ?phone|mobile phone|phone|smartphone)");
    private static final Pattern SILENT=words("(?:cell ?phone|mobile phone|phone|smartphone)"+
            "(?:['’]s| (is|was|has been|had been|will be)) (?:still |already )?"+
            "(?:on silent(?: mode)?|in silent mode|set to silent(?: mode)?)"+
            "(?=[.!?]?$|, | (?:all|since|during|throughout|for|until|today|yesterday|tonight|now|this|every|at|while|when)\\b)");
    private static final Pattern POWER=words("not|never|off|powered|switched|turned|vibrate|mute|silent (?:film|movie|alarm)");
    private static final String FRENCH_PHONE="(?:téléphone(?: portable| mobile)?|(?:mon|ton|son|le|ce|notre|votre|leur) portable|smartphone)";
    private static final Pattern DEVICE=words(FRENCH_PHONE);
    private static final Pattern LIT=words(FRENCH_PHONE+" "+
            "(est|était|sera|a été|avait été|est resté) (?:toujours |déjà |encore )?(allumé)"+
            "(?=[.!?]?$|, | (?:tout|toute|depuis|ce|cette|pendant|durant|hier|aujourd'hui|maintenant|à|pour|quand|lorsque|jusqu)(?!\\p{L}))");
    private static final Pattern OTHER=words("pas|jamais|sans|silence|silencieu(?:x|se)|muet|sonnerie|mode|vibreur|éteint|le son|du son");
    private static final Pattern ENTIRE=words("all (?:morning|afternoon|evening|night|day|week)");
    private static final Pattern PERIOD=words("tout(?:e)? (?:la|le) (?:matinée|journée|soirée|nuit|semaine|jour|matin)");

    private static String mode(String s,String t,String output){
        MatchResult english=single(SILENT,s);
        if(english==null||single(PHONE,s)==null||POWER.matcher(s).find()||
                single(DEVICE,t)==null||OTHER.matcher(t).find())return output;
        MatchResult french=single(LIT,t);
        if(french==null)return output;
        String mode="en mode silencieux";
        if("has been".equals(english.group(1))&&ENTIRE.matcher(s).find()&&PERIOD.matcher(t).find()&&
                t.substring(french.start(1),french.start(2)).equals("est "))mode="resté "+mode;
        return output.substring(0,french.start(2))+mode+output.substring(french.end(2));
    }

    static String correct(String source,String target,String input,String output){
        boolean deEn="deu_Latn".equals(source)&&"eng_Latn".equals(target);
        if(!deEn&&!("eng_Latn".equals(source)&&"fra_Latn".equals(target)))return output;
        if(input.length()>200||output.length()>300||PROTECTED.matcher(input).find()||
                PROTECTED.matcher(output).find()||Inference48.LITERAL.matcher(input).find()||
                Inference48.LITERAL.matcher(output).find())return output;
        String s=input.toLowerCase(Locale.ROOT),t=output.toLowerCase(Locale.ROOT);
        if(s.length()!=input.length()||t.length()!=output.length())return output;
        return deEn?clock(s,t,output):mode(s,t,output);
    }
}
