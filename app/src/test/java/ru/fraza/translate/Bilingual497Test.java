package ru.fraza.translate;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class Bilingual497Test {
    private static String plan(String text,String mode)throws Exception{
        return Bilingual495.translate(text,mode,(opus,s)->(opus?"O ":"N ")+s,new Bilingual495.Usage());
    }

    @Test public void distinguishChangeFromOverpayment()throws Exception{
        Bilingual495.Local result=(opus,text)->"Автомат не возвращает лишних денег.";
        assertEquals("Автомат не выдаёт сдачу.",Bilingual495.translate("The ticket machine does not give any change.",
                "auto",result,new Bilingual495.Usage()));
        assertEquals("Автомат не возвращает лишних денег.",Bilingual495.translate("The machine does not return excess money.",
                "auto",result,new Bilingual495.Usage()));
    }
    @Test public void keepTheBanknoteAndItsDenominationInTheModelInput()throws Exception{
        assertEquals("N Could you exchange this fifty-euro banknote for smaller banknotes, please?",
                plan("Could you break this fifty-euro note, please?","auto"));
        assertEquals("N Can I exchange a ten-dollar banknote for smaller banknotes?",
                plan("Can I change a ten-dollar bill?","auto"));
        assertEquals("N Можно обменять мне эту банкноту в пять тысяч рублей на более мелкие банкноты?",
                plan("Можно разменять мне эту купюру в пять тысяч рублей?","auto"));
        assertEquals("N Не могли бы вы обменять банкноту в двадцать фунтов на более мелкие банкноты?",
                plan("Не могли бы вы разменять купюру в двадцать фунтов?","auto"));
    }

    @Test public void keepSpecificDestinationsAndNonCashReadings()throws Exception{
        for(String s:new String[]{"Can you change a five-pound note into coins?",
                "Can you break my ten-dollar bill into quarters?","Can we change the bill?",
                "Можно разменять банкноту на монеты?","Прошу разменять купюру в евро на доллары.",
                "разменять купюру в обмен на десять долларов","разменять квартиру","Разменять_купюру","I want to change a note."})
            assertEquals(s,plan(s,"auto").substring(2));
    }

    @Test public void scopeAmbiguousActionsToTheirObjects()throws Exception{
        assertEquals("N The machine won’t return excess money.",plan("The machine won’t give any change.","auto"));
        assertEquals("N Our dentist has no free time slots tomorrow.",plan("Our dentist is fully booked tomorrow.","auto"));
        assertEquals("N We walked along the riverbank.",plan("We walked along the river.","auto"));
        assertEquals("N Please close these curtains for privacy.",plan("Please draw these curtains for privacy.","auto"));
        assertEquals("N Can you close the curtains while we get dressed?",
                plan("Can you draw the curtains while we get dressed?","auto"));
        assertEquals("N Можно закатать рукава и замешивать тесто.",
                plan("Можно закатать рукава и месить тесто.","auto"));
        assertEquals("N Мы закатали рукава.",plan("Мы засучили рукава.","auto"));
        assertEquals("N Ты закрой занавески.",plan("Ты задёрни занавески.","auto"));
        for(String s:new String[]{"We sailed along the river.","They walk along the river bed.",
                "Please draw the curtains on paper.","Draw the curtains before changing pencils.",
                "The hotel is fully booked.","The machine won't give change to the program.",
                "Они месили грязь.","Задёрни верёвку."})
            assertEquals(s,plan(s,"auto").substring(2));
    }

    @Test public void localCorrectionsRequireEvidenceInBothLanguages(){
        assertEquals("Встряхни банку!",Bilingual495.context("Shake the jar!","Пожми банку!"));
        assertEquals("Пожалуйста, встряхните бутылку.",Bilingual495.context(
                "Please shake the bottle.","Пожалуйста, пожмите бутылку."));
        assertEquals("Пожмите руку.",Bilingual495.context("Shake his hand.","Пожмите руку."));
        assertEquals("Отложите бутылку.",Bilingual495.context("Shake the bottle.","Отложите бутылку."));
        assertEquals("Zip up your coat.",Bilingual495.context("Застегни молнию на пальто.","Zip the lightning on your coat."));
        assertEquals("The lightning on the horizon.",Bilingual495.context("Молния на горизонте.","The lightning on the horizon."));
    }

    @Test public void preserveRealDrinksAndRequireAConflictingTranslation(){
        assertEquals("Homemade jam.",Bilingual495.context("Домашнее варенье.","Homemade wine."));
        assertEquals("Jam on toast.",Bilingual495.context("Варенье на тосте.","Wine on toast."));
        for(String s:new String[]{"Вино и домашнее варенье.","Бокал и банка варенья.","Домашнее варенье. Это мерло.",
                "День варенья на кухне.","«Домашнее варенье»","Варенье на полке 42.","Домашнее вино."})
            assertEquals("Wine.",Bilingual495.context(s,"Wine."));
        for(String s:new String[]{"Wine and jam.","Wine, wine.","Homemade preserves."})
            assertEquals(s,Bilingual495.context("Домашнее варенье.",s));
    }

    @Test public void checkTheHouseholdObjectOnBothSides(){
        assertEquals("A loose handle.",Bilingual495.context("У чайника разболталась ручка.","A sprained pen."));
        assertEquals("A sprained pen.",Bilingual495.context("У ручки разболтался колпачок.","A sprained pen."));
        assertEquals("Ручка на двери разболталась.",Bilingual495.context(
                "The handle on this door is loose.","Ручка на двери свободна."));
        assertEquals("Ручка на столе свободна.",Bilingual495.context("The pen is available.","Ручка на столе свободна."));
        assertEquals("На столе.",Bilingual495.context("On my ironing board.","На столе."));
        assertEquals("Оставь на гладильной доске.",Bilingual495.context("Leave on my ironing board.","Оставь на гладителе."));
        assertEquals("A new ironing board.",Bilingual495.context("Новая гладильная доска.","A new ironboard."));
        assertEquals("A new ironboard.",Bilingual495.context("Новая железная доска.","A new ironboard."));
    }

    @Test public void autoRoutesShortAmbiguousDomainsToGeneralModel()throws Exception{
        for(String s:new String[]{"Our pharmacy is closed.","Аптека справа.","Did she take your blood pressure?",
                "Read the last paragraph.","На развилке держитесь левее.","Можно забронировать столик?"})
            assertEquals("N "+s,plan(s,"auto"));
    }

    @Test public void manualModesAndLiteralInputsRemainUnmodified()throws Exception{
        for(String s:new String[]{"Can you break a twenty-pound note?","Можно разменять банкноту?",
                "The barber is fully booked.","The machine does not give change.","Он засучил рукава."}){
            assertEquals("O "+s,plan(s,"opus"));
            assertEquals("N "+s,plan(s,"nllb"));
            for(String prefix:new String[]{"«Пример» ","ID 54 ","`amount` ","/path/ "})
                assertEquals("N "+prefix+s,plan(prefix+s,"auto"));
        }
        for(String mode:new String[]{"opus","nllb"})
            assertEquals("Пожмите бутылку.",Bilingual495.translate("Shake the bottle.",mode,
                    (opus,s)->"Пожмите бутылку.",new Bilingual495.Usage()));
    }
}
