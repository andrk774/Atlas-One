package ru.fraza.translate;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Parsed offsets point into the original UTF-8 document, including its line endings.
 *  Only plain text spans go to the translation activity. Cues and tags stay local. */
final class Srt46 {
    static final int MAX_BYTES=3_000_000, MAX_CUES=20000, MAX_FRAGMENTS=100000;
    private static final Pattern TIME=Pattern.compile("([0-9]{1,4}):([0-5][0-9]):([0-5][0-9])[,.]([0-9]{3})[ \\t]*-->[ \\t]*([0-9]{1,4}):([0-5][0-9]):([0-5][0-9])[,.]([0-9]{3})(?:[ \\t]+.*)?");
    private static final Pattern TAG=Pattern.compile("<[^<>\\r\\n]{1,512}>|\\{\\\\[^{}\\r\\n]{0,512}\\}|&(?:[a-zA-Z]{2,16}|#[0-9]{1,7}|#x[0-9a-fA-F]{1,6});");
    private static final Pattern LINE=Pattern.compile("([^\\r\\n]*)(\\r\\n|\\n|\\r|\\z)");
    final String source;
    final ArrayList<Cue> cues=new ArrayList<>();
    private int fragments,revision,translationChars;
    static final class Piece{
        final int from,to;
        String value;
        Piece(int start,int end){from=start;to=end;}
    }
    static final class Cue {
        final String id,range,separator;
        final int start,end;
        final List<Piece> parts=new ArrayList<>();
        Cue(String number,String time,String nl,int a,int b){id=number;range=time;separator=nl;start=a;end=b;}
        String original(String s){return s.substring(start,end);}
        boolean done(){return !parts.isEmpty()&&parts.get(0).value!=null;}
        String current(String s){
            StringBuilder buf=new StringBuilder();int p=start;
            for(Piece x:parts){
                buf.append(s,p,x.from).append(x.value==null?s.substring(x.from,x.to):x.value);
                p=x.to;
            }
            return buf.append(s,p,end).toString();
        }
    }
    static Srt46 read(InputStream in)throws IOException{
        if(in==null)throw new IOException("Не удалось открыть файл");
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        byte[] block=new byte[8192];int n;
        while((n=in.read(block))!=-1){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            if(buf.size()+n>MAX_BYTES)throw new IOException("Файл SRT больше 3 МБ");
            buf.write(block,0,n);
        }
        try{return new Srt46(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(buf.toByteArray())).toString());}
        catch(java.nio.charset.CharacterCodingException invalid){throw new IOException("Пересохраните SRT в UTF-8");}
    }
    private static long time(Matcher m,int n){
        return Long.parseLong(m.group(n))*3600000+Integer.parseInt(m.group(n+1))*60000+
               Integer.parseInt(m.group(n+2))*1000+Integer.parseInt(m.group(n+3));
    }
    Srt46(String s)throws IOException{
        source=s;
        if(s.length()>MAX_BYTES||s.indexOf(0)>=0)throw new IOException("Некорректный SRT");
        Matcher lines=LINE.matcher(s);if(s.startsWith("\ufeff"))lines.region(1,s.length());
        int number=0;
        while(lines.find()){
            String id=lines.group(1).trim();if(id.isEmpty())continue;
            if(++number>MAX_CUES)throw new IOException("Слишком много реплик");
            if(!id.matches("[0-9]{1,12}")||!lines.find())throw new IOException("Проверьте номер реплики "+number);
            String range=lines.group(1).trim(),nl=lines.group(2);
            Matcher timed=TIME.matcher(range);
            if(nl.isEmpty()||!timed.matches()||time(timed,5)<=time(timed,1))throw new IOException("Проверьте время реплики "+id);
            int start=lines.end(),end=start;
            while(lines.find()&&!lines.group(1).trim().isEmpty()){
                if(lines.group(1).contains("-->"))throw new IOException("Проверьте разделитель после реплики "+id);
                end=lines.end(1);
            }
            if(start==end||end-start>16000)throw new IOException("Проверьте текст реплики "+id);
            Cue cue=new Cue(id,range,nl,start,end);
            Matcher row=LINE.matcher(s).region(start,end);
            while(row.find()&&row.start()<end){
                Matcher tag=TAG.matcher(s).region(row.start(1),row.end(1));
                int p=row.start(1);
                while(tag.find()){span(cue,p,tag.start());p=tag.end();}
                span(cue,p,row.end(1));
            }
            cues.add(cue);
        }
        if(cues.isEmpty())throw new IOException("Нет реплик SRT");
    }
    private void span(Cue cue,int a,int b)throws IOException{
        while(a<b&&Character.isWhitespace(source.charAt(a)))a++;
        while(a<b&&Character.isWhitespace(source.charAt(b-1)))b--;
        if(a==b)return;
        // Skip standalone punctuation between styling tags, but keep a one-word numeric cue editable.
        boolean translatable=false;
        for(int i=a;i<b;i++)if(Character.isLetterOrDigit(source.codePointAt(i))){translatable=true;break;}
        if(!translatable)return;
        if(++fragments>MAX_FRAGMENTS)throw new IOException("Слишком много фрагментов SRT");
        cue.parts.add(new Piece(a,b));
    }
    static final class Selection {
        final Srt46 owner;
        final int revision;
        final ArrayList<Piece> pieces=new ArrayList<>();
        final ArrayList<String> input=new ArrayList<>();
        Selection(Srt46 s){owner=s;revision=s.revision;}
    }
    Selection select(BitSet marked)throws IOException{
        Selection q=new Selection(this);int count=0;
        for(int i=marked.nextSetBit(0);i>=0;i=marked.nextSetBit(i+1)){
            if(i>=cues.size())throw new IOException("Список реплик изменился");
            for(Piece p:cues.get(i).parts){
                if(p.to-p.from>3500)throw new IOException("Слишком длинная строка в реплике "+cues.get(i).id);
                if(q.input.size()>=100||(count+=p.to-p.from)>16000)throw new IOException("Выберите меньше реплик. До 100 фрагментов и 16 000 символов за раз.");
                q.pieces.add(p);q.input.add(source.substring(p.from,p.to));
            }
        }
        if(q.input.isEmpty())throw new IOException("Отметьте реплики с текстом");
        return q;
    }
    void apply(Selection q,List<String> values)throws IOException{
        if(q==null||q.owner!=this||q.revision!=revision||values==null||values.size()!=q.pieces.size())
            throw new IOException("Набор строк изменился. Повторите перевод.");
        int next=translationChars;
        for(int i=0;i<values.size();i++){
            String value=values.get(i),old=q.pieces.get(i).value;
            if(value==null||value.length()>16000||value.trim().isEmpty()||value.contains("-->")||value.indexOf('\0')>=0||value.indexOf('\n')>=0||value.indexOf('\r')>=0||TAG.matcher(value).find())
                throw new IOException("Некорректная строка перевода. Исходник не изменён.");
            next+=value.trim().length()-(old==null?0:old.length());
            if(next>MAX_BYTES)throw new IOException("Перевод больше 3 МБ");
        }
        translationChars=next;
        for(int i=0;i<values.size();i++)q.pieces.get(i).value=values.get(i).trim();
        revision++;
    }
    int finished(){int n=0;for(Cue c:cues)if(c.done())n++;return n;}
    byte[] export(boolean dual)throws IOException{
        if(finished()==0)throw new IOException("Сначала переведите хотя бы одну реплику");
        StringBuilder out=new StringBuilder();int p=0;
        for(Cue cue:cues)if(cue.done()){
            out.append(source,p,cue.start);
            if(dual)out.append(cue.original(source)).append(cue.separator);
            out.append(cue.current(source));p=cue.end;
            if(out.length()>MAX_BYTES)throw new IOException("Экспорт больше 3 МБ. Выберите один язык.");
        }
        byte[] bytes=out.append(source,p,source.length()).toString().getBytes(StandardCharsets.UTF_8);
        Srt46 checked=read(new ByteArrayInputStream(bytes));
        if(cues.size()!=checked.cues.size())throw new IOException("Изменилось число реплик");
        for(int i=0;i<cues.size();i++){
            Cue a=cues.get(i),b=checked.cues.get(i);
            if(!a.id.equals(b.id)||!a.range.equals(b.range))throw new IOException("Проверьте таймкоды");
        }
        return bytes;
    }
}
