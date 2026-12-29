package ru.fraza.translate;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/** Native engine only. Both directions start from reference text. */
public final class Quality491 {
    static final Map<Integer,ByteBuffer> data=new HashMap<>();
    static final Map<Integer,Opus48> opus=new HashMap<>();
    static Tokenizer48 nllb;
    static MadTokenizer49 mad;
    static Path home,assets;
    static Inference48 load(Neural48.Language lang,boolean reverse)throws Exception{
        int index=lang.index(reverse);
        String file=Neural48.filename(index);
        if(!data.containsKey(index))try(FileChannel ch=FileChannel.open(home.resolve(file))){
            data.put(index,ch.map(FileChannel.MapMode.READ_ONLY,0,ch.size()));
        }
        ByteBuffer bytes=data.get(index);
        if(index==0){
            if(nllb==null)try(InputStream i=Files.newInputStream(assets.resolve("tokenizer48.bin"))){nllb=new Tokenizer48(i);}
            return new Inference48(bytes,nllb,reverse?lang.tag:"eng_Latn",reverse?"eng_Latn":lang.tag);
        }
        if(lang.isMad()){
            if(mad==null)try(InputStream i=Files.newInputStream(assets.resolve("mad49.tok"))){mad=new MadTokenizer49(i);}
            return new Inference48(bytes,mad,lang.prefix(reverse));
        }
        if(!opus.containsKey(index))try(InputStream i=Files.newInputStream(assets.resolve(file.replace(".atlas48",".opus48")))){
            opus.put(index,new Opus48(i));
        }
        return new Inference48(bytes,opus.get(index),lang.prefix(reverse));
    }
    public static void main(String[] args)throws Exception{
        home=Paths.get(args[0]);assets=Paths.get("app/src/main/assets/neural48");
        Map<String,Neural48.Language> langs=new HashMap<>();
        for(String row:Files.readAllLines(assets.resolve("routes.tsv"))){
            Neural48.Language a=new Neural48.Language(row.split("\t",4));langs.put(a.code,a);
        }
        System.out.println("id\tcode\tdirection\tstatus\tms\toutput");
        for(String row:Files.readAllLines(Paths.get(args[1]))){
            String[] r=row.split("\t");
            if(r[0].equals("id"))continue;
            Neural48.Language a=langs.get(r[1]);
            if(!a.supported()||a.tag.equals("eng_Latn"))throw new IllegalArgumentException(a.code);
            for(boolean reverse:new boolean[]{false,true}){
                String answer="",status="OK";
                long start=System.nanoTime();
                Inference48 model=load(a,reverse);
                try{answer=model.translate(reverse?r[3]:r[2],reverse?Locale.forLanguageTag(a.code):Locale.ENGLISH);}
                catch(IllegalStateException|UnsupportedOperationException ex){status=ex.getClass().getSimpleName();}
                System.out.println(r[0]+"\t"+a.code+"\t"+(reverse?"to-en":"from-en")+"\t"+status+"\t"+(System.nanoTime()-start)/1000000+"\t"+answer.replace('\n',' ').replace('\t',' '));
            }
        }
    }
}
