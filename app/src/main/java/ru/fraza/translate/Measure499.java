package ru.fraza.translate;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Make explicit quantities visible to the existing numeric checks before translation. */
final class Measure499 {
    private Measure499(){}

    // A separate preposition is required. In particular, "2 h 30" alone may be a duration.
    private static final String START="(?iu)(?<![^\\p{Zs}])";
    private static final String SPACE="\\p{Zs}++";
    private static final String END="(?=$|[\\p{Zs}!?;)]|[.,](?![\\p{L}\\p{M}\\p{N}_]))";
    private static final Pattern CLOCK=Pattern.compile(START+"((?:à|vers)"+SPACE+")"+
            "([01]?[0-9]|2[0-3])"+SPACE+"h"+SPACE+"([0-5][0-9])"+END);
    private static final Pattern HALF=Pattern.compile(START+"(de"+SPACE+")medio"+SPACE+"litro"+END);

    // Do not reinterpret the end of "de 9 h à 10 h 30" as an independent appointment.
    private static final Pattern BEFORE=Pattern.compile("(?iu)(?:[\\p{N}–—−+/-]|\\p{N}h|\\b(?:h|min|heures?|midi|minuit|matin|soir|demie?|quart))"+SPACE+"$");
    private static final Pattern AFTER=Pattern.compile("(?iu)"+SPACE+
            "(?:[\\p{N}–—−+/:=-]|(?:à|jusqu|min|minutes?|secondes?|s|a|hasta|por)(?![\\p{L}\\p{M}\\p{N}_])|y"+SPACE+"medio\\b)");

    static String prepare(String src,String dst,String text){
        if(!"eng_Latn".equals(dst)||text.indexOf('`')>=0)return text;
        boolean french="fra_Latn".equals(src);
        if(!french&&!"spa_Latn".equals(src))return text;
        Matcher match=(french?CLOCK:HALF).matcher(text);
        StringBuffer out=null;
        while(match.find()){
            if(french&&BEFORE.matcher(text).region(Math.max(0,match.start()-32),match.start()).find())continue;
            if(AFTER.matcher(text).region(match.end(),text.length()).lookingAt())continue;
            if(out==null)out=new StringBuffer();
            match.appendReplacement(out,french?"$1$2:$3":match.group(1)+"0,5 litros");
        }
        return out==null?text:match.appendTail(out).toString();
    }
}
