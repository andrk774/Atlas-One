package ru.fraza.translate;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/** CLI with no Android or network dependency. Args: tables, weights directory or APK plus verified offsets from models.py --all-offsets. */
public final class Smoke48 {
    static ByteBuffer map(String[] args,int index,String name,int bytes)throws IOException {
        Path p=Paths.get(args[1]);
        boolean archive=args.length>=5;
        try(FileChannel in=FileChannel.open(archive?p:p.resolve(name+".atlas48"))){
            return in.map(FileChannel.MapMode.READ_ONLY,archive?Long.parseLong(args[index+2]):0,bytes);
        }
    }
    static Opus48 table(Path root,String stem)throws IOException{
        try(InputStream stream=Files.newInputStream(root.resolve(stem+".opus48"))){
            return new Opus48(stream);
        }
    }
    static void require(boolean ok){if(!ok)throw new AssertionError();}
    static void bilingual(String[] args,Path root)throws Exception{
        Inference48 enRu=new Inference48(map(args,10,"en-ru",77247660),table(root,"en-ru"),"eng_Latn","rus_Cyrl");
        Inference48 ruEn=new Inference48(map(args,11,"ru-en",77247660),table(root,"ru-en"),"rus_Cyrl","eng_Latn");
        String russian=enRu.translate("I asked for tea without sugar, not without milk.",Locale.ENGLISH);
        String english=ruEn.translate("Механик ещё не перезвонил.",Locale.forLanguageTag("ru"));
        System.out.println("OPUS en-ru: "+russian);
        System.out.println("OPUS ru-en: "+english);
        require(russian.contains("чай")&&russian.contains("без сахара"));
        require(english.toLowerCase(Locale.ROOT).contains("mechanic")&&
                (english.contains("n't")||english.contains("not ")));
    }
    public static void main(String[] args)throws Exception{
        Path root=Paths.get(args[0]);
        bilingual(args,root);
        Tokenizer48 t=new Tokenizer48(Files.newInputStream(root.resolve("tokenizer48.bin")));
        Opus48 forward,reverse;
        try(InputStream f=Files.newInputStream(root.resolve("en-mul.opus48"));
            InputStream r=Files.newInputStream(root.resolve("mul-en.opus48"))){
            forward=new Opus48(f);reverse=new Opus48(r);
        }
        ByteBuffer n=map(args,0,"nmt",618441132),a=map(args,1,"en-mul",78075500),b=map(args,2,"mul-en",78107740);
        String en="eng_Latn";
        Inference48 ru=new Inference48(n,t,en,"rus_Cyrl");
        require(ru.translate("  256 🙂\nhttps://example.org/a  ",Locale.ENGLISH).equals("  256 🙂\nhttps://example.org/a  "));
        Thread.currentThread().interrupt();
        try{ru.translate("We live near a river.",Locale.ENGLISH);throw new AssertionError();}
        catch(InterruptedException expected){Thread.interrupted();}
        try{Native48.generate(ByteBuffer.allocateDirect(48),new int[]{256047,511,2},256147,Thread.currentThread());throw new AssertionError();}
        catch(IllegalArgumentException expected){}
        String result=ru.translate("My sister left her blue notebook on the kitchen table yesterday.\nATX460ZX https://example.org 📚",Locale.ENGLISH);
        require(result.contains("сестр")&&result.endsWith("\nATX460ZX https://example.org 📚"));
        System.out.println(result);
        String rev=new Inference48(n,t,"rus_Cyrl",en).translate("Завтра после обеда мы поедем в новую библиотеку на велосипеде.",Locale.forLanguageTag("ru"));
        require(rev.contains("library"));
        System.out.println(rev);
        boolean opusOnly="1".equals(System.getenv("ATLAS_ONLY_OPUS"));
        int total=0,attempts=0,ok=0,missing=0,opusCount=0,extra=0;
        Set<String> seen=new HashSet<>();
        Opus48 bible=table(root,"bible");
        ByteBuffer special=map(args,9,"bible",249418772);
        for(String row:Files.readAllLines(root.resolve("routes.tsv"))){
            String[] fields=row.split("\t");
            String code=fields[0],tag=fields[1];
            if(tag.equals("-")||tag.startsWith("~")||tag.startsWith("!")){missing++;continue;}
            total++;
            if(tag.equals(en)||!seen.add(tag))continue;
            Inference48 out,back;
            String text="The children are reading a book in the garden.";
            if(tag.startsWith("+")){
                opusCount++;
                if(tag.startsWith("+b:")){
                    out=new Inference48(special,bible,tag.substring(3));
                    back=new Inference48(special,bible,"eng");
                    text="The children are reading a book.";
                    extra++;
                }else if(tag.startsWith("+p:")){
                    String key=tag.substring(3);
                    int index=key.equals("gaa")?3:key.equals("crs")?5:7;
                    int bytes=index==3?74475020:index==5?67420700:75134900;
                    String f="en-"+key,r=key+"-en";
                    out=new Inference48(map(args,index,f,bytes),table(root,f),null);
                    back=new Inference48(map(args,index+1,r,bytes),table(root,r),null);
                    text=index==3?"You can eat that flower.":index==5?"Thank you.":"Where did you put my red shoes?";
                    extra++;
                }else{
                    out=new Inference48(a,forward,tag.substring(1));
                    back=new Inference48(b,reverse,null);
                }
            }else{
                require(t.id(tag)>=256001);
                if(opusOnly)continue;
                out=new Inference48(n,t,en,tag);back=new Inference48(n,t,tag,en);
            }
            attempts++;
            try {
                String target=out.translate(text,Locale.ENGLISH);
                String inverse=back.translate(target,Locale.forLanguageTag(code));
                System.out.println(code+"\t"+tag+"\t"+target+"\t"+inverse);
                ok++;
            }catch(Inference48.Unreliable rejected){
                System.out.println(code+"\t"+tag+"\tREJECTED\tcopy, repetition or malformed output");
            }
        }
        System.out.println("Base catalog "+total+" / "+(total+missing)+", generated both ways "+ok+" / "+attempts);
        require(total==200&&total+missing==233&&opusCount==23&&extra==10&&seen.size()==181);
        require(attempts==(opusOnly?23:181)&&ok==attempts);
    }
}
