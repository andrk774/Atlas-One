package ru.fraza.translate;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class Choices412Test {
    private static String seat(String src,String dst){return Choices412.correct("rus_Cyrl","eng_Latn",src,dst);}
    private static String route(String src,String dst){return Choices412.correct("eng_Latn","deu_Latn",src,dst);}
    private static String prefer(String src,String dst){return Choices412.correct("fra_Latn","eng_Latn",src,dst);}

    @Test public void preserveChangeOfTable(){
        assertEquals("Can I move to that table by the window?",
                seat("Можно пересесть за тот столик у окна?","Can I sit at that table by the window?"));
        assertEquals("May we move to another table?",
                seat("Можно ли нам пересесть за другой стол?","May we take a seat at another table?"));
        assertEquals("Could I move to this table in the corner?",
                seat("Могу я пересесть за этот стол в углу?","Could I sit at this table in the corner?"));
    }
    @Test public void noAssumedChange(){
        String dst="Can I sit at that table by the window?";
        for(String s:new String[]{"Можно сесть за тот столик у окна?","Нельзя пересесть за тот столик?",
                "Можно нам пересесть за тот столик у окна?","Можно пересесть на поезд?",
                "Можно пересесть за этот столик у окна?","«Можно пересесть за тот столик у окна?»",
                "Можно пересесть за тот столик у окна? А потом?"})
            assertEquals(s,dst,seat(s,dst));
        String s="Можно пересесть за тот столик у окна?";
        for(String t:new String[]{"Can I move to that table by the window?","Can I not sit at that table by the window?",
                "Can I sit at that table by the window if I pay?","Can I sit at that table by the window tomorrow?"})
            assertEquals(t,seat(s,t));
        assertEquals(dst,Choices412.correct("ukr_Cyrl","eng_Latn",s,dst));
    }

    @Test public void retainWalkAndPointOfDeparture(){
        assertEquals("Wie lange dauert es, von hier zu Fuß bis zum Schloss zu gehen?",
                route("How long does it take to walk to the castle from here?",
                        "Wie lange dauert es, bis zum Schloss zu Fuß?"));
        assertEquals("Wie lange dauert es, von hier zu Fuß zur Bibliothek zu gehen?",
                route("How long does it take to walk from here to the library?",
                        "Wie lange dauert es, zur Bibliothek zu Fuß zu gehen?"));
        assertEquals("Wie lange dauert es, von hier zu Fuß bis zum Bahnhof zu gehen?",
                route("How long does it take to walk to the train station from here?",
                        "Wie lange dauert es, bis zum Bahnhof zu Fuß?"));
    }
    @Test public void noInventedOriginOrDestination(){
        String t="Wie lange dauert es, bis zum Schloss zu Fuß?";
        for(String s:new String[]{"How long does it take to walk to the castle?",
                "How long does it take to walk to the castle from there?",
                "How long does it take to walk to the library from here?",
                "How long does it take to walk to the castle from here at night?",
                "How long does it take to drive to the castle from here?",
                "How long does it take to walk from here to the castle from here?"})
            assertEquals(t,route(s,t));
        String s="How long does it take to walk to the castle from here?";
        for(String out:new String[]{"Wie lange dauert es, von hier bis zum Schloss zu Fuß zu gehen?",
                "Wie lange dauert es, bis zum Schloss mit dem Auto?",
                "Wie lange dauert es, bis zum Schloss zu Fuß oder mit der Bahn?",
                "Wie lange dauert es, bis zum Schloss zu Fuß? Wirklich?"})
            assertEquals(out,route(s,out));
    }

    @Test public void sharedPreferences(){
        assertEquals("Do you prefer that we eat here or on the terrace?",
                prefer("Tu préfères qu'on mange ici ou sur la terrasse ?","Do you prefer to eat here or on the terrace?"));
        assertEquals("Would you prefer that we stay here or outside?",
                prefer("Préférez-vous qu’on reste ici ou dehors ?","Would you prefer to stay here or outside?"));
        assertEquals("Would you prefer that we leave today or tomorrow?",
                prefer("Vous préférez que nous partions aujourd’hui ou demain ?","Would you prefer to leave today or tomorrow?"));
    }
    @Test public void noInventedGroupOrVerb(){
        String t="Do you prefer to eat here or on the terrace?";
        for(String s:new String[]{"Tu préfères manger ici ou sur la terrasse ?",
                "Tu préfères que je mange ici ou sur la terrasse ?",
                "Tu préfères qu'on mange ici ou pas ?",
                "Tu préfères qu'on attende ici ou sur la terrasse ?",
                "Tu préfères qu'on mange ici ou que tu partes ?",
                "Tu préfères qu'on ne mange pas ici ou sur la terrasse ?"})
            assertEquals(t,prefer(s,t));
        String s="Tu préfères qu'on mange ici ou sur la terrasse ?";
        for(String out:new String[]{"Do you prefer that we eat here or on the terrace?",
                "Do you prefer to eat here or not?","Do you prefer us to eat here or on the terrace?",
                "I prefer to eat here or on the terrace."})assertEquals(out,prefer(s,out));
    }
}
