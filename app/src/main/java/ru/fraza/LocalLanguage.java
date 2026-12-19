package ru.fraza;

import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.nio.charset.StandardCharsets;

/** Portable word-trigram model. One UTF-8 row per transition: token token next frequency. */
final class LocalLanguage {
    static final class Choice{
        final String word;final int weight;
        Choice(String s,int n){word=s;weight=n;}
    }
    final Map<String,List<Choice>> table=new HashMap<>();
    static String normalize(String text){return text.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+"," ");}
    static LocalLanguage read(InputStream source,BooleanSupplier stop)throws IOException{
        if(source==null)throw new IOException("Не удалось открыть модель");
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        byte[] chunk=new byte[4096];int n;
        while((n=source.read(chunk))!=-1){
            if(stop.getAsBoolean())throw new InterruptedIOException();
            if(buf.size()+n>1048576)throw new IOException("Модель больше 1 МиБ");
            buf.write(chunk,0,n);
        }
        LocalLanguage model=new LocalLanguage();
        String text=new String(buf.toByteArray(),StandardCharsets.UTF_8).replaceFirst("^\uFEFF","");
        int count=0;
        for(String line:text.split("\\r?\\n")){
            if(stop.getAsBoolean())throw new InterruptedIOException();
            if(line.isEmpty()||line.startsWith("#"))continue;
            if(++count>20000||line.length()>300)throw new IOException("Слишком большая таблица");
            String[] part=line.split("\t",-1);
            if(part.length!=4||!part[3].matches("[1-9][0-9]{0,5}"))throw new IOException("Нужен TSV · два слова, продолжение и частота");
            for(int i=0;i<3;i++)if(!part[i].matches("[^\\s\\p{Cntrl}]{1,90}"))throw new IOException("Некорректное слово в модели");
            String prefix=normalize(part[0]+" "+part[1]);
            model.table.computeIfAbsent(prefix,k->new ArrayList<>()).add(new Choice(part[2],Integer.parseInt(part[3])));
        }
        if(count==0)throw new IOException("Нет данных для продолжения");
        return model;
    }
    String generate(String prompt,Random rnd,BooleanSupplier stop)throws IOException{
        if(prompt.length()>2000)throw new IOException("Сократите запрос");
        String[] words=normalize(prompt).split(" ");
        if(words.length<2)throw new IOException("Введите хотя бы два слова");
        String a=words[words.length-2],b=words[words.length-1];
        StringBuilder result=new StringBuilder(prompt.trim());
        for(int i=0;i<40;i++){
            if(stop.getAsBoolean())throw new InterruptedIOException();
            List<Choice> options=table.get(a+" "+b);
            if(options==null){
                if(i==0)throw new IOException("Модель не знает начало фразы. Попробуйте другую пару слов.");
                break;
            }
            long total=0;
            for(Choice c:options)total+=c.weight;
            long pick=(long)(rnd.nextDouble()*total);
            String next="";
            for(Choice c:options)if((pick-=c.weight)<0){next=c.word;break;}
            if(next.equals("<END>"))break;
            result.append(' ').append(next);
            a=b;b=normalize(next);
        }
        return result.toString();
    }
}
