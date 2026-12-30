package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Sense and missing-argument checks on short, unquoted sentences.
 * Require evidence on both sides. A second occurrence makes alignment ambiguous.
 */
final class Situations411 {
    private Situations411(){}

    private static Pattern words(String re){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_-])(?:"+re+")(?![\\p{L}\\p{M}\\p{N}_-])");
    }
    private static MatchResult one(Pattern pattern,String line){
        Matcher match=pattern.matcher(line);
        if(!match.find())return null;
        MatchResult first=match.toMatchResult();
        return match.find()?null:first;
    }
    private static String edit(String line,MatchResult hit,int group,String replacement){
        return edit(line,hit.start(group),hit.end(group),replacement);
    }
    private static String edit(String line,int start,int end,String replacement){
        if(Character.isUpperCase(line.charAt(start)))
            replacement=Character.toUpperCase(replacement.charAt(0))+replacement.substring(1);
        return line.substring(0,start)+replacement+line.substring(end);
    }
    private static final Pattern LITERAL=Pattern.compile(
            "ATX46[0-9]+ZX|%[1-9][0-9]*\\$[sdf]|[\\r\\n\\t\\x{85}\\x{2028}\\x{2029};:@/\\\\=#{}<>\\x60\\[\\]«»\"“”„‘「」『』]|[.!?].*\\p{L}|"+
            "(?<!\\p{L})['’]|['’](?!\\p{L})");
    private static final Pattern NEGATIVE=words("не|нет|ни|без|никогда|едва|неужели|нельзя|no|not|never|neither|"+
            "[a-z]+n['’]t|almost|nearly|barely|partly|halfway|without|вряд|лишь|casi|nunca|sin|apenas|ne|pas|jamais|sans|guère|n['’]");

    static String correct(String src,String dst,String text,String out){
        boolean russian="rus_Cyrl".equals(src)&&"eng_Latn".equals(dst);
        boolean french="fra_Latn".equals(src)&&"eng_Latn".equals(dst);
        boolean toRu="eng_Latn".equals(src)&&"rus_Cyrl".equals(dst);
        boolean toEs="eng_Latn".equals(src)&&"spa_Latn".equals(dst);
        if(!(russian||french||toRu||toEs)||text.length()>200||out.length()>260||
                LITERAL.matcher(text).find()||LITERAL.matcher(out).find())return out;
        String s=text.toLowerCase(Locale.ROOT).replace('’','\''),t=out.toLowerCase(Locale.ROOT).replace('’','\'');
        if(s.length()!=text.length()||t.length()!=out.length()||NEGATIVE.matcher(s).find()||NEGATIVE.matcher(t).find())
            return out;
        if(toRu)return fruit(s,t,out);
        if(toEs)return sever(s,t,out);
        if(french)return checkout(s,t,out);
        if(s.contains("проживани"))return stay(s,t,out);
        if(s.contains("ласточ"))return birds(s,t,out);
        if(s.contains("украшением"))return decorate(s,t,out);
        return out;
    }

    // The same phrase may mean local living expenses. Require accommodation or a meal in the rate.
    private static final Pattern STAY=words("(?:стоимост[ьи]|цен[ауые]) проживания");
    private static final Pattern HOTEL=words("отел[ьяеию]|гостиниц[аеыу]|хостел[аеу]?|пансионат[аеу]?|"+
            "апартамент(?:ах|ы)|за (?:одну )?(?:ночь|сутки)|за номер");
    private static final Pattern MEAL=words("завтрак\\p{L}*|обед\\p{L}*|ужин\\p{L}*|питание");
    private static final Pattern INCLUDED=words("вход(?:ит|ят)|включ[аеё]\\p{L}*|вош[её]л");
    private static final Pattern MEAL_EN=words("breakfasts?|lunch(?:es)?|dinners?|meals?|board");
    private static final Pattern INCLUDED_EN=words("part of|include[ds]?|including|cover(?:s|ed)?");
    private static final Pattern LIVING=words("(?:cost|price) of living");
    private static final Pattern ELSEWHERE=words("жизни|прожиточн\\p{L}*|аренда|регион\\p{L}*|город\\p{L}*|стране|страны");
    private static final Pattern ALSO=words("^заодно (?:узнай(?:те)?|уточни(?:те)?|проверь(?:те)?|спроси(?:те)?)");
    private static final Pattern ASK=words("^(?:see|ask|check|find out) (?:if|whether)");
    private static String stay(String s,String t,String out){
        MatchResult living=one(LIVING,t);
        if(living==null||one(STAY,s)==null||ELSEWHERE.matcher(s).find())return out;
        boolean meal=MEAL.matcher(s).find()&&INCLUDED.matcher(s).find()&&MEAL_EN.matcher(t).find()&&
                INCLUDED_EN.matcher(t).find();
        if(!meal&&!HOTEL.matcher(s).find())return out;
        String prefix=t.substring(0,living.start());
        String part="part of the ";
        if(meal&&prefix.endsWith(part))
            out=edit(out,living.start()-part.length(),living.end(),"included in the room rate");
        else out=edit(out,living,0,meal?"room rate":"cost of accommodation");
        if(ALSO.matcher(s).find()&&ASK.matcher(t).find()&&!t.contains("also ")&&!t.contains("while ")&&
                !t.contains("as well")&&!t.contains(" too"))
            out="While you're at it, "+Character.toLowerCase(out.charAt(0))+out.substring(1);
        return out;
    }

    // Preserve aspect when a completed nest-building action became an ongoing activity.
    private static final Pattern SWALLOW=words("ласточки|ласточка");
    private static final Pattern BIRDS=words("гн[её]зд\\p{L}*|птенц\\p{L}*|гнездятся|гнездится");
    private static final Pattern CONFLICT=words("поезд\\p{L}*|ресниц\\p{L}*|электричк\\p{L}*|прозвищ\\p{L}*|названи\\p{L}*");
    private static final Pattern LASH=words("(?:eye)?lash(es)?");
    private static final Pattern NEST=words("nests?|nesting|nested|chicks?|nestlings?");
    private static final Pattern BUILT=words("(?:свили|свила|построили|построила) (?:себе )?гнездо");
    private static final Pattern SEASON=words("^(весной|осенью|летом|зимой) ласточки "+
            "(?:возвращаются|прилетают|улетают|летят|перелетают)");
    private static final Pattern FLIGHT=words("^the (spring|summer|fall|autumn|winter) swallows "+
            "(?:are )?(?:return|returning|come|coming|fly|flying|leave|leaving|migrate|migrating|arrive|arriving)");
    private static final Pattern WHEN=words("spring|summer|fall|autumn|winter");
    private static String birds(String s,String t,String out){
        MatchResult season=one(SEASON,s),flight=one(FLIGHT,t);
        if(season!=null&&flight!=null&&one(WHEN,t)!=null&&!CONFLICT.matcher(s).find()){
            String word=flight.group(1);
            switch(season.group(1)){
                case "весной":if(!word.equals("spring"))return out;break;
                case "осенью":if(!word.equals("autumn")&&!word.equals("fall"))return out;break;
                case "летом":if(!word.equals("summer"))return out;break;
                case "зимой":if(!word.equals("winter"))return out;break;
                default:return out;
            }
            return "In "+word+", the"+out.substring(flight.end(1));
        }
        MatchResult source=one(SWALLOW,s),subject=one(LASH,t);
        if(source==null||subject==null||!BIRDS.matcher(s).find()||CONFLICT.matcher(s).find()||
                !NEST.matcher(t).find()||t.contains("swallow")||t.contains("train "))return out;
        boolean plural=source.group().endsWith("и");
        if(plural!=(subject.group(1)!=null))return out;
        String noun=plural?"swallows":"swallow";
        String action=plural?" were nesting":" was nesting";
        if(BUILT.matcher(s).find()&&t.startsWith(action,subject.end())&&!t.contains("while ")&&
                !t.contains("nesting in ")&&!t.contains("nesting a nest"))
            return edit(out,subject.start(),subject.end()+action.length(),noun+" built a nest");
        return edit(out,subject,0,noun);
    }

    // A recognized time adjunct can follow the dropped object. Its meaning must be preserved.
    private static final String[] RU_TIME={"после завтрака","после обеда","после ужина","сегодня","завтра","вечером","утром"};
    private static final String[] EN_TIME={"after breakfast","after lunch","after dinner","today","tomorrow","in the evening","in the morning"};
    private static boolean sameTime(String ru,String en){
        if(ru==null||en==null)return ru==en;
        for(int i=0;i<RU_TIME.length;i++)if(RU_TIME[i].equals(ru))return EN_TIME[i].equals(en);
        return false;
    }
    private static final Pattern TASK=words("(?:займ(?:ись|итесь|[её]мся|утся|усь|[её]тся)|"+
            "занимай(?:ся|тесь)|займ[её]шься) украшением (зала|кухни|комнаты|гостиной|террасы|класса)(?: ("+String.join("|",RU_TIME)+"))?[.!]?$");
    private static final Pattern DECORATE=words("(do|take care of) the (?:decorating|decorations)(?=(?: ("+String.join("|",EN_TIME)+"))?[.!]?$)");
    private static final Pattern SITE=words("hall|room|kitchen|classroom|terrace|venue|ballroom|auditorium|lounge");
    private static String decorate(String s,String t,String out){
        MatchResult task=one(TASK,s),verb=one(DECORATE,t);
        if(task==null||verb==null||!sameTime(task.group(2),verb.group(2))||SITE.matcher(t).find()||
                s.indexOf("украшением")!=s.lastIndexOf("украшением"))
            return out;
        String location;
        switch(task.group(1)){
            case "зала":location="hall";break;
            case "кухни":location="kitchen";break;
            case "комнаты":location="room";break;
            case "гостиной":location="living room";break;
            case "террасы":location="terrace";break;
            case "класса":location="classroom";break;
            default:return out;
        }
        String action=verb.group(1).equals("do")?"decorate":"take care of decorating";
        return edit(out,verb,0,action+" the "+location);
    }

    // A caisse may also be a physical crate. Bare locations need a retail landmark.
    private static final Pattern MEET=words("retrouve|retrouvons(?:-nous)?|retrouver|rendez-vous|attends?|attendez|attendons|attendrai");
    private static final Pattern REGISTER=words("(?:devant|derrière|près (?:de|des)|à côté (?:de|des)|aux|à) "+
            "(?:(?:les|la) )?(caisses?)(?= *[.?!]?$| (?:du magasin|du supermarché|de la boutique|ou |et |à ))");
    private static final Pattern SHOP=words("magasin|supermarché|boutique|entrée (?:principale|du centre commercial)|centre commercial");
    private static final Pattern STORE=words("du (?:magasin|supermarché)|de la boutique");
    private static final Pattern OTHER_BOX=words("cartons?|entrepôt|bois|emballage|cagettes?|bo[iî]tes?|palette|"+
            "containers?|billets?|billetterie|concert|musée|théâtre|cinéma|stade|tickets?|theater|theatre|museum|cinema");
    private static final Pattern BOX=words("box(es)?(?: office)?");
    private static final Pattern PLACE=words("(in front of|near|at|by|behind|next to) (?:the )?"+
            "(?:(supermarket|store|shop) )?box(?:es)?(?: office)?");
    private static String checkout(String s,String t,String out){
        MatchResult location=one(REGISTER,s),box=one(BOX,t),place=one(PLACE,t);
        if(location==null||box==null||place==null||!MEET.matcher(s).find()||!SHOP.matcher(s).find()||
                OTHER_BOX.matcher(s).find()||OTHER_BOX.matcher(t).find()||t.contains("checkout")||t.contains("cash register"))
            return out;
        boolean plural=location.group(1).endsWith("s");
        // A real box office also often sits near a main entrance. Require a shop in both languages.
        if(box.group().endsWith("office")){
            if(place.group(2)==null||!STORE.matcher(s).find())return out;
        }else if(plural!=(box.group(1)!=null))return out;
        out=edit(out,box,0,plural?"checkouts":"checkout");
        if(place.group(1).equals("at")||place.group(1).equals("by")){
            if(location.group().startsWith("devant "))out=edit(out,place,1,"in front of");
            if(location.group().startsWith("derrière "))out=edit(out,place,1,"behind");
        }
        if(s.startsWith("on se retrouve ")&&s.endsWith("?")&&t.endsWith("?")&&t.startsWith("i'll meet you "))
            out="Shall we meet "+out.substring("i'll meet you ".length());
        return out;
    }

    // Correct physical hardness only if the fruit, number and grammatical form agree.
    private static final Pattern HARD=words("^(?:(?:the|these|those|this|that|my|our|your|a|an) )?"+
            "(peaches|peach|apples?|pears?|plums?|apricots?|bananas?|nectarines?|avocado|mango) (is|are) (?:still )?too hard to (eat|chew)[.!]?$");
    private static final Pattern DIFFICULT=Pattern.compile(
            "^((?:(?:этот|эта|эту|это|эти|тот|та|ту|те|мои|наши|ваши) )?)([а-яё]+) "+
            "((?:вс[её] ещ[её] |ещ[её] |пока )?)слишком (?:трудно|сложно|тяжело) (есть|съесть|жевать)([.!]?)$");
    private static String fruit(String s,String t,String out){
        MatchResult subject=one(HARD,s);
        Matcher ru=DIFFICULT.matcher(t);
        if(subject==null||!ru.matches()||subject.group(3).equals("chew")!=ru.group(4).equals("жевать"))return out;
        String noun,agreement;
        switch(subject.group(1)){
            case "peach":noun="персик";break;
            case "peaches":noun="персики";break;
            case "apple":noun="яблоко";break;
            case "apples":noun="яблоки";break;
            case "pear":noun="груша";break;
            case "pears":noun="груши";break;
            case "plum":noun="слива";break;
            case "plums":noun="сливы";break;
            case "apricot":noun="абрикос";break;
            case "apricots":noun="абрикосы";break;
            case "banana":noun="банан";break;
            case "bananas":noun="бананы";break;
            case "nectarine":noun="нектарин";break;
            case "nectarines":noun="нектарины";break;
            case "avocado":noun="авокадо";break;
            case "mango":noun="манго";break;
            default:return out;
        }
        boolean feminine=noun.endsWith("а"),plural=subject.group(2).equals("are");
        if(plural!=subject.group(1).endsWith("s"))return out;
        String object=feminine?noun.substring(0,noun.length()-1)+"у":noun;
        if(!noun.equals(ru.group(2))&&!object.equals(ru.group(2)))return out;
        if(plural)agreement="твёрдые, чтобы их";
        else if(feminine)agreement="твёрдая, чтобы её";
        else if(noun.endsWith("о"))agreement="твёрдое, чтобы его";
        else agreement="твёрдый, чтобы его";
        String prefix=out.substring(0,ru.end(2));
        if(feminine&&ru.group(2).endsWith("у")){
            prefix=prefix.substring(0,prefix.length()-1)+"а";
            prefix=prefix.replace("Эту ","Эта ").replace("эту ","эта ").replace("Ту ","Та ").replace("ту ","та ");
        }
        String time=ru.group(3).replace("все еще","всё ещё");
        if(time.isEmpty()&&s.contains("still "))time="всё ещё ";
        return prefix+" "+time+"слишком "+agreement+" "+out.substring(ru.start(4));
    }

    // Only a completed "chewed through" with a matching severable object.
    private static final Pattern CHEW=words("chewed through (?:the |a |an |my |your |his |her |our |their |its )?"+
            "(shoe ?laces?|laces?|leash|rope|wire|cable|cord|strap)(?=[.!]?$)");
    private static final Pattern BITE=words("(masticó|mordió|mascó|royó|masticaron|mordieron|mascaron|royeron) "+
            "((?:(?:mi|tu|su|mis|tus|sus|nuestro|nuestra|nuestros|nuestras|la|el|los|las|un|una) )?"+
            "(cordones|cordón|correa|cuerda|cable|alambre)( de (?:los )?zapatos)?)(?=[.!]?$)");
    private static final Pattern INCOMPLETE=words("partly|almost|nearly|partially|if|would|never|barely|"+
            "apenas|parcialmente|si|mordiscos?|rompi[óe]|cortó");
    private static String sever(String s,String t,String out){
        MatchResult source=one(CHEW,s),target=one(BITE,t);
        if(source==null||target==null||INCOMPLETE.matcher(s).find()||INCOMPLETE.matcher(t).find())return out;
        String item=source.group(1),noun=target.group(3);
        boolean shoes=item.contains("lace");
        if(shoes){
            if(!noun.equals(item.endsWith("s")?"cordones":"cordón"))return out;
        }else if(target.group(4)!=null)return out;
        else if(item.equals("leash")||item.equals("strap")){if(!noun.equals("correa"))return out;}
        else if(item.equals("rope")){if(!noun.equals("cuerda"))return out;}
        else if(item.equals("cord")){if(!noun.equals("cordón")&&!noun.equals("cable"))return out;}
        else if(!noun.equals("cable")&&!noun.equals("alambre"))return out;
        String tail=shoes&&item.startsWith("shoe")&&target.group(4)==null?" de los zapatos":"";
        String verb=target.group(1).endsWith("ron")?"rompieron ":"rompió ";
        return edit(out,target,0,verb+out.substring(target.start(2),target.end(2))+tail+" a mordiscos");
    }
}
