package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** High-confidence contradictions in short affirmative clauses.
 * Absence of an anchor in either language is never a reason to reject. */
final class Sense499 {
    private Sense499(){}
    // Each table below uses this column order.
    private static int language(String tag){
        if(tag==null)return -1;
        switch(tag){
            case "eng_Latn":return 0;
            case "rus_Cyrl":return 1;
            case "deu_Latn":return 2;
            case "fra_Latn":return 3;
            case "spa_Latn":return 4;
            default:return -1;
        }
    }
    private static Pattern terms(String body){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_])(?:"+body+")(?![\\p{L}\\p{M}\\p{N}_])");
    }
    // All inner groups must be noncapturing. The first group identifies the pole.
    private static Pattern pair(String first,String second){
        return terms("("+first+")|(?:"+second+")");
    }

    private static final Pattern SIMPLE=Pattern.compile("[\\p{L}\\p{M} ']+");
    private static final Pattern[] EXCLUDE={
        terms("not|no|never|neither|nor|nobody|nothing|none|cannot|without|unless|hardly|unlikely|barely|doubt|rather|false|"+
                "only|except|instead|if|whether|before|after|until|since|than|and|or|but|avoid|stop|from"),
        terms("не|ни|нет|нельзя|никогда|никто|ничего|невозможно|вряд|едва|без|кроме|лишь|только|вместо|если|"+
                "до|после|с|раньше|позже|чем|и|или|но|а|ли|либо|избегать"),
        terms("nicht|nie|niemals|niemand|nichts|nein|kaum|keineswegs|kein(?:e|en|em|es|er)?|ohne|weder|noch|"+
                "nur|außer|statt|wenn|falls|ob|vor|nachdem|bis|seit|als|und|oder|aber|sondern|von"),
        terms("ne|n|pas|plus|jamais|personne|rien|aucun(?:e)?|ni|non|sans|guère|impossible|sauf|seulement|"+
                "si|avant|après|jusqu|depuis|et|ou|mais|éviter"),
        terms("no|nunca|jamás|tampoco|nadie|nada|apenas|imposible|ningún|ningun[ao]?|sin|ni|excepto|solo|sólo|"+
                "si|antes|después|hasta|desde|y|o|pero|sino|evitar|pasado")
    };
    private static String clause(int lang,String value){
        if(value==null||value.length()>120)return null;
        String s=value.trim().toLowerCase(Locale.ROOT).replace('’','\'');
        if(s.endsWith(".")||s.endsWith("!"))s=s.substring(0,s.length()-1);
        if(s.isEmpty()||!SIMPLE.matcher(s).matches()||EXCLUDE[lang].matcher(s).find()
                ||s.contains("n't")||(lang==3&&s.contains("n'")))return null;
        return s;
    }

    // Morgen and mañana can also mean 'morning'. Accept the adverb only next
    // to an explicit future marker or a motion verb, never after a determiner.
    private static final Pattern[] DAY={
        pair("yesterday","tomorrow"),pair("вчера","завтра"),
        pair("gestern","(?:komme|kommt|kommen|fahre|fährt|fahren|gehe|geht|gehen|reise|reisen) morgen|"+
                "^morgen (?:werde|wird|werden|komme|kommt|kommen|fahre|fährt|fahren|gehe|geht|gehen)"),
        pair("hier","demain"),
        pair("ayer","(?:llego|llega|llegamos|llegaré|llegará|llegaremos|salgo|sale|salimos|vendré|vendrá|iré|vamos) mañana|"+
                "^mañana (?:voy|va|vamos|iré|será|salgo|sale|salimos|llego|llega|llegará|vendré|vendrá)")
    };
    private static final Pattern[] WEEK={
        pair("last week","next week"),
        pair("прошлой неделе|прошлую неделю","следующей неделе|следующую неделю"),
        pair("letzte[nr]? woche","(?:nächste[nr]?|kommende[nr]?) woche"),
        pair("semaine (?:dernière|passée)","semaine prochaine"),
        pair("semana pasada","semana próxima|próxima semana|semana que viene")
    };
    private static final Pattern[] MIDDAY={
        pair("at noon","at midnight"),pair("в полдень","в полночь"),
        pair("um mittag|am mittag","um mitternacht"),pair("à midi","à minuit"),
        pair("a mediodía|al mediodía","a medianoche")
    };
    // Use motion only. Static relations can swap landmarks without changing meaning.
    private static String motion(String point){
        return "(?:head|heads|headed|heading|drive|drives|driving|drove|walk|walked|fly|flew|sail|sailed|travel|travelled|traveled) "+point;
    }
    private static final Pattern[] NORTH={
        pair(motion("north"),motion("south")),pair("на север","на юг"),
        pair("nach norden","nach süden"),pair("vers le nord","vers le sud"),
        pair("hacia el norte","hacia el sur")
    };
    private static final Pattern[] EAST={
        pair(motion("east"),motion("west")),pair("на восток","на запад"),
        pair("nach osten","nach westen"),pair("vers l'est","vers l'ouest"),
        pair("hacia el este","hacia el oeste")
    };
    // Whole status statements only. A reported or doubted state need not be true.
    private static Pattern state(String noun,String open,String closed){
        return pair("^"+noun+" "+open+"$","^"+noun+" "+closed+"$");
    }
    private static final Pattern[] STATE={
        state("(?:(?:the|this|that|a) )?(?:door|window) (?:is|was)","open","(?:closed|shut)"),
        pair("^(?:дверь открыта|окно открыто)$","^(?:дверь закрыта|окно закрыто)$"),
        state("(?:(?:die|das|eine|ein) )?(?:tür|fenster) (?:ist|war)","(?:offen|geöffnet)","(?:zu|geschlossen)"),
        state("(?:(?:la|une|cette) )?(?:porte|fenêtre) (?:est|était)","ouverte","fermée"),
        state("(?:(?:la|una|esta) )?(?:puerta|ventana) (?:está|estaba)","abierta","cerrada")
    };
    // Direct perception and understanding keep their argument order in all five
    // languages. Do not generalize to experiencer verbs like 'miss' / 'manquer'.
    private static String russian(String subject,String object,String verb){
        return "^"+subject+" (?:"+object+" "+verb+"|"+verb+" "+object+")$";
    }
    private static Pattern[] roles(String en,String first,String second,String deFirst,String deSecond,
                                   String frFirst,String frSecond,String esFirst,String esSecond){
        // German 'Sie' can be formal second person or third person. Abstain.
        return new Pattern[]{
            pair("^i (?:can )?"+en+" you$","^you (?:can )?"+en+" me$"),
            pair(russian("я","(?:тебя|вас)",first),russian("(?:ты|вы)","меня",second)),
            pair("^ich "+deFirst+" dich$","^du "+deSecond+" mich$"),
            pair("^je "+frFirst+"$","^tu "+frSecond+"$"),
            pair("^(?:yo )?te "+esFirst+"$","^(?:tú )?me "+esSecond+"$")
        };
    }
    private static final Pattern[][] AXES={
        DAY,WEEK,MIDDAY,NORTH,EAST,STATE,
        roles("see","вижу","(?:видишь|видите)","sehe","siehst","te vois","me vois","veo","ves"),
        roles("hear","слышу","(?:слышишь|слышите)","höre","hörst","t'entends","m'entends","oigo","oyes"),
        roles("understand","понимаю","(?:понимаешь|понимаете)","verstehe","verstehst",
                "te comprends","me comprends","(?:entiendo|comprendo)","(?:entiendes|comprendes)")
    };

    private static int direction(Pattern p,String text){
        Matcher m=p.matcher(text);
        if(!m.find())return 0;
        int sign=m.group(1)==null?-1:1;
        return m.find()?0:sign;
    }
    // Repair only one aligned noun. Colocation, a shared flat and another
    // occupant are different senses and require the unmodified model output.
    private static final Pattern NEIGHBOR=terms("сосед(?:а|у|ом|е|и|ей|ям|ями|ях|к[аиуе]|кой|ою|ок|кам|ками|ках)?");
    private static final Pattern SHARED=terms("комнат\\p{L}*|квартир\\p{L}*|общежити\\p{L}*|жиль\\p{L}*|"+
            "сожител\\p{L}*|однокурсни\\p{L}*|парт[аеой]|купе|кают\\p{L}*|палат\\p{L}*|по|вместе");
    private static final Pattern ROOMMATE=terms("room[ -]?mates?|flatmates?|housemates?");
    private static final Pattern DIST_RU=terms("(?:километр(?:а|у|ы|ов|е|ом|ах|ам|ами)?|км)|(мил(?:я|ю|и|ь|ей|ях|ям|ями))");
    private static final Pattern DIST_EN=terms("(?:kilomet(?:er|re)s?|km)|(miles?)");
    private static final Pattern HALF_KM=terms("полтора километр[а]?|километр с половиной");
    private static final Pattern HALF_MI=terms("полторы мили|миля с половиной");
    private static final Pattern HALF_EN=terms("(?:a|one) (?:mile|kilomet(?:er|re)) and a half|"+
            "(?:one and a half|1[.,]5) (?:miles?|kilomet(?:er|re)s?|km)");
    private static final Pattern UNPLUG=terms("unplug (the|a|your|this|my|our) freezer(?=$|[.,!?]| (?:at|during|until|before|after|while|every|on) )");
    private static final Pattern FLOWER_POT=terms("flowerpot|flower pot");
    private static final Pattern VESSEL=terms("boats?|cans?|containers?|pans?|jars?|vessels?|buckets?|pots?|tubs?|vases?|bottles?|tins?|jugs?");
    private static final Pattern SPANISH_POT=terms("(del|al|el|un|este|ese|aquel) (?:bote|tarro|recipiente|frasco)"+
            "(?: (azul|verde|gris|marrón|negro|rojo|blanco|amarillo|pequeño|grande|nuevo|viejo))?(?=$|[.,;!?])");
    private static final Pattern APPLIANCE=terms("refrigerators?|fridges?|iceboxes?|fridge-freezers?");
    private static final Pattern FREEZER=terms("freezer");
    private static final Pattern FRIDGE=terms("kühlschrank(?:s|es)?");
    private static boolean one(Pattern p,String s){
        Matcher m=p.matcher(s);
        return m.find()&&!m.find();
    }

    static String prepare(String src,String dst,String text){
        if(!src.equals("eng_Latn")||text.length()>170||text.indexOf('@')>=0||text.contains("://"))return text;
        if(dst.equals("deu_Latn")&&!APPLIANCE.matcher(text.toLowerCase(Locale.ROOT)).find()){
            Matcher m=UNPLUG.matcher(text.toLowerCase(Locale.ROOT));
            if(m.find()&&m.end()<=text.length()&&text.substring(m.start(),m.end()).equalsIgnoreCase(m.group())){
                String verb=Character.isUpperCase(text.charAt(m.start()))?"Disconnect":"disconnect";
                return text.substring(0,m.start())+verb+" "+m.group(1)+" freezer from the power supply"+text.substring(m.end());
            }
        }
        return text;
    }
    private static final Pattern GAS=terms("(?:cerrar|cierr[ao]|cierren|cierre|cerramos|cerraron|cerró|cerré) "+
            "(?:la )?llave (?:de|del) (?:gas|agua)");
    private static final Pattern KEY=terms("(lock|locks|locked|locking|close|closes|closed|closing|shut|shuts|shutting) "+
            "(the |a )?(gas|water) key");
    private static final Pattern GRINDER=terms("кофемолк(?:а|у|е|и|ой|ою)|кофемолок");
    private static final Pattern GRINDER_MISREAD=terms("coffee (?:chick|chicks|hen|hens|chicken|chickens)");
    private static final Pattern SOIL=terms("terreau(?:x)?");
    private static final Pattern GARDEN=terms("jardin\\p{L}*|plant\\p{L}*|kilos?|kilogrammes?|fleurs?|rempot\\p{L}*|pots?");
    private static final Pattern DIRT=terms("dirt");
    private static final Pattern SET_TEMP=terms("^set (?:the|your) oven to [0-9]{2,3} *°[cf][.!]?$");
    private static final Pattern TEMP_NOUN=terms("^настройка (?:печи|духовки) (?:до|на) ([0-9]{2,3} *°[cсf])[.!]?$");
    private static String household(String src,String dst,String s,String t,String output){
        if(dst.equals("eng_Latn")){
            if(src.equals("spa_Latn")&&one(GAS,s)&&one(KEY,t)){
                Matcher m=KEY.matcher(t);
                if(!m.find()||!s.contains(m.group(3).equals("gas")?" gas":" agua"))return output;
                String action=m.group(1);
                switch(action){
                    case "lock":action="close";break;
                    case "locks":action="closes";break;
                    case "locked":action="closed";break;
                    case "locking":action="closing";break;
                }
                if(Character.isUpperCase(output.charAt(m.start())))action=Character.toUpperCase(action.charAt(0))+action.substring(1);
                return output.substring(0,m.start())+action+" "+(m.group(2)==null?"the ":m.group(2))
                        +m.group(3)+" valve"+output.substring(m.end());
            }
            if(src.equals("rus_Cyrl")&&one(GRINDER,s)&&one(GRINDER_MISREAD,t)&&!t.contains("grinder")){
                Matcher m=GRINDER_MISREAD.matcher(t);
                if(m.find())return output.substring(0,m.start())+(m.start()==0?"Coffee":"coffee")+" grinder"
                        +(m.group().endsWith("s")?"s":"")+output.substring(m.end());
            }
            if(src.equals("fra_Latn")&&one(SOIL,s)&&GARDEN.matcher(s).find()&&one(DIRT,t)&&!t.contains("soil")){
                Matcher m=DIRT.matcher(t);
                if(m.find())return output.substring(0,m.start())+(m.start()==0?"Potting":"potting")+" soil"+output.substring(m.end());
            }
        }
        if(src.equals("eng_Latn")&&dst.equals("rus_Cyrl")&&SET_TEMP.matcher(s).matches()){
            Matcher m=TEMP_NOUN.matcher(t);
            if(m.matches())return "Установите температуру духовки на "+output.substring(m.start(1));
        }
        return output;
    }
    static String clarify(String src,String dst,String text,String output){
        if(!(src.equals("eng_Latn")&&(dst.equals("spa_Latn")||dst.equals("deu_Latn")||dst.equals("rus_Cyrl"))||
                (src.equals("rus_Cyrl")||src.equals("spa_Latn")||src.equals("fra_Latn"))&&dst.equals("eng_Latn")))return output;
        if(text.length()>220||output.length()>320||text.indexOf('@')>=0||text.contains("://"))return output;
        String s=text.toLowerCase(Locale.ROOT),t=output.toLowerCase(Locale.ROOT);
        if(s.length()!=text.length()||t.length()!=output.length())return output;
        if(src.equals("eng_Latn")&&dst.equals("deu_Latn")&&one(FREEZER,s)&&!APPLIANCE.matcher(s).find()
                &&one(FRIDGE,t)&&!t.contains("gefrier")){
            Matcher m=FRIDGE.matcher(t);
            if(m.find())return output.substring(0,m.start())+"Gefrierschrank"+output.substring(m.start()+"kühlschrank".length());
        }
        String fixed=household(src,dst,s,t,output);
        if(!fixed.equals(output))return fixed;
        if(src.equals("eng_Latn")&&dst.equals("spa_Latn")&&one(FLOWER_POT,s)&&
                !VESSEL.matcher(s).find()&&!t.contains("maceta")&&one(SPANISH_POT,t)){
            Matcher m=SPANISH_POT.matcher(t);
            if(m.find()){
                String article=m.group(1);
                switch(article){
                    case "del":article="de la";break;
                    case "al":article="a la";break;
                    case "el":article="la";break;
                    case "un":article="una";break;
                    case "este":article="esta";break;
                    case "ese":article="esa";break;
                    case "aquel":article="aquella";break;
                }
                if(Character.isUpperCase(output.charAt(m.start())))article=Character.toUpperCase(article.charAt(0))+article.substring(1);
                String adj=m.group(2)==null?"":" "+m.group(2).replaceFirst("o$","a");
                return output.substring(0,m.start())+article+" maceta"+adj+output.substring(m.end());
            }
        }
        if(!src.equals("rus_Cyrl")||!dst.equals("eng_Latn"))return output;
        if(one(NEIGHBOR,s)&&!SHARED.matcher(s).find()&&one(ROOMMATE,t)&&!t.contains("neighbo")){
            Matcher m=ROOMMATE.matcher(t);
            if(m.find())return output.substring(0,m.start())+(Character.isUpperCase(output.charAt(m.start()))?"Neighbor":"neighbor")
                    +(m.group().endsWith("s")?"s":"")+output.substring(m.end());
        }
        if(!one(DIST_RU,s)||!one(DIST_EN,t))return output;
        Matcher from=DIST_RU.matcher(s),to=DIST_EN.matcher(t);
        if(!from.find()||!to.find())return output;
        boolean miles=from.group(1)!=null;
        if((HALF_KM.matcher(s).find()||HALF_MI.matcher(s).find())&&!HALF_EN.matcher(t).find())
            throw new Inference48.Unreliable();
        if(miles==(to.group(1)!=null))return output;
        // Correct the unit only when the quantity stays explicit. The final
        // numeric integrity check also requires the digits to agree.
        String before=t.substring(0,to.start());
        boolean explicit=before.matches("(?s).*\\d *")||HALF_EN.matcher(t).find();
        if(!explicit)throw new Inference48.Unreliable();
        String unit=miles?"mile":"kilometer";
        if(to.group().endsWith("s")||to.group().equals("km")&&!before.matches("(?s).*(?<![\\d.])1 *"))unit+="s";
        return output.substring(0,to.start())+unit+output.substring(to.end());
    }
    static boolean reversed(String src,String dst,String source,String out){
        int a=language(src),b=language(dst);
        if(a<0||b<0||a==b)return false;
        String x=clause(a,source),y=clause(b,out);
        if(x==null||y==null)return false;
        for(Pattern[] axis:AXES){
            int sign=direction(axis[a],x);
            if(sign!=0&&direction(axis[b],y)==-sign)return true;
        }
        return false;
    }
}
