package ru.fraza.translate;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.Locale;

/** Exercise the enabled model targets from the verified Full APK, without Android or the network. */
public final class MadSmoke49 {
    public static void main(String[] args) throws Exception {
        MadTokenizer49 tokenizer;
        try(InputStream tok=new FileInputStream(args[0]+"/mad49.tok")){
            tokenizer=new MadTokenizer49(tok);
        }
        try(FileChannel input=new FileInputStream(args[1]).getChannel()){
            ByteBuffer model=input.map(FileChannel.MapMode.READ_ONLY,Long.parseLong(args[2]),1654597280);
            Inference48 en=new Inference48(model,tokenizer,"en");
            String source="The children are reading a book.";
            for(String code:new String[]{"bts","btx","dv","haw","hmn","kha","iu","tet"}){
                Inference48 to=new Inference48(model,tokenizer,code);
                String translated=to.translate(source,Locale.ENGLISH);
                String back=en.translate(translated,Locale.forLanguageTag(code));
                System.out.println(code+"\t"+translated+"\t"+back);
                if(code.equals("iu")&&!Inuktitut497.toSyllabics(Inuktitut497.toLatin(translated)).equals(translated))
                    throw new AssertionError("Inuktitut round trip");
                if((code.equals("haw")||code.equals("iu"))&&!(back.contains("hildren")&&back.contains("reading")&&back.contains("book")))
                    throw new AssertionError("Unexpected control sentence: "+code);
            }
        }
    }
}
