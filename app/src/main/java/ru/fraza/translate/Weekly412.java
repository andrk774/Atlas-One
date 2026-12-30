package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Align recurring opening hours with a single matching weekday in the translation. */
final class Weekly412 {
    private Weekly412() {}
    private static final String[] FR={"lundi","mardi","mercredi","jeudi","vendredi","samedi","dimanche"};
    private static final String[] EN={"monday","tuesday","wednesday","thursday","friday","saturday","sunday"};
    private static final String[] RU={"понедельник","вторник","среду","четверг","пятницу","субботу","воскресенье"};
    private static final String[] WEEKLY={"понедельникам","вторникам","средам","четвергам","пятницам","субботам","воскресеньям"};
    private static final Pattern UNSAFE=Pattern.compile(
            "[;\\r\\n\\t:@/\\\\=#{}\\[\\]<>\\x60«»\"“”„‘「」\\p{N}]|[.?!].*\\p{L}|"+
            "(?<!\\p{L})['’]|['’](?!\\p{L})");
    private static final String FR_TIME=" à (?:midi|minuit|(?:une|deux|trois|quatre|cinq|six|sept|huit|neuf|dix|onze|douze) heures?)(?: et demie)?";
    private static final String EN_TIME=" at (?:midnight|noon|(?:one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)(?: o'clock)?)";
    private static final String[] SHOP_FR={"pharmacie","boutique|magasin","bibliothèque","banque","poste|bureau de poste",
            "boulangerie","musée","restaurant","supermarché","café"};
    private static final String[] SHOP_EN={"pharmacy|drugstore","shop|store","library","bank","post office",
            "bakery","museum","restaurant","supermarket","café|cafe|coffee shop"};
    private static final String SHOP="(?:la|le|notre|cette|ce) ("+String.join("|",SHOP_FR)+")(?: du coin| du quartier| de la gare| du village)?";
    private static final String FR_WHEN="(?:(?:le|chaque) ("+String.join("|",FR)+")|(?:tous )?les ("+String.join("|",FR)+")s)";
    private static final Pattern FR_SCHEDULE=Pattern.compile("^(?:"+FR_WHEN+",? )?"+SHOP+
            " (ouvre|ferme|est ouverte?|est fermée?)(?:"+FR_TIME+")?(?: "+FR_WHEN+"(?:"+FR_TIME+")?)?[.!?]?$");
    private static final Pattern EN_HOURS=Pattern.compile(
            "^(?:on \\p{L}+,? )?(?:the|our|this) (?:corner |local |village |neighbou?rhood )?("+String.join("|",SHOP_EN)+")"+
            "(?: on the corner| in the neighbou?rhood| at the station)? (opens|closes|is open|is closed)"+
            "(?:"+EN_TIME+")?(?: on \\p{L}+(?:"+EN_TIME+")?)?[.!?]?$");
    private static final Pattern EN_ON=Pattern.compile("(?<!\\p{L})on ("+String.join("|",EN)+")(?=[,.?! ]|$)");
    private static final Pattern EN_DAY=Pattern.compile("(?<!\\p{L})(?:"+String.join("|",EN)+")s?(?!\\p{L})");
    private static final String REPEAT="(?:on (\\p{L}+)s|every (\\p{L}+))";
    private static final Pattern DOCTOR=Pattern.compile(
            "^(didn't you say|did you say|you said|i thought) (?:that )?(?:the |our |your |my )?"+
            "(dentist|doctor|pediatrician|paediatrician|surgeon|cardiologist) (?:was|is) closed "+REPEAT+"[?.!]?$");
    private static final Pattern RU_DOCTOR=Pattern.compile(
            "^((?:разве )?(?:вы|ты) (?:не )?(?:говорили?|сказали?|говорила|сказала)|я думала?), что "+
            "(?:(мой|наш|ваш|твой) )?(дантист|стоматолог|врач|доктор|педиатр|хирург|кардиолог) (?:был )?закрыт (по|в|во) (\\p{L}+)([?.!]?)$");
    private static final String VENUE="(pharmacy|library|bank|shop|store|bakery|post office)";
    private static final Pattern EN_STORE=Pattern.compile(
            "^(?:is there a "+VENUE+"(?: near here| nearby)? (?:that's|that is|which is) open|is (?:the|this|our) "+
            VENUE+" open|(?:the|this|our) "+VENUE+" (?:opens|is open)) "+REPEAT+"[?.!]?$");
    private static final Pattern RU_STORE=Pattern.compile(
            "^(?:есть ли (?:здесь |поблизости |рядом )?|(?:эта |наша )?)"+
            "(аптека|библиотека|банк|магазин|пекарня|почта)(?: поблизости| рядом| здесь)?"+
            "(?:, котор(?:ая|ый))? (?:открыта?|работает|открывается) (в(?:о)? (\\p{L}+))[?.!]?$");

