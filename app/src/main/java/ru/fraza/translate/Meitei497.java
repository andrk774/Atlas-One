package ru.fraza.translate;

import java.util.regex.Matcher;

/**
 * Modern Meetei Mayek and the Bengali spelling of Manipuri (mni_Beng).
 * See Unicode blocks U+ABC0, U+0980. Bengali has no distinct lonsum forms,
 * and several Bengali spellings share one Mayek letter. The rules therefore
 * choose a spelling by syllable position, not a reversible substitution.
 */
final class Meitei497 {
    private Meitei497(){}
    private static final String BASE="কসলমপনচতখঙথৱয়হউইফঅগঝরবজদঘধভ"; // U+ABC0..ABDA
    private static final String FINAL="কলমপনতঙই"; // U+ABDB..ABE2
    private static final String SIGNS="োিােৌুৈ"; // U+ABE3..ABE9
    private static final String VOWELS="ওইআএঔউঐ";
    static String toBengali(String text){return convert(text,true);}
    static String toMeitei(String text){return convert(text,false);}

    private static String convert(String text,boolean toBengali){
        StringBuilder out=new StringBuilder(text.length());
        Matcher literal=Inference48.LITERAL.matcher(text);
        boolean letters=false,converted=false;
        int pos=0;
        do{
            boolean found=literal.find();
            int end=found?literal.start():text.length();
            while(pos<end){
                int cp=text.codePointAt(pos);
                if(inWord(cp,toBengali)){
                    int start=pos;
                    do{
                        if(Character.isLetter(text.charAt(pos)))converted=true;
                    }while(++pos<end&&inWord(text.charAt(pos),toBengali));
                    String word=text.substring(start,pos);
                    if(toBengali)bengali(word,out);
                    else mayek(word,out);
                    continue;
                }
                if(Character.isLetter(cp)){
                    letters=true;
                    if(Character.UnicodeScript.of(cp)!=Character.UnicodeScript.LATIN)
                        throw new Inference48.Unreliable();
                }
                pos+=Character.charCount(cp);
                if(toBengali&&cp>='꯰'&&cp<='꯹')cp+='০'-'꯰';
                else if(!toBengali&&cp>='০'&&cp<='৯')cp+='꯰'-'০';
                else if(toBengali&&cp=='꯫')cp='।';
                else if(!toBengali&&cp=='।')cp='꯫';
                out.appendCodePoint(cp);
            }
            if(!found)break;
            out.append(text,pos,literal.end());
            pos=literal.end();
        }while(pos<text.length());
        if(letters&&!converted)throw new Inference48.Unreliable();
        return out.toString();
    }
    private static boolean inWord(int c,boolean mayek){
        return mayek?(c>=0xabc0&&c<=0xabea)||c==0xabed:c>=0x0981&&c<=0x09e3||c==0x09f0||c==0x09f1;
    }
    private static char at(String s,int pos){
        return pos<0||pos>=s.length()?0:s.charAt(pos);
    }
    private static void bengali(String word,StringBuilder out){
        for(int i=0;i<word.length();i++){
            char c=word.charAt(i),next=at(word,i+1),prev=at(word,i-1);
            if(c=='ꯑ'&&next>='ꯣ'&&next<='ꯩ'){
                out.append(VOWELS.charAt(next-'ꯣ'));i++;
            }else if(c=='ꯌ')out.append(prev=='꯭'?"য":"য়");
            else if(c=='ꯋ'&&prev=='꯭')out.append('ব');
            else if(c=='ꯁ'&&next=='꯭'&&at(word,i+2)=='ꯇ'){out.append("ষ্ট");i+=2;}
            else if(c=='ꯁ'&&(next=='ꯤ'&&at(word,i+2)=='ꯡ'&&prev!='ꯏ'||next=='ꯥ'||next=='ꯤ'&&prev=='ꯡ'))out.append('শ');
            else if(c>='ꯀ'&&c<='ꯚ')out.append(BASE.charAt(c-'ꯀ'));
            else if(c=='ꯠ')out.append(next=='ꯇ'||next=='ꯊ'?"ত্":next==0&&prev=='ꯔ'?"ত":"ৎ");
            else if(c=='ꯪ'||c=='ꯡ')out.append('ং');
            else if(c>='ꯛ'&&c<='ꯢ'){
                out.append(FINAL.charAt(c-'ꯛ'));
                // A medial coda may require a hasanta to suppress the inherent vowel.
                if(c=='ꯛ'&&"ꯀꯂꯇꯅꯁꯕ".indexOf(next)>=0
                        ||c=='ꯟ'&&"ꯅꯗꯇꯊꯁ".indexOf(next)>=0
                        ||c=='ꯝ'&&("ꯕꯃꯂ".indexOf(next)>=0||next=='ꯅ'&&at(word,i+2)=='ꯥ')
                        ||c=='ꯜ'&&next=='ꯂ'||c=='ꯞ'&&next=='ꯄ')out.append('্');
            }else if(c=='ꯤ'&&(prev=='ꯒ'||prev=='ꯀ'&&next==0||prev=='ꯃ'&&(next=='ꯑ'||next==0)))out.append('ী');
            else if(c>='ꯣ'&&c<='ꯩ')out.append(SIGNS.charAt(c-'ꯣ'));
            else if(c=='꯭')out.append('্');
            else throw new Inference48.Unreliable();
        }
    }
    private static boolean vowelSign(char c){return SIGNS.indexOf(c)>=0;}
    private static boolean fullVowel(char c){return c=='অ'||VOWELS.indexOf(c)>=0;}
    private static boolean explicit(char c){return vowelSign(c)||"আওঔএঐ".indexOf(c)>=0;}
    private static boolean coda(char c){return c>='ꯛ'&&c<='ꯢ'||c=='ꯪ';}
    private static void mayek(String input,StringBuilder out){
        // Resolve decomposed vowels and nukta first, then fold distinctions
        // absent in modern Mayek. Do not normalize unrelated user text.
        String word=input.replace("য়","য়").replace("ড়","র").replace("ঢ়","র")
                .replace("ো","ো").replace("ৌ","ৌ").replace("াে","ো")
                .replace('ী','ি').replace('ূ','ু').replace('ঈ','ই').replace('ঊ','উ')
                .replace('ট','ত').replace('ঠ','থ').replace('ড','দ').replace('ঢ','ধ')
                .replace('ড়','র').replace('ঢ়','র').replace('ৰ','র').replace('ণ','ন')
                .replace('শ','স').replace('ষ','স').replace('ছ','চ').replace('ঞ','ন')
                .replace("ৃ","্রি").replace("ঋ","রি").replace("ঁ","");
        int start=out.length();
        for(int i=0;i<word.length();i++){
            char c=word.charAt(i),prev=at(word,i-1),next=at(word,i+1),after=at(word,i+2);
            char last=out.length()==start?0:out.charAt(out.length()-1);
            if(c=='্'){
                if(next!=0&&!coda(last)&&(prev!='র'||i==1))out.append('꯭');
                continue;
            }
            if(c=='ৎ'){out.append('ꯠ');continue;}
            if(c=='ং'){out.append(explicit(prev)?'ꯡ':'ꯪ');continue;}
            if(vowelSign(c)){out.append((char)('ꯣ'+SIGNS.indexOf(c)));continue;}
            if(c=='য')c='য়';
            if(c=='ব'&&last=='꯭')c='ৱ';
            if((c=='ই'||c=='য়')&&"াোুআওউ".indexOf(prev)>=0&&!vowelSign(next)){
                out.append('ꯢ');continue;
            }
            if(fullVowel(c)&&c!='ই'&&c!='উ'){
                out.append('ꯑ');
                if(c!='অ')out.append((char)('ꯣ'+VOWELS.indexOf(c)));
                continue;
            }
            int base=BASE.indexOf(c);
            if(base<0)throw new Inference48.Unreliable();
            int end=FINAL.indexOf(c);
            // An explicit vowel starts a syllable. Otherwise, a stop, nasal or
            // lateral following an open syllable can close it. Never consume
            // two codas in succession or break an initial consonant cluster.
            boolean close=end>=0&&c!='ই'&&last!=0&&!coda(last)&&last!='꯭'
                    &&!vowelSign(next)&&next!='ং'&&!fullVowel(next);
            if(close&&next=='্'&&(after=='য'||after=='র'))close=false;
            if(close&&next!=0&&next!='্'&&FINAL.indexOf(next)>=0&&(after==0||after=='্'))close=false;
            if(close&&c=='ঙ'&&!explicit(prev))out.append('ꯪ');
            else out.append(close?(char)('ꯛ'+end):(char)('ꯀ'+base));
        }
    }
}
