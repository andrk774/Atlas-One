package ru.fraza.translate;

import java.io.IOException;
import java.text.BreakIterator;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/** Direct English and Russian translation. Both backends are packaged on the device. */
final class Bilingual495 {
    static final String KEY="pair495", AUTO="auto", DIRECT="opus", GENERAL="nllb";
    static final int EN_RU=10, RU_EN=11;
    private Bilingual495(){}
    interface Local {
        String translate(boolean direct,String source)throws InterruptedException,IOException;
    }
    static final class Usage {
        private boolean opus, general;
        void add(boolean direct){if(direct)opus=true;else general=true;}
        String name(String mode){
            if(!opus&&!general)return label(mode);
            return (opus?(general?"OPUS-MT + NLLB":"OPUS-MT"):"NLLB")+" · офлайн";
        }
    }
    static String label(String mode){
        return (DIRECT.equals(mode)?"OPUS-MT":GENERAL.equals(mode)?"NLLB":"OPUS-MT / NLLB")+" · офлайн";
    }
    static int index(String from,String to){
        if("en".equals(from)&&"ru".equals(to))return EN_RU;
        if("ru".equals(from)&&"en".equals(to))return RU_EN;
        return -1;
    }
    // Preserve the established NLLB handling of numbers, IDs, paths, code and quoted spans.
    static boolean technical(String text){
        return text.codePoints().anyMatch(Character::isDigit)||text.indexOf('`')>=0||
                text.indexOf('/')>=0||text.indexOf('\\')>=0||Inference48.LITERAL.matcher(text).find();
    }
    // On short service and transit prompts, colloquial English may otherwise be read
    // literally. Route by domain, never substitute a stored translation.
    private static final Pattern SERVICE=Pattern.compile(
            "(?i)\\b(?:check[ -]?(?:in|out)|board(?:ing)? pass|platforms?|tickets?|(?:change|switch|missed?|catch) "+
            "(?:(?:my|your|the|a) )?(?:trains?|planes?|flights?|buses|bus)|reservations?|hotel|room rate|"+
            "fares?|parking|refunds?|receipts?|invoices?|cashier|discounts?|charg(?:e|es|ed|ing)|fees?|"+
            "batter(?:y|ies)|scales?|staff only)\\b");
    // Require a time anchor. A bare "a quarter to one of them" is not a clock.
    private static final String[] HOURS={"twelve","one","two","three","four","five","six","seven","eight","nine","ten","eleven"};
    private static final Pattern SPOKEN=Pattern.compile("(?i)\\b(at|until|by|before|after|from|around|for|it is|it's|it’s) "+
            "(half past|(?:a )?quarter (?:past|to)) ("+String.join("|",HOURS)+")\\b(?! (?:of\\b|hundred\\b|thousand\\b))");
    private static final Pattern SCHEDULE=Pattern.compile(
            "(?i)\\b(?:alarm|timer|reminder|meeting|appointment|flight|reservations?|book(?:ed)?|schedul(?:e|ed)|reschedul(?:e|ed))\\b");
    private static final Pattern PAYMENT=Pattern.compile(
            "(?iu)(?<![\\p{L}\\p{M}\\p{N}_])(?:списа(?:н|на|ли|л|ла|но|ть)|плат[её]ж\\p{L}*|деньг\\p{L}*|оплат\\p{L}*|заплат\\p{L}*|возврат\\p{L}*|комисси\\p{L}*)(?![\\p{L}\\p{M}\\p{N}_])");
    // English perfect negatives describe an event that has not happened.
    // In particular "hasn't run out" must not turn into an absence of stock.
    private static final Pattern PERFECT_NEG=Pattern.compile(
            "(?i)\\b(?:ha(?:s|ve|d)(?:n['’]t| (?:not|never))|not yet|no longer)\\b");
    private static final Pattern NOT_DEPLETED=Pattern.compile(
            "(?i)\\b(?:ha(?:s|ve|d)(?:n['’]t| not)|not) (?:yet )?(?:run out of|used up|exhausted)\\b");
    private static final Pattern SHORTAGE=Pattern.compile(
            "(?iu)(?<![\\p{L}\\p{M}\\p{N}_])(?:нет|не осталось|больше нет|не хватает)(?![\\p{L}\\p{M}\\p{N}_])");
    // Android and the host JDK disagree about \b for Cyrillic. Use explicit
    // Unicode boundaries to keep identifiers out of linguistic processing.
    private static Pattern terms(String body){
        return Pattern.compile("(?iu)(?<![\\p{L}\\p{M}\\p{N}_])(?:"+body+")(?![\\p{L}\\p{M}\\p{N}_])");
    }
    private static final String[] ORDINAL={"первого","второго","третьего","четвёртого","пятого","шестого",
            "седьмого","восьмого","девятого","десятого","одиннадцатого","двенадцатого"};
    private static final String[] CARDINAL={"час","два","три","четыре","пять","шесть","семь",
            "восемь","девять","десять","одиннадцать","двенадцать"};
    // In «в половине второго» the ordinal names the next hour. Restrict
    // trailing words so «в половине первого этажа» remains a fraction.
    private static final Pattern RU_CLOCK=terms(
            "(?:((?:в|на|к|сейчас|ровно|уже|до|около|после|с) )(половине |половины |половину |пол|четверть |четверти )("+
            String.join("|",ORDINAL).replace("ё","[её]")+")|без четверти ("+String.join("|",CARDINAL)+")"+
            ")(?=$|[.,!?;:…]| (?:и|или|мы|он|она|они|ты|вы|я|сегодня|завтра|вчера|утра|вечера|ночи|дня)(?!\\p{L}))");
    private static String russianClock(String text){
        Matcher m=RU_CLOCK.matcher(text);
        if(!m.find())return text;
        StringBuffer out=new StringBuffer();
        do{
            boolean to=m.group(4)!=null;
            String[] hours=to?CARDINAL:ORDINAL;
            String key=m.group(to?4:3).toLowerCase(Locale.ROOT).replace('ё','е');
            int h=0;
            while(h<hours.length&&!hours[h].replace('ё','е').equals(key))h++;
            if(h==hours.length)continue;
            String minutes=to?":45":m.group(2).toLowerCase(Locale.ROOT).startsWith("четверт")?":15":":30";
            m.appendReplacement(out,Matcher.quoteReplacement((to?"":m.group(1))+(h==0?12:h)+minutes));
        }while(m.find());
        m.appendTail(out);
        return out.toString();
    }
    private static final Pattern CONTEXT=terms(
            "банкомат\\p{L}*|вчера|сегодняшн\\p{L}* дат\\p{L}*|сч[её]т\\p{L}* по датам|"+
            "pharmac(?:y|ies)|аптек[аиуе]|blood pressure|paragraphs?|на развилке|"+
            "забронировать (?:для \\p{L}+ )?столик|(?:дождь|снег|ливень) не (?:закончится|прекратится)|"+
            "раз в (?:две|три|четыре) недели|just (?:before|after)|(?:gone|went|goes|going) sour");
    private static final Pattern CLOCK_DRIFT=terms("часы(?: [\\p{L}-]+){0,4} (?:спешат|отстают|убегают)");
    private static final Pattern ATM=terms("cash machine");
    private static final Pattern ATM_CARD=terms("(ATM) (kept|retained) (my|your|his|her|our|their|the) card");
    private static final Pattern SOUR=terms("(молоко) (?:с|про)кисло");
    private static final String TRAPPED="(?:застрял[аои]?|закатил(?:ся|ась|ось|ись)|упал[аои]?)";
    private static final Pattern HEATER=terms(
            "((?:"+TRAPPED+" )?(?:за|под)) батареей(?= "+TRAPPED+"(?!\\p{L})|$|[.,!?;:])");
    private static final Pattern PHYSICAL=terms(TRAPPED);
    private static final Pattern POWER=terms("телефон\\p{L}*|ноутбук\\p{L}*|аккумулятор\\p{L}*|электр\\p{L}*|заряд\\p{L}*");
    private static final Pattern SIGNAL=terms("((?:the |my |your )?(?:connection|signal|sound|audio|voice)) is breaking up(?! with )");
    private static final Pattern HEARING=terms("hear (?:you|him|her|them)|poor reception|bad signal");
    private static final Pattern BREAKUP=terms("you(?: are|['’]re) breaking up(?! (?:with|the|a|our) )");
    private static final Pattern TEMPORARY_COVER=terms(
            "covering for(?= [^.!?\\n]{1,64} (?:on (?:leave|holiday|vacation)|away|off sick)(?!\\p{L}))");
    private static final Pattern SHORTCUT=terms("срезать путь");
    private static final Pattern PHONE=terms("(телефон) разрядился");
    private static final Pattern FLAT=terms("разрядился телефон");
    private static final Pattern DROPPED=terms("(phone) died halfway through (the|my|our|a) (call|conversation)");
    private static final Pattern RETURNS=terms("counter (?:handles|processes) returns");
    // Retain both duration and destination rather than losing the trip in
    // an ambiguous "...сюда [duration]" construction. Exclude deadlines.
    private static final Pattern JOURNEY=Pattern.compile(
            "(?iu)^(Я добирал(?:ся|ась)|Мы добирались) (сюда|туда|домой|обратно) "+
            "((?:(?:почти|ровно|примерно|около) )?(?:(?:один|полтора|два|три|четыре|пять|шесть|семь|восемь|девять|"+
            "десять|пятнадцать|двадцать|тридцать|сорок|пятьдесят) )?(?:час|часа|часов|минут|минуты|минуту))(?=$|[.,!?;])");
    // Resolve idioms on the source side only, before inference. The neural
    // decoder still translates the entire clause, including its inflection.
    // Narrow context windows distinguish portable ladders and flower pots
    // from stairs and cookware. Leave mixed or uncertain contexts alone.
    private static final Pattern LADDER=terms("(придержи(?:шь|те)?|подержи(?:шь|те)?|принеси(?:те|шь)?|перенеси(?:те|шь)?) лестницу");
    private static final Pattern POT=terms("pot(?! (?:of|roast|pie|luck|plant))");
    private static final Pattern PLANT=terms("plant|houseplant|seedling|cactus|orchid|flower|repot");
    private static final Pattern COOKING=terms("boil|cook|soup|kitchen|steam|stew|sauce|tea|coffee|bake|roast");
    private static final Pattern VEGETABLE=terms("морков\\p{L}*|огур\\p{L}*|карто\\p{L}*|перец|капуст\\p{L}*|св[её]кл\\p{L}*|овощ\\p{L}*");
    private static final Pattern SLICE=terms("нареж\\p{L}*|пореж\\p{L}*|нареза\\p{L}*|пореза\\p{L}*");
    private static final Pattern STRIPS=terms("(?:тонкой )?соломкой");
    private static final Pattern BURNT=terms("(?:something|it) smells (?:burnt|burned)");
    private static final Pattern SAFE=terms("combination (?:to|for) (the|my|your|our|his|her) safe(?! [a-z])");
    private static final Pattern FOGGED=terms("запотели очки|очки запотели");
    private static final Pattern NONE=terms("none of (?:the|these|those|my|your|our|their)");
    // "Change" can mean altering the amount or changing currency. Expand only
    // a single banknote with no explicit destination, leaving "into coins",
    // "на доллары" etc. and their original amounts to the unmodified model.
    private static final Pattern EN_CHANGE=terms(
            "(?:change|break) ((?:a|the|this|that|my|your|our) (?:five|ten|twenty|fifty|(?:one )?hundred)[ -]"+
            "(?:pound|dollar|euro)) (?:bill|note|banknote)(?=(?:,? please)?[.!?]?$)");
    private static final Pattern RU_CHANGE=terms(
            "разменя(ть|й|йте|ешь|ете|ем|ет|ют|ю|л[аи]?) ((?:(?:мне|нам) )?(?:(?:эту|мою|нашу) )?)"+
            "(?:купюру|банкноту)((?: (?:в|номиналом) (?:(?:пять|десять|двадцать|пятьдесят|сто|двести|пятьсот)"+
            "(?: тысяч)?|тысячу|две тысячи) (?:фунтов|долларов|евро|рублей))?)"+
            "(?=(?:,? пожалуйста)?[.!?]?$)");
    private static final Pattern CHANGE_RETURN=terms(
            "(machine (?:does not|doesn['’]t|will not|won['’]t)) give (?:any )?change(?=[.!?]?$)");
    private static final Pattern BUSY=terms(
            "(barber|hairdresser|dentist|doctor|stylist) is fully booked");
    private static final Pattern RIVER_WALK=terms("(walk(?:ed|ing|s)? along the) river(?=[.!?,;:]|$)");
    private static final Pattern CLOSE_CURTAINS=terms(
            "draw (the|these|those) curtains(?= (?:for privacy|(?:before|while) (?:[a-z]+ ){0,3}"+
            "(?:get(?:ting)? (?:changed|dressed|undressed)|chang(?:e|ing) clothes|undress(?:ing)?)(?!\\p{L})))");
    private static final Pattern DRAPES=terms("зад[её]рни(те)? (шторы|занавески)");
    private static final Pattern SLEEVES=terms("засучил([аи]?) рукава");
    private static final Pattern KNEAD=terms("месить тесто");
    // Resolve a concrete sense before decoding, keeping the subject, polarity,
    // tense and surrounding sentence in the model's input.
    private static final Pattern EMPTY_BATTERY=terms("(батарея (?:была )?почти) пуста");
    private static final Pattern CHARGE=terms("(battery (?:is|was)) running low(?=[.!? ,]|$)");
    private static final Pattern FLAT_DEVICE=terms("у меня (?:сел (телефон|смартфон|планшет|ноутбук)|"+
            "(телефон|смартфон|планшет|ноутбук) сел)(?=[.!?,]|$)");
    private static final Pattern CASH=terms("снять наличные(?=[.!?,]|$)");
    private static final Pattern DESK=terms("check in at the front desk(?=[,.!?]|$)");
    private static final Pattern STORE=terms("(магазин|аптека|супермаркет|кафе|ресторан|отель|заправка) "+
            "работает круглосуточно(?=[,.!?]|$)");
    private static String device(String s){
        switch(s.toLowerCase(Locale.ROOT)){
            case "телефон":return "телефона";
            case "смартфон":return "смартфона";
            case "планшет":return "планшета";
            default:return "ноутбука";
        }
    }
    private static String disambiguate(String text){
        Matcher flat=FLAT_DEVICE.matcher(text);
        if(flat.find()){
            String noun=flat.group(1)==null?flat.group(2):flat.group(1);
            String battery=Character.isUpperCase(text.charAt(flat.start()))?"Батарея":"батарея";
            text=flat.replaceFirst(battery+" моего "+device(noun)+" разрядилась");
        }
        text=CHARGE.matcher(text).replaceAll("$1 almost empty");
        text=CASH.matcher(text).replaceAll("снять наличные деньги");
        text=DESK.matcher(text).replaceAll("register at the reception desk");
        return STORE.matcher(text).replaceAll("$1 работает днём и ночью");
    }
    private static String paraphrase(String text){
        if(text.length()<=180){
            text=EN_CHANGE.matcher(text).replaceAll("exchange $1 banknote for smaller banknotes");
            text=RU_CHANGE.matcher(text).replaceAll("обменя$1 $2банкноту$3 на более мелкие банкноты");
            text=CHANGE_RETURN.matcher(text).replaceAll("$1 return excess money");
            text=BUSY.matcher(text).replaceAll("$1 has no free time slots");
            text=RIVER_WALK.matcher(text).replaceAll("$1 riverbank");
            text=CLOSE_CURTAINS.matcher(text).replaceAll("close $1 curtains");
            text=DRAPES.matcher(text).replaceAll("закрой$1 $2");
            text=SLEEVES.matcher(text).replaceAll("закатал$1 рукава");
            text=KNEAD.matcher(text).replaceAll("замешивать тесто");
            if(PLANT.matcher(text).find()&&!COOKING.matcher(text).find())
                text=POT.matcher(text).replaceAll("flowerpot");
            if(VEGETABLE.matcher(text).find()&&SLICE.matcher(text).find())
                text=STRIPS.matcher(text).replaceAll("на тонкие полоски");
            text=BURNT.matcher(text).replaceAll("It smells like something is burning");
            text=SAFE.matcher(text).replaceAll("code for $1 safe");
            text=FOGGED.matcher(text).replaceAll("очки покрылись конденсатом");
            text=disambiguate(text);
        }
        text=ATM.matcher(text).replaceAll("ATM");
        text=ATM_CARD.matcher(text).replaceAll("$1 did not return $3 bank card");
        text=SOUR.matcher(text).replaceAll("$1 стало кислым");
        if(PHYSICAL.matcher(text).find()&&!POWER.matcher(text).find())
            text=HEATER.matcher(text).replaceAll("$1 радиатором");
        text=SIGNAL.matcher(text).replaceAll("$1 keeps cutting out");
        if(HEARING.matcher(text).find())
            text=BREAKUP.matcher(text).replaceAll("The signal keeps cutting out");
        text=TEMPORARY_COVER.matcher(text).replaceAll("substituting for");
        text=SHORTCUT.matcher(text).replaceAll("выбрать более короткий путь");
        text=PHONE.matcher(text).replaceAll("$1 остался без заряда");
        text=FLAT.matcher(text).replaceAll("полностью разрядился аккумулятор телефона");
        text=DROPPED.matcher(text).replaceAll("$1 stopped working in the middle of $2 $3");
        text=RETURNS.matcher(text).replaceAll("service desk accepts returned goods");
        Matcher travel=JOURNEY.matcher(text);
        if(travel.find()){
            String owner=travel.group(1).equalsIgnoreCase("мы добирались")?"Нам":"Мне";
            text=travel.replaceFirst(owner+" понадобилось $3, чтобы добраться $2");
        }
        return text;
    }
    static String numericClock(String text){
        return technical(text)?text:clockWords(text);
    }
    private static String clockWords(String text){
        text=russianClock(text);
        Matcher m=SPOKEN.matcher(text);
        if(!m.find())return text;
        StringBuffer result=new StringBuffer();
        do{
            if(m.group(1).equalsIgnoreCase("for")&&!SCHEDULE.matcher(text).region(Math.max(0,m.start()-60),m.start()).find())continue;
            int h=0;
            while(!HOURS[h].equalsIgnoreCase(m.group(3)))h++;
            String fraction=m.group(2).toLowerCase(Locale.ROOT);
            if(fraction.endsWith("to"))h=(h+11)%12;
            String minute=fraction.startsWith("half")?":30":fraction.endsWith("to")?":45":":15";
            m.appendReplacement(result,Matcher.quoteReplacement(m.group(1)+" "+(h==0?12:h)+minute));
        }while(m.find());
        m.appendTail(result);
        return result.toString();
    }
    private static final Pattern LAND=Pattern.compile("(?i)\\b(?:parcels? of (?:[a-z-]+ ){0,2}land|land parcels?)\\b");
    private static final Pattern ROAD=Pattern.compile("(?iu)\\b(?:keep|bear|stay) (?:to )?(?:the )?(?:left|right)\\b");
    private static final Pattern KEYBOARD=Pattern.compile("(?iu)\\bspace ?bar\\b");
    private static final Pattern VOLUME=Pattern.compile("(?iu)\\b(?:turn (?:the )?volume down|turn down (?:the )?volume|lower (?:the )?volume)\\b");
    private static final Pattern QUANTITY=Pattern.compile("(?iu)\\b(?:one|two|three|four|five|six|seven|eight|nine|ten) (?:floors?|levels?|storeys?|flights?)\\b");
    // These false friends have a reliable second reading in the general model.
    private static boolean suspect(String source,String answer){
        String a=answer.toLowerCase(Locale.ROOT);
        if(NOT_DEPLETED.matcher(source).find()&&SHORTAGE.matcher(a).find())return true;
        if(LAND.matcher(source).find()&&a.contains("посылк"))return true;
        if(ROAD.matcher(source).find()&&a.contains("вилк")&&!a.contains("развилк"))return true;
        if(KEYBOARD.matcher(source).find()&&a.contains("космическ"))return true;
        if(VOLUME.matcher(source).find()&&(a.contains("сними")||a.contains("снимай")))return true;
        if(QUANTITY.matcher(source).find()&&a.contains("тот же этаж"))return true;
        return source.toLowerCase(Locale.ROOT).contains("этаж")&&a.contains("same floor")
                &&!source.toLowerCase(Locale.ROOT).contains("же этаж");
    }
    private static String checked(Local local,boolean direct,String text,Usage usage)throws InterruptedException,IOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        String answer=local.translate(direct,text);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        if(answer.trim().isEmpty()||suspect(text,answer))throw new Inference48.Unreliable();
        usage.add(direct);
        return answer;
    }
    private static final Pattern HOLD_STAIRS=terms("(hold(?:ing)? (?:my|the|this|our|that)) stairs");
    private static final Pattern SHAKE_CONTAINER=terms("shake (?:the|this|that|a|your) (?:bottle|jar|can)");
    private static final Pattern SQUEEZE=terms("пожми(те)?(?= (?:бутылку|банку)(?!\\p{L}))");
    private static final Pattern FASTEN=terms("застег(?:нуть|ни(?:те)?|н[её]шь) молнию на");
    private static final Pattern LIGHTNING=terms("(zip) the lightning on");
    // Require both a concrete household sense and its particular false friend.
    // Avoid changing a real drink mentioned alongside the preserves.
    private static final Pattern PRESERVES=terms("варенье|варенья|вареньем");
    private static final Pattern KITCHEN=terms(
            "домашн\\p{L}*|полк[аеуи]|банк[аеуи]|баноч\\p{L}*|хлеб\\p{L}*|тост\\p{L}*|"+
            "клубничн\\p{L}*|малинов\\p{L}*|вишн[её]в\\p{L}*|абрикосов\\p{L}*");
    private static final Pattern DRINK=terms(
            "вин\\p{L}*|алкогол\\p{L}*|напит\\p{L}*|шампан\\p{L}*|портвейн\\p{L}*|"+
            "спирт\\p{L}*|пив\\p{L}*|бокал\\p{L}*|бутыл\\p{L}*|глинтвейн\\p{L}*|кагор\\p{L}*|wine|день варенья");
    private static final Pattern WINE=terms("wine");
    private static final Pattern JAM=terms("jam|jelly|marmalade|preserves");
    private static final Pattern LOOSE_GRIP=terms("разболталась ручка|ручка разболталась");
    private static final Pattern HANDLE_OWNER=terms("сковород\\p{L}*|кастрюл\\p{L}*|чайник\\p{L}*|двер\\p{L}*|чемодан\\p{L}*");
    private static final Pattern PEN=terms("sprained pen");
    private static final Pattern LOOSE=terms("handle (?:on|of) (?:the|this|my|your) (?:frying pan|pan|pot|kettle|door|suitcase) is loose");
    private static final Pattern FREE=terms("(ручка (?:на|у) [а-яё]+) свободна");
    private static final Pattern BOARD=terms("on (?:the|this|my|your) ironing board");
    private static final Pattern IRONER=terms("на гладителе");
    private static final Pattern BOARD_RU=terms("гладильн(?:ой|ая|ую) доск[аеуи]");
    private static final Pattern IRONBOARD=terms("ironboard");
    private static final Pattern MORE_SENTENCES=Pattern.compile("[.!?;][^.!?;]*\\p{L}");
    static String context(String source,String answer){
        if(source.length()<=180&&LADDER.matcher(source).find())
            return HOLD_STAIRS.matcher(answer).replaceFirst("$1 ladder");
        // The same verb as a handshake and the same noun as lightning.
        // Only repair a matching mistranslation of the local collocation.
        if(source.length()<=180&&SHAKE_CONTAINER.matcher(source).find()&&!technical(source)){
            Matcher verb=SQUEEZE.matcher(answer);
            if(verb.find())return verb.replaceFirst(Character.isUpperCase(answer.charAt(verb.start()))?"Встряхни$1":"встряхни$1");
        }
        if(source.length()<=180&&FASTEN.matcher(source).find()&&!technical(source))
            return LIGHTNING.matcher(answer).replaceFirst("$1 up");
        if(source.length()<=180&&!technical(source)&&!MORE_SENTENCES.matcher(source).find()){
            if(PRESERVES.matcher(source).find()&&KITCHEN.matcher(source).find()
                    &&!DRINK.matcher(source).find()&&!JAM.matcher(answer).find()){
                Matcher wine=WINE.matcher(answer);
                if(wine.find()){
                    String noun=Character.isUpperCase(answer.charAt(wine.start()))?"Jam":"jam";
                    if(!wine.find())return wine.replaceFirst(noun);
                }
            }
            if(LOOSE_GRIP.matcher(source).find()&&HANDLE_OWNER.matcher(source).find())
                return PEN.matcher(answer).replaceFirst("loose handle");
            if(LOOSE.matcher(source).find())return FREE.matcher(answer).replaceFirst("$1 разболталась");
            if(BOARD.matcher(source).find())return IRONER.matcher(answer).replaceFirst("на гладильной доске");
            if(BOARD_RU.matcher(source).find())return IRONBOARD.matcher(answer).replaceFirst("ironing board");
        }
        return answer;
    }
    private static final Pattern EXTRA_MONEY=terms("не возвращает (?:лишних денег|лишние деньги)(?=[.!?]?$)");
    private static String corrected(String original,String sent,String answer){
        // Distinguish a vending machine giving change from a refund of an overpayment.
        if(!sent.equals(original)&&CHANGE_RETURN.matcher(original).find()&&!MORE_SENTENCES.matcher(original).find())
            return EXTRA_MONEY.matcher(answer).replaceFirst("не выдаёт сдачу");
        if(CHARGE.matcher(original).find()&&!sent.equals(original))
            answer=EMPTY_BATTERY.matcher(answer).replaceFirst("$1 разряжена");
        return context(sent,answer);
    }
    private static String line(String text,String mode,Local local,Usage usage)throws InterruptedException,IOException{
        if(text.trim().isEmpty())return text;
        if(DIRECT.equals(mode))return checked(local,true,text,usage);
        if(GENERAL.equals(mode))return checked(local,false,text,usage);
        String original=text;
        boolean literal=technical(text);
        if(!literal)text=paraphrase(clockWords(Journey416.prepare(text)));
        boolean direct=!literal&&text.equals(original)&&!SERVICE.matcher(text).find()
                &&!CONTEXT.matcher(text).find()&&!CLOCK_DRIFT.matcher(text).find()
                &&!NONE.matcher(text).find()&&!PERFECT_NEG.matcher(text).find()&&!PAYMENT.matcher(text).find();
        try{
            String first=corrected(original,text,checked(local,direct,text,usage));
            Retry411 retry=direct?Retry411.plan(original,first):null;
            if(retry!=null){
                try{
                    String next=checked(local,true,retry.normalized,usage);
                    if(retry.accepts(next))return next;
                }catch(IllegalStateException|UnsupportedOperationException|IOException ignored){
                    // The original completed. The optional second decode cannot invalidate it.
                    if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                }
            }else if(direct){
                Retry413 context=Retry413.plan(original,first);
                if(context!=null){
                    try{
                        return context.select(checked(local,true,context.normalized,usage),first);
                    }catch(IllegalStateException|UnsupportedOperationException|IOException ignored){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                        return first;
                    }
                }
            }
            // The general model can lose a concrete detail too. Never chain retries.
            if(retry==null&&!literal&&text.equals(original)){
                Details411 missing=Details411.missing(original,first);
                if(missing!=null){
                    try{
                        String second=corrected(original,text,checked(local,!direct,text,usage));
                        if(missing.prefer(original,first,second))return second;
                    }catch(IllegalStateException|UnsupportedOperationException|IOException ignored){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                    }
                }
            }
            return first;
        }
        catch(IllegalStateException|UnsupportedOperationException rejected){
            // Never route online. A failed second candidate still raises an error.
            return corrected(original,text,checked(local,!direct,text,usage));
        }
    }
    private static final Pattern HAS_BOUNDARY=Pattern.compile("[.!?][\\p{Zs}\\t]+\\p{Lu}");
    private static final Pattern ABBREVIATION=Pattern.compile(
            "(?:^|[\\s(])(?:\\p{Lu}|(?i:Dr|Prof|Sr|Jr|Ms|Mrs|Mr|St|Mt|e\\.g|i\\.e)|г|ул|им|стр|д|рис|см)\\.$");
    private static final Pattern CYRILLIC=Pattern.compile("[А-Яа-яЁё]");
    private static boolean blank(char c){return Character.isWhitespace(c)||Character.isSpaceChar(c);}

    // Inference48 already decodes one sentence at a time. Select its model
    // at the same boundary so that neighbouring dates and domain vocabulary
    // cannot reroute the other sentence. Leave protected spans intact.
    private static String paragraph(String text,String mode,Local local,Usage usage)
            throws InterruptedException,IOException {
        if(DIRECT.equals(mode)||GENERAL.equals(mode)||!HAS_BOUNDARY.matcher(text).find()
                ||text.indexOf(96)>=0||Inference48.LITERAL.matcher(text).find())
            return line(text,mode,local,usage);
        BreakIterator iterator=BreakIterator.getSentenceInstance(
                CYRILLIC.matcher(text).find()?Locale.forLanguageTag("ru"):Locale.ENGLISH);
        iterator.setText(text);
        int start=iterator.first();
        StringBuilder out=new StringBuilder();
        for(int end=iterator.next();end!=BreakIterator.DONE;end=iterator.next()){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            int left=start,right=end;
            while(left<right&&blank(text.charAt(left)))left++;
            while(right>left&&blank(text.charAt(right-1)))right--;
            if(end<text.length()&&(right==end||!Character.isUpperCase(text.codePointAt(end))
                    ||ABBREVIATION.matcher(text.substring(Math.max(start,right-12),right)).find()))continue;
            if(start==0&&end==text.length())return line(text,mode,local,usage);
            out.append(text,start,left);
            if(right>left)out.append(line(text.substring(left,right),mode,local,usage));
            out.append(text,right,end);
            if(out.length()>14000)throw new IllegalStateException();
            start=end;
        }
        return out.toString();
    }
    static String translate(String text,String mode,Local local,Usage usage)throws InterruptedException,IOException{
        // A code or a price in a neighboring line must not select the model for the entire document.
        int start=0;
        StringBuilder out=new StringBuilder();
        for(int i=0;i<=text.length();i++){
            if(i<text.length()&&text.charAt(i)!='\n'&&text.charAt(i)!='\r')continue;
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            out.append(paragraph(text.substring(start,i),mode,local,usage));
            if(i<text.length())out.append(text.charAt(i));
            if(out.length()>14000)throw new IllegalStateException();
            start=i+1;
        }
        return out.toString();
    }
}
