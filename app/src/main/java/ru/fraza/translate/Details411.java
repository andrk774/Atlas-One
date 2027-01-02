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
        pair("yesterday","вчера"); pair("tomorrow","завтра завтрашн*"); pair("today","сегодня");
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
        pair("jacket jackets blazer blazers","куртк* курток пиджак*"); pair("shoes shoe","туфли туфлях туфель обувь обуви");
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
        // A second candidate must preserve the whole set. These entries
        // identify concepts, they are never used to generate translations.
        pair("spare backup","запасн* резервн*"); pair("cottage dacha","дача дачи дачу даче дачей");
        pair("house houses","дом дома дому домом доме"); pair("apartment apartments flat flats","квартир*");
        pair("office offices","офис*"); pair("car cars automobile","машин* автомобил*");
        pair("elevator elevators lift","лифт*"); pair("stairs staircase stairway","лестниц*");
        pair("basement cellar","подвал*"); pair("corridor hallway","коридор* прихожая прихожей прихожую");
        pair("entrance entrances","вход входе входу входа входом подъезд*");
        pair("station stations","станци* вокзал*"); pair("platform platforms","платформ* перрон*");
        pair("flight flights","рейс* перелёт* перелет*"); pair("driver drivers","водител*");
        pair("luggage baggage","багаж*"); pair("bag bags","сумк* сумок пакет пакетах пакета пакете пакетом");
        pair("helmet helmets","шлем*"); pair("wheel wheels","колесо колёса колесом колесах колёсах");
        pair("parking","парковк* стоянк* паркинг*"); pair("receipt receipts","чек чека чеке чеком чеки квитанци*");
        pair("bakery bakeries","пекарн* булочн*"); pair("cafe","кафе кофейн*");
        pair("restaurant restaurants","ресторан*"); pair("supermarket supermarkets","супермаркет*");
        pair("market markets","рынок рынке рынка рынку рынком"); pair("cinema cinemas","кинотеатр*");
        pair("doctor doctors","врач врача врачу врачом врачи доктор*");
        pair("dentist dentists","стоматолог* дантист*"); pair("nurse nurses","медсестр*");
        pair("medicine medication medicines","лекарств*"); pair("prescription prescriptions","рецепт*");
        pair("letter letters","письмо письма письме письмом писем");
        pair("newspaper newspapers","газет*"); pair("documents document","документ*");
        pair("camera cameras","фотоаппарат* камера камеру камерой камеры");
        pair("headphones earphones earbuds","наушник*"); pair("battery batteries","батаре* аккумулятор*");
        pair("glasses eyeglasses spectacles","очки очков очках очками");
        pair("coat coats overcoat","пальто"); pair("shirt shirts","рубашк* рубашек"); pair("sweater jumper","свитер*");
        pair("boots boot","сапог* ботинк*"); pair("dress dresses","платье платья платьем платьев");
        pair("towel towels","полотенце полотенца полотенец полотенцем");
        pair("pillow pillows","подушк* подушек"); pair("blanket blankets","одеял*");
        pair("sink","раковин*"); pair("faucet tap","кран крана крану краном кране");
        pair("drips dripping dripped","капает капал капала капало капали");
        pair("leaks leaking leaked","протекает протекал протекала протекало течёт течет протечк*");
        pair("stove cooker","плита плиту плите плиты плитой"); pair("dishwasher","посудомоечн* посудомойк*");
        pair("mirror mirrors","зеркал*"); pair("carpet rug","ковёр ковер ковра ковре ковром");
        pair("cake cakes","торт*"); pair("rice","рис риса рисом"); pair("sugar","сахар*");
        pair("fish","рыба рыбы рыбу рыбой"); pair("chicken","курица курицу курицы курицей");
        pair("apple apples","яблоко яблоки яблок яблоком"); pair("potato potatoes","картошк* картофел*");
        pair("aunt aunts","тётя тетя тётю тетю тёте тете тёти тети"); pair("uncle uncles","дядя дядю дяди дяде");
        pair("parents","родители родителей родителям родителями"); pair("husband","муж мужа мужу мужем");
        pair("wife","жена жены жену жене женой"); pair("children kids","дети детей детям детьми детях детск*");
        pair("meeting meetings","встреча встречу встречи встрече встречей совещани*");
        // Recurrence and position in a series must survive alongside the
        // concrete subject. A lost marker alone cannot trigger a retry.
        pair("again","снова опять заново");
        pair("early earlier sooner","рано пораньше раньше"); pair("later","позже попозже позднее");
        pair("first","первый первая первое первую первых первым первой первому первом");
        pair("forgot forgotten","забыл забыла забыли забыто");
        pair("shelf shelves","полка полку полке полки полок");
        pair("drawer drawers","ящик*");
        pair("pool","бассейн*");
        pair("frozen","замороженн*"); pair("fresh","свежий свежая свежую свежего свежие");
        pair("bottle bottles","бутылк* бутылок");
        pair("flower flowers","цветок цветы цветов цветами");
        pair("laundry","белья белье бельё бельём"); pair("tire tires tyre tyres","шину шины шина");
        pair("appointment appointments","приём прием приёма приема приёму приему");
        pair("park parks","парк парке парка парку парком");
        pair("concert concerts","концерт*"); pair("movie film movies films","фильм фильмы фильма фильму фильмом фильме кино");
        pair("midnight","полночь полуночи"); pair("noon midday","полдень полудня полудню");
    }
    // "Last" can also mean the previous day or an elapsed interval.
    // Count it as a separate signal only for a final service or departure.
    private static final Pattern LAST_SERVICE=Pattern.compile(
            "(?<![\\p{L}])(?:last (?:commuter |suburban )?(?:bus|train|flight|tram)|"+
            "последн(?:ий|яя|юю|его|ем|ей) (?:поезд|электричк|автобус|рейс|трамва)[а-яё]*)(?![\\p{L}])");
    private static BitSet details(String text){
        BitSet result=new BitSet();
        if(LAST_SERVICE.matcher(text).find())result.set(0);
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
        // A Russian adjective can name a room (детская) or a place (детский сад).
        // Do not reinterpret it as a person when comparing whole translations.
        if(ru && s.contains("детск"))return null;
        if(ru==LAT.matcher(s).find()||ru==CYR.matcher(t).find()||ru!=LAT.matcher(t).find())return null;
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
