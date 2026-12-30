package ru.fraza.translate;

import java.util.regex.Matcher;

/** Case-sensitive Klingon orthography, ConScript pIqaD U+F8D0..F8E9.
 * Leave names in foreign orthographies intact, including their first characters. */
final class Klingon497 {
    private Klingon497(){}
    private static final String[] LETTERS={"a","b","ch","D","e","gh","H","I","j","l","m","n","ng",
            "o","p","q","Q","r","S","t","tlh","u","v","w","y","'"};
    private static boolean word(char c){
        return Character.isLetter(c)||c=='\''||c=='\u02bc'||c=='\u2019';
    }
    private static int letter(String s,int p,int end){
        if(end-p>=3){
            if(s.startsWith("tlh",p))return 20;
            if(s.startsWith("ngh",p))return 11; // n + gh
        }
        if(end-p>=2){
            if(s.startsWith("ch",p))return 2;
            if(s.startsWith("gh",p))return 5;
            if(s.startsWith("ng",p))return 12;
        }
        char c=s.charAt(p);
        if(c=='\u02bc'||c=='\u2019')return 25;
        for(int i=0;i<LETTERS.length;i++)
            if(LETTERS[i].length()==1&&LETTERS[i].charAt(0)==c)return i;
        return -1;
    }
    static String toLatin(String text){return convert(text,true);}
    static String toPiqd(String text){return convert(text,false);}
    private static String convert(String text,boolean latin){
        Matcher literal=Inference48.LITERAL.matcher(text);
        int pos=0;
        StringBuilder out=new StringBuilder(text.length());
        boolean any=false,converted=false;
        while(pos<text.length()){
            boolean found=literal.find();
            int end=found?literal.start():text.length();
            while(pos<end){
                char c=text.charAt(pos);
                if(c>=0xf8d0&&c<=0xf8e9){
                    if(latin){out.append(LETTERS[c-0xf8d0]);converted=true;}
                    else out.append(c);
                    pos++;
                }else if(latin&&c>=0xf8f0&&c<=0xf8f9){
                    out.append((char)('0'+c-0xf8f0));pos++;
                }else if(latin&&(c==0xf8fd||c==0xf8fe)){
                    out.append(c==0xf8fd?',':'.');pos++;
                }else if(!latin&&word(c)){
                    int start=pos,mark=out.length();
                    while(pos<end&&word(text.charAt(pos)))pos++;
                    boolean valid=true,letters=false;
                    for(int p=start;p<pos;){
                        int n=letter(text,p,pos);
                        if(n<0){valid=false;break;}
                        letters|=n!=25;
                        out.append((char)(0xf8d0+n));p+=LETTERS[n].length();
                    }
                    if(valid&&letters)converted=true;
                    else {out.setLength(mark);out.append(text,start,pos);}
                    any|=Character.isLetter(c)||letters;
                }else{
                    any|=Character.isLetter(c);
                    out.append(c);pos++;
                }
            }
            if(!found)break;
            out.append(literal.group());pos=literal.end();
        }
        if(any&&!converted)throw new Inference48.Unreliable();
        return out.toString();
    }
}
