package ru.fraza.translate;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * In AUTO, ask the other offline decoder for a whole translation if a short
 * EN/RU clause loses a concrete detail. The lexicon supplies evidence only,
 * never output words. Unknown and ambiguous units are not counted.
 */
final class Details411 {
    private final boolean toEnglish;
    private final BitSet required;
    private static final Pattern WORD=Pattern.compile("[a-zа-яё]+");
    private static final Pattern SKIP=Pattern.compile(
            "[\\r\\n;:@/\\\\={}<>«»“”„\\x60\\p{N}]|[.!?].*\\p{L}|(?<![a-zа-яё])(?:"+
            "не|ни|нет|никогда|никто|никому|без|кроме|пока|только|хотя|если|либо|или|вместо|один|одна|одну|два|две|три|четыре|пять|шесть|семь|восемь|девять|десять|"+
            "one|two|three|four|five|six|seven|eight|nine|ten|never|nobody|not|no|without|unless|only|neither|nor|except|or|if|instead|[a-z]+n['’]t"+
            ")(?![a-zа-яё])");
    private static final Map<String,Integer> WORDS=new HashMap<>();
    private static final Map<String,Integer> STEMS=new HashMap<>();
    private static int group;
    private static void pair(String english,String russian){
        ++group;
        for(String word:english.split(" "))WORDS.put(word,group);
        for(String word:russian.split(" ")){
            if(word.endsWith("*"))STEMS.put(word.substring(0,word.length()-1),group);
            else WORDS.put(word,group);
        }
    }
    static {
        pair("yesterday","вчера"); pair("tomorrow","завтра"); pair("today","сегодня");
        pair("morning mornings","утро утром утра утренн*"); pair("evening evenings","вечер вечером вечера вечерн*");
        pair("night nights","ночь ночи ночью ночн*"); pair("weekend weekends","выходные выходных выходным");
        pair("monday mondays","понедельник*"); pair("tuesday tuesdays","вторник*");
        pair("wednesday wednesdays","среду средам среда"); pair("thursday thursdays","четверг четверга четвергу четвергам четверги");
        pair("friday fridays","пятниц*"); pair("saturday saturdays","суббот*"); pair("sunday sundays","воскресень*");
        pair("breakfast breakfasts","завтрак завтрака завтраком завтраку"); pair("lunch lunches","обед обеда обеду обедом обеды обедов"); pair("dinner dinners supper","ужин ужина ужину ужином");
        pair("milk","молоко молока молоком"); pair("coffee","кофе"); pair("tea","чай чаю чая чаем");
        pair("bread loaf","хлеб хлеба хлебом"); pair("cheese","сыр сыра сыром");
        pair("water","вода воде воду воды водой"); pair("soup","суп супа супом"); pair("eggs egg","яйца яйцо яиц");
        pair("kitchen kitchens","кухня кухне кухню кухни кухонн*"); pair("fridge refrigerator","холодильник*");
        pair("oven","духовк*"); pair("balcony balconies","балкон*"); pair("roof rooftop","крыше крышей крышу крыши крыша");
        pair("bathroom bathrooms","ванной ванную ванная"); pair("bedroom bedrooms","спальн*");
        pair("window windows","окно окна окне окном окон окнами окнах");
        pair("door doors doorway","дверь дверям двери дверей дверью дверях");
        pair("sofa couch","диван*"); pair("wardrobe closet cupboard cabinet bookcase bookshelf","шкаф*");
        pair("chair chairs","стул стула стуле стулом стулья стульев");
        pair("garage","гараж*"); pair("garden gardens","сад саду садом сада");
        pair("rain raining rainy","дождь дождя дождём дождем дождлив*");
        pair("snow snowy snowing","снег снегом снегу снега снежн*"); pair("umbrella umbrellas","зонты зонт зонтик зонтика зонтом зонта зонтики");
        pair("gloves glove","перчатк* перчаток"); pair("scarf scarves","шарф*");
        pair("jacket jackets","куртк* курток"); pair("shoes shoe","туфли туфлях туфель обувь обуви");
        pair("suitcase suitcases","чемодан*"); pair("backpack rucksack","рюкзак*");
        pair("passport passports","паспорт*"); pair("tickets ticket","билет*"); pair("boarding","посадочн*");
        pair("airport airports","аэропорт*"); pair("plane planes airplane aircraft","самолёт* самолет*");
        pair("train trains","поезд поезда поездом поезде поезду поездов электричк*");
        pair("bus buses","автобус*"); pair("tram trams streetcar","трамва*"); pair("subway metro underground","метро");
        pair("taxi cab","такси"); pair("bike bicycle bikes bicycles","велосипед*");
        pair("hotel hotels","гостиниц* отеле отель отеля отелю отелем"); pair("museum museums","музей музеем музея музею музее");
        pair("pharmacy drugstore chemist","аптек*"); pair("school schools","школа школу школе школы школой школьн*");
        pair("hospital hospitals","больниц*"); pair("theater theatre","театр*"); pair("library libraries","библиотек*");
        pair("neighbor neighbour neighbors neighbours","сосед*"); pair("brother brothers","брат брата братом брату братья");
        pair("sister sisters","сестра сестре сестры сестру сестрой"); pair("daughter daughters","дочь дочери дочке дочку дочка");
        pair("son sons","сын сына сыну сыном"); pair("dad father daddy","папа папу папе отца отец отцу папой отцом");
        pair("mom mum mother","мама маму маме мамой мать матери");
        pair("grandma grandmother granny","бабушк*"); pair("grandfather grandpa","дедушк* дед деду деда");
        pair("cat cats","кот кота коту котом кошка кошки кошке кошку");
        pair("dog dogs","собака собаки собаке собаку собакой пёс пес пса");
        pair("puppy puppies","щенок щенка щенки щенков"); pair("kitten kittens","котёнок котенок котята котят");
        pair("keys key","ключ ключа ключи ключей ключом"); pair("wallet purse","кошелёк кошелек кошельк*");
        pair("phone phones cellphone mobile smartphone","телефон* смартфон*");
        pair("charger chargers","зарядку зарядка зарядное зарядного");
        pair("computer computers","компьютер*"); pair("laptop notebook","ноутбук*");
        pair("book books","книга книги книгу книге книг книгой");
        pair("package parcel parcels packages","посылк*"); pair("courier deliveryman","курьер*");
        pair("postman mailman","почтальон*"); pair("bridges bridge","мост моста мосту мостом");
    }
    private static BitSet details(String text){
        BitSet result=new BitSet();
        Matcher m=WORD.matcher(text);
        while(m.find()){
            String word=m.group();
            Integer value=WORDS.get(word);
            if(value==null&&word.charAt(0)>127){
                for(int i=Math.min(12,word.length());i>=3;i--){
                    value=STEMS.get(word.substring(0,i));
                    if(value!=null)break;
                }
            }
            if(value!=null)result.set(value);
        }
        return result;
    }
    private Details411(boolean en,BitSet bits){toEnglish=en;required=bits;}
    private static final Pattern CYR=Pattern.compile("[а-яё]");
    private static final Pattern LAT=Pattern.compile("[a-z]");
    static Details411 missing(String source,String answer){
        if(source.length()>108||answer.length()>180)return null;
        String s=source.toLowerCase(Locale.ROOT),t=answer.toLowerCase(Locale.ROOT);
        if(SKIP.matcher(s).find()||SKIP.matcher(t).find())return null;
        boolean ru=CYR.matcher(s).find();
        if(ru==LAT.matcher(s).find()||ru==CYR.matcher(t).find())return null;
        BitSet need=details(s);
        if(need.cardinality()<2)return null;
        BitSet seen=details(t);
        BitSet absent=(BitSet)need.clone();
        absent.andNot(seen);
        if(absent.isEmpty())return null;
        return new Details411(ru,need);
    }
    boolean prefer(String source,String primary,String other){
        if(other.length()>180||other.length()*2<primary.length()||other.length()>primary.length()*2+10||
                other.endsWith("?")!=source.endsWith("?"))return false;
        String t=other.toLowerCase(Locale.ROOT);
        if(SKIP.matcher(t).find()||CYR.matcher(t).find()==toEnglish||LAT.matcher(t).find()!=toEnglish)return false;
        return details(t).equals(required);
    }
}
