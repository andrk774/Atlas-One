package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local sense and agreement repairs for the two English/Russian decoders.
 * Both the source construction and its specific mistranslation must be present. */
final class Everyday410 {
    private Everyday410(){}
    private static Pattern words(String body){
        return Pattern.compile("(?iu)(?<![\\p{L}\\p{M}\\p{N}_])(?:"+body+")(?![\\p{L}\\p{M}\\p{N}_])");
    }
    private static final Pattern COMPLEX=Pattern.compile("[.!?;][^.!?;]*\\p{L}|[\\r\\n;]");
    private static final Pattern NEGATIVE=words("не|ни|никто|нет|никогда|без|если|not|no|never|without|unless|if|[a-z]+n['’]t");

    // In a temporal subordinate construction the decoder sometimes makes the
    // newly introduced subject of the main clause an unexplained 'it'.
    private static final Pattern ENDED=Pattern.compile(
            "^(?:пока|когда|к тому времени как) [^,]+, (дождь|ливень|снегопад|гроза|концерт|урок|матч|встреча) "+
            "(уже )?(?:закончился|закончилась|кончился|кончилась|прекратился|прекратилась)[.!]?$");
    private static final Pattern OMITTED=Pattern.compile(
            "(?i)^(?:while|when|by the time) [^,]+, (it) (?:was (?:already )?over|had (?:already )?(?:ended|stopped|finished))[.!]?$");
    private static String event(String noun){
        switch(noun){
            case "дождь":return "rain";
            case "ливень":return "downpour";
            case "снегопад":return "snowfall";
            case "гроза":return "thunderstorm";
            case "концерт":return "concert";
            case "урок":return "lesson";
            case "матч":return "match";
            case "встреча":return "meeting";
            default:return null;
        }
    }
    private static final Pattern ESTIMATE=words("смету");
    private static final Pattern COMPETING=words("сметы|смет|оценк\\p{L}*|прогноз\\p{L}*|расч[её]т\\p{L}*");
    private static final Pattern COST=words("(?:discuss|check|review|update|approve|prepare|sign|send|revise|look at) "+
            "(?:the|our|your|my|this|their) (estimates?)");
    private static final Pattern REPAIR=words("смету на ремонт");
    private static final Pattern WORK=words("(?:approve|discuss|review|check|update) ((?:the|our|your|their) (?:repairs|renovations?))");
    private static final Pattern PICKUP=words("успел[аи]? +(?:вовремя +)?забрать");
    private static final Pattern COLLECTION=words("(?:коробк[иу]|коробок|посылк[иу]|посылок|пакет(?:ы|ов)?|документ(?:ы|ов)?|"+
            "письма|письмо|писем|багаж|чемодан(?:ы|ов)?|ключ(?:и|ей)?|пропуск(?:а|ов)?|заказ(?:ы|ов)?)");
    private static final Pattern GOT=Pattern.compile(
            "(?i)^(?:i|you|he|she|we|they) (?:only )?(got) (?:only )?[0-9]+ (?:out )?of [0-9]+ [a-z ]+[.!]?$");
    private static final Pattern HANDOFF=words("у (охранника|охранницы|сторожа|вахт[её]ра|секретаря|курьера|администратора)[?]?$");
    private static final Pattern RECEIVE=Pattern.compile(
            "(?i)^(did (?:you|he|she|we|they|i)) get ((?:the|your|his|her|our|their|my) "+
            "(?:security )?(?:pass|badge|keys?|package|parcel|documents?|letter|suitcase|bag|order|box))(?: back)?(\\??)$");
    private static final Pattern KEEP_AGENT=Pattern.compile(
            "(?i)^did (?:you|he|she|we|they|i) (get|collect|pick up) [a-z ]+ from (?:the|a) "+
            "(?:(?:security )?guard|watchman|doorman|secretary|courier|administrator)\\??$");
    private static String person(String noun){
        switch(noun){
            case "охранника":case "охранницы":return "security guard";
            case "сторожа":return "watchman";
            case "вахтёра":case "вахтера":return "doorman";
            case "секретаря":return "secretary";
            case "курьера":return "courier";
            case "администратора":return "administrator";
            default:return null;
        }
    }
    private static String english(String s,String output){
        Matcher ended=ENDED.matcher(s),pronoun=OMITTED.matcher(output);
        if(ended.matches()&&pronoun.matches()){
            String name=event(ended.group(1));
            if(name!=null&&!output.toLowerCase(Locale.ROOT).contains(name))
                return output.substring(0,pronoun.start(1))+"the "+name+output.substring(pronoun.end(1));
        }
        if(ESTIMATE.matcher(s).find()&&!COMPETING.matcher(s).find()&&!s.contains(" и ")){
            Matcher work=WORK.matcher(output);
            if(REPAIR.matcher(s).find()&&work.find()&&!output.contains("estimate"))
                return output.substring(0,work.start(1))+"the cost estimate for "+output.substring(work.start(1));
            Matcher cost=COST.matcher(output);
            if(cost.find()){
                int start=cost.start(1),end=cost.end(1);
                if(!cost.find())return output.substring(0,start)+"cost estimate"+output.substring(end);
            }
        }
        if(!PICKUP.matcher(s).find()||!COLLECTION.matcher(s).find()||s.contains("обратно")
                ||s.contains(" и ")||s.contains(",")||s.contains(" или "))return output;
        Matcher got=GOT.matcher(output);
        if(got.matches()&&s.contains(" из "))
            return output.substring(0,got.start(1))+"managed to pick up"+output.substring(got.end(1));
        Matcher agent=HANDOFF.matcher(s),ask=RECEIVE.matcher(output);
        if(!agent.find())return output;
        Matcher kept=KEEP_AGENT.matcher(output);
        if(kept.matches())return output.substring(0,kept.start(1))+"manage to pick up"+output.substring(kept.end(1));
        if(ask.matches()){
            String who=person(agent.group(1));
            if(who!=null)return ask.group(1)+" manage to pick up "+ask.group(2)+" from the "+who+ask.group(3);
        }
        return output;
    }

