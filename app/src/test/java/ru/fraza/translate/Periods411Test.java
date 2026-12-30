package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Periods411Test {
    private static final String RU="rus_Cyrl", EN="eng_Latn";
    private static void check(String src,String dst,String text,String before,String after){
        assertEquals(text,after,Periods411.correct(src,dst,text,before));
        assertEquals(after,Periods411.correct(src,dst,text,after));
        assertEquals(before,Periods411.correct(dst,src,text,before));
    }
    @Test public void explicitPreviousPeriod(){
        check(RU,EN,"В этом месяце мы потратили на продукты меньше, чем в прошлом.",
                "We spent less on food this month than we did in the past.",
                "We spent less on food this month than we did last month.");
        check(RU,EN,"В этом году снега больше, чем в прошлом.",
                "There is more snow this year than in the past.",
                "There is more snow this year than last year.");
        check(RU,EN,"На этой неделе заказов меньше, чем на прошлой.",
                "There are fewer orders this week than before.",
                "There are fewer orders this week than last week.");
        check(RU,EN,"В этом квартале доход выше, чем в предыдущем.",
                "Income is higher this quarter than previously.",
                "Income is higher this quarter than last quarter.");
        check(RU,EN,"За этот месяц мы выручили больше, чем за прошлый.",
                "We earned more this month than in the past.",
                "We earned more this month than last month.");
    }
    @Test public void noUnanchoredPeriods(){
        String out="We spent less this month than in the past.";
        for(String s:new String[]{"Мы потратили меньше, чем в прошлом.",
                "В этом году мы потратили меньше, чем в прошлом.",
                "В этом месяце потратили меньше, чем в прошлом году.",
                "В этом месяце и в этом году траты ниже, чем в прошлом.",
                "В этом месяце потратили не меньше, чем в прошлом.",
                "В этом месяце потратили меньше, чем когда-то в прошлом.",
                "«В этом месяце» потратили меньше, чем в прошлом."})
            check(RU,EN,s,out,out);
        String s="В этом месяце мы потратили меньше, чем в прошлом.";
        for(String t:new String[]{"This month we talked about life in the past.",
                "We spent less this month than last month.","We spent less than we did in the past.",
                "This month we spent less than we did in the past year."})check(RU,EN,s,t,t);
    }
    @Test public void officeIsTheLocation(){
        check(EN,RU,"I thought the dentist’s office was at the end of this hallway.",
                "Я думал, стоматолог находится в конце коридора.",
                "Я думал, кабинет стоматолога находится в конце этого коридора.");
        check(EN,RU,"The doctor's office is on the second floor.",
                "Врач расположен на втором этаже.",
                "Кабинет врача расположен на втором этаже.");
        check(EN,RU,"The pediatrician's office is next to the stairs.",
                "Педиатр находится рядом с лестницей.",
                "Кабинет педиатра находится рядом с лестницей.");
        check(EN,RU,"The dentist's office is across from the elevator.",
                "Зубной врач находится напротив лифта.",
                "Кабинет зубного врача находится напротив лифта.");
    }
    @Test public void actualDoctorAndAmbiguity(){
        String out="Стоматолог находится в конце коридора.";
        for(String s:new String[]{"The dentist is at the end of the hall.",
                "The dentist's office manager is at the end of this hallway.",
                "The dentist’s office is not at the end of this hallway.",
                "The doctor's office is at the end of this hallway.",
                "The dentist’s office and the dentist are at the end of this hallway.",
                "The dentist's office is moving to another building.",
                "The “dentist's office” is at the end of this hallway."})check(EN,RU,s,out,out);
        String s="The dentist's office is at the end of this hallway.";
        for(String t:new String[]{"Стоматолог ждёт в конце коридора.",
                "Кабинет стоматолога находится в конце коридора.",
                "Стоматолог не находится в конце коридора.",
                "Стоматолог находится на приёме.","Стоматолог находится у пациента."})
            check(EN,RU,s,t,t);
    }
}
