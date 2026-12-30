package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Everyday410Test {
    private static final String EN="eng_Latn", RU="rus_Cyrl";
    private static String russian(String input,String output){return Everyday410.clarify(EN,RU,input,output);}
    private static String english(String input,String output){return Everyday410.clarify(RU,EN,input,output);}

    @Test public void introduceAnOmittedEventWithoutChangingTheTimeClause(){
        assertEquals("While we waited outside, the concert had ended.",
                english("Пока мы ждали снаружи, концерт закончился.","While we waited outside, it had ended."));
        assertEquals("When she arrived, the rain was already over.",
                english("Когда она приехала, дождь уже закончился.","When she arrived, it was already over."));
        String explicit="When she returned, the rain had stopped.";
        assertEquals(explicit,english("Когда она вернулась, дождь прекратился.",explicit));
        String other="When she arrived, it was over.";
        assertEquals(other,english("Когда она приехала, всё закончилось.",other));
        assertEquals(other,english("Когда она приехала, дождь ещё не закончился.",other));
    }

    @Test public void growthRequiresClothingAndGenitiveAgreement(){
        assertEquals("Дети выросли из своих новых коньков.",
                russian("The twins have outgrown their new skates.","Дети вырастили свои новые коньки."));
        assertEquals("Лена выросла из своей летней обуви.",
                russian("Lena has outgrown her summer shoes.","Лена вырастила свою летнюю обувь."));
        assertEquals("Он вырос из этих старых джинсов.",
                russian("He outgrew these old jeans.","Он вырастил эти старые джинсы."));
        String crop="Он вырастил свои зимние помидоры.";
        assertEquals(crop,russian("He grew his winter tomatoes.",crop));
        String unchanged="Ей малы школьные туфли.";
        assertEquals(unchanged,russian("She has outgrown her school shoes.",unchanged));
        String other="Он вырастил свои зимние ботинки.";
        assertEquals(other,russian("He has outgrown his old habits.",other));
        assertEquals(other,russian("He has not outgrown his winter boots.",other));
    }

    @Test public void schedulingDoesNotChangeEmployment(){
        assertEquals("Подойдёт ли среда для собеседования?",
                russian("Would Wednesday work for the interview?","Сработает ли в среду для собеседования?"));
        assertEquals("Подойдёт ли вторник для вашего первого занятия?",
                russian("Will Tuesday work for your first class?","Будет ли вторник работать на ваше первое занятие?"));
        assertEquals("Подойдёт ли пятница для нашей встречи?",
                russian("Would Friday work for our meeting?","Будет ли пятница работать на нашу встречу?"));
        String work="Будет ли он работать на нашу компанию?";
        assertEquals(work,russian("Will he work for our company?",work));
        String correct="Вам удобно встретиться в среду?";
        assertEquals(correct,russian("Would Wednesday work for the meeting?",correct));
    }

    @Test public void singularCostEstimateIsDifferentFromEstimates(){
        assertEquals("We should review our cost estimate.",
                english("Нам стоит проверить нашу смету.","We should review our estimates."));
        assertEquals("They will approve the cost estimate for the repairs.",
                english("Они утвердят смету на ремонт.","They will approve the repairs."));
        String many="We should review the estimates.";
        assertEquals(many,english("Нам стоит проверить сметы.",many));
        assertEquals(many,english("Нам стоит проверить прогнозы.",many));
        String repair="We will approve the repairs.";
        assertEquals(repair,english("Мы утвердим ремонт.",repair));
    }

    @Test public void pickupKeepsTheSourceOfTheItemAndAnyQuantity(){
        assertEquals("Did she manage to pick up her package from the courier?",
                english("Она успела забрать посылку у курьера?","Did she get her package?"));
        assertEquals("Did you manage to pick up the keys from the guard?",
                english("Ты успел забрать ключи у охранника?","Did you get the keys from the guard?"));
        assertEquals("They only managed to pick up 4 of 11 suitcases.",
                english("Они успели забрать лишь 4 из 11 чемоданов.","They only got 4 of 11 suitcases."));
        String money="They only got 4 of 11 payments.";
        assertEquals(money,english("Они получили лишь 4 из 11 выплат.",money));
        String pass="Did you get your pass back?";
        assertEquals(pass,english("Ты успел забрать свой пропуск обратно у охранника?",pass));
        assertEquals(pass,english("Ты забрал пропуск у охранника?",pass));
    }

    @Test public void protectedTextAndOtherDirectionsRemainUntouched(){
        String estimate="Please review the estimates.";
        assertEquals(estimate,english("Проверьте смету {amount}.",estimate));
        assertEquals(estimate,english("Составьте смету. Проверьте оценки.",estimate));
        assertEquals(estimate,Everyday410.clarify(RU,"spa_Latn","Проверьте смету.",estimate));
    }
}
