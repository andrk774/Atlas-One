package ru.fraza.translate;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/** Exercise English locale aliases and Spanish using their actual NLLB tags.
 * The regional aliases share one model. This checks routing, not dialect fidelity.
 */
public final class Variants496 {
    public static void main(String[] args)throws Exception{
        Path assets=Path.of("app/src/main/assets/neural48");
        Map<String,Neural48.Language> langs=new HashMap<>();
        for(String row:Files.readAllLines(assets.resolve("routes.tsv"))){
            Neural48.Language lang=new Neural48.Language(row.split("\t",4));
            langs.put(lang.code,lang);
        }
        Tokenizer48 tokenizer;
        try(InputStream input=Files.newInputStream(assets.resolve("tokenizer48.bin"))){
            tokenizer=new Tokenizer48(input);
        }
        try(FileChannel ch=FileChannel.open(Path.of(args[0]).resolve("nmt.atlas48"))){
            ByteBuffer data=ch.map(FileChannel.MapMode.READ_ONLY,0,ch.size());
            System.out.println("from\tto\tsource\ttranslation");
            for(String row:Files.readAllLines(Path.of("docs/0.49.6/variants.tsv"))){
                String[] r=row.split("\t");
                if(r[0].equals("from"))continue;
                Neural48.Language a=langs.get(r[0]),b=langs.get(r[1]);
                if(!Neural48.route(a,b)||a.experimental()||b.experimental())throw new AssertionError(row);
                String text=new Inference48(data,tokenizer,a.tag,b.tag).translate(r[2],Locale.forLanguageTag(a.code));
                if(text.isBlank())throw new AssertionError(row);
                System.out.println(row+'\t'+text);
            }
        }
    }
}
