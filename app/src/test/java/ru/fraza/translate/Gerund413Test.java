package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class Gerund413Test {
    private static final String FR = "fra_Latn", EN = "eng_Latn";

    private static void check(String input, String raw, String expected) {
        String result = Gerund413.correct(FR, EN, input, raw);
        assertEquals(input, expected, result);
        assertEquals(input, result, Gerund413.correct(FR, EN, input, result));
        assertFalse(input, Inference48.distorted(input, result));
    }

    private static void unchanged(String input, String raw) {
        assertEquals(input, raw, Gerund413.correct(FR, EN, input, raw));
    }

    @Test public void attachTheActivityToTheFinder() {
        check("J’ai trouvé un dessin de toi en rangeant mon bureau.",
                "I found a drawing of you putting up my desk.",
                "I found a drawing of you while I was tidying up my desk.");
        check("J'ai découvert une photo de nous en triant mes papiers.",
                "I found a photo of us sorting out my papers.",
                "I found a photo of us while I was sorting out my papers.");
        check("J'ai trouvé une photo de lui en nettoyant le garage.",
                "I found a picture of him cleaning the garage.",
                "I found a picture of him while I was cleaning the garage.");
        check("Nous avons découvert un portrait de Léa en vidant notre grenier !",
                "We discovered a portrait of Léa emptying our attic!",
                "We discovered a portrait of Léa while we were emptying our attic!");
        check("Tu as retrouvé des lettres en rangeant ton placard.",
                "You found letters tidying your closet.",
                "You found letters while you were tidying your closet.");
        check("Elles ont retrouvé un album en rangeant leur maison.",
                "They found an album cleaning up their house.",
                "They found an album while they were cleaning up their house.");
    }

    @Test public void recoverAnActivityReducedToALocation() {
        check("J’ai retrouvé une photo de toi en rangeant ma chambre.",
                "I found a picture of you in my room.",
                "I found a picture of you while I was tidying up my room.");
        check("Il a trouvé un vieux portrait de nous en rangeant son bureau.",
                "He found an old portrait of us in his desk.",
                "He found an old portrait of us while he was tidying up his desk.");
        check("Elle a trouvé son billet en triant les dossiers.",
                "She found her ticket in the files.",
                "She found her ticket while she was sorting through the files.");
        check("Vous avez remarqué une fissure en nettoyant votre cuisine.",
                "You noticed a crack in your kitchen.",
                "You noticed a crack while you were cleaning your kitchen.");
    }

    @Test public void repairPackingInEitherOrder() {
        check("J'ai retrouvé les clés en rangeant mon bureau.",
                "I found the keys when I was packing up my desk.",
                "I found the keys while I was tidying up my desk.");
        check("En rangeant mon bureau, j'ai trouvé une photo de nous.",
                "When I packed my desk, I found a picture of us.",
                "While I was tidying up my desk, I found a picture of us.");
        check("Elle a déniché une guitare, tout en rangeant son garage.",
                "In her garage, she found a guitar.",
                "While she was tidying up her garage, she found a guitar.");
        check("En rangeant notre bureau, nous avons trouvé un contrat.",
                "We came across a contract, setting up our office.",
                "We came across a contract, while we were tidying up our office.");
    }

    @Test public void preserveTheActualSubjectOfAPictureAndOtherSenses() {
        String t = "I found a picture of you putting up my desk.";
        for (String s : new String[]{
                "J'ai trouvé une photo de toi en train de monter mon bureau.",
                "J'ai trouvé une photo de toi montant mon bureau.",
                "J'ai trouvé une photo de toi qui montes mon bureau.",
                "J'ai trouvé une photo de toi en montant mon bureau.",
                "J'ai trouvé une photo de toi dans mon bureau.",
                "J'ai trouvé une photo de toi en rangeant ta chambre.",
                "J'ai trouvé une photo de toi en rangeant ton bureau.",
                "J'ai trouvé une photo de toi en rangeant mon tiroir.",
                "Tu as trouvé une photo de toi en rangeant mon bureau.",
                "J'ai trouvé une photo de toi en nettoyant mon bureau.",
                "J'ai trouvé une photo de toi en rangeant mon bureau et ma chambre.",
                "J'ai trouvé une photo de toi en rangeant mon bureau, puis une lettre.",
                "J'ai trouvé une photo et il est parti en rangeant mon bureau.",
                "J'ai trouvé une photo de toi. En rangeant mon bureau.",
                "J'ai trouvé une photo de toi qui souris en rangeant mon bureau.",
                "J'ai trouvé « une photo » en rangeant mon bureau.",
                "J'ai trouvé le dossier Q711 en rangeant mon bureau.",
                "J'ai trouvé le fichier `p.jpg` en rangeant mon bureau."}) unchanged(s, t);
        unchanged("J'ai trouvé une carte en rangeant mes photos.",
                "I found a card while putting away my photos.");
    }

    @Test public void preserveGoodTranslationsAndRejectAmbiguity() {
        String s = "J'ai découvert un portrait de lui en rangeant mon bureau.";
        for (String t : new String[]{
                "I discovered a portrait of him while I was tidying up my desk.",
                "I found a portrait of him while organizing my office.",
                "Tidying up my desk, I found a portrait of him.",
                "I found a portrait of him when he was packing up my office.",
                "I found a portrait of him by packing up my office.",
                "I found a portrait of him as I was tidying my office.",
                "She found a portrait of him packing up my office.",
                "I found a portrait of him painting my desk.",
                "I found a portrait of him putting up his desk.",
                "I found a portrait of him putting up my desk, then went home.",
                "I found a portrait of him putting up my desk. He left.",
                "I found a portrait of him putting up my office wall.",
                "I found a portrait of him in my room.",
                "I found a portrait of him. In my office.",
                "I found “a portrait” of him in my office."}) unchanged(s, t);
        String t = "I found a portrait of him putting up my desk.";
        assertEquals(t, Gerund413.correct(EN, FR, s, t));
        assertEquals(t, Gerund413.correct("spa_Latn", EN, s, t));
        assertEquals(t, Gerund413.correct(FR, "deu_Latn", s, t));
    }
}
