package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class TimeMode410Test {
    private static final String DE="deu_Latn", EN="eng_Latn", FR="fra_Latn";
    private static void check(String src,String dst,String text,String raw,String expected){
        String result=TimeMode410.correct(src,dst,text,raw);
        assertEquals(text,expected,result);
        assertEquals(text,result,TimeMode410.correct(src,dst,text,result));
        assertFalse(text,Inference48.distorted(text,result));
    }
    private static void unchanged(String src,String dst,String text,String raw){
        assertEquals(text,raw,TimeMode410.correct(src,dst,text,raw));
    }

    @Test public void allTwelveGermanHalfHours(){
        String[] german={"eins","zwei","drei","vier","fünf","sechs","sieben","acht","neun","zehn","elf","zwölf"};
        String[] wrong={"one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve"};
        String[] expected={"twelve","one","two","three","four","five","six","seven","eight","nine","ten","eleven"};
        for(int i=0;i<12;i++){
            String input="Der Bus kommt um halb "+german[i]+".";
            String start="The bus arrives at half past ";
            check(DE,EN,input,start+wrong[i]+".",start+expected[i]+".");
            unchanged(DE,EN,input,start+expected[i]+".");
        }
    }
    @Test public void differentWordClocksAndAlarmSettings(){
        check(DE,EN,"Ich habe den Wecker auf halb sieben gestellt.",
                "I put the alarm clock on half past seven.","I set the alarm clock for half past six.");
        check(DE,EN,"Stell deinen Wecker auf halb neun!","Put your alarm on half past nine!",
                "Set your alarm for half past eight!");
        check(DE,EN,"Es ist halb zwölf.","It's half twelve.","It's half past eleven.");
        check(DE,EN,"Wir kommen gegen halb zehn.","We arrive around ten thirty.","We arrive around nine thirty.");
        check(DE,EN,"Halb eins?","Half past one?","Half past twelve?");
    }
    @Test public void leaveDurationsRangesAndUnmatchedHoursAlone(){
        unchanged(DE,EN,"Es ist halb vier.","It is half past five.");
        unchanged(DE,EN,"Wir warten eine halbe Stunde.","We wait half an hour.");
        unchanged(DE,EN,"Um halb sieben Minuten.","At half past seven minutes.");
        unchanged(DE,EN,"Um fünf vor halb neun.","At half past nine.");
        unchanged(DE,EN,"Von halb zwei bis halb drei.","From half past two to half past three.");
        unchanged(DE,EN,"Um halb zehn oder elf.","At half past ten or eleven.");
        unchanged(DE,EN,"Um halb acht.","At half past eight or half past nine.");
        unchanged(DE,EN,"Um halb 8.","At half past 8.");
        unchanged(DE,EN,"Um halb sieben.","At 7:30.");
        unchanged(DE,EN,"Um halb sieben.","At half past seven p.m.");
        unchanged(DE,EN,"Um halb sieben.","At half to seven.");
    }
    @Test public void explicitPhoneSetting(){
        check(EN,FR,"My phone has been on silent all morning.","Mon téléphone est allumé toute la matinée.",
                "Mon téléphone est resté en mode silencieux toute la matinée.");
        check(EN,FR,"His phone was in silent mode.","Son téléphone était allumé.",
                "Son téléphone était en mode silencieux.");
        check(EN,FR,"The smartphone is set to silent.","Le smartphone est allumé.",
                "Le smartphone est en mode silencieux.");
        check(EN,FR,"Your cell phone has been on silent since Monday.","Votre téléphone portable est allumé depuis lundi.",
                "Votre téléphone portable est en mode silencieux depuis lundi.");
        check(EN,FR,"My phone's on silent.","Mon portable est allumé.","Mon portable est en mode silencieux.");
    }
    @Test public void silenceIsNotNecessarilyASetting(){
        String raw="Mon téléphone est allumé.";
        for(String input:new String[]{"My phone is silent.","My phone is on.","My phone is not on silent.",
                "My phone is on silent alert.","My phone is on Silent Hill.","My phone was turned on silently.",
                "My phone is on silent and her phone is charging.","The television is on silent."})
            unchanged(EN,FR,input,raw);
        String input="My phone is on silent.";
        for(String candidate:new String[]{"Mon téléphone est en mode silencieux.","Mon téléphone est éteint.",
                "Mon téléphone est allumé sans son.","Mon téléphone est allumé et le son est coupé.",
                "Mon téléphone est allumé par erreur.","Mon ordinateur est allumé.","Mon ordinateur portable est allumé."})
            unchanged(EN,FR,input,candidate);
    }
    @Test public void skipLiteralsAndUnrelatedRoutes(){
        unchanged(DE,EN,"Sie schreibt `um halb sieben`.","She writes half past seven.");
        unchanged(DE,EN,"Um halb sieben auf https://a.de","At half past seven on https://a.de");
        unchanged(EN,FR,"My phone is on silent. It is late.","Mon téléphone est allumé.");
        unchanged(DE,FR,"Um halb sieben.","At half past seven.");
        unchanged(EN,DE,"My phone is on silent.","Mon téléphone est allumé.");
    }
}
