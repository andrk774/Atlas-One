package ru.fraza.translate;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Locale;

/** Real JNI inference with weights mapped from the verified APK. No dictionary or server. */
public final class Script497 {
    public static void main(String[] args)throws Exception{
        Tokenizer48 n;
        try(InputStream tok=Files.newInputStream(Paths.get(args[0],"tokenizer48.bin"))){n=new Tokenizer48(tok);}
        ByteBuffer base=Smoke48.map(args,0,"nmt",618441132);
        String en="eng_Latn",mni="mni_Beng";
        String home=new Inference48(base,n,en,mni).translate("This is my house.",Locale.ENGLISH);
        String mayek=Meitei497.toMeitei(home);
        String back=new Inference48(base,n,mni,en).translate(Meitei497.toBengali(mayek),Locale.ROOT);
        System.out.println("mni-Mtei\t"+mayek+"\t"+back);
        Smoke48.require(mayek.codePoints().anyMatch(c->c>=0xabc0&&c<=0xabda)
                &&(back.contains("house")||back.contains("home")));
        if(args.length<16)return;
        ByteBuffer extra=Smoke48.map(args,13,"tlh",618441132);
        String privateSlot="ace_Arab";
        String klingon=new Inference48(extra,n,en,privateSlot).translate("I want a book.",Locale.ENGLISH);
        String piqd=Klingon497.toPiqd(klingon);
        String read=new Inference48(extra,n,privateSlot,en).translate(Klingon497.toLatin(piqd),Locale.ROOT);
        System.out.println("tlh-Latn\t"+klingon+"\ttlh-Piqd\t"+piqd+"\t"+read);
        Smoke48.require(klingon.contains("paq")&&piqd.startsWith("\uf8de")&&read.contains("book"));
    }
}
