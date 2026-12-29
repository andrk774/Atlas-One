package ru.fraza.translate;
import java.util.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
public class MadBoth {
    static MadTokenizer49 tokenizer;
    static ByteBuffer weights;
    static String translate(String tag, String input)throws Exception{
        int[] src=tokenizer.encode(tag+" "+input);
        if(src.length<2||src[0]!=805||src[1]!=tokenizer.id(tag))throw new IllegalStateException("Bad prefix "+tag);
        int[] ids=Arrays.copyOf(src,src.length+1);
        ids[src.length]=2;
        int[] out=Native48.generate(weights,ids,0,Thread.currentThread());
        return tokenizer.decode(out);
    }
    static String safe(String input){
        return input.replace("\r","\\r").replace("\n","\\n").replace("\t","\\t");
    }
    public static void main(String[] args)throws Exception{
        tokenizer=new MadTokenizer49(new FileInputStream("app/src/main/assets/neural48/mad49.tok"));
        try(FileChannel f=new FileInputStream(args[0]).getChannel()){
            weights=f.map(FileChannel.MapMode.READ_ONLY,0,f.size());
            String question="The children are reading a book.";
            System.out.println("code\ttag\tenglish\ttranslation\tback_en\tstatus\telapsed_ms");
            for(String row:Files.readAllLines(Paths.get("docs/0.49/remaining49.tsv"))){
                String[] col=row.split("\t");
                if(col[1].equals("-"))continue;
                String a="",b="",status="OK";
                long now=System.nanoTime();
                try{
                    a=translate(col[1],question);
                    if(a.trim().isEmpty())throw new IllegalStateException("empty output");
                    b=translate("<2en>",a);
                    if(a.equalsIgnoreCase(question))status="IDENTICAL_SOURCE";
                    else if(a.indexOf('\ufffd')>=0||b.indexOf('\ufffd')>=0)status="INVALID_CODEPOINT";
                    else if(b.trim().isEmpty())status="EMPTY_BACK";
                    else if(a.contains("<2")||b.contains("<2"))status="OUTPUT_TAG";
                }catch(Exception ex){status="ERROR "+ex;}
                System.out.println(String.join("\t",col[0],col[1],question,safe(a),safe(b),safe(status),Long.toString((System.nanoTime()-now)/1000000)));
            }
        }
    }
}
