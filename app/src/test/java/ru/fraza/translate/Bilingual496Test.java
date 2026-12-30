package ru.fraza.translate;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class Bilingual496Test {
    // Capture the model input and actual route, independently of model weights.
    private static String plan(String text,String mode)throws Exception{
        return Bilingual495.translate(text,mode,(opus,source)->(opus?"O ":"N ")+source,new Bilingual495.Usage());
    }
    @Test public void russianClocksFollowTheNextHourAndRollOver()throws Exception{
        assertEquals("N В 12:30",plan("В половине первого","auto"));
        assertEquals("N В 9:15",plan("В четверть десятого","auto"));
        assertEquals("N К 7:30",plan("К полвосьмого","auto"));
        assertEquals("N Поставь напоминание на 11:45.",plan("Поставь напоминание на без четверти двенадцать.","auto"));
        assertEquals("N Сейчас 12:45",plan("Сейчас без четверти час","auto"));
        assertEquals("N В 6:30 и в 7:15",plan("В половине седьмого и в четверть восьмого","auto"));
    }
    @Test public void fractionsOutsideClockContextArePreserved()throws Exception{
        for(String s:new String[]{"в половине первого этажа","от половины седьмого класса","за четверть шестого яблока",
                "без четверти часа","на полвторого_ключ","в половине первого тома","на полдесятого января"}){
            assertEquals(s,plan(s,"auto").substring(2));
        }
    }
    @Test public void routeEverydayAndScheduleContexts()throws Exception{
        for(String s:new String[]{"The cream went sour.","We left just after dawn.","Вчера мы встретились.",
                "Часы отстают на минуту.","Она приезжает раз в две недели.","Нужен ближайший банкомат."})
            assertEquals("N "+s,plan(s,"auto"));
    }
    @Test public void disambiguateWithinTheSourceLanguage()throws Exception{
        assertEquals("N Молоко стало кислым.",plan("Молоко прокисло.","auto"));
        assertEquals("N Носок застрял за радиатором.",plan("Носок застрял за батареей.","auto"));
        assertEquals("N Which ATM is working?",plan("Which cash machine is working?","auto"));
        assertEquals("N The connection keeps cutting out.",plan("The connection is breaking up.","auto"));
        assertEquals("O We are breaking up.",plan("We are breaking up.","auto"));
        assertEquals("O Я слежу за батареей телефона.",plan("Я слежу за батареей телефона.","auto"));
    }
    @Test public void travelTimeMustBeADuration()throws Exception{
        assertEquals("N Мне понадобилось почти два часа, чтобы добраться сюда.",
                plan("Я добиралась сюда почти два часа.","auto"));
        assertEquals("N Нам понадобилось сорок минут, чтобы добраться домой.",
                plan("Мы добирались домой сорок минут.","auto"));
        for(String s:new String[]{"Мы добирались туда к двум часам.","Я добирался до станции через парк.",
                "Мы добирались не туда целый час."})
            assertEquals(s,plan(s,"auto").substring(2));
    }
    @Test public void scopeTechnicalAndFigurativeExpressions()throws Exception{
        assertEquals("N Behind the ATM",plan("Behind the cash machine","auto"));
        assertEquals("N Мой телефон остался без заряда.",plan("Мой телефон разрядился.","auto"));
        assertEquals("N За радиатором застряла игрушка.",plan("За батареей застряла игрушка.","auto"));
        assertEquals("N The phone stopped working in the middle of our call.",
                plan("The phone died halfway through our call.","auto"));
        for(String s:new String[]{"The plant died halfway through the winter.",
                "The connection is breaking up with an error.","The counter handles tax returns.",
                "Я застрял за батареей орудий."})
            assertEquals(s,plan(s,"auto").substring(2));
    }
    @Test public void noParaphrasesInManualModeOrLiteralSpans()throws Exception{
        String s="За батареей застрял мяч.";
        assertEquals("O "+s,plan(s,"opus"));
        assertEquals("N "+s,plan(s,"nllb"));
        for(String literal:new String[]{"«В половине первого»","Код ATX460ZX, в полвторого","cash machine 4321","Use \u0060cash machine\u0060."})
            assertEquals("N "+literal,plan(literal,"auto"));
    }
}
