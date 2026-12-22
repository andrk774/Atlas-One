package ru.lab;

import java.nio.charset.StandardCharsets;
import java.util.*;

final class PyTree {
    static {System.loadLibrary("atlaspython");}
    static native int[] parse(byte[] source);
}

final class Diagram {
    static final String[] K={"","def ","class ","if ","elif ","else","for","while ","try","except","finally","match ","case","→ ","return","raise","break","continue","Ошибка","if … else","yield"};
    final String text,dot;
    private static String quote(String name){return "\""+name.replace("\\","\\\\").replace("\"","\\\"").replaceAll("[\\p{Cntrl}]"," ")+"\"";}
    Diagram(byte[] bytes,int[] rows){
        if(rows==null||rows.length<2)throw new IllegalArgumentException("Разбор остановлен. Выберите меньший фрагмент.");
        int n=(rows.length-2)/6;
        String[] scopes=new String[n],owners=new String[n];
        int[] depth=new int[n];
        StringBuilder body=new StringBuilder(),graph=new StringBuilder("digraph Python {\n  rankdir=LR\n  node [shape=box]\n");
        Set<String> links=new LinkedHashSet<>(),definitions=new LinkedHashSet<>();
        int branches=0,defs=0;
        for(int i=0;i<n;i++){
            int o=2+6*i,k=rows[o],from=rows[o+2],until=rows[o+3],parent=rows[o+4];
            int end=Math.min(until,from+240);
            while(end<until&&(bytes[end]&192)==128)end--;
            String name=new String(bytes,from,end-from,StandardCharsets.UTF_8).split("\\R",2)[0].trim();
            if(end<until)name+="…";
            String scope=parent<0?"":scopes[parent],owner=parent<0?"<module>":owners[parent];
            int indent=parent<0?0:depth[parent]+1;
            if(k==4||k==5||k==9||k==10)indent=Math.max(0,indent-1);
            if(k==1||k==2){
                scope+=name+".";
                owner=scope.substring(0,scope.length()-1);
                definitions.add(owner);if(k==1)defs++;
            }else if(k==13)links.add(owner+"\t"+name.replace('\t',' '));
            else if((k>=3&&k<=12)||k==19)branches++;
            scopes[i]=scope;owners[i]=owner;depth[i]=indent;
            if(body.length()<120000){
                String label=k==1||k==2||k==3||k==4||k==7||k==11||k==13?K[k]+name:k==18?"⚠ "+name:name;
                body.append(rows[o+1]).append("  ");
                for(int d=0;d<Math.min(12,indent);d++)body.append("│  ");
                body.append(indent>0?"└─ ":"").append(label).append('\n');
            }
        }
        StringBuilder out=new StringBuilder("Функции  "+defs+"    Ветви  "+branches+"\n");
        if(rows[1]!=0)out.append("⚠ Ошибка синтаксиса. Схема может быть неполной.\n");
        if(rows[0]!=0||body.length()>=120000)out.append("⚠ Схема сокращена по объёму.\n");
        out.append("\nВЫЗОВЫ\n");
        if(links.isEmpty())out.append("Вызовов не найдено\n");
        for(String d:definitions)graph.append("  ").append(quote(d)).append('\n');
        for(String link:links){
            String[] edge=link.split("\t",2);String a=edge[0],b=edge[1];
            String context=a;
            while(!context.isEmpty()){
                String key=context+"."+b;
                if(definitions.contains(key)){b=key;break;}
                int dot=context.lastIndexOf('.');
                context=dot<0?"":context.substring(0,dot);
            }
            if(b.startsWith("self.")&&a.contains(".")){
                String resolved=a.substring(0,a.lastIndexOf('.')+1)+b.substring(5);
                if(definitions.contains(resolved))b=resolved;
            }
            out.append(a).append("  →  ").append(b);
            if(!definitions.contains(b))out.append("  ·  цель не определена");
            out.append('\n');
            graph.append("  ").append(quote(a)).append(" -> ").append(quote(b)).append('\n');
        }
        dot=graph.append("}\n").toString();
        text=out.append("\nВЕТВЛЕНИЯ И СТРОКИ\n").append(body)
            .append("\nСтатическая схема. Вызовы через переменные и импорты могут быть неоднозначны.").toString();
    }
}
