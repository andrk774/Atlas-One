package ru.fraza.translate;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class Weekly412Test {
    private static String ru(String s,String t){return Weekly412.correct("eng_Latn","rus_Cyrl",s,t);}
    private static String en(String s,String t){return Weekly412.correct("fra_Latn","eng_Latn",s,t);}

    @Test public void weeklyDoctorHoursInReportedSpeech(){
        assertEquals("Разве вы не говорили, что стоматолог не принимает по понедельникам?",
                ru("Didn't you say the dentist was closed on Mondays?",
                        "Разве вы не говорили, что дантист был закрыт по понедельникам?"));
        assertEquals("Разве ты не сказала, что наш врач не принимает по субботам?",
                ru("Didn’t you say our doctor was closed every Saturday?",
                        "Разве ты не сказала, что наш врач был закрыт в субботу?"));
        assertEquals("Вы говорили, что педиатр не принимает по воскресеньям.",
                ru("You said the pediatrician was closed on Sundays.",
                        "Вы говорили, что педиатр был закрыт по воскресеньям."));
    }
    @Test public void agreementAndTimeContext(){
        String raw="Разве вы не говорили, что дантист был закрыт по понедельникам?";
        for(String source:new String[]{"Didn't you say the dentist was closed on Monday?",
                "Didn't you say the dentist was closed on Mondays last year?",
                "Didn't you say the dentist wasn't closed on Mondays?",
                "Didn't you say the dentist was open on Mondays?",
                "Didn't you say the dentist was closed on Tuesdays?",
                "Didn't you say the surgeon was closed on Mondays?",
                "Didn't you say the dentist was closed on Mondays in 2024?",
                "Didn't you say the dentist was closed on Mondays except last week?",
                "Did you say the dentist was closed on Mondays?"})
            assertEquals(source,raw,ru(source,raw));
        String source="Didn't you say the dentist was closed on Mondays?";
        for(String t:new String[]{"Разве вы не говорили, что стоматолог не принимает по понедельникам?",
                "Разве вы не говорили, что дантист не был закрыт по понедельникам?",
                "Разве вы не говорили, что стоматолог был закрыт по пятницам?",
                "Разве вы не говорили, что дантист был закрыт в тот понедельник?"})
            assertEquals(t,ru(source,t));
    }

    @Test public void habitualOpening(){
        assertEquals("Есть ли здесь аптека, которая открыта по воскресеньям?",
                ru("Is there a pharmacy near here that's open on Sundays?",
                        "Есть ли здесь аптека, которая открыта в воскресенье?"));
        assertEquals("Банк работает по вторникам?",
                ru("Is the bank open on Tuesdays?","Банк работает во вторник?"));
        assertEquals("Пекарня открыта по средам.",
                ru("The bakery is open every Wednesday.","Пекарня открыта в среду."));
        assertEquals("Есть ли поблизости библиотека, которая работает по четвергам?",
                ru("Is there a library nearby that's open on Thursdays?",
                        "Есть ли поблизости библиотека, которая работает в четверг?"));
    }
    @Test public void keepSingleDaysAndUnrelatedSchedules(){
        String out="Банк открыт в пятницу?";
        for(String s:new String[]{"Is the bank open on Friday?","Is the bank open on Fridays in December?",
                "Is the bank closed on Fridays?","Is the shop open on Fridays?",
                "Is the bank open on Wednesdays?","Was the bank open on Fridays?"})
            assertEquals(out,ru(s,out));
        String s="Is the bank open on Fridays?";
        for(String t:new String[]{"Банк открыт по пятницам?","Банк не открыт в пятницу?",
                "Банк открыт в пятницу и в субботу?","Банк открыт в пятницу, 7 июня?"})
            assertEquals(t,ru(s,t));
    }
    @Test public void frenchTimeAndAllWeekdays(){
        assertEquals("The corner pharmacy closes at noon on Wednesdays.",
                en("La pharmacie du coin ferme à midi le mercredi.",
                        "The corner pharmacy closes at noon on Wednesday."));
        assertEquals("On Thursdays, the library opens at nine.",
                en("Le jeudi, la bibliothèque ouvre à neuf heures.",
                        "On Thursday, the library opens at nine."));
        assertEquals("The pharmacy on the corner closes on Wednesdays at noon.",
                en("La pharmacie du coin ferme le mercredi à midi.",
                        "The pharmacy on the corner closes on Wednesday at noon."));
        String[] fr={"lundi","mardi","mercredi","jeudi","vendredi","samedi","dimanche"};
        String[] eng={"Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"};
        for(int i=0;i<fr.length;i++){
            String raw="The museum is closed on "+eng[i]+".";
            String expected="The museum is closed on "+eng[i]+"s.";
            for(String prefix:new String[]{"le "+fr[i],"chaque "+fr[i],"les "+fr[i]+"s","tous les "+fr[i]+"s"})
                assertEquals(prefix,expected,en("Le musée est fermé "+prefix+".",raw));
        }
    }
    @Test public void frenchScope(){
        String raw="The museum closes on Saturday.";
        for(String s:new String[]{"Le musée ferme samedi.","Le musée fermera le samedi 4 mai.",
                "Le musée ferme le samedi prochain.","Le musée ferme le dimanche.",
                "Le musée ne ferme pas le samedi.","Le musée ferme le samedi et le lundi.",
                "Le samedi, le musée ferme le mardi.","«Le musée ferme le samedi.»",
                "Le musée a fermé le samedi.","Le musée ferme le samedi. On vient ?"})
            assertEquals(s,raw,en(s,raw));
        String s="Le musée ferme le samedi.";
        for(String t:new String[]{"The museum closes on Saturdays.","The museum closed on Saturday.",
                "The museum does not close on Saturday.","The museum never closes on Saturday.",
                "The museum opens on Saturday.","The bank closes on Saturday.","The museum closes on Saturday 4th.",
                "On Monday, the museum closes on Saturday.","The museum closes on Monday."})
            assertEquals(t,en(s,t));
        assertEquals(raw,Weekly412.correct("spa_Latn","eng_Latn",s,raw));
    }
}
