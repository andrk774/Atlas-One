package ru.fraza.translate;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class LongText48 {
    public static void main(String[] args)throws Exception {
        Tokenizer48 t=new Tokenizer48(new FileInputStream(args[0]+"/tokenizer48.bin"));
        try(FileChannel file=new FileInputStream(args[1]).getChannel()){
            ByteBuffer bytes=file.map(FileChannel.MapMode.READ_ONLY,Long.parseLong(args[2]),618441132);
            Inference48 ru=new Inference48(bytes,t,"eng_Latn","rus_Cyrl");
            String block="The wind was blowing across the valley, and the small boats were still moving slowly towards the shore. ";
            String longText=block.repeat(25);
            AtomicBoolean cancelled=new AtomicBoolean();
            Thread worker=new Thread(()->{
                try{ru.translate(longText,Locale.ENGLISH);}
                catch(InterruptedException ex){cancelled.set(true);}
            });
            worker.start();
            Thread.sleep(200);worker.interrupt();worker.join(15000);
            if(worker.isAlive()||!cancelled.get())throw new AssertionError("Cancellation failed");
            System.out.println("Cancellation OK");
            String multi="The children are reading a book in the garden.\n\nMy brother works in a small library.\nATX461ZX 🙂\nuser@example.org";
            String translated=ru.translate(multi,Locale.ENGLISH);
            if(!translated.endsWith("\nATX461ZX 🙂\nuser@example.org")||!translated.contains("\n\n")||
               !translated.contains("брат")||!translated.contains("книг"))throw new AssertionError(translated);
            System.out.println(translated);
            String text="As we walked through the forest on a quiet morning, we stopped near the river and looked at the mountains, "+
                "while the clouds slowly moved across the sky and the sound of birds became louder with every step we took, "+
                "and when we finally reached the small wooden bridge in the middle of the valley, we saw that the storm "+
                "had damaged the steps leading to the station, so we turned around, crossed the field where our neighbours "+
                "had planted potatoes in April, followed the narrow road past the old school and the bakery and arrived at "+
                "the railway station just in time to catch the last train to the city, where we planned to visit the museum "+
                "and meet our friends in the evening before going home.";
            int count=t.encode(text).length;
            if(count<=128)throw new AssertionError("Test text too short");
            String answer=ru.translate(text,Locale.ENGLISH);
            System.out.println(count+" tokens\n"+answer);
            if(!answer.contains("музе")||!answer.contains("лес"))throw new AssertionError("Missing start or end");
        }
    }
}
