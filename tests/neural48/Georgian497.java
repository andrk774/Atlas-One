package ru.fraza.translate;

import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Host regression test. Pass the directory containing nmt.atlas48. */
public final class Georgian497 {
    private static void reject(String generated){
        try{
            Inference48.georgianBody(generated,"ქართული:");
            throw new AssertionError("Accepted malformed retry: "+generated);
        }catch(Inference48.Unreliable expected){}
    }
    private static void check(Inference48 model,String source,String stem)throws Exception{
        String out=model.translate(source,Locale.ENGLISH);
        System.out.println(source+"\t"+out);
        if(!out.contains(stem)||out.contains(":")||out.matches(".*[ჱ-ჵ].*")
                ||(source.endsWith("?")&&!out.endsWith("?")))throw new AssertionError(out);
    }
    public static void main(String[] args)throws Exception{
        String label="ქართული: ";
        String text="ჰაერი სუფთაა.";
        if(!text.equals(Inference48.georgianBody(label+text,"ქართული:")))throw new AssertionError(text);
        reject(text);
        reject(label);
        reject("ტექსტი: "+text);
        reject(label+label+text);
        reject(label+"ბჲლჲ!");
        reject(label+"Hello!");
        reject(label+"123!");
        Tokenizer48 tok=new Tokenizer48(Files.newInputStream(Path.of("app/src/main/assets/neural48/tokenizer48.bin")));
        try(FileChannel file=FileChannel.open(Path.of(args[0],"nmt.atlas48"))){
            ByteBuffer data=file.map(FileChannel.MapMode.READ_ONLY,0,file.size());
            Inference48 model=new Inference48(data,tok,"eng_Latn","kat_Geor");
            check(model,"Hello!","გამარჯობა");
            check(model,"Good morning!","დილა მშვიდობისა");
            check(model,"What is your name?","გქვია");
            check(model,"Can you help me?","დამეხმარ");
            check(model,"We'll help you, okay?","დაგეხმარ");
            check(model,"Where are you going?","მიდიხარ");
        }
    }
}
