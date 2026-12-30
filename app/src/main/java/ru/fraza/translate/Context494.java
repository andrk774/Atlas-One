package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Disambiguate a translated term only when source context and a known wrong sense both match. */
final class Context494 {
    private Context494() {}
    private static Pattern term(String s) {
        return Pattern.compile("(?iu)(?<![\\p{L}\\p{M}\\p{N}_])(?:"+s+")(?![\\p{L}\\p{M}\\p{N}_])");
    }
    private static final Pattern BANK=term("банк(?:а|е|ом|у|и|ов)?|банковск\\p{L}+|денежн\\p{L}+|межбанк\\p{L}*|плат[её]ж\\p{L}*|со сч[её]та|на сч[её]т");
    private static final Pattern TRANSFER=term("перевод(?:а|е|ом|у)?");
    private static final Pattern LANGUAGE=term("текст\\p{L}*|стать\\p{L}*|переводчик\\p{L}*|язык\\p{L}*|письм\\p{L}*|документ\\p{L}*|договор\\p{L}*|инструкци\\p{L}*|английск\\p{L}*|русск\\p{L}*|книг\\p{L}*|речи|техническ\\p{L}*|справк\\p{L}*|сайт\\p{L}*");
    private static final Pattern FINANCE=term("комисси\\p{L}*|денег|деньги|денежн\\p{L}+|банковск\\p{L}+|средств\\p{L}*|сч[её]т\\p{L}*|рубл\\p{L}*|валют\\p{L}*|плат[её]ж\\p{L}*");
    private static final Pattern WATER=term("родник(?:а|е|ом|у)?");
    private static final Pattern FOUNTAIN=term("фонтан\\p{L}*");
    private static final Pattern RU_SPACE=term("(?:нажм(?:и|ите)|нажать|нажимай(?:те)?|удерживай(?:те)?|отпусти(?:те)?) (?:на )?(?:клавишу )?пробел");
    private static final Pattern GAP=term("((?:press|hit|hold|release|tap)(?: down)? )(?:(?:on )?(?:the |a )?)(?:gap|blank|space|interval)(?: key)?(?! bar)");
    private static final Pattern PAUSE_MEDIA=term("приостановить (?:видео|музыку|фильм|воспроизведение)|поставить (?:видео|фильм) на паузу");
    private static final Pattern STOP_MEDIA=term("to stop (the )?(video|music|movie|playback)");
    private static final Pattern FORK=term("на развилке|у развилки");
    private static final Pattern TURN=term("(on|at) (?:the |a )?turn");
    private static final Pattern EN_SPACE=term("(?:press|hold|tap|hit|release) (?:down )?(?:the )?space ?bar");
    private static final Pattern STRIP=term("((?:нажм(?:и|ите)|нажать|удерживай(?:те)?|отпусти(?:те)?) )(?:на )?(?:полосу|полоску|пробельную панель|панель пробела|интервал|пробел)");
    private static final Pattern VIDEO_PAUSE=term("пробел для паузы (видео|музыки|фильма|воспроизведения)");
    private static final Pattern LAUNDRY=term("washing powder|laundry (?:detergent|powder)|detergent powder");
    private static final Pattern ASH=term("ash(?:es)?|dust|remains|other powder|gunpowder");
    private static final Pattern DUST=term("прах(а|у|ом|е)?");
    private static final Pattern SIDE=term("(?:keep|stay|bear) (?:to )?(?:the )?(right|left) (?:at|by) (?:a|the) fork");
    private static final Pattern CUTLERY=term("(держись|держитесь)(?: (?:прямо|справа|слева|правее|левее|вправо|влево))? (?:у|на|возле) (?:вилки|вилке|развилке|развилки)");
    private static final Pattern VOLUME=term("(?:turn (?:the )?volume down|turn down (?:the )?volume|lower (?:the )?volume)( a little| a bit| slightly)?");
    private static final Pattern MUTE=term("снимай(?:те)? звук|сними(?:те)? звук|выключи(?:те)? звук|отключи(?:те)? звук");
    private static final Pattern ALREADY_SOFT=term("немного|слегка|чуть|чуть-чуть");
    private static final Pattern TRANSLATION=term("translation");
    private static final Pattern JET=term("fountain");
    private static String one(String output,Pattern pattern,String to) {
        Matcher m=pattern.matcher(output);
        if(!m.find())return output;
        int start=m.start(),end=m.end();
        if(m.find())return output;
        if(Character.isUpperCase(output.charAt(start)))to=to.substring(0,1).toUpperCase(Locale.ROOT)+to.substring(1);
        return output.substring(0,start)+to+output.substring(end);
    }
    private static boolean once(Pattern pattern,String s){
        Matcher m=pattern.matcher(s);
        return m.find()&&!m.find();
    }
    static String english(String source,String target){
        if(once(TRANSFER,source)&&BANK.matcher(source).find()&&FINANCE.matcher(source).find()
                &&!LANGUAGE.matcher(source).find())target=one(target,TRANSLATION,"transfer");
        if(once(WATER,source)&&!FOUNTAIN.matcher(source).find())target=one(target,JET,"spring");
        if(once(RU_SPACE,source)&&once(GAP,target)){
            target=GAP.matcher(target).replaceFirst("$1the space bar");
            if(PAUSE_MEDIA.matcher(source).find())target=STOP_MEDIA.matcher(target).replaceFirst("to pause $1$2");
        }
        if(once(FORK,source)&&!source.contains("поворот")&&!source.contains("очеред"))target=one(target,TURN,"at the fork");
        return target;
    }
    static String russian(String source,String target){
        if(once(EN_SPACE,source)&&once(STRIP,target)){
            target=STRIP.matcher(target).replaceFirst("$1пробел");
            Matcher pause=VIDEO_PAUSE.matcher(target);
            if(source.contains("to pause")&&pause.find()){
                String media=pause.group(1);
                if(media.equals("музыки"))media="музыку";
                else if(media.equals("фильма"))media="фильм";
                else if(media.equals("воспроизведения"))media="воспроизведение";
                target=pause.replaceFirst("пробел, чтобы приостановить "+media);
            }
        }
        if(once(LAUNDRY,source)&&!ASH.matcher(source).find()&&once(DUST,target)){
            Matcher dust=DUST.matcher(target);dust.find();String suffix=dust.group(1);
            String adj="стиральный порошок";
            if(suffix!=null)switch(suffix){
                case "а":adj="стирального порошка";break;
                case "у":adj="стиральному порошку";break;
                case "е":adj="стиральном порошке";break;
                case "ом":adj="стиральным порошком";break;
            }
            target=one(target,DUST,adj);
        }
        Matcher side=SIDE.matcher(source);
        if(side.find()&&once(SIDE,source)&&once(CUTLERY,target)){
            String direction=side.group(1).equalsIgnoreCase("right")?"правее":"левее";
            target=CUTLERY.matcher(target).replaceFirst("$1 "+direction+" на развилке");
        }
        Matcher volume=VOLUME.matcher(source);
        if(volume.find()&&once(VOLUME,source)&&once(MUTE,target)
                &&!source.contains("mute")&&!source.contains("turn off")&&!source.contains("zero")){
            boolean little=volume.group(1)!=null&&!ALREADY_SOFT.matcher(target).find();
            target=one(target,MUTE,(little?"немного ":"")+"убавьте громкость");
        }
        return target;
    }
}
