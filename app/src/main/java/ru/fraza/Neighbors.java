package ru.fraza;

import java.util.*;
import org.json.JSONArray;

/** Local character trigram nearest neighbours. No model download or remote inference. */
final class Neighbors {
    static Set<String> grams(String raw){
        String s=" "+raw.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}\\p{N}]+"," ").trim()+" ";
        HashSet<String> out=new HashSet<>();
        for(int i=0;i+2<s.length();i++)out.add(s.substring(i,i+3));
        return out;
    }
    static double similarity(Set<String> a,Set<String> b){
        if(a.isEmpty()||b.isEmpty())return 0;
        int shared=0;
        for(String token:a)if(b.contains(token))shared++;
        return 2.0*shared/(a.size()+b.size());
    }
    static String fold(String raw,int mode){
        String lower=raw.toLowerCase(mode==3?Locale.forLanguageTag("tr"):Locale.ROOT).trim();
        if(mode==2)return lower.replace('ё','е');
        if(mode!=1&&mode!=3)return lower;
        StringBuilder plain=new StringBuilder();
        for(int i=0;i<lower.length();){
            int c=lower.codePointAt(i);i+=Character.charCount(c);
            if(Character.UnicodeScript.of(c)==Character.UnicodeScript.LATIN)
                plain.append(java.text.Normalizer.normalize(new String(Character.toChars(c)),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+",""));
            else plain.appendCodePoint(c);
        }
        return plain.toString();
    }
    static String explain(String query,String pair,int mode){
        Set<String> terms=new LinkedHashSet<>();
        Set<String> words=new HashSet<>();
        for(String q:Practice.words(query))words.add(fold(q,mode));
        for(String token:Practice.words(pair))if(words.contains(fold(token,mode)))terms.add(token);
        return terms.isEmpty()?"":"\nОбщие слова • "+String.join(", ",terms);
    }
    static String search(String query,Map<String,?> db)throws Exception{
        int mode=db.get("accentMode") instanceof Integer?(Integer)db.get("accentMode"):0;
        String exact=fold(query,0),needle=fold(query,mode);
        Set<String> q=grams(needle);
        if(q.isEmpty())return "Введите слово или фразу";
        TreeMap<Double,List<String>> best=new TreeMap<>(Collections.reverseOrder());
        for(String id:db.keySet())if(id.startsWith("card")&&db.get(id) instanceof String){
            if(Thread.interrupted())throw new InterruptedException();
            JSONArray row=new JSONArray((String)db.get(id));
            String text=row.optString(0),answer=row.optString(1);
            double score=Math.max(similarity(q,grams(fold(text,mode))),similarity(q,grams(fold(answer,mode))));
            if(exact.equals(fold(text,0))||exact.equals(fold(answer,0)))score=1;
            else if(needle.equals(fold(text,mode))||needle.equals(fold(answer,mode)))score=.99;
            else score=Math.min(.98,score);
            if(score<.18)continue;
            List<String> bucket=best.computeIfAbsent(score,k->new ArrayList<>());
            if(bucket.size()<5)bucket.add(text+"\n"+answer+explain(query,text+" "+answer,mode));
            if(best.size()>5)best.pollLastEntry();
        }
        StringBuilder result=new StringBuilder();int n=0;
        for(double score:best.keySet())for(String pair:best.get(score)){
            result.append(Math.round(score*100)).append("% сходства\n").append(pair).append("\n\n");
            if(++n==5)return result.toString();
        }
        return n>0?result.toString():"Похожих карточек нет. Добавьте фразы или уточните запрос.";
    }
}
