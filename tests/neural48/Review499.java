package ru.fraza.translate;

import java.nio.file.*;
import java.util.*;

/** CPU reproduction of the English -> target -> English diagnostic.
 * A back-translation is only a clue. Check both strings with a speaker. */
public final class Review499 {
    public static void main(String[] args)throws Exception{
        Quality491.home=Path.of(args[0]);
        Quality491.assets=Path.of("app/src/main/assets/neural48");
        Map<String,Neural48.Language> langs=new HashMap<>();
        for(String s:Files.readAllLines(Quality491.assets.resolve("routes.tsv"))){
            Neural48.Language lang=new Neural48.Language(s.split("\t",4));
            langs.put(lang.code,lang);
        }
        System.out.println("code\tinput\ttranslation\treverse\tstatus\tms");
        for(String s:Files.readAllLines(Path.of(args[1]))){
            String[] row=s.split("\t");
            Neural48.Language a=Objects.requireNonNull(langs.get(row[0]));
            String output="",reverse="",status="OK";
            long start=System.nanoTime();
            try{
                Inference48 f=Quality491.load(a,false);
                output=a.output(Quality491.forward(a,f,row[1]));
                String input=a.input(output);
                reverse=a.checkPivot(input,Quality491.load(a,true).translate(input,Locale.forLanguageTag(a.code)));
            }catch(IllegalStateException|UnsupportedOperationException ex){status=ex.getClass().getSimpleName();}
            System.out.println(String.join("\t",a.code,row[1],output,reverse,status,
                    Long.toString((System.nanoTime()-start)/1000000)));
        }
    }
}
