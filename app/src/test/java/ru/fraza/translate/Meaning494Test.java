package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;
import static ru.fraza.translate.Meaning494.*;

public final class Meaning494Test {
    private static final String EN="eng_Latn", RU="rus_Cyrl";
    @Test public void preserveForwardScoresForShortQueriesAndCodes(){
        assertFalse(Inference48.enoughContext("How are you?"));
        assertFalse(Inference48.enoughContext("هل لديك وقت؟"));
        assertFalse(Inference48.enoughContext("红色"));
        assertFalse(Inference48.enoughContext("My order is A42"));
        assertFalse(Inference48.enoughContext("casa blanca"));
        assertTrue(Inference48.enoughContext("Уже наступила весна."));
    }
    @Test public void distinguishMiddayMidnightAndSentenceEnd(){
        assertEquals("00:09 – 12:50",clocks("12:09 am – 12:50 PM"));
        assertEquals("At 17:25 tomorrow.",clocks("At 5:25 p.m. tomorrow."));
        assertEquals("At 17:25. Wait.",clocks("At 5:25 p.m. Wait."));
        assertEquals("11:00",clocks("11:00"));
        assertEquals("15:25 PM",clocks("15:25 PM"));
        assertFalse(Inference48.distorted("Meet at 5:25 pm","Встреча в 17:25"));
        assertTrue(Inference48.distorted("Meet at 5:25 pm","Встреча в 5:25 утра"));
    }
    @Test public void meaningOfShipmentDependsOnUse(){
        assertEquals("Посылка весит 6 кг.",clarify(EN,RU,"The parcel weighs 6 kg.","Паркет весит 6 кг."));
        assertEquals("Посылка уже была доставлена.",clarify(EN,RU,"The parcel has been delivered.","Пакет уже был доставлен."));
        assertEquals("Отправьте посылку.",clarify(EN,RU,"Send the parcel.","Отправьте пакет."));
        assertEquals("Пакет был отправлен.",clarify(EN,RU,"The data parcel was sent.","Пакет был отправлен."));
        assertEquals("Участок земли.",clarify(EN,RU,"A parcel of land.","Участок земли."));
        assertEquals("Паркет весит 1 кг.",clarify(EN,RU,"The parquet weighs 1 kg.","Паркет весит 1 кг."));
    }
    @Test public void lostProhibitionsAreRejectedInSeveralLanguages(){
        assertTrue(reversed(EN,RU,"Don't open this box.","Откройте коробку."));
        assertFalse(reversed(EN,RU,"Please do not open the door.","Пожалуйста, не открывайте дверь."));
        assertFalse(reversed(EN,RU,"Don't forget to call.","Обязательно позвони."));
        assertTrue(reversed(RU,EN,"Не отправляйте письмо.","Send the letter."));
        assertTrue(reversed(EN,"deu_Latn","Never share your password.","Teile dein Passwort."));
        assertFalse(reversed(EN,"fra_Latn","Don't leave.","Ne partez pas."));
        assertFalse(reversed(EN,"spa_Latn","Do not enter.","No entrar."));
        assertFalse(reversed(RU,"ita_Latn","Не входить.","Non entrare."));
        assertFalse(reversed(EN,"por_Latn","Do not enter.","Não entre."));
    }
    @Test public void polarityCheckIgnoresSynonymsAndContrast(){
        assertTrue(reversed(EN,RU,"I did not pay.","Я заплатил."));
        assertTrue(reversed(RU,EN,"Я получил заказ.","I did not receive the order."));
        assertTrue(reversed(EN,RU,"Breakfast isn't included.","Завтрак включён."));
        assertFalse(reversed(EN,RU,"I don't know.","Я не знаю."));
        assertFalse(reversed(EN,RU,"I didn't remember.","Я забыл."));
        assertFalse(reversed(EN,RU,"Not only did I pay.","Я заплатил и сделал ещё больше."));
        assertFalse(reversed(EN,RU,"He was not allowed to enter.","Ему запретили входить."));
    }
    @Test public void oppositeActionsAndDirections(){
        assertTrue(reversed(EN,RU,"Turn left.","Поверните направо."));
        assertTrue(reversed(RU,EN,"Он продал машину.","He bought a car."));
        assertTrue(reversed(EN,RU,"The rate increased.","Ставка упала."));
        assertTrue(reversed(EN,RU,"He is younger.","Он старше."));
        assertTrue(reversed(EN,RU,"Fewer than 6.","Больше 6."));
        assertFalse(reversed(EN,RU,"Turn left and then right.","Поверните налево, затем направо."));
        assertFalse(reversed(EN,RU,"They left in the morning.","Они уехали утром."));
        assertFalse(reversed(EN,RU,"We buy and sell.","Мы покупаем и продаём."));
        assertEquals("Магазин слева.",clarify(EN,RU,"The shop is on the left.","Магазин лево."));
    }
}
