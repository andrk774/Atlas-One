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
    static String forward(Neural48.Language lang,Inference48 model,String input)throws Exception{
        if(Refine499.enabled(lang.tag,input,"auto"))
            return Refine499.translate(input,Refine499.alternateDecoder(lang.tag),model,load(lang,true),Locale.forLanguageTag(lang.code));
        return model.translate(input,Locale.ENGLISH);
    }
    static Inference48 load(Neural48.Language lang,boolean reverse)throws Exception{
        int index=lang.index(reverse);
        String file=Neural48.filename(index);
        if(!data.containsKey(index))try(FileChannel ch=FileChannel.open(home.resolve(file))){
            data.put(index,ch.map(FileChannel.MapMode.READ_ONLY,0,ch.size()));
        }
        ByteBuffer bytes=data.get(index);
        if(index==0||lang.klingon()){
            if(nllb==null)try(InputStream i=Files.newInputStream(assets.resolve("tokenizer48.bin"))){nllb=new Tokenizer48(i);}
            return new Inference48(bytes,nllb,reverse?lang.nativeTag():"eng_Latn",reverse?"eng_Latn":lang.nativeTag());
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
    static Inference48 direct(boolean reverse)throws IOException{
        int key=reverse?Bilingual495.RU_EN:Bilingual495.EN_RU;
        String file=Neural48.filename(key);
        if(!data.containsKey(key)){
            Path weights=Paths.get(System.getProperty("atlas.direct",home.toString())).resolve(file);
            try(FileChannel ch=FileChannel.open(weights)){
                data.put(key,ch.map(FileChannel.MapMode.READ_ONLY,0,ch.size()));
            }
            try(InputStream in=Files.newInputStream(assets.resolve(file.replace(".atlas48",".opus48")))){
                opus.put(key,new Opus48(in));
            }
        }
        return new Inference48(data.get(key),opus.get(key),reverse?"rus_Cyrl":"eng_Latn",reverse?"eng_Latn":"rus_Cyrl");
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
                Locale locale=reverse?Locale.forLanguageTag(a.code):Locale.ENGLISH;
                String input=reverse?r[3]:r[2];
                try{
                    answer=a.code.equals("ru")?Bilingual495.translate(input,System.getProperty("atlas.mode","auto"),
                        (pair,text)->(pair?direct(reverse):model).translate(text,locale),new Bilingual495.Usage())
                        :reverse?a.checkPivot(a.input(input),model.translate(a.input(input),locale)):a.output(forward(a,model,input));
                }
                catch(IllegalStateException|UnsupportedOperationException ex){status=ex.getClass().getSimpleName();}
                System.out.println(r[0]+"\t"+a.code+"\t"+(reverse?"to-en":"from-en")+"\t"+status+"\t"+(System.nanoTime()-start)/1000000+"\t"+answer.replace('\n',' ').replace('\t',' '));
            }
        }
    }
}
