package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Narrow contextual corrections. Preserve the decoded subject, modifiers and clause order. */
final class Context410 {
    private Context410(){}
    private static Pattern term(String fragment){
        return Pattern.compile("(?iu)(?<![\\p{L}\\p{M}\\p{N}_])(?:"+fragment+")(?![\\p{L}\\p{M}\\p{N}_])");
    }
    private static final Pattern MULTIPLE=Pattern.compile("[!?;.]\\s*\\p{L}|[;\\n\\r]");

    // A perfective future with никак не can describe a present difficulty.
    // Only replace a categorical prediction, never an explicit 'никогда'.
    private static final Pattern DIFFICULTY=term("никак не (?:привык(?:ну|нешь|нет|нем|нете|нут)|"+
            "(?:могу|можешь|может|можем|можете|могут) привыкнуть) к");
    private static final Pattern PERMANENT=term("никогда|навсегда|навечно|ни за что|ни разу|до конца жизни|"+
            "вряд ли|если|в будущем|завтра|всю жизнь|ни при каких обстоятельствах");
    private static final Pattern NEVER=Pattern.compile("(?i)(?<=\\p{L})(?:['’](?:s|m|re|ll)| (?:am|is|are|will|can))"+
            " never (?:gonna |going to |be able to )?get used to ");

    // A routine contract attachment is distinct from a named or diplomatic treaty.
    private static final Pattern MAIL=term("письму|сообщению|почте|вложени(?:е|ем)|имейлу");
    private static final Pattern FILE=term("(?:скан|скан-копию|сканированную копию|копию) договора"+
            "(?= *(?:[.!?]?$|к (?:электронному )?(?:письму|сообщению)[.!?]?$|по (?:электронной )?почте[.!?]?$))");
    private static final Pattern DIPLOMACY=term("(?:международ|межгосудар|правительств|дипломат|посольств|"+
            "государств|президент|министерств|ратифиц|консул|мирн|соглашени|министр|безопасност|стран)\\p{L}*|"+
            "оон|нато|мид|ес|снг|сша|между|treaties|international|diplomatic|peace|ratif\\p{L}*|embassy");
    private static final Pattern TREATY=term("(scan|scanned copy|copy) of (the |a |our |your |my |this )?treaty"+
            "(?= *(?:[.!?]?$|(?:to|in|via|by) (?:the |a |your |my |this )?(?:letter|message|e-?mail)[.!?]?$))");
    private static final Pattern DIGITAL=term("скан|сканированную копию|скан-копию");
    private static final Pattern ATTACH=term("приложи(?:ть|те|л[аи]?)?|прикрепи(?:ть|те|л[аи]?)?");
    private static final Pattern ENVELOPE=term("(?:бумажн|конверт|распечат|печатн|заказн|курьер|почтальон)\\p{L}*|обычной почте");
    private static final Pattern LETTER=term("to the (letter)[.!?]?$");
    private static String english(String input,String output){
        if(DIFFICULTY.matcher(input).find()&&!PERMANENT.matcher(input).find()
                &&input.indexOf(',')<0&&input.indexOf('?')<0){
            Matcher future=NEVER.matcher(output);
            if(future.find()&&!future.find())return future.replaceFirst(" still can't get used to ");
        }
        if(MAIL.matcher(input).find()&&FILE.matcher(input).find()
                &&!DIPLOMACY.matcher(input).find()&&!DIPLOMACY.matcher(output).find()){
            Matcher m=TREATY.matcher(output);
            if(m.find()){
                String noun=m.start()==0?m.group(1):m.group(1).toLowerCase(Locale.ROOT);
                output=output.substring(0,m.start())+noun+" of "+(m.group(2)==null?"":m.group(2))+
                        "contract"+output.substring(m.end());
                // A scanned attachment signals email unless the medium is explicitly physical.
                Matcher letter=LETTER.matcher(output);
                if(DIGITAL.matcher(input).find()&&ATTACH.matcher(input).find()&&!ENVELOPE.matcher(input).find()
                        &&input.toLowerCase(Locale.ROOT).contains("письму")&&letter.find())
                    return output.substring(0,letter.start(1))+"email"+output.substring(letter.end(1));
            }
        }
        return output;
    }