    static String correct(String src,String dst,String input,String out){
        boolean fr="fra_Latn".equals(src)&&"eng_Latn".equals(dst);
        if(!fr&&!("eng_Latn".equals(src)&&"rus_Cyrl".equals(dst)))return out;
        if(input.length()>175||out.length()>200||UNSAFE.matcher(input).find()||UNSAFE.matcher(out).find())return out;
        String s=input.toLowerCase(Locale.ROOT).replace('’','\''),t=out.toLowerCase(Locale.ROOT).replace('’','\'');
        if(s.length()!=input.length()||t.length()!=out.length())return out;
        if(fr){
            Matcher schedule=FR_SCHEDULE.matcher(s),hours=EN_HOURS.matcher(t);
            if(!schedule.matches()||!hours.matches())return out;
            int venue=0;
            while(venue<SHOP_FR.length&&!schedule.group(3).matches(SHOP_FR[venue]))venue++;
            if(venue==SHOP_FR.length||!hours.group(1).matches(SHOP_EN[venue]))return out;
            if(schedule.group(4).contains("ferm")!=hours.group(2).contains("clos"))return out;
            int day=day(FR,schedule.group(1),schedule.group(2),schedule.group(5),schedule.group(6));
            if(day<0)return out;
            Matcher on=EN_ON.matcher(t),all=EN_DAY.matcher(t);
            if(!on.find()||!on.group(1).equals(EN[day])||!all.find()||all.find())return out;
            return out.substring(0,on.end(1))+"s"+out.substring(on.end(1));
        }
        Matcher doctor=DOCTOR.matcher(s);
        if(doctor.matches())return doctor(doctor,t,out);
        Matcher shop=EN_STORE.matcher(s),place=RU_STORE.matcher(t);
        if(!shop.matches()||!place.matches())return out;
        int day=day(EN,shop.group(4),shop.group(5));
        if(day<0||!RU[day].equals(place.group(3)))return out;
        String venue=shop.group(1)!=null?shop.group(1):shop.group(2)!=null?shop.group(2):shop.group(3);
        String noun;
        switch(venue){
            case "pharmacy":noun="аптека";break;
            case "library":noun="библиотека";break;
            case "bank":noun="банк";break;
            case "store":case "shop":noun="магазин";break;
            case "bakery":noun="пекарня";break;
            default:noun="почта";
        }
        if(!noun.equals(place.group(1)))return out;
        return out.substring(0,place.start(2))+"по "+WEEKLY[day]+out.substring(place.end(2));
    }

    private static int day(String[] days,String... candidates){
        String value=null;
        for(String candidate:candidates){
            if(candidate==null)continue;
            if(value!=null)return -1;
            value=candidate;
        }
        for(int i=0;i<days.length;i++)if(days[i].equals(value))return i;
        return -1;
    }

    private static String doctor(Matcher en,String t,String out){
        Matcher ru=RU_DOCTOR.matcher(t);
        int day=day(EN,en.group(3),en.group(4));
        if(day<0||!ru.matches()||en.group(1).startsWith("didn't")!=ru.group(1).contains(" не "))return out;
        String expected=ru.group(4).equals("по")?WEEKLY[day]:RU[day];
        if(!ru.group(5).equals(expected))return out;
        String noun=ru.group(3);
        switch(en.group(2)){
            case "dentist":if(!noun.equals("дантист")&&!noun.equals("стоматолог"))return out;noun="стоматолог";break;
            case "doctor":if(!noun.equals("доктор")&&!noun.equals("врач"))return out;break;
            case "surgeon":if(!noun.equals("хирург"))return out;break;
            case "cardiologist":if(!noun.equals("кардиолог"))return out;break;
            default:if(!noun.equals("педиатр"))return out;
        }
        return out.substring(0,ru.start(3))+noun+" не принимает по "+WEEKLY[day]+ru.group(6);
    }
}
