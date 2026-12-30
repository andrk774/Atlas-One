package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Eastern Canadian Inuktitut. The normal output uses separate a + i signs,
 * but also reads the Nunavik ai series and older spelling of clusters. */
final class Inuktitut497 {
    private Inuktitut497(){}
    // Unicode Canadian Aboriginal Syllabics. Columns are i, ii, u, uu, a,
    // aa, ai and the syllable-final consonant. A dash means no single sign.
    private static final String[] ONSET={"","p","t","k","g","m","n","l","s","j","r","v","q","ng","nng","ł","h"};
    private static final String[] END={"i","ii","u","uu","a","aa","ai",""};
    private static final String[] ROW={
            "ᐃᐄᐅᐆᐊᐋᐁ-","ᐱᐲᐳᐴᐸᐹᐯᑉ","ᑎᑏᑐᑑᑕᑖᑌᑦ","ᑭᑮᑯᑰᑲᑳᑫᒃ",
            "ᒋᒌᒍᒎᒐᒑᒉᒡ","ᒥᒦᒧᒨᒪᒫᒣᒻ","ᓂᓃᓄᓅᓇᓈᓀᓐ","ᓕᓖᓗᓘᓚᓛᓓᓪ",
            "ᓯᓰᓱᓲᓴᓵᓭᔅ","ᔨᔩᔪᔫᔭᔮᔦᔾ","ᕆᕇᕈᕉᕋᕌᕃᕐ","ᕕᕖᕗᕘᕙᕚᕓᕝ",
            "ᕿᖀᖁᖂᖃᖄᙯᖅ","ᖏᖐᖑᖒᖓᖔᙰᖕ","ᙱᙲᙳᙴᙵᙶ-ᖖ","ᖠᖡᖢᖣᖤᖥ-ᖦ","ᕵᕶᕷᕸᕹᕺᕴᕻ"};
    private static final Pattern TOKEN=Pattern.compile(Inference48.LITERAL.pattern()
            +"|\\p{Nd}++[\\p{Z}\\t]*+(?:°[CF]|kg|mg|g|km|cm|mm|m|ml|MB|GB|TB)(?!\\p{L})"
            +"|[\\p{L}\\p{M}\\p{N}_&]+");
    static String toSyllabics(String s){return convert(s,true);}
    static String toLatin(String s){return convert(s,false);}

    private static String convert(String s,boolean toSyllabics){
        StringBuilder out=new StringBuilder(s.length());
        Matcher tokens=TOKEN.matcher(s);
        boolean letters=false,converted=false;
        int pos=0;
        while(tokens.find()){
            out.append(s,pos,tokens.start());
            pos=tokens.end();
            String word=tokens.group();
            if(Inference48.LITERAL.matcher(word).matches()||word.indexOf('_')>=0
                    ||word.codePoints().anyMatch(Character::isDigit)||word.codePoints().noneMatch(Character::isLetter)){
                out.append(word);
                continue;
            }
            letters=true;
            String result=toSyllabics?syllabics(word):latin(word);
            if(result==null)out.append(word); // leave foreign names intact
            else{out.append(result);converted=true;}
        }
        if(letters&&!converted)throw new Inference48.Unreliable();
        return out.append(s,pos,s.length()).toString();
    }
    private static String syllabics(String input){
        // Accept legacy spellings also present in the offline dictionary.
        String word=input.toLowerCase(Locale.ROOT).replace('o','u').replace('f','v')
                .replace('y','j').replace('c','g').replace("ŋ","ng")
                .replace("lh","ł").replace('&','ł').replace("e","ai");
        StringBuilder out=new StringBuilder(word.length());
        for(int i=0;i<word.length();){
            int row=0;
            if(word.startsWith("nng",i)){row=14;i+=3;}
            else if(word.startsWith("ng",i)){row=13;i+=2;}
            else if("iua".indexOf(word.charAt(i))<0){
                char c=word.charAt(i++);
                // A doubled q uses the q final followed by the k series.
                if(c=='q'&&i>1&&word.charAt(i-2)=='q')c='k';
                for(row=1;row<ONSET.length;row++)
                    if(ONSET[row].length()==1&&ONSET[row].charAt(0)==c)break;
                if(row==ONSET.length)return null;
            }
            int vowel=i==word.length()?-1:"iua".indexOf(word.charAt(i));
            int column=7;
            if(vowel>=0){
                column=vowel*2;
                char v=word.charAt(i++);
                if(i<word.length()&&word.charAt(i)==v){column++;i++;}
            }
            out.append(ROW[row].charAt(column));
        }
        return out.toString();
    }
    private static String latin(String word){
        StringBuilder out=new StringBuilder(word.length()*2);
        for(int i=0;i<word.length();i++){
            char ch=word.charAt(i),prev=i==0?0:word.charAt(i-1);
            if(ch=='ᐦ'||ch=='ᕼ'){out.append('h');continue;}
            if(ch=='ᕂ')ch='ᕃ';
            int row=0,col=-1;
            while(row<ROW.length&&(col=ROW[row].indexOf(ch))<0)row++;
            if(col<0){
                if(Character.UnicodeScript.of(ch)==Character.UnicodeScript.CANADIAN_ABORIGINAL)
                    throw new Inference48.Unreliable();
                return null;
            }
            String onset=ONSET[row];
            if(prev=='ᖅ'&&onset.equals("k"))onset="q";
            if(prev=='ᕐ'&&onset.equals("k")&&col!=7){out.setLength(out.length()-1);onset="q";}
            if((prev=='ᖕ'||prev=='ᖖ')&&onset.equals("g"))onset="";
            if(prev=='ᖕ'&&onset.equals("ng"))out.setLength(out.length()-1);
            out.append(onset).append(END[col]);
        }
        return out.toString();
    }
}
