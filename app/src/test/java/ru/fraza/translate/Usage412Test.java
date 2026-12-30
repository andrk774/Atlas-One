package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class Usage412Test {
    private static void check(String lang,String source,String original,String expected){
        String result=Usage412.correct("eng_Latn",lang,source,original);
        assertEquals(source,expected,result);
        assertEquals(result,Usage412.correct("eng_Latn",lang,source,result));
    }
    private static void de(String source,String original,String expected){check("deu_Latn",source,original,expected);}
    private static void es(String source,String original,String expected){check("spa_Latn",source,original,expected);}

    @Test public void missingAudience(){
        de("Do we have enough chairs for everyone tonight?","Haben wir genug Stühle für heute Abend?",
                "Haben wir heute Abend genug Stühle für alle?");
        de("Do you have enough plates for everybody tomorrow?","Habt ihr morgen genügend Teller?",
                "Habt ihr morgen genügend Teller für alle?");
        de("We have enough tickets for everyone.","Wir haben genug Karten.","Wir haben genug Karten für alle.");
        de("Is there enough food for everyone?","Gibt es genug Essen?","Gibt es genug Essen für alle?");
    }
    @Test public void doNotInventAudience(){
        String out="Haben wir genug Stühle für heute Abend?";
        for(String source:new String[]{"Do we have enough chairs tonight?","Do we have enough chairs for everyone except Tim tonight?",
                "Do we have enough chairs for everyone tomorrow?","Do we have enough chairs for everyone else's guests?",
                "Do we have enough chairs for everyone tonight? I have no idea."})de(source,out,out);
        String source="Do we have enough chairs for everyone tonight?";
        for(String other:new String[]{"Haben wir heute Abend genug Stühle für jeden?","Haben wir für alle heute Abend genug Stühle?",
                "Haben wir genug Stühle für die Gäste?","Haben wir genug Stühle für heute Abend? Oder nicht?",
                "Haben wir genug Stühle für morgen Abend?"})de(source,other,other);
        assertEquals(out,Usage412.correct("fra_Latn","deu_Latn",source,out));
    }
    @Test public void garmentFit(){
        es("The blue jacket fits me better than the black one.","La chaqueta azul me encaja mejor que la negra.",
                "La chaqueta azul me queda mejor que la negra.");
        es("Those shoes fit you well.","Esos zapatos te encajan bien.","Esos zapatos te quedan bien.");
        es("This dress fits her perfectly.","Este vestido le encaja perfectamente.","Este vestido le queda perfectamente.");
        es("My new coat fits me.","Mi abrigo nuevo me encaja.","Mi abrigo nuevo me queda.");
    }
    @Test public void preserveOtherUsesOfFit(){
        String out="La chaqueta azul me encaja mejor.";
        for(String source:new String[]{"The blue jacket fits me in the photo.", "The metal jacket fits the valve.",
                "That jacket fits my style.","A screw fits me better.","The jacket doesn't fit me."}) es(source,out,out);
        String source="The jacket fits me better.";
        for(String other:new String[]{"La pieza me encaja mejor.","La chaqueta encaja en la caja.",
                "La chaqueta me encaja en el bolso.","«La chaqueta me encaja mejor»","La chaqueta me encaja mejor. ¿Qué opinas?"})
            es(source,other,other);
    }
    @Test public void invitations(){
        es("Let's ask the waiter for two more glasses.","Pedimos al camarero dos vasos más.",
                "Pidámosle al camarero dos vasos más.");
        es("Let’s ask the waitress for the bill.","Le pedimos la cuenta a la camarera.",
                "Pidámosle la cuenta a la camarera.");
        es("Let's ask for help!","¡Pedimos ayuda!","¡Pidamos ayuda!");
        es("Let's ask the neighbors for directions.","Les pedimos indicaciones a los vecinos.",
                "Pidámosles indicaciones a los vecinos.");
    }
    @Test public void preserveStatementsAndQuestions(){
        String out="Pedimos al camarero dos vasos más.";
        for(String source:new String[]{"We asked the waiter for two more glasses.","Let's not ask the waiter for two more glasses.",
                "Let's ask whether we should pay for it.","They said: Let's ask for help.","Let's ask for help. Then we can go."})
            es(source,out,out);
        String source="Let's ask for help.";
        for(String other:new String[]{"¿Pedimos ayuda?","No pedimos ayuda.","Pedimos ayuda. Nadie respondió.",
                "Vamos a pedir ayuda.","Pedimos ayuda en https://example.com","Pedimos ATX4612ZX.","Pedimos ayuda, pero no recibimos nada."})
            es(source,other,other);
    }
}
