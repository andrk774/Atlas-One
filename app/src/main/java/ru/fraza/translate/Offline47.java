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
    private static final Pattern EDGE=Pattern.compile("^[«“„¿¡\\s]+|[,.!?;:。！？、؟…»”\\s]+$");
    private static final Pattern WORD=Pattern.compile("ATX46[0-9]+ZX|[\\uF8D0-\\uF8E9]+|[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*");
    private static final Pattern PHONE=Pattern.compile("[-+\\d.,\\s]+");
    static final Pattern LINK=Pattern.compile("(?i)(?:https?://|www\\.)\\S+|[^\\s@]+@[^\\s@]+|ATX46\\d+ZX");
    static String key(String s,boolean sensitive){
        String normalized=Normalizer.normalize(s,Normalizer.Form.NFC).replace('’','\'').replace('ʼ','\'');
        normalized=WHITE.matcher(normalized).replaceAll(" ").trim();
        normalized=EDGE.matcher(normalized).replaceAll("");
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
        Entry(String key,String value){original=key;meaning=value;}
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
        void add(String a,String b){
            String k=key(a,sensitive);
            if(!k.isEmpty())entries.putIfAbsent(k,new Entry(a,b));
        }
        Entry find(String text){return entries.get(key(text,sensitive));}
        boolean contains(String text){return find(text)!=null;}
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
            Entry phrase=find(raw);
            if(phrase!=null)return new Result(punctuate(raw,phrase.meaning),1,0,true);
            if(PHONE.matcher(raw).matches())return new Result(raw,0,0,true);
            // Keep input indices, including combining marks and surrogate pairs. Never rewrite links or placeholders.
            int[] starts=new int[raw.length()+1],ends=new int[starts.length];
            int size=0;
            Matcher words=WORD.matcher(raw),links=LINK.matcher(raw);
            boolean has=links.find();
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
                    term=find(raw.substring(begin,ends[limit]));
                    if(term!=null)break;
                }
                if(term==null){unknown++;i++;continue;}
                out.append(raw,last,begin);
                if(last==begin&&last!=0&&out.length()>0&&Character.isLetter(out.codePointBefore(out.length()))&&
                        Character.isLetter(term.meaning.codePointAt(0))&&!dense(term.meaning.codePointAt(0)))out.append(' ');
                String part=term.meaning;
                if(!part.isEmpty()&&ends[limit]<raw.length()&&".!?。！？".indexOf(raw.charAt(ends[limit]))>=0)
                    part=part.replaceFirst("[.!?。！？]+$","");
                out.append(part);
                last=ends[limit];i=limit+1;matches++;
            }
            out.append(raw,last,raw.length());
            if(raw.contains("ATX46"))matches++;
            return new Result(out.toString(),matches,unknown,false);
        }
        private static String punctuate(String raw,String text){
            String trimmed=raw.trim();
            if(trimmed.isEmpty()||text.isEmpty())return text;
            char last=trimmed.charAt(trimmed.length()-1);
            if(".!?。！？؟".indexOf(last)>=0&&".!?。！？؟".indexOf(text.charAt(text.length()-1))<0)
                return text+last;
            return text;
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
                    for(String variant:a.text.split("\t"))dict.add(variant,target);
                    a.advance();b.advance();
                }
            }
        }catch(IOException problem){throw new Failure("Не удалось прочитать встроенный словарь. Проверьте установку.");}
        if(dict.entries.isEmpty())throw new Failure("В словарях нет общих фраз для этой пары.");
        return latest=dict;
    }
    static synchronized void release(){latest=null;}
}
