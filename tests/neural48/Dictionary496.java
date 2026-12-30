package ru.fraza.translate;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
/** Compare unambiguous dictionary forms to the stored primary target. Pass --from-en for the reverse direction. */
public class Dictionary496 {
 static final Path root=Paths.get("app/src/main/assets/language/offline47");
 static Map<Integer,String[]> load(String filename)throws Exception{
   try (DataInputStream src=new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(root.resolve(filename+".bin")))))){
    int n=src.readInt();Map<Integer,String[]> m=new LinkedHashMap<>();
    while(n-->0){int key=src.readInt();int len=src.readUnsignedShort();byte[] b=new byte[len];src.readFully(b);m.put(key,new String(b,StandardCharsets.UTF_8).split("\t"));}
    return m;
   }
 }
 public static void main(String[] args)throws Exception{
  boolean reverse=args.length==1&&args[0].equals("--from-en");
  Map<Integer,String[]> en=load("en");
  System.out.println("code\tspellings\tuniqueSpellingMatches\tdistinctMeanings\tmisses");
  for(String line:Files.readAllLines(root.resolve("index.tsv"))){
   String[] fields=line.split("\t");
   Map<Integer,String[]> translations=load(fields[1]);
   Offline47.Pair dict=reverse?new Offline47.Pair("en",fields[0]):new Offline47.Pair(fields[0],"en");
   Map<String,String> original=new HashMap<>();
   for(Map.Entry<Integer,String[]> item:translations.entrySet()){
    if(!en.containsKey(item.getKey()))continue;
    String[] english=en.get(item.getKey());
    String target=(reverse?item.getValue():english)[0];
    for(String text:reverse?english:item.getValue()){
     dict.add(text,target);
     original.merge(text,target,(prev,now)->prev.equals(now)?prev:"");
    }
   }
   int right=0,other=0,none=0;
   for(Map.Entry<String,String> entry:original.entrySet()){
    if(entry.getValue().isEmpty())continue;
    Offline47.Entry actual=dict.find(entry.getKey());
    if(actual==null)none++;
    else if(actual.meaning.equals(entry.getValue()))right++;
    else other++;
   }
   System.out.printf("%s\t%d\t%d\t%d\t%d%n",fields[0],original.size(),right,other,none);
  }
 }
}
