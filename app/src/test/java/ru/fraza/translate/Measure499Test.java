package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class Measure499Test {
    private static final String EN="eng_Latn", FR="fra_Latn", ES="spa_Latn";

    private static void unchanged(String lang,String... texts){
        for(String text:texts)assertEquals(text,text,Measure499.prepare(lang,EN,text));
    }

    @Test public void frenchClockNeedsAClockContext(){
        assertEquals("Le train part à 18:40, même le dimanche.",
                Measure499.prepare(FR,EN,"Le train part à 18 h 40, même le dimanche."));
        assertEquals("À 8:05 puis vers 22:59.",Measure499.prepare(FR,EN,"À 8\u202fh\u202f05 puis vers 22\u00a0h\u00a059."));
        assertEquals("Rendez-vous à 00:01.",Measure499.prepare(FR,EN,"Rendez-vous à 00 h 01."));
        unchanged(FR,"Le trajet dure 2 h 30.","Dans 2 h 30.","Il reste 18 h 40.",
                "À 24 h 01.","à 15 h 60","à 18 h 2","à 18 h 402","à 18 h 40,5","à 18 h 40 min",
                "Entre 7 h 15 et 21 h 40.","De 6 h à 17 h 10.","de 6 h 30 à 17 h 10",
                "De 9h à 17 h 10.","De sept heures à 12 h 45.","De midi à 13 h 45.","jusqu’à 19 h 12","à 8 h 30 – 9 h 15","à 8 h 30 à 9 h 15");
    }

    @Test public void spanishHalfLitreKeepsTheCount(){
        String input="Paquete de 3 frascos de medio litro cada uno.";
        String normalized="Paquete de 3 frascos de 0,5 litros cada uno.";
        assertEquals(normalized,Measure499.prepare(ES,EN,input));
        assertEquals(normalized,Measure499.prepare(ES,EN,normalized));
        assertEquals("Envases de 0,5 litros de agua.",Measure499.prepare(ES,EN,"Envases de medio litro de agua."));
        unchanged(ES,"Un litro y medio.","De medio litro a un litro.","de medio litro por minuto",
                "de medio litro y medio","de medio litro/segundo","de medio litros","de 0,50 litros",
                "de medio litro - 2 litros","medio litro","de medio kilo","de medio litro2");
    }

    @Test public void literalsAndOtherDirections(){
        unchanged(FR,"ID-18 h 40","REF-à 18 h 40","à 18 h 40-A","à 18 h 40_01","à 18 h 40:23",
                "https://site.fr/à 18 h 40","https://site.fr/?q=à 18 h 40","`à 18 h 40`");
        unchanged(ES,"ID-de medio litro","de medio litro_Z","https://sitio.es/de medio litro",
                "`de medio litro`","de medio litro-123");
        String mixed="à 18 h 40 de medio litro";
        assertEquals(mixed,Measure499.prepare(FR,ES,mixed));
        assertEquals(mixed,Measure499.prepare(EN,EN,mixed));
        assertEquals(mixed,Measure499.prepare(ES,"rus_Cyrl",mixed));
        assertEquals(mixed,Measure499.prepare("","",mixed));
    }

    @Test public void numericGuardsStayActive(){
        String clock=Measure499.prepare(FR,EN,"Départ à 18 h 40.");
        String capacity=Measure499.prepare(ES,EN,"2 vasos de medio litro.");
        assertFalse(Inference48.distorted(clock,"Departure at 18:40."));
        assertTrue(Inference48.distorted(clock,"Departure at 18:14."));
        assertFalse(Inference48.distorted(capacity,"2 glasses of 0.5 liters."));
        assertTrue(Inference48.distorted(capacity,"2 glasses of 5 liters."));
        assertTrue(Inference48.distorted(capacity,"3 glasses of 0.5 liters."));
    }
}
