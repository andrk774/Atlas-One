package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Distinguish window orientation from motion and shelter from a cast shadow. */
final class Views414 {
    private Views414() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\\r\\n\\t@/#=<>\\[\\]{}\"“”«»‘\\x60]|ATX46[0-9]+ZX|[.?!].*\\p{L}|(?<!\\p{L})['’]|['’](?!\\p{L})");

    static String correct(String sourceTag, String targetTag, String text, String translated) {
        if (!"rus_Cyrl".equals(sourceTag) || !"eng_Latn".equals(targetTag) ||
                text.length() > 180 || translated.length() > 210 ||
                UNSAFE.matcher(text).find() || UNSAFE.matcher(translated).find()) return translated;
        String s = text.toLowerCase(Locale.ROOT);
        String t = translated.toLowerCase(Locale.ROOT).replace('’', '\'');
        if (t.length() != translated.length()) return translated;
        if (s.contains("окн")) return window(s, t, translated);
        if (s.contains("в тени") && t.contains("shadow")) return shade(s, t, translated);
        return translated;
    }

    private static final String PLACE_RU = "(?:во? |на )((?:внутренний )?двор|сад|парк|улицу|площадь|реку)";
    private static final String PLACE_EN = "(?:the |a |an )?((?:inner )?(?:yard|courtyard)|garden|park|street|square|river)";
    private static final Pattern VIEW = Pattern.compile(
            "(?<!\\p{L})(окно|окна) (?:(?:(?:в|на) )?(детской|кухне|кухни|спальне|спальни|гостиной|комнате|комнаты|кабинете|кабинета) )?" +
            "выход(?:ит|ят) " + PLACE_RU + "(?: (или|и) " + PLACE_RU + ")?(?=[,.!?]|$)");
    private static final Pattern MOTION = Pattern.compile(
            "(?<!\\p{L})(baby |child )?(windows?) (?:in (?:the |my |our |your |his |her |their )?" +
            "(?:kitchen|bedroom|living room|room|study|office|nursery|child(?:ren)?'s room) )?(?:that |which )?" +
            "(is coming|are coming|is going|are going|coming|going|comes?|goes|go)" +
            "(?: (?:out )?(?:of|into|to|onto|on|from) (" + PLACE_EN + "(?: (or|and) " + PLACE_EN + ")?)| out)(?=[,.!?]|$)");

    private static String destination(String noun) {
        switch (noun) {
            case "двор": return "yard";
            case "внутренний двор": return "inner courtyard";
            case "сад": return "garden";
            case "парк": return "park";
            case "улицу": return "street";
            case "площадь": return "square";
            case "реку": return "river";
            default: return "";
        }
    }

    private static boolean samePlace(String source, String target) {
        return target != null && target.replace("courtyard", "yard")
                .equals(destination(source).replace("courtyard", "yard"));
    }

    private static String window(String s, String t, String out) {
        Matcher view = VIEW.matcher(s), motion = MOTION.matcher(t);
        if (!view.find() || !motion.find()) return out;
        boolean plural = view.group(1).equals("окна");
        if (plural != motion.group(2).equals("windows")) return out;
        if (motion.group(5) != null && !samePlace(view.group(3), motion.group(5))) return out;
        if (view.group(4) != null) {
            String link = view.group(4).equals("или") ? "or" : "and";
            if (!link.equals(motion.group(6)) || !samePlace(view.group(5), motion.group(7))) return out;
        } else if (motion.group(6) != null) return out;

        String prefix = out.substring(0, motion.start(3));
        if (motion.group(1) != null) {
            if (!"детской".equals(view.group(2))) return out;
            prefix = out.substring(0, motion.start(1)) + (motion.start(1) == 0 ? "Nursery " : "nursery ") +
                    out.substring(motion.start(2), motion.start(3));
        }
        String verb = motion.group(3);
        String form = verb.startsWith("is ") || verb.endsWith("s") ? "faces" :
                verb.equals("coming") || verb.equals("going") ? "facing" : "face";
        // Preserve a question about which direction the addressee's windows face.
        if (plural && motion.group(1) == null && motion.start(3) == motion.end(2) + 1 &&
                t.substring(0, motion.start()).equals("do you have ") &&
                (s.startsWith("у вас ") || s.startsWith("у тебя ")) && view.group(4) != null) {
            prefix = "Do your " + out.substring(motion.start(2), motion.start(3));
            form = "face";
        }
        // Restore a dropped object only for bare "out".
        String object = motion.group(4) == null ? "the " + destination(view.group(3)) :
                out.substring(motion.start(4), motion.end());
        return prefix + form + " " + object + out.substring(motion.end());
    }

