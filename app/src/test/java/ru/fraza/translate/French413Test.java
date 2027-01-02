package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class French413Test {
    private static final String EN="eng_Latn",FR="fra_Latn";

    private static void check(String src,String dst,String input,String raw,String expected){
        String result=French413.correct(src,dst,input,raw);
        assertEquals(input,expected,result);
        assertEquals(input,result,French413.correct(src,dst,input,result));
        assertFalse(input,Inference48.distorted(input,result));
    }

    private static void unchanged(String src,String dst,String input,String raw){
        assertEquals(input,raw,French413.correct(src,dst,input,raw));
    }

    @Test public void changeOnlyTheVerbForCondensation(){
        check(EN,FR,"The lenses keep fogging up in the rain.",
                "Les lentilles ne cessent de se brouiller sous la pluie.",
                "Les lentilles ne cessent de s'embuer sous la pluie.");
        check(EN,FR,"My visor keeps fogging up on my helmet.",
                "Ma visière ne cesse de s'enfoncer sur mon casque.",
                "Ma visière ne cesse de s'embuer sur mon casque.");
        check(EN,FR,"My glasses keep fogging up because of the steam.",
                "Mes lunettes ne cessent de s'embouiller à cause de la vapeur.",
                "Mes lunettes ne cessent de s'embuer à cause de la vapeur.");
        check(EN,FR,"His glasses keep fogging up outside.",
                "Ses lunettes ne cessent de brouiller dehors.",
                "Ses lunettes ne cessent de s'embuer dehors.");
        check(EN,FR,"Our goggles keep fogging up in the pool.",
                "Nos lunettes n’arrêtent pas de se brouiller dans la piscine.",
                "Nos lunettes n’arrêtent pas de s’embuer dans la piscine.");
        check(EN,FR,"The mirror keeps fogging up after a shower.",
                "Le miroir continue de brouiller après la douche.",
                "Le miroir continue de s'embuer après la douche.");
        check(EN,FR,"His glasses keep fogging up after lunch.",
                "Ses lunettes ne cessent de s'embouvoir après le déjeuner.",
                "Ses lunettes ne cessent de s'embuer après le déjeuner.");
        check(EN,FR,"The windscreen fogs up when it rains.",
                "Le pare-brise se brouille quand il pleut.",
                "Le pare-brise s'embue quand il pleut.");
        check(EN,FR,"The visor fogs up when it rains.",
                "La visière s'estompe quand il pleut.",
                "La visière s'embue quand il pleut.");
        check(EN,FR,"The windows keep fogging up after a shower.",
                "Les vitres ne cessent de s'obscurcir après la douche.",
                "Les vitres ne cessent de s'embuer après la douche.");
        check(EN,FR,"Why do your lenses fog up?",
                "Pourquoi vos lentilles sont brouillées ?",
                "Pourquoi vos lentilles s'embuent ?");
        check(EN,FR,"Why do your glasses fog up?",
                "Pourquoi tes lunettes se brouillent ?",
                "Pourquoi tes lunettes s'embuent ?");
    }

    @Test public void distinguishObjectsAndTransitiveVerbs(){
        String raw="Mes lunettes ne cessent de brouiller.";
        for(String s:new String[]{"My glasses keep blurring.", "My thoughts keep fogging up.",
                "The mirror keeps fogging up.", "I see fog through my glasses.",
                "My glasses keep fogging up every camera.", "My glasses keep fogging up the camera.", "My glasses keep fogging up. It rains."})
            unchanged(EN,FR,s,raw);
        String s="My glasses keep fogging up.";
        for(String t:new String[]{"Mes lunettes ne cessent de brouiller la vue.",
                "Mes lunettes ne cessent de brouiller chaque image.",
                "Ma vue ne cesse de se brouiller.", "Mes lunettes ne cessent de s'embuer.",
                "Mes lunettes sont couvertes de buée.", "La radio ne cesse de brouiller.",
                "Mes lunettes ne cessent de brouiller. Je pars."})
            unchanged(EN,FR,s,t);
        unchanged(EN,"spa_Latn",s,raw);
        unchanged("deu_Latn",FR,s,raw);
        unchanged(EN,FR,"`"+s+"`",raw);
        unchanged(EN,FR,s,"« "+raw+" »");
    }

    @Test public void matchingHoursDoNotTripNumericValidation(){
        String[] french={"une","deux","trois","quatre","cinq","six","sept","huit","neuf","dix","onze","douze"};
        String[] english={"one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve"};
        for(int i=0;i<12;i++){
            String s="Le train arrivera vers "+french[i]+(i==0?" heure.":" heures.");
            String t="The train will arrive around ";
            String raw=t+(i+1)+".";
            assertTrue(s,Inference48.distorted(s,raw));
            check(FR,EN,s,raw,t+english[i]+".");
        }
        check(FR,EN,"Tu viens à trois heures ?", "Are you coming at 3 o’clock?", "Are you coming at three o’clock?");
        check(FR,EN,"Je rentre vers deux heures.", "I'll be back about 2:00.", "I'll be back about two.");
        check(FR,EN,"Je rentrerai vers neuf heures ?", "I should return around 9: 00?", "I should return around nine?");
    }

    @Test public void neutralQuestionOnlyForMatchingRequest(){
        check(FR,EN,"Tu veux que je téléphone vers six heures ?",
                "You want me to call around 6: 00?", "Do you want me to call around six?");
        check(FR,EN,"Tu veux que je parte à onze heures ?",
                "Do you want me to leave at 11?", "Do you want me to leave at eleven?");
        check(FR,EN,"Tu veux que je téléphone vers six heures.",
                "You want me to call around 6.", "You want me to call around six.");
        check(FR,EN,"Vous voulez que je téléphone vers six heures ?",
                "You want me to call around 6?", "You want me to call around six?");
        check(FR,EN,"Tu veux que je téléphone vers six heures ?",
                "Would you like me to call around 6?", "Would you like me to call around six?");
        unchanged(FR,EN,"Tu veux que je téléphone vers six heures ?", "You want me to call around 7?");
        unchanged(FR,EN,"Tu veux que je téléphone demain ?", "You want me to call tomorrow?");
    }

    @Test public void leaveUnmatchedAndAmbiguousNumbersToValidation(){
        String input="Tu arrives vers cinq heures ?";
        for(String raw:new String[]{"Are you arriving at 5?", "Are you arriving around 6?", "Are you arriving around 5:30?",
                "Are you arriving around 5 hours later?", "Are you arriving around 5 or 6?",
                "Are you arriving on platform 2 around 5?", "Is there a bus 5?"}){
            unchanged(FR,EN,input,raw);
            assertTrue(Inference48.distorted(input,raw));
        }
        String raw="We meet at 4.";
        for(String s:new String[]{"On se retrouve dans quatre heures.","On se retrouve à 4 heures.",
                "On se retrouve à quatre heures et demie.","On se retrouve à quatre heures du matin.",
                "De deux à quatre heures.","De midi à quatre heures.","On se retrouve à trois ou à quatre heures.",
                "On se retrouve à quatre heures. Ça va ?","On se retrouve à « quatre heures »."}){
            unchanged(FR,EN,s,raw);
        }
        unchanged(FR,EN,"Il part vers six heures.","He leaves around six.");
        unchanged(FR,"deu_Latn","On se retrouve à quatre heures.",raw);
        unchanged("spa_Latn",EN,"On se retrouve à quatre heures.",raw);
    }
}
