package ru.fraza.translate;
import java.util.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
public class OpusCheck {
 static String clean(String s){return s.replace('\n',' ').replace('\t',' ');}
 static class Model {
    Opus48 tok;
    ByteBuffer w;
    Model(String name)throws Exception{
        try(InputStream i=new FileInputStream(name+".opus48")) {tok=new Opus48(i);}
        try(FileChannel c=new FileInputStream(name+".atlas48").getChannel()){
            w=c.map(FileChannel.MapMode.READ_ONLY,0,c.size());
        }
    }
    String apply(String s,String language,int dest){
        try {
            int[] x=tok.encode(s);
            int start=language.isEmpty()?0:1;
            int[] in=new int[x.length+1+start]; System.arraycopy(x,0,in,start,x.length);
            in[in.length-1]=tok.eos();
            if(start>0)in[0]=tok.id(language);
            if(start>0&&in[0]<0)return "NO_TAG";
            for(int id:x)if(id==tok.unknown()||id==tok.eos())return "UNKNOWN";
            int[] ids=Native48.generate(w,in,dest==0?-tok.vocabulary():dest,Thread.currentThread());
            return clean(tok.decode(ids));
        }catch(Exception e){return "ERROR_"+e.getClass().getSimpleName();}
    }
 }
 public static void main(String[] args)throws Exception{
    String name=args[0];boolean bible="bible".equals(name);
    List<String> lines=Files.readAllLines(Paths.get(args[1]));
    Map<String,String> tags=new HashMap<>();
    for(String l:Files.readAllLines(Paths.get(args[2]))){
       String[] fields=l.split("\t");
       if(bible&&fields[1].startsWith("+b:"))tags.put(fields[0],fields[1].substring(3));
       if(!bible&&fields[1].startsWith("+")&&!fields[1].contains(":"))tags.put(fields[0],fields[1].substring(1));
    }
    Model f=new Model(args[3]+(bible?"/bible":"/en-"+name)),b=bible?f:new Model(args[3]+"/"+name+"-en");
    System.out.println("code\tsource\tenglish\tout_048\tback_048\tout_049\tback_049");
    for(String line:lines){
       String[] t=line.split("\t");
       if(bible||name.equals("mul")?!tags.containsKey(t[0]):!name.equals(t[0]))continue;
       String prefix=bible||name.equals("mul")?tags.get(t[0]):"";
       String orig=name.equals("mul")?f.apply(t[2],prefix,-1)+"\t"+b.apply(t[1],"",-2):"\t";
       System.out.println(t[0]+"\t"+t[1]+"\t"+t[2]+"\t"+orig+"\t"+f.apply(t[2],prefix,0)+"\t"+b.apply(t[1],bible?"eng":"",0));
    }
 }
}
