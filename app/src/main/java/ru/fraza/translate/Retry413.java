package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Retry two ambiguous constructions in Russian with a more explicit verb.
 * Only an aligned second translation with an intact main clause can be used. */
final class Retry413 {
    private static final Pattern MOTION = Pattern.compile(
            "(?:[а-яё -]{1,64}, (?:как только |когда )?|(?:когда |как только )?)" +
            "(?:наш[а]? |этот |эта )?(поезд|автобус|трамвай|машина|автомобиль|электричка|такси) " +
            "(тронется)(?: с места)?([.?!]?)");
    private static final Pattern CONTACT = Pattern.compile(
            "(?:^| )(train|bus|tram|car|taxi) (?:touches|will touch|is touching)([.?!]?)$");
    private static final Pattern MOVES = Pattern.compile(
            "(?:starts? (?:moving|to move)|begins? (?:moving|to move)|pulls? away|departs?|sets? off)[.?!]?");
    private static final Pattern FIT = Pattern.compile(
            "(?:я )?хотел[а]? примерить (куртку|рубашку|платье|пальто|юбку|костюм|свитер|брюки|джинсы|туфли|ботинки), " +
            "но (?:моего размера не было|не было моего размера)([.!]?)");
    private static final Pattern STOCK = Pattern.compile(
            "(i wanted to try (?:on )?)(?:(?:my|a|the|this|these|some) )?([a-z]+)( on)?, but (.+)");
    private static final Pattern LOST = Pattern.compile(
            "(?:i|we|the store) (?:wasn't|weren't|was not|were not) my size[.!]?");
    private static final Pattern AVAILABLE = Pattern.compile(
            "(?:they (?:didn't|did not) have my size|my size wasn't available|there was none in my size)[.!]?");
    private static String lower(String value) {
        return value.toLowerCase(Locale.ROOT).replace('’', '\'');
    }

    final String normalized;
    private final String prefix;
    private final String item;

    private Retry413(String normalized, String prefix, String item) {
        this.normalized=normalized;
        this.prefix=prefix;
        this.item=item;
    }

    static Retry413 plan(String source, String first) {
        if (source.length()>145 || first.length()>180 || source.indexOf(' ')<0) return null;
        String s=lower(source), t=lower(first);
        if (s.length()!=source.length() || t.length()!=first.length()) return null;
        if (s.contains("тронется") && !s.contains(" не ")) {
            Matcher src=MOTION.matcher(s), dst=CONTACT.matcher(t);
            if (!src.matches() || !dst.find() || !matches(src.group(1),dst.group(1))) return null;
            return new Retry413(source.substring(0,src.start(2))+"начнёт движение"+src.group(3),
                    t.substring(0,dst.end(1))+" ", null);
        }
        if (!s.contains("примерить")) return null;
        Matcher src=FIT.matcher(s), dst=STOCK.matcher(t);
        if (!src.matches() || !dst.matches() || !LOST.matcher(dst.group(4)).matches()
                || !matches(src.group(1),dst.group(2))) return null;
        return new Retry413(source.substring(0,src.end(1))+", но у них не было моего размера"+src.group(2),
                dst.group(1), dst.group(2));
    }

    String select(String candidate, String first) {
        if (candidate.length()>180) return first;
        String t=lower(candidate);
        if (candidate.length()!=t.length() || !t.startsWith(prefix)) return first;
        if (item==null) return MOVES.matcher(t.substring(prefix.length())).matches() ? candidate : first;
        Matcher dst=STOCK.matcher(t);
        if (!dst.matches() || !item.equals(dst.group(2)) || !AVAILABLE.matcher(dst.group(4)).matches())
            return first;
        // The original has no possessive on the item. Only the size is mine.
        if (t.startsWith("my ",dst.end(1)))
            return candidate.substring(0,dst.end(1))+"the "+candidate.substring(dst.start(2));
        return candidate;
    }

    private static boolean matches(String source,String target) {
        switch(source) {
            case "поезд": case "электричка": return target.equals("train");
            case "автобус": return target.equals("bus");
            case "трамвай": return target.equals("tram");
            case "автомобиль": case "машина": return target.equals("car");
            case "такси": return target.equals("taxi");
            case "куртку": return target.equals("jacket");
            case "рубашку": return target.equals("shirt");
            case "платье": return target.equals("dress");
            case "пальто": return target.equals("coat");
            case "юбку": return target.equals("skirt");
            case "костюм": return target.equals("suit");
            case "свитер": return target.equals("sweater");
            case "брюки": return target.equals("trousers") || target.equals("pants");
            case "джинсы": return target.equals("jeans");
            case "туфли": return target.equals("shoes");
            case "ботинки": return target.equals("boots");
            default: return false;
        }
    }
}
