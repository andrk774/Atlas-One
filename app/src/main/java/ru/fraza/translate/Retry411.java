package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A decoder can drop a postposed Russian subject, especially a counted one.
 * Retry the same engine once with neutral word order. Neither English text nor
 * a stored translation is emitted here. Accept only a supported, complete result.
 */
final class Retry411 {
    private static final Pattern INVERTED=Pattern.compile(
        "((?:возле|около|у|за|под|рядом с|напротив|перед|на|в) "+
        "(?:[а-яё-]{2,24} ){0,2}[а-яё-]{2,24}) "+
        "(вьют гнездо|строят гнездо|сидят|стоят|играют|спят|ждут|гуляют|бегают|плавают|лежат) "+
        "(два|две|три|четыре|пять|шесть|семь|восемь|девять|десять) ([а-яё]+)([.!]?)");
    private static final Pattern NON_LITERAL=Pattern.compile(
        "(?iu)(?<![\\p{L}\\p{M}])(?:не|никогда|нет|ни|или|и|только|уже|почти|больше|меньше|"+
        "примерно|кроме|без|каждые|никто|если|пока|когда|not|no|never|without|only|nearly|about|less|more|except|unless|"+
        "did|was|were|will|would|could|should|might|can|[a-z]+n['’]t)(?![\\p{L}\\p{M}])");
    private static final String NUMBERS="one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|[0-9]+";
    private static final Pattern NUMBER=word(NUMBERS);
    private static Pattern word(String s) {return Pattern.compile("(?<![a-z-])(?:"+s+")(?![a-z-])");}

    private static String noun(String s){
        switch(s){
            case "ласточки":case "ласточек":return "swallows";
            case "воробья":case "воробьёв":case "воробьев":return "sparrows";
            case "голубя":case "голубей":return "pigeons|doves";
            case "птицы":case "птиц":return "birds";
            case "утки":case "уток":return "ducks";
            case "гуся":case "гусей":return "geese";
            case "белки":case "белок":return "squirrels";
            case "кошки":case "кота":case "котов":case "кошек":return "cats";
            case "котёнка":case "котенка":case "котят":return "kittens";
            case "собаки":case "собак":return "dogs";
            case "щенка":case "щенков":return "puppies";
            case "мальчика":case "мальчиков":return "boys";
            case "девочки":case "девочек":return "girls";
            case "ребёнка":case "ребенка":case "детей":case "ребят":return "children|kids";
            case "врача":case "врачей":return "doctors|physicians";
            case "пассажира":case "пассажиров":return "passengers";
            case "туриста":case "туристов":return "tourists";
            case "автобуса":case "автобусов":return "buses|busses";
            case "машины":case "машин":case "автомобиля":case "автомобилей":return "cars|vehicles";
            case "лодки":case "лодок":return "boats";
            case "стула":case "стульев":return "chairs";
            case "чемодана":case "чемоданов":return "suitcases";
            case "коробки":case "коробок":return "boxes";
            case "книги":case "книг":return "books";
            default:return "";
        }
    }
    private static String verb(String action){
        switch(action){
            case "вьют гнездо":case "строят гнездо":return "(?:build|building|making|make) (?:a |the |their )?nest";
            case "сидят":return "sit|sitting|perch|perching|perched";
            case "стоят":return "stand|standing|parked|are";
            case "играют":return "play|playing";
            case "спят":return "asleep|sleep|sleeping";
            case "ждут":return "wait|waiting";
            case "гуляют":return "walk|walking|stroll|strolling";
            case "бегают":return "run|running";
            case "плавают":return "swim|swimming|float|floating";
            case "лежат":return "lie|lying|are";
            default:return "";
        }
    }
    private static final String[] RU={"два","две","три","четыре","пять","шесть","семь","восемь","девять","десять"};
    private static final String[] EN={"two","two","three","four","five","six","seven","eight","nine","ten"};
    private final Pattern subjects,action,location;
    private final String count;
    final String normalized;
    private Retry411(String subjects,String action,String location,String count,String normalized){
        this.subjects=word(subjects);
        this.action=word(action);
        this.location=word(location);
        this.count=count;
        this.normalized=normalized;
    }
    private static String landmark(String s){
        // Require independent evidence for the place as well as the participants.
        String place=s.substring(s.lastIndexOf(' ')+1);
        switch(place){
            case "окном":case "окна":case "окну":case "окне":return "window";
            case "двери":case "дверью":case "дверей":case "дверьми":return "door|doors|doorway";
            case "входа":case "входом":return "entrance|entry";
            case "крышей":case "крыше":case "крыши":return "roof|rooftop";
            case "дома":case "домом":case "доме":return "home|house|building";
            case "школы":case "школой":case "школе":return "school";
            case "дерева":case "деревом":case "дереве":return "tree";
            case "берега":case "берегу":return "shore|bank|beach";
            case "остановке":case "остановки":return "stop|station";
            case "скамейке":case "скамейки":case "скамейкой":return "bench";
            case "стола":case "столом":case "столе":return "table|desk";
            case "диване":case "дивана":case "диваном":return "sofa|couch";
            case "саду":case "садом":case "сада":return "garden";
            case "парке":case "парка":case "парком":return "park";
            case "озере":case "озера":case "озером":return "lake";
            case "пруду":case "прудом":case "пруда":return "pond";
            case "воде":case "воды":return "water";
            case "дворе":case "двором":return "yard|courtyard";
            default:return "";
        }
    }
    static Retry411 plan(String input,String output){
        if(input.length()>100||output.length()>160||NON_LITERAL.matcher(input).find())return null;
        Matcher m=INVERTED.matcher(input.toLowerCase(Locale.ROOT));
        if(!m.matches())return null;
        String subject=noun(m.group(4)),action=verb(m.group(2)),location=landmark(m.group(1));
        if(subject.isEmpty()||action.isEmpty()||location.isEmpty())return null;
        String en="";
        for(int i=0;i<RU.length;i++)if(RU[i].equals(m.group(3)))en=EN[i];
        String qty=m.group(3);
        String normalized=Character.toUpperCase(qty.charAt(0))+qty.substring(1)+" "+m.group(4)+" "+
                m.group(2).replace("вьют гнездо","строят гнездо")+" "+m.group(1)+m.group(5);
        Retry411 plan=new Retry411(subject,action,location,en,normalized);
        String first=output.toLowerCase(Locale.ROOT);
        // Leave a valid paraphrase alone if subject and count already survived.
        return plan.subjects.matcher(first).find()&&word(en).matcher(first).find()?null:plan;
    }
    boolean accepts(String output){
        if(output.length()>160||NON_LITERAL.matcher(output).find())return false;
        String result=output.toLowerCase(Locale.ROOT);
        Matcher n=NUMBER.matcher(result);
        if(!n.find()||!n.group().equals(count)||n.find())return false;
        Matcher subject=subjects.matcher(result);
        if(!subject.find()||subject.find())return false;
        return action.matcher(result).find()&&location.matcher(result).find();
    }
}
