package ru.fraza.translate;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
import java.util.zip.GZIPInputStream;
import static ru.fraza.translate.Engine46.Failure;

/** Local phrase tables shared by text, captions, OCR and the reader. No service or model dependency. */
final class Offline47 {
    static final String ID="builtin47";
    private static final String ROOT="language/offline47/";
    static final class Language {
        final String tag,file,name;
        final int count;
        Language(String[] row){
            tag=row[0];file=row[1];count=Integer.parseInt(row[2]);name=row[3];
        }
    }
    private static volatile Map<String,Language> index;
    static Map<String,Language> languages(Context context){
        Map<String,Language> cached=index;
        if(cached!=null)return cached;
        Map<String,Language> rows=new LinkedHashMap<>();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(context.getAssets().open(ROOT+"index.tsv"),StandardCharsets.UTF_8))){
            String line;
            while((line=reader.readLine())!=null){
                Language lang=new Language(line.split("\t"));
                if(!lang.file.matches("[a-zA-Z0-9-]+")||lang.count<=0)throw new IOException();
                rows.put(lang.tag,lang);
            }
            if(rows.size()!=233)throw new IOException();
        }catch(IOException|RuntimeException missing){return Collections.emptyMap();}
        return index=Collections.unmodifiableMap(rows);
    }
    static String label(String tag){
        Language lang=index==null?null:index.get(tag);
        return lang==null?null:lang.name;
    }
    static boolean available(Context c,String from,String to){
        Map<String,Language> codes=languages(c);
        return codes.containsKey(from)&&codes.containsKey(to)&&!from.equals(to);
    }
    private static final Pattern WHITE=Pattern.compile("[\\s\\p{Z}]+");
    private static final String STOPS=".!?。！？؟…।॥۔။።፧։";
    private static final Pattern EDGE=Pattern.compile("^[«“„¿¡\\s\\p{Z}]+|[,;:、،؛၊"+STOPS+"»”\\s\\p{Z}]+$");
    private static final Pattern WRAPPER=Pattern.compile("^[«“„]+|[»”]+[,;:、،؛၊"+STOPS+"]*$");
    private static final Pattern TRAILING_STOP=Pattern.compile("["+STOPS+"]+$");
    private static final Pattern LEADING_STOP=Pattern.compile("^[\\s\\p{Z}]*["+STOPS+"]+");
    private static final Pattern WORD=Pattern.compile("ATX46[0-9]+ZX|[\\uF8D0-\\uF8E9]+|[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*");
    private static final Pattern PHONE=Pattern.compile("[-+\\d.,\\s]+");
    private static final Pattern SHORT_TERM=Pattern.compile("[\\p{L}\\p{M}]+(?: [\\p{L}\\p{M}]+){0,2}");
    static boolean shortTerm(String text){return text.length()<=128&&SHORT_TERM.matcher(text).matches();}
    static final Pattern LINK=Pattern.compile(Inference48.PROTECTED+"|(?i)(?:https?://|www\\.)\\S+|[^\\s@]+@[^\\s@]+|ATX46\\d+ZX");
    private static String surface(String s){
        String normalized=Normalizer.normalize(s,Normalizer.Form.NFC).replace('’','\'').replace('ʼ','\'');
        return WHITE.matcher(normalized).replaceAll(" ").trim();
    }
    static String key(String s,boolean sensitive){
        String normalized=EDGE.matcher(surface(s)).replaceAll("");
        return sensitive?normalized:normalized.toLowerCase(Locale.ROOT);
    }
    static final class Result {
        final String text;
        final int matches,unknown;
        final boolean exact;
        Result(String text,int matches,int unknown,boolean exact){
            this.text=text;this.matches=matches;this.unknown=unknown;this.exact=exact;
        }
    }
    static final class Entry {
        final String original,meaning;
        boolean primary,unique;
        // Only colliding spellings need a second lookup. Keep case and sentence
        // punctuation here, e.g. GB/Gb or jIH./jIH, even for a quoted input.
        private Map<String,Entry> forms;
        void retain(String a,String b){
            if(a.equals(original))return;
            if(forms==null){
                forms=new HashMap<>();
                forms.put(original,this);
            }
            forms.putIfAbsent(a,new Entry(a,b,false,false));
        }
        Entry resolve(String raw){
            if(forms==null)return this;
            Entry hit=forms.get(raw);
            if(hit!=null)return hit;
            String form=surface(raw);
            hit=forms.get(form);
            if(hit==null)hit=forms.get(WRAPPER.matcher(form).replaceAll("").trim());
            if(hit==null)hit=forms.get(EDGE.matcher(form).replaceAll(""));
            return hit==null?this:hit;
        }
        Entry(String key,String value,boolean primary,boolean unique){
            original=key;meaning=value;this.primary=primary;this.unique=unique;
        }
    }
    // Sorted IDs allow a streaming intersection. Only the active pair stays in memory.
    private static final class Table implements Closeable {
        final DataInputStream stream;
        int remaining,id;
        String text;
        Table(Context c,Language lang)throws IOException{
            stream=new DataInputStream(new BufferedInputStream(new GZIPInputStream(c.getAssets().open(ROOT+lang.file+".bin"))));
            try{
                remaining=stream.readInt();
                if(remaining!=lang.count||remaining>300000)throw new IOException();
                advance();
            }catch(IOException e){stream.close();throw e;}
        }
        void advance()throws IOException{
            if(remaining--==0){id=Integer.MAX_VALUE;text=null;return;}
            int next=stream.readInt(),n=stream.readUnsignedShort();
            if(next<=id||n==0||n>4096)throw new IOException();
            byte[] bytes=new byte[n];stream.readFully(bytes);
            text=new String(bytes,StandardCharsets.UTF_8);id=next;
        }
        @Override public void close()throws IOException{stream.close();}
    }
    static final class Pair {
        final String from,to;
        final boolean sensitive;
        final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();
        Pair(String from,String to){this.from=from;this.to=to;sensitive=from.equals("tlh-Latn");}
        void add(String a,String b){add(a,b,true,true);}
        private void add(String a,String b,boolean primary,boolean unique){
            String k=key(a,sensitive);
            if(k.isEmpty())return;
            Entry old=entries.putIfAbsent(k,new Entry(a,b,primary,unique));
            if(old!=null){
                old.retain(a,b);
                old.unique=false;
                if(!old.meaning.equals(b))old.primary=false;
            }
        }
        Entry find(String text){
            Entry head=entries.get(key(text,sensitive));
            return head==null?null:head.resolve(text);
        }
        boolean contains(String text){return find(text)!=null;}
        // A normalized alias may carry a different sense of the English pivot.
        // Keep the permissive lookup for explicitly requested dictionary work.
        boolean preferred(String text,boolean opus){
            Entry e=entries.get(key(text,sensitive));
            return e!=null&&e.primary&&text.equals(e.original)
                    &&(opus||e.unique&&shortTerm(text)&&shortTerm(e.meaning));
        }
        private boolean dense(int ch){
            Character.UnicodeScript s=Character.UnicodeScript.of(ch);
            return s==Character.UnicodeScript.HAN||s==Character.UnicodeScript.HIRAGANA||s==Character.UnicodeScript.KATAKANA||
                s==Character.UnicodeScript.THAI||s==Character.UnicodeScript.LAO||s==Character.UnicodeScript.KHMER||
                s==Character.UnicodeScript.MYANMAR;
        }
        private boolean join(String value,int a,int b){
            if(a==b)return true;
            for(int i=a;i<b;i++)if(!(Character.isSpaceChar(value.charAt(i))||value.charAt(i)=='-'))return false;
            return true;
        }
        Result translate(String raw)throws InterruptedException{
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            Matcher links=LINK.matcher(raw);
            boolean has=links.find();
            Entry phrase=has?null:find(raw);
            if(phrase!=null)return new Result(punctuate(raw,phrase.meaning),1,0,true);
            if(PHONE.matcher(raw).matches())return new Result(raw,0,0,true);
            // Keep input indices, including combining marks and surrogate pairs. Never rewrite links or placeholders.
            int[] starts=new int[raw.length()+1],ends=new int[starts.length];
            int size=0;
            Matcher words=WORD.matcher(raw);
            while(words.find()){
                int a=words.start(),b=words.end();
                while(has&&links.end()<=a)has=links.find();
                if(has&&a<links.end()&&b>links.start())continue;
                if(Character.isDigit(raw.codePointAt(a)))continue;
                int first=a;
                while(a<b){
                    int ch=raw.codePointAt(a);
                    if(a!=first&&(dense(ch)||dense(raw.codePointBefore(a)))&&Character.isLetter(ch)){
                        starts[size]=first;ends[size++]=a;first=a;
                    }
                    a+=Character.charCount(ch);
                }
                starts[size]=first;ends[size++]=b;
            }
            int last=0,matches=0,unknown=0;
            StringBuilder out=new StringBuilder();
            for(int i=0;i<size;){
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                int begin=starts[i],limit=i;
                while(limit+1<size&&limit-i<7&&join(raw,ends[limit],starts[limit+1]))limit++;
                Entry term=null;
                for(;limit>=i;limit--){
                    int end=ends[limit];
                    // A sentence stop may be part of an exact spelling. Look it up
                    // with the word, but leave the punctuation at its source position.
                    if(end<raw.length()&&STOPS.indexOf(raw.charAt(end))>=0&&
                            (end+1==raw.length()||!Character.isLetterOrDigit(raw.codePointAt(end+1))))end++;
                    term=find(raw.substring(begin,end));
                    if(term!=null)break;
                }
                if(term==null){unknown++;i++;continue;}
                out.append(raw,last,begin);
                if(last==begin&&last!=0&&out.length()>0&&Character.isLetter(out.codePointBefore(out.length()))&&
                        Character.isLetter(term.meaning.codePointAt(0))&&!dense(term.meaning.codePointAt(0)))out.append(' ');
                String part=term.meaning;
                if(!part.isEmpty()&&ends[limit]<raw.length()&&STOPS.indexOf(raw.charAt(ends[limit]))>=0)
                    part=TRAILING_STOP.matcher(part).replaceFirst("");
                out.append(part);
                last=ends[limit];i=limit+1;matches++;
            }
            out.append(raw,last,raw.length());
            return new Result(out.toString(),matches,unknown,false);
        }
        private static String punctuate(String raw,String text){
            // Restore the quotes, spaces and punctuation removed by the lookup key.
            // Initial Spanish question/exclamation signs belong to the target phrase.
            Matcher edges=EDGE.matcher(raw);
            String before="",after="";
            while(edges.find()){
                if(edges.start()==0)before=edges.group().replace("¿","").replace("¡","");
                else after=edges.group();
            }
            // In 'салат «Цезарь»' the final quote is part of the dictionary entry.
            // Only closing quotes paired with a leading quote wrap the translation.
            if(after.indexOf('»')>=0||after.indexOf('”')>=0){
                int opened=0;
                for(int i=0;i<before.length();i++)if("«“„".indexOf(before.charAt(i))>=0)opened++;
                StringBuilder tail=new StringBuilder(after);
                for(int i=tail.length()-1;i>=0;i--)
                    if("»”".indexOf(tail.charAt(i))>=0&&--opened<0)tail.deleteCharAt(i);
                after=tail.toString();
            }
            if(!text.isEmpty()&&STOPS.indexOf(text.charAt(text.length()-1))>=0)
                after=LEADING_STOP.matcher(after).replaceFirst("");
            return before+text+after;
        }
    }
    private static Pair latest;
    static synchronized Pair load(Context c,String from,String to)throws Failure,InterruptedException{
        if(latest!=null&&latest.from.equals(from)&&latest.to.equals(to))return latest;
        if(!available(c,from,to))throw new Failure("Для этой пары нет встроенного словаря.");
        Map<String,Language> codes=languages(c);
        Pair dict=new Pair(from,to);
        try(Table a=new Table(c,codes.get(from));Table b=new Table(c,codes.get(to))){
            while(a.text!=null&&b.text!=null){
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                if(a.id<b.id)a.advance();
                else if(b.id<a.id)b.advance();
                else{
                    String target=b.text.split("\t",2)[0];
                    String[] variants=a.text.split("\t");
                    boolean unique=variants.length==1&&b.text.indexOf('\t')<0;
                    for(int i=0;i<variants.length;i++)dict.add(variants[i],target,i==0,unique);
                    a.advance();b.advance();
                }
            }
        }catch(IOException problem){throw new Failure("Не удалось прочитать встроенный словарь. Проверьте установку.");}
        if(dict.entries.isEmpty())throw new Failure("В словарях нет общих фраз для этой пары.");
        return latest=dict;
    }
    static synchronized void release(){latest=null;}
}
