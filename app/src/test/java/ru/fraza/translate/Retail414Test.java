package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Retail414Test {
    private static void check(String s,String t,String wanted) {
        assertEquals(s,wanted,Retail414.correct("rus_Cyrl","eng_Latn",s,t));
        assertEquals(s,wanted,Retail414.correct("rus_Cyrl","eng_Latn",s,wanted));
        assertEquals(t,Retail414.correct("rus_Cyrl","fra_Latn",s,t));
    }
    private static void keep(String s,String t) {check(s,t,t);}
    @Test public void exchangeAndProof() {
        check("Можно обменять эти туфли, если я потеряла чек?","Can I trade these shoes if I lost the check?",
                "Can I exchange these shoes if I lost the receipt?");
        check("Можно обменять платье без чека?","Can I exchange a dress without a check?",
                "Can I exchange a dress without a receipt?");
        check("Я купил эту рубашку, но потерял чек.","I bought this shirt, but I lost my check.",
                "I bought this shirt, but I lost my receipt.");
    }
    @Test public void returns() {
        check("Можно вернуть эту куртку, если я потерял чек?","Can I get that jacket back if I lost the check?",
                "Can I return that jacket if I lost the receipt?");
        check("Я хочу вернуть товар, но потерял чек.","I want the goods back, but I lost the check.",
                "I want to return the goods, but I lost the receipt.");
        check("Сохраните чек на случай возврата.","Keep the check in case you come back.",
                "Keep the receipt in case of a return.");
        check("Где мой кассовый чек?","Where's my cashier's check?","Where's my receipt?");
    }
    @Test public void otherUses() {
        keep("В банке можно обменять этот чек?","Can I exchange this check at the bank?");
        keep("Он купил товар и выписал чек.","He bought the item and wrote a check.");
        keep("Я хочу вернуть банковский чек.","I want the check back.");
        keep("Я купил чек-лист.","I bought the check list.");
        keep("Нужно вернуть чек и второй чек.","I need the check and the second check back.");
        keep("Где чек?","Where's the check?");
        keep("Покажите чек на покупку.","Show me the receipt for this purchase.");
        keep("Я купил чек, проверьте номер.","I bought the check number.");
        keep("Можно вернуть чек в ресторан?","Can I return the check to the restaurant?");
        keep("Можно вернуть покупку без чека?","Can I return it without my cashier's check?");
        keep("Покажите чек при покупке.","Show the check and your check.");
        keep("Я купил чай, но потерял чек.","Check my purchase.");
    }
    @Test public void retailContext() {
        check("Нужен ли чек для обмена на другой размер?","Do you need a check for a different size?",
                "Do you need a receipt to exchange it for a different size?");
        check("Кассир положил чек в пакет с покупками.","The cashier put the check in the shopping bag.",
                "The cashier put the receipt in the shopping bag.");
        keep("В магазине выписали чек в банке.","They wrote a check in the bank.");
        keep("Он купил кофе и оплатил чек в кафе.","He bought coffee and paid the check in the cafe.");
    }
}
