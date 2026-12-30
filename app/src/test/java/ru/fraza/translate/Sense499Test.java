package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class Sense499Test {
    private static final String EN="eng_Latn", RU="rus_Cyrl", DE="deu_Latn", FR="fra_Latn", ES="spa_Latn";
    private static final String[] TAGS={EN,RU,DE,FR,ES};

    // For each concept, check both correct translations and both reversed
    // translations for every ordered pair of supported languages.
    private static void compare(String[] first,String[] second){
        for(int i=0;i<TAGS.length;i++)for(int j=0;j<TAGS.length;j++)if(i!=j){
            String a=TAGS[i],b=TAGS[j];
            assertFalse(first[i]+" / "+first[j],Sense499.reversed(a,b,first[i],first[j]));
            assertFalse(second[i]+" / "+second[j],Sense499.reversed(a,b,second[i],second[j]));
            assertTrue(first[i]+" / "+second[j],Sense499.reversed(a,b,first[i],second[j]));
            assertTrue(second[i]+" / "+first[j],Sense499.reversed(a,b,second[i],first[j]));
        }
    }

    @Test public void datesAndHours(){
        compare(new String[]{"I arrived yesterday.","Я приехал вчера.","Ich kam gestern.","Je suis arrivé hier.","Llegué ayer."},
                new String[]{"I arrive tomorrow.","Я приеду завтра.","Ich komme morgen.","J’arrive demain.","Llego mañana."});
        compare(new String[]{"Last week","На прошлой неделе","Letzte Woche","La semaine passée","La semana pasada"},
                new String[]{"Next week","На следующей неделе","Nächste Woche","La semaine prochaine","La próxima semana"});
        compare(new String[]{"At noon","В полдень","Am Mittag","À midi","A mediodía"},
                new String[]{"At midnight","В полночь","Um Mitternacht","À minuit","A medianoche"});
    }

    @Test public void motionAndState(){
        compare(new String[]{"We drove north.","Мы ехали на север.","Wir fuhren nach Norden.","Nous roulions vers le nord.","Íbamos hacia el norte."},
                new String[]{"We drove south.","Мы ехали на юг.","Wir fuhren nach Süden.","Nous roulions vers le sud.","Íbamos hacia el sur."});
        compare(new String[]{"Drive east.","Езжайте на восток.","Fahr nach Osten.","Roulez vers l’est.","Conduce hacia el este."},
                new String[]{"Drive west.","Езжайте на запад.","Fahr nach Westen.","Roulez vers l'ouest.","Conduce hacia el oeste."});
        compare(new String[]{"The window is open.","Окно открыто.","Das Fenster ist offen.","La fenêtre est ouverte.","La ventana está abierta."},
                new String[]{"The window is closed.","Окно закрыто.","Das Fenster ist zu.","La fenêtre est fermée.","La ventana está cerrada."});
        assertTrue(Sense499.reversed(DE,RU,"Die Tür war geschlossen.","Дверь открыта."));
    }

    @Test public void sameTransitiveActionSwappedRoles(){
        compare(new String[]{"I see you.","Я тебя вижу.","Ich sehe dich.","Je te vois.","Te veo."},
                new String[]{"You see me.","Ты видишь меня.","Du siehst mich.","Tu me vois.","Tú me ves."});
        compare(new String[]{"I can hear you.","Я слышу вас.","Ich höre dich.","Je t’entends.","Yo te oigo."},
                new String[]{"You hear me.","Вы меня слышите.","Du hörst mich.","Tu m'entends.","Me oyes."});
        compare(new String[]{"I understand you.","Я вас понимаю.","Ich verstehe dich.","Je te comprends.","Te entiendo."},
                new String[]{"You understand me.","Ты понимаешь меня.","Du verstehst mich.","Tu me comprends.","Me comprendes."});
    }

    @Test public void ambiguousMorningRelativeDatesAndMultipleEvents(){
        assertFalse(Sense499.reversed(ES,EN,"Ayer por la mañana llegué.","I arrived yesterday morning."));
        assertFalse(Sense499.reversed(ES,EN,"Por la mañana.","Yesterday."));
        assertFalse(Sense499.reversed(DE,RU,"Am Morgen.","Вчера."));
        assertFalse(Sense499.reversed(EN,DE,"Yesterday.","Morgen!"));
        assertFalse(Sense499.reversed(FR,EN,"Après-demain.","Yesterday."));
        assertFalse(Sense499.reversed(EN,RU,"The day after tomorrow.","Вчера."));
        assertFalse(Sense499.reversed(RU,FR,"Вчера или завтра.","Demain."));
        assertFalse(Sense499.reversed(EN,ES,"We discussed tomorrow yesterday.","Llegamos mañana."));
    }

    @Test public void skipNegationContrastAndIdioms(){
        assertFalse(Sense499.reversed(EN,RU,"The window isn't open.","Окно закрыто."));
        assertFalse(Sense499.reversed(EN,RU,"The door is open.","Дверь не закрыта."));
        assertFalse(Sense499.reversed(ES,DE,"La puerta no está cerrada.","Die Tür ist offen."));
        assertFalse(Sense499.reversed(DE,FR,"Das Fenster ist nicht offen.","La fenêtre est fermée."));
        assertFalse(Sense499.reversed(FR,EN,"Je n'arrive pas demain.","I arrived yesterday."));
        assertFalse(Sense499.reversed(EN,FR,"I miss you.","Tu me manques."));
        assertFalse(Sense499.reversed(DE,EN,"Sie sehen mich.","I see you."));
        assertFalse(Sense499.reversed(EN,DE,"It all went south.","Wir fahren nach Norden."));
        assertFalse(Sense499.reversed(RU,EN,"Москва к северу от Тулы.","Tula is south of Moscow."));
        assertFalse(Sense499.reversed(EN,RU,"What if the door is open?","Дверь закрыта."));
        assertFalse(Sense499.reversed(EN,ES,"I see you.","Me oyes."));
        assertFalse(Sense499.reversed(FR,DE,"On prétend que la porte est ouverte.","Die Tür ist geschlossen."));
        assertFalse(Sense499.reversed(EN,RU,"They denied the door was open.","Дверь закрыта."));
        assertFalse(Sense499.reversed(EN,RU,"I doubt he arrived yesterday.","Он приедет завтра."));
        assertFalse(Sense499.reversed(EN,EN,"Yesterday.","Tomorrow."));
        assertFalse(Sense499.reversed("ita_Latn",EN,"Hier","Tomorrow"));
    }
}
