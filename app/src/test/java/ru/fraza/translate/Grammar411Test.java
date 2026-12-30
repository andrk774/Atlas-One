package ru.fraza.translate;
import static org.junit.Assert.assertEquals;
import org.junit.Test;
public class Grammar411Test {
    private String fix(String source,String result){return Grammar411.correct("eng_Latn","rus_Cyrl",source,result);}
    @Test public void twoToFour(){
        assertEquals("Им нужны ещё три билета.",fix("They need three extra tickets.","Им нужны ещё три билетов."));
        assertEquals("Нам нужно два стула.",fix("We need two chairs.","Нам нужно два стульев."));
        assertEquals("Нам нужно 12 стульев.",fix("We need 12 chairs.","Нам нужно 12 стульев."));
        assertEquals("Мне нужны три стула.",fix("I need three chairs.","Мне нужны три стула."));
    }
    @Test public void staticStorage(){
        assertEquals("Я храню ключи в коробке.",fix("I keep keys in a box.","Я храню ключи в коробку."));
        assertEquals("Я кладу ключи в коробку.",fix("I put keys in a box.","Я кладу ключи в коробку."));
    }
    @Test public void prohibition(){
        assertEquals("Не кладите их туда.",fix("Please don't put them there.","Не положите их туда."));
        assertEquals("Не клади это сюда.",fix("Do not put it here.","Не положи это сюда."));
        assertEquals("Не положите ли вы это сюда?",fix("Could you put it here?","Не положите ли вы это сюда?"));
    }
}
