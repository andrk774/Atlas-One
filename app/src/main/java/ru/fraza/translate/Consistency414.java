package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Food viscosity, distinct from physical dimensions of a layer or container. */
final class Consistency414 {
    private Consistency414() {}
    private static final Pattern SOURCE = Pattern.compile(
            "\\b(milkshake|soup|sauce|porridge|gravy|cream|batter|dough|yogh?urt|broth|stew|puree|purée|smoothie|syrup|jam|honey|milk|pudding|paste|ketchup|mayonnaise|custard|juice|coffee|tea)" +
            "(?: is| was|['’]s| seems| looks| gets| got| has become| becomes) (?:not )?(?:(?:a little|a bit|too|so|very|really|quite|much|too much) )?thick(er)?\\b");
    private static final Pattern TARGET = Pattern.compile(
            "(?<![\\p{L}\\p{N}_])(суп|соус|каша|молочный коктейль|подливка|подлива|крем|тесто|йогурт|бульон|рагу|пюре|смузи|сироп|джем|м[её]д|молоко|пудинг|паста|кетчуп|майонез|сок|кофе|чай|аккумулятор)" +
            "(?: (?:был[ао]?|выглядит|кажется|стал[ао]?|становится))? (?:не )?(?:(?:слишком|довольно|очень|немного|такой|такая|такое|чуть|намного|гораздо) )?" +
            "(толст(?:ый|ая|ое|ым|ой)|толще)(?![\\p{L}\\p{N}_])");
    private static final Pattern RECIPE = Pattern.compile("\\b(?:add|pour|mix|stir)\\b.+\\b(?:water|milk|flour|oil|buttermilk)\\b");
    private static final Pattern PHYSICAL = Pattern.compile("\\b(?:layer|slice|crust|roll(?:ed)?|mm|inches|centimeters|cm|sheets?|walls?|coating)\\b");
    private static final Pattern STIR = Pattern.compile(", stir in (some |a little )?(broth|stock|water|milk|cream)[.!]?$");
    private static final Pattern SMEAR = Pattern.compile(", (?:по|на)?мажьте (бульон|воду|молоко|сливки)([.!]?)$");

    private static String recipeTail(String s,String tail) {
        Matcher liquid=STIR.matcher(s);
        Matcher action=SMEAR.matcher(tail);
        if (!liquid.find() || !action.matches()) return tail;
        String acc,gen;
        switch (liquid.group(2)) {
            case "broth": case "stock": acc="бульон"; gen="бульона"; break;
            case "water": acc="воду"; gen="воды"; break;
            case "milk": acc="молоко"; gen="молока"; break;
            case "cream": acc="сливки"; gen="сливок"; break;
            default: return tail;
        }
        if (!action.group(1).equals(acc)) return tail;
        return ", добавьте "+(liquid.group(1)==null?acc:"немного "+gen)+" и перемешайте"+action.group(2);
    }
    private static String noun(String term) {
        switch(term){
            case "milkshake":return "молочный коктейль";
            case "soup":return "суп";
            case "sauce":return "соус";
            case "porridge":return "каша";
            case "gravy":return "подлива";
            case "cream":case "custard":return "крем";
            case "batter":case "dough":return "тесто";
            case "yoghurt":case "yogurt":return "йогурт";
            case "broth":return "бульон";
            case "stew":return "рагу";
            case "purée":case "puree":return "пюре";
            case "smoothie":return "смузи";
            case "syrup":return "сироп";
            case "jam":return "джем";
            case "honey":return "мед";
            case "milk":return "молоко";
            case "pudding":return "пудинг";
            case "paste":return "паста";
            case "ketchup":return "кетчуп";
            case "mayonnaise":return "майонез";
            case "juice":return "сок";
            case "coffee":return "кофе";
            case "tea":return "чай";
            default:return "";
        }
    }
    static String correct(String source,String target,String text,String out) {
        if (!"eng_Latn".equals(source) || !"rus_Cyrl".equals(target) || text.length()>220 || out.length()>240)
            return out;
        String s=text.toLowerCase(Locale.ROOT), t=out.toLowerCase(Locale.ROOT).replace('ё','е');
        if (!s.contains("thick") || !t.contains("тол") || t.length()!=out.length() || PHYSICAL.matcher(s).find()) return out;
        Matcher a=SOURCE.matcher(s),b=TARGET.matcher(t);
        if (!a.find() || !b.find()) return out;
        String src=a.group(1), word=b.group(1), adjective=b.group(2);
        boolean comparative=adjective.equals("толще");
        if ((a.group(2)!=null)!=comparative) return out;
        int start=b.start(1), end=b.end(1), adjStart=b.start(2), adjEnd=b.end(2);
        if (a.find() || b.find()) return out;
        boolean batter=src.equals("batter") && word.equals("аккумулятор") && RECIPE.matcher(s).find()
                && (start==0 || t.substring(0,start).endsWith("если "))
                && t.substring(end,adjStart).matches(" (?:слишком )?");
        if (!batter && !word.equals(noun(src)) && !(src.equals("gravy") && word.equals("подливка"))) return out;
        if (src.equals("dough") && !RECIPE.matcher(s).find()) return out;
        String fixed=comparative?"гуще":batter?"густое":adjective.equals("толстый")?"густой":"густ"+adjective.substring(5);
        String before=out.substring(0,adjStart);
        if (batter) before=out.substring(0,start)+(Character.isUpperCase(out.charAt(start))?"Тесто":"тесто")+out.substring(end,adjStart);
        return before+fixed+recipeTail(s,out.substring(adjEnd));
    }
}