    private static final Pattern REST = Pattern.compile(
            "(?<!\\p{L})(?:сяд(?:ь|ьте|ем|у|ут|ет)|сел[аи]?|сид(?:им|ите|еть|ел[аи]?|ит|ят)|" +
            "посид(?:им|ите|еть|ел[аи]?)|отдохн(?:уть|ём|ем|и|ите)|отдых(?:ать|аем|ал[аи]?)) в тени(?=[,.!?]|$| и )");
    private static final Pattern SHADOW = Pattern.compile(
            "(?<!\\p{L})(?:sit|sat|sitting|rest|resting|rested)(?: down)? in the (shadows?)(?=[,.!?]|$| (?:and|so) | in the heat[.!?]?$)");
    private static final Pattern HEAT = Pattern.compile("(?<!\\p{L})(?:солнц|жар[чкаыуе]|зно[йяе]|пекл)");
    private static final Pattern HOT = Pattern.compile("(?<!\\p{L})(?:hot|heat|sun|sunshine|sunburned|sunburnt)(?!\\p{L})");
    private static final Pattern LEISURE = Pattern.compile(
            "(?:(?:я|мы|они|он|она|лучше|можно|давай|давайте) )?");
    private static final Pattern PASTIME = Pattern.compile(
            "(?: и (?:пил[аи]?|пьём|пьем|ели|читал[аи]?|болтали) [а-яё]+)?[.!?]?");

    private static final Pattern WEATHER_RU = Pattern.compile(
            "(?<!\\p{L})в тени(?=[,.!?]|$| (?:сегодня|вчера|завтра|всё ещё|слишком|очень|жарко|жарче|жарковато|было|будет|сейчас|уже)(?!\\p{L}))");
    private static final Pattern WEATHER_EN = Pattern.compile(
            "(?<!\\p{L})in the (shadows?)(?=[,.!?]|$| (?:today|yesterday|tomorrow|now|it|it's|is|was)\\b)");

    private static String shade(String s, String t, String out) {
        boolean hot = HEAT.matcher(s).find() && HOT.matcher(t).find();
        Matcher weather = WEATHER_EN.matcher(t);
        if (hot && WEATHER_RU.matcher(s).find() && weather.find() &&
                (t.startsWith("in the ") || t.startsWith("even in the ") || t.startsWith("it's ") || t.startsWith("it is ")))
            return out.substring(0, weather.start(1)) + "shade" + out.substring(weather.end(1));
        Matcher rest = REST.matcher(s), shadow = SHADOW.matcher(t);
        if (!rest.find() || !shadow.find()) return out;
        // Without a heat cue, limit the edit to plain descriptions of outdoor rest.
        if (!hot &&
                !(LEISURE.matcher(s.substring(0, rest.start())).matches() &&
                  PASTIME.matcher(s.substring(rest.end())).matches())) return out;
        String tail = out.substring(shadow.end(1));
        if (tail.startsWith(", it's ") || tail.startsWith(", it’s ") || tail.startsWith(", it is "))
            tail = ". I" + tail.substring(3);
        return out.substring(0, shadow.start(1)) + "shade" + tail;
    }
}