    // Only the indefinite quantity in a shopping errand. Definite stamps,
    // orders, reservations, a specified sender or a relative clause do not qualify.
    private static final Pattern ERRAND=Pattern.compile(
            "^(?:(?:could|can|would|will) you )?(?:please )?pick up (?:some|a few|a couple of) "+
            "(?:postage )?stamps (?:on (?:your|the) way (?:back|home)|at the post office)(?:,? please)?[.!?]?$");
    private static final Pattern FETCH=term("(забрать|забери|заберите|забер[её]шь|забер[её]те) "+
            "(?:несколько|пару|немного) (?:почтовых )?марок");
    private static final Pattern ORDER=term("(?:заказ|забронир|оплачен|куплен|оставлен|зарезервир)\\p{L}*|уже|не надо|не нужно");
    private static String purchase(String verb){
        String v=verb.toLowerCase(Locale.ROOT);
        String action=v.equals("забрать")?"купить":v.equals("забери")?"купи":v.equals("заберите")?"купите":
                v.endsWith("шь")?"купишь":"купите";
        return Character.isUpperCase(verb.charAt(0))?"К"+action.substring(1):action;
    }

    // English particle 'in' ties the medication to the previously named meal.
    // Require the same conditional relation and an otherwise bare drug object.
    private static final String DRUG="(?:the |its |his |her |some )?(?:medicine|medication)";
    private static final Pattern FOOD=term("(?:won't|will not|doesn't|does not|refuses to) (?:touch|eat|finish) "+
            "(?:(?:its|his|her|the|any) )?(?:food|meal|dinner|breakfast|kibble) (?:if|when|whenever) "+
            "(?:i|you|he|she|we|they) mix(?:es)? (?:in "+DRUG+"|"+DRUG+" in)[.!]?$");
    private static final Pattern MEAL=term("(?:не (?:тронет|трогает|ест|станет есть|будет есть|притронется|прикасается)|"+
            "отказывается есть) (?:к )?(?:свою |свой |своей |своему )?(пищ[уеи]|ед[уеы]|корм(?:а|у)?)"+
            ", (?:если|когда) (?:я|мы|ты|вы|он|она|они)(?= )");
    private static final Pattern STIR=term("(?:перемеш|смеш|размеш)(аю|аешь|ает|аем|аете|ают|иваю|иваешь|ивает|иваем|иваете|ивают) "+
            "(?:лекарство|препарат|лекарства)[.!]?$");
    private static String russian(String input,String output){
        if(ERRAND.matcher(input).matches()&&!ORDER.matcher(output).find()){
            Matcher m=FETCH.matcher(output);
            if(m.find())return output.substring(0,m.start(1))+purchase(m.group(1))+output.substring(m.end(1));
        }
        if(FOOD.matcher(input).find()){
            Matcher meal=MEAL.matcher(output),mix=STIR.matcher(output);
            if(meal.find()&&mix.find(meal.end())&&mix.start()==meal.end()+1){
                boolean feed=meal.group(1).startsWith("корм");
                String location=feed?"в него":"в неё";
                String prefix=output.substring(0,mix.start());
                if(meal.group().startsWith("не тронет "+meal.group(1))&&
                        (meal.group(1).endsWith("ы")||meal.group(1).endsWith("и")||meal.group(1).endsWith("а")))
                    prefix=output.substring(0,meal.start())+"не притронется к "+(feed?"корму":"еде")+
                            output.substring(meal.end(1),mix.start());
                return prefix+"подмеш"+mix.group(1)+" "+location+output.substring(mix.end(1));
            }
        }
        return output;
    }
    static String correct(String source,String target,String input,String output){
        boolean ru="rus_Cyrl".equals(source)&&"eng_Latn".equals(target);
        if(!ru&&!("eng_Latn".equals(source)&&"rus_Cyrl".equals(target)))return output;
        if(input.length()>180||output.length()>240||MULTIPLE.matcher(input).find()||MULTIPLE.matcher(output).find()
                ||Inference48.LITERAL.matcher(input).find()||Inference48.LITERAL.matcher(output).find())return output;
        return ru?english(input,output):russian(input.toLowerCase(Locale.ROOT).replace('’','\''),output);
    }
}