    // Russian requires the genitive after 'вырасти из'. Only inflect known
    // clothing forms and modifiers, never the free text around them.
    private static final Pattern OUTGROWN=words("(?:outgrown|outgrew) (?:his|her|their|your|my|our|the|these|those) "+
            "(?:(?:winter|summer|old|new|school|running|hiking) )?(?:boots|shoes|sneakers|sandals|skates|jeans|trousers|pants)[.!]?$");
    private static final Pattern FOOTWEAR=words("вырастил([аи]?) ((?:(?:свою|эту|нашу|вашу|школьную|спортивную|новую|старую|зимнюю|летнюю) ){0,3})(обувь)[.!]?$");
    private static final Pattern GROWN=words("вырастил([аи]?) ((?:(?:свои|эти|те|ваши|наши|новые|старые|летние|зимние|школьные|спортивные) ){0,3})"+
            "(ботинки|сапоги|туфли|кроссовки|сандалии|коньки|джинсы|брюки|штаны)[.!]?$");
    private static String clothing(String noun){
        switch(noun){
            case "обувь":return "обуви";
            case "ботинки":return "ботинок";
            case "сапоги":return "сапог";
            case "туфли":return "туфель";
            case "кроссовки":return "кроссовок";
            case "сандалии":return "сандалий";
            case "коньки":return "коньков";
            case "джинсы":return "джинсов";
            case "брюки":return "брюк";
            case "штаны":return "штанов";
            default:return null;
        }
    }
    private static String genitive(String word){
        switch(word){
            case "свою":return "своей";
            case "эту":return "этой";
            case "нашу":return "нашей";
            case "вашу":return "вашей";
            case "свои":return "своих";
            case "эти":return "этих";
            case "те":return "тех";
            case "ваши":return "ваших";
            case "наши":return "наших";
            default:
                if(word.endsWith("ую"))return word.substring(0,word.length()-2)+"ой";
                if(word.endsWith("юю"))return word.substring(0,word.length()-2)+"ей";
                return word.substring(0,word.length()-1)+"х";
        }
    }
    private static final Pattern SCHEDULE=Pattern.compile("^(?:would|will|could|does) (?:this |next )?"+
            "(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|tomorrow|today) work for "+
            "(?:our|your|their|the|my) (?:next |first )?(?:meeting|rehearsal|practice|training|lesson|class|interview|call|session|conference|presentation)\\??$");
    private static final Pattern WORKS_ON=Pattern.compile("(?iu)^(?:сработает|будет работать) ли (?:в|во) "+
            "(понедельник|вторник|среду|четверг|пятницу|субботу|воскресенье) (для [а-яё ]+\\??)$");
    private static final Pattern LITERAL_WORK=Pattern.compile("(?iu)^будет ли "+
            "(понедельник|вторник|среда|четверг|пятница|суббота|воскресенье|завтра|сегодня) работать на "+
            "(?:(нашу|наше|наш|вашу|ваше|ваш|мою|моё|мое|мой|их) )?"+
            "(?:(следующую|следующее|следующий|первую|первое|первый) )?"+
            "(репетицию|конференцию|презентацию|встречу|тренировку|занятие|собеседование|совещание|урок|звонок)(\\??)$");
    private static String appointment(Matcher m){
        String noun=m.group(4);
        boolean fem=noun.endsWith("у")||noun.endsWith("ю");
        String owner=m.group(2),adj=m.group(3);
        StringBuilder out=new StringBuilder("Подойдёт ли ").append(m.group(1)).append(" для ");
        if(owner!=null){
            if(owner.equals("их"))out.append(owner);
            else if(owner.startsWith("мо"))out.append(fem?"моей":"моего");
            else out.append(owner,0,3).append(fem?"ей":"его");
            out.append(' ');
        }
        if(adj!=null){
            if(adj.startsWith("перв"))out.append(fem?"первой ":"первого ");
            else out.append(fem?"следующей ":"следующего ");
        }
        if(noun.equals("звонок"))out.append("звонка");
        else if(noun.equals("урок"))out.append("урока");
        else out.append(noun,0,noun.length()-1).append(fem?"и":"я");
        return out.append(m.group(5)).toString();
    }
    private static String russian(String s,String output){
        if(OUTGROWN.matcher(s).find()){
            Matcher grown=GROWN.matcher(output);
            if(grown.find()||(grown=FOOTWEAR.matcher(output)).find()){
                String noun=clothing(grown.group(3));
                if(noun==null)return output;
                StringBuilder phrase=new StringBuilder(Character.isUpperCase(output.charAt(grown.start()))?"Вырос":"вырос");
                if(!grown.group(1).isEmpty())phrase.append('л').append(grown.group(1));
                phrase.append(" из ");
                for(String w:grown.group(2).split(" "))if(!w.isEmpty())phrase.append(genitive(w)).append(' ');
                return output.substring(0,grown.start())+phrase+noun+output.substring(grown.end(3));
            }
        }
        if(SCHEDULE.matcher(s).matches()){
            Matcher on=WORKS_ON.matcher(output);
            if(on.matches()){
                String day=on.group(1);
                if(day.endsWith("у"))day=day.substring(0,day.length()-1)+"а";
                return "Подойдёт ли "+day+" "+on.group(2);
            }
            Matcher m=LITERAL_WORK.matcher(output);
            if(m.matches())return appointment(m);
        }
        return output;
    }
    static String clarify(String src,String dst,String text,String translated){
        boolean ruEn="rus_Cyrl".equals(src)&&"eng_Latn".equals(dst);
        if(!ruEn&&!("eng_Latn".equals(src)&&"rus_Cyrl".equals(dst)))return translated;
        if(text.length()>180||translated.length()>240||COMPLEX.matcher(text).find()||COMPLEX.matcher(translated).find()
                ||Inference48.LITERAL.matcher(text).find()||Inference48.LITERAL.matcher(translated).find()
                ||NEGATIVE.matcher(text).find()||NEGATIVE.matcher(translated).find())return translated;
        String source=text.toLowerCase(Locale.ROOT);
        return ruEn?english(source,translated):russian(source,translated);
    }
}
