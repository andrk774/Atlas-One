package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Place412Test {
    private static void check(String lang,String source,String out,String expected){
        String result=Place412.correct("eng_Latn",lang,source,out);
        assertEquals(source,expected,result);
        assertEquals(source,result,Place412.correct("eng_Latn",lang,source,result));
    }
    private static void ru(String source,String out,String expected){check("rus_Cyrl",source,out,expected);}
    private static void fr(String source,String out,String expected){check("fra_Latn",source,out,expected);}
    @Test public void watering(){
        ru("Could you water the plants on my balcony while I'm away?",
           "Не могли бы вы полить растения на мой балкон, пока меня нет?",
           "Не могли бы вы полить растения на моём балконе, пока меня нет?");
        ru("Water our roses on the balcony.","Полей наши розы на балкон.","Полей наши розы на балконе.");
        ru("Please water the flowers on our balcony today.","Пожалуйста, поливайте цветы на наш балкон сегодня.",
           "Пожалуйста, поливайте цветы на нашем балконе сегодня.");
    }
    @Test public void unchangedMovement(){
        String out="Полей цветы на мой балкон.";
        for(String s:new String[]{"Please carry the flowers onto my balcony.","Water the flowers on your balcony.",
                "Water the flowers on my balcony. Thanks.","Move them and water the flowers on my balcony."})ru(s,out,out);
        String move="Вынесите цветы на мой балкон.";
        ru("Water the flowers on my balcony.",move,move);
    }
    @Test public void place(){
        ru("Is there a place nearby where I can print these tickets?",
           "Есть ли где-нибудь рядом, где я могу напечатать эти билеты?",
           "Есть ли рядом место, где я могу напечатать эти билеты?");
        ru("Is there a spot near here where we could sit?","Есть ли поблизости, где мы можем посидеть?",
           "Есть ли поблизости место, где мы можем посидеть?");
        ru("Is there a place close by where I can eat?","Есть где-то неподалёку, где можно поесть?",
           "Есть неподалёку место, где можно поесть?");
    }
    @Test public void doNotRemovePlaces(){
        String s="Is there a place nearby where I can eat?";
        for(String out:new String[]{"Есть ли рядом кафе, где можно поесть?","Есть ли место поблизости, где можно поесть?",
             "Можно ли где-нибудь рядом поесть?","Есть ли место рядом, где я могу поесть?"})ru(s,out,out);
        String out="Есть ли рядом, где можно поесть?";
        ru("Is there a restaurant nearby where I can eat?",out,out);
    }
    @Test public void nightNoise(){
        fr("Our neighbours have a dog that barks every night.","Nos voisins ont un chien qui aboie tous les soirs.",
           "Nos voisins ont un chien qui aboie toutes les nuits.");
        fr("The cats meow each night.","Les chats miaulent chaque soir.","Les chats miaulent chaque nuit.");
        fr("My brother snores every night.","Mon frère ronfle tous les soirs.","Mon frère ronfle toutes les nuits.");
    }
    @Test public void leaveEveningAndQuotedSpeech(){
        String out="Le chien aboie tous les soirs.";
        for(String s:new String[]{"The dog barks every evening.","The dog barks every night at seven.",
           "The dog eats every night.","The dog barks every night. It's fine.","“He barks every night.”"})fr(s,out,out);
        String s="The dog barks every night.";
        for(String t:new String[]{"Le chien aboie toutes les nuits.","Le chien mange chaque soir.","Le chien aboie tous les soirs à cinq heures."})
            fr(s,t,t);
        assertEquals(out,Place412.correct("deu_Latn","fra_Latn",s,out));
    }
}
