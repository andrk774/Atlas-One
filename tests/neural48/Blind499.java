package ru.fraza.translate;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipFile;

/** Read-only one-way host regression. Use the matching JNI library and compiled Java
 * classes. Arguments are the APK, verified --all-offsets file and blind499.tsv. */
public final class Blind499 {
    private static final Map<String,String> LANG=Map.of(
        "en","eng_Latn","ru","rus_Cyrl","de","deu_Latn","es","spa_Latn","fr","fra_Latn");
    private static final String PREFIX="assets/neural48/";
    private static ByteBuffer map(FileChannel ch,String[] offsets,int i,int size)throws Exception{
        return ch.map(FileChannel.MapMode.READ_ONLY,Long.parseLong(offsets[i]),size);
    }
    private static InputStream table(ZipFile apk,String name)throws Exception{
        return apk.getInputStream(apk.getEntry(PREFIX+name));
    }
    public static void main(String[] args)throws Exception{
        String[] offsets=Files.readString(Path.of(args[1])).trim().split("\\s+");
        Map<Integer,Inference48> direct=new HashMap<>();
        ByteBuffer nmt;
        Tokenizer48 tokenizer;
        try(ZipFile apk=new ZipFile(args[0]); FileChannel ch=FileChannel.open(Path.of(args[0]));
                InputStream vocab=table(apk,"tokenizer48.bin");
                InputStream english=table(apk,"en-ru.opus48");InputStream russian=table(apk,"ru-en.opus48")){
            tokenizer=new Tokenizer48(vocab);
            nmt=map(ch,offsets,0,618441132);
            direct.put(Bilingual495.EN_RU,new Inference48(map(ch,offsets,10,77247660),new Opus48(english),"eng_Latn","rus_Cyrl"));
            direct.put(Bilingual495.RU_EN,new Inference48(map(ch,offsets,11,77247660),new Opus48(russian),"rus_Cyrl","eng_Latn"));
        }
        System.out.println("id\tstatus\tengine\toutput");
        for(String row:Files.readAllLines(Path.of(args[2]))){
            String[] f=row.split("\t",-1);
            if("id".equals(f[0]))continue;
            if(f.length!=7||f[3].isEmpty())throw new IllegalArgumentException("Invalid input "+f[0]);
            String source=f[1],target=f[2],input=f[3];
            Locale locale=Locale.forLanguageTag(source);
            int pair=Bilingual495.index(source,target);
            Inference48 general=new Inference48(nmt,tokenizer,LANG.get(source),LANG.get(target)).strategy("auto");
            String status="ok",output="";
            Bilingual495.Usage used=new Bilingual495.Usage();
            try{
                output=pair<0?general.translate(input,locale):Bilingual495.translate(input,Bilingual495.AUTO,
                    (special,text)->(special?direct.get(pair):general).translate(text,locale),used);
            }catch(IllegalStateException|UnsupportedOperationException e){
                status=e.getClass().getSimpleName();
            }
            String engine=pair<0?"NLLB":used.name(Bilingual495.AUTO);
            System.out.println(f[0]+"\t"+status+"\t"+engine+"\t"+output.replace('\n',' ').replace('\t',' ').replace('\r',' '));
        }
    }
}
