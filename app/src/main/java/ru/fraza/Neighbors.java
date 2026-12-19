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
    static String search(String query,Map<String,?> db)throws Exception{
        Set<String> q=grams(query);
        if(q.isEmpty())return "Введите слово или фразу";
        TreeMap<Double,List<String>> best=new TreeMap<>(Collections.reverseOrder());
        for(String id:db.keySet())if(id.startsWith("card")&&db.get(id) instanceof String){
            if(Thread.interrupted())throw new InterruptedException();
            JSONArray row=new JSONArray((String)db.get(id));
            String text=row.optString(0),answer=row.optString(1);
            double score=Math.max(similarity(q,grams(text)),similarity(q,grams(answer)));
            if(score<.18)continue;
            List<String> bucket=best.computeIfAbsent(score,k->new ArrayList<>());
            if(bucket.size()<5)bucket.add(text+"\n"+answer);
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
