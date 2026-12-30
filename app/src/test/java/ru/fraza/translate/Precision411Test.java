package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class Precision411Test {
    private static final String RU="rus_Cyrl",EN="eng_Latn";
    private static void pair(String text,String raw,String expected){
        assertEquals(text,expected,Precision411.correct(RU,EN,text,raw));
        assertEquals(text,expected,Precision411.correct(RU,EN,text,expected));
        assertEquals(raw,Precision411.correct(EN,RU,text,raw));
        assertEquals(raw,Precision411.correct(RU,"fra_Latn",text,raw));
    }
    @Test public void preserveDayPart(){
        pair("По субботам аптека у вокзала закрывается в три часа дня.",
                "On Saturdays, the pharmacy at the station closes at three o'clock.",
                "On Saturdays, the pharmacy at the station closes at three in the afternoon.");
        pair("Магазин открывается в восемь утра.",
                "The store opens at eight o’clock.","The store opens at eight in the morning.");
        pair("Встретимся в семь часов вечера?",
                "Shall we meet at seven?","Shall we meet at seven in the evening?");
        pair("В два часа ночи он позвонил.",
                "At two o'clock, he called.","At two in the morning, he called.");
        pair("Курьер приезжает в час дня.",
                "The courier arrives at one o'clock.","The courier arrives at one in the afternoon.");
        pair("Это случилось в одиннадцать ночи.",
                "It happened at eleven o'clock.","It happened at eleven at night.");
        pair("Приходите в двенадцать часов дня.","Come at twelve o'clock.","Come at noon.");
        pair("Они уехали в двенадцать ночи.","They left at twelve o'clock.","They left at midnight.");
    }
    @Test public void preserveAmbiguousAndContradictoryClocks(){
        String raw="The store closes at three o'clock.";
        for(String source:new String[]{"Магазин закрывается в три часа.", "Магазин закрывается в пять часов дня.",
                "Магазин закрывается в 3 часа дня.", "Магазин закрывается не в три часа дня.",
                "Магазин закрывается в три часа дня или в семь вечера.",
                "Сначала в три часа, потом в три часа дня.","Вместо трёх часов в три часа дня.",
                "Закрыто на три часа дня.","В три часа дня и в полночь.","В три часа дня. Приходи."})
            pair(source,raw,raw);
        String source="Магазин закрывается в три часа дня.";
        for(String target:new String[]{"The store closes at three in the afternoon.",
                "The store closes at three o'clock PM.","The store closes at three o'clock in the morning.",
                "The store closes at three o'clock today and at seven tomorrow.",
                "The store closes at three o'clock and opens at three o'clock.",
                "The store closes at three thirty.","The store closes at three stores.",
                "The store closes at four o'clock.","It doesn't close at three o'clock."})
            pair(source,target,target);
    }
    @Test public void preserveNeutralAge(){
        pair("Можно мне ещё одно одеяло для ребёнка?",
                "Can I have another blanket for the baby?","Can I have another blanket for the child?");
        pair("Возьму воду для ребенка.","I'll get water for a baby.","I'll get water for a child.");
        pair("Принеси стул для нашего ребёнка, пожалуйста.",
                "Bring a chair for our baby, please.","Bring a chair for our child, please.");
        pair("Дайте ребёнку карандаш.","Give the baby a pencil.","Give the child a pencil.");
        pair("Для её ребёнка это важно.","For her baby, it matters.","For her child, it matters.");
    }
    @Test public void skipInfancyAndOtherRoles(){
        String raw="A blanket for the baby.";
        for(String source:new String[]{"Одеяло для младенца.","Одеяло для малыша.",
                "Одеяло для новорождённого ребёнка.","Одеяло для ребёнка, которому три месяца.",
                "Одеяло для ребёнка в коляску.","Одеяло для маленького ребёнка.",
                "Одеяло для ребёнка и для малыша.","Одеяло для ребёнка и другой ребёнок.",
                "Одеяло не для ребёнка.","Одеяло для ребёнка 5 месяцев.","Одеяло для её грудного ребёнка.",
                "Одеяло для ребёнка своей подруги.","Одеяло для детей."})pair(source,raw,raw);
        String source="Одеяло для ребёнка.";
        for(String t:new String[]{"A blanket for the baby boy.","A blanket for the baby sitter.",
                "A blanket for the baby's brother.","A blanket for the child.","A baby blanket for the baby.",
                "A blanket for the baby-sitter.","A blanket from the baby.","The baby is asleep.",
                "A blanket for the newborn baby.","A blanket for the baby and a toy for another child."})
            pair(source,t,t);
    }
    @Test public void skipQuotedAndProtectedSpans(){
        String raw="A toy for the baby.";
        for(String prefix:new String[]{"«Внимание» ","'Заметка' ","\"Заметка\" ","ATX462ZX ","https://example.com/ ",
                "x@mail.net ","{user} ","%2$s ","Жди. ","Один\n"})pair(prefix+"Игрушка для ребёнка.",raw,raw);
        pair("Игрушка для ребёнка.","A toy for the “baby”.","A toy for the “baby”.");
    }
}
