package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Context410Test {
    private static final String EN="eng_Latn",RU="rus_Cyrl";
    private static String en(String input,String output){return Context410.correct(RU,EN,input,output);}
    private static String ru(String input,String output){return Context410.correct(EN,RU,input,output);}

    @Test public void ongoingDifficultyIsNotAPrediction(){
        assertEquals("My sister still can't get used to the noise.",
                en("Сестра никак не привыкнет к шуму.","My sister’s never gonna get used to the noise."));
        assertEquals("I still can't get used to this climate.",
                en("Я никак не могу привыкнуть к этому климату.","I'm never going to get used to this climate."));
        assertEquals("We still can't get used to our new office.",
                en("Мы никак не привыкнем к новому офису.","We will never get used to our new office."));
        String forecast="He'll never get used to working nights.";
        assertEquals(forecast,en("Он никогда не привыкнет к ночной работе.",forecast));
        assertEquals(forecast,en("Он никак не привыкнет к ночной работе и вряд ли привыкнет.",forecast));
        String past="He never got used to the smell.";
        assertEquals(past,en("Он так и не привык к запаху.",past));
    }

    @Test public void contractInOrdinaryCorrespondence(){
        assertEquals("Attach a copy of our contract to this message.",
                en("Приложите копию договора к сообщению.","Attach a copy of our treaty to this message."));
        assertEquals("Please send the scan of the contract by email.",
                en("Прошу отправить скан договора по почте.","Please send the Scan of the Treaty by email."));
        String correct="Attach the scan of the agreement to the email.";
        assertEquals(correct,en("Приложи к письму скан договора.",correct));
    }

    @Test public void scannedAttachmentDoesNotOverridePhysicalMail(){
        String raw="Attach a scan of our Treaty to the letter.";
        assertEquals("Attach a scan of our contract to the email.",
                en("Прикрепи скан договора к письму.",raw));
        assertEquals("Attach a scan of our contract to the letter.",
                en("Приложите к бумажному письму скан договора.",raw));
        assertEquals("Attach a copy of the contract to the letter.",
                en("Приложи к письму копию договора.","Attach a copy of the treaty to the letter."));
    }

    @Test public void protectTreatyNamesAndDiplomaticContext(){
        String output="Attach the copy of the treaty to the letter.";
        for(String input:new String[]{"Приложи к письму копию международного договора.",
                "Приложите к письму копию договора о нераспространении оружия.",
                "Для МИД приложите к письму копию договора.",
                "Отправь в посольство по почте копию договора.",
                "Приложите к письму копию договора между странами."})
            assertEquals(output,en(input,output));
        String named="Attach a scan of the Treaty of Paris to the letter.";
        assertEquals(named,en("Приложите к письму скан договора.",named));
    }

    @Test public void indefinitePostageStampsOnAnErrand(){
        assertEquals("Купи пару марок по дороге домой.",
                ru("Pick up a couple of stamps on the way home.","Забери пару марок по дороге домой."));
        assertEquals("Можете купить несколько почтовых марок на почте?",
                ru("Can you pick up a few postage stamps at the post office?",
                        "Можете забрать несколько почтовых марок на почте?"));
        String output="Забери несколько марок по дороге домой.";
        for(String source:new String[]{"Pick up the stamps on the way home.",
                "Pick up some stamps I ordered on your way home.",
                "Pick up my prepaid stamps on the way home.",
                "Pick up some stamps from our neighbor on the way home.",
                "Please pick up some rubber stamps on the way home.",
                "Please don't pick up some stamps on the way home."})
            assertEquals(output,ru(source,output));
        String paid="Забери несколько марок по дороге домой, они уже оплачены.";
        assertEquals(paid,ru("Pick up some stamps on the way home.",paid));
    }

    @Test public void medicineIsMixedIntoTheNamedFood(){
        assertEquals("Пёс не ест корм, когда мы подмешиваем в него лекарство.",
                ru("The dog doesn't eat his food when we mix the medicine in.",
                        "Пёс не ест корм, когда мы перемешиваем лекарство."));
        assertEquals("Она не притронется к еде, если ты подмешаешь в неё препарат.",
                ru("She won't eat dinner if you mix in her medication.",
                        "Она не тронет еды, если ты смешаешь препарат."));
        String correct="Пёс не тронет корм, если я добавлю в него лекарство.";
        assertEquals(correct,ru("The dog won’t touch its food if I mix in the medicine.",correct));
    }

    @Test public void doNotInferUnstatedDestination(){
        String output="Пёс не тронет корм, если я перемешаю лекарство.";
        for(String input:new String[]{"The dog won't eat its food if I mix the medicine separately.",
                "The dog won't eat its food if I mix the medicine in water.",
                "The dog won't eat its food if I mix in the medicine bottle.",
                "The dog won't eat its food if I mix the medicine.",
                "The dog won't eat its food if I mix in the medicine for another pet."})
            assertEquals(output,ru(input,output));
        String separate="Пёс не тронет корм, если я отдельно смешаю лекарство.";
        assertEquals(separate,ru("The dog won't eat its food if I mix in the medicine.",separate));
        String source="Сын никак не привыкнет к шуму.";
        String forecast="He'll never get used to the noise.";
        assertEquals(forecast,Context410.correct("fra_Latn",EN,source,forecast));
        assertEquals(forecast,en("Сын никак не привыкнет к шуму {volume}.",forecast));
    }
}
