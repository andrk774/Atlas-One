package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Restore explicit walk-in conditions and fix English verb agreement.
 * Only edit simple aligned clauses. Leave quoted speech and existing qualifications alone. */
final class English413 {
    private English413() {}

    private static final Pattern WALK_IN = Pattern.compile(
            "можно (?:ли )?(у вас )?(?:(?:сегодня|завтра) )?" +
            "(подстричься|постричься|прийти|зайти|попасть к врачу|попасть к стоматологу)" +
            "(?: у вас)?(?: сегодня| завтра)? без (?:предварительной )?записи *\\?");
    private static final Pattern SERVICE = Pattern.compile(
            "(?:can|could|may) (?:i|we) (get (?:a haircut|my hair cut)|have (?:a haircut|my hair cut)|" +
            "come(?: in| by)?|stop by|see (?:a|the) (?:doctor|dentist))" +
            "(?: here)?(?: today| tomorrow)? *\\?");
    private static final Pattern FRUIT = Pattern.compile(
            "(?:apples|pears|plums|peaches|cherries|grapes|berries|tomatoes|oranges|bananas|lemons|strawberries|fruits) (are )ripen(?= |[.!?]|$)");
    private static final Pattern PLURAL = Pattern.compile(
            "(?:^|[.!,] )there('s| is) (?:fewer|more) (?:cars|people|buses|trains|shops|trees|children|bikes|tourists|trucks)(?=[.!?]|$)");

    static String correct(String src,String dst,String text,String out) {
        if (!"rus_Cyrl".equals(src) || !"eng_Latn".equals(dst) || text.length()>144 || out.length()>180)
            return out;
        String s=text.trim().toLowerCase(Locale.ROOT);
        String t=out.toLowerCase(Locale.ROOT).replace('’','\'');
        if (t.length()!=out.length() || s.contains("«") || s.contains("\"") || t.contains("\"")) return out;
        if (s.contains("записи") && !t.contains("appointment")) {
            Matcher a=WALK_IN.matcher(s), b=SERVICE.matcher(t);
            if (a.matches() && b.matches()) {
                String verb=a.group(2), action=b.group(1);
                boolean hair=verb.endsWith("стричься");
                if (hair!=action.contains("hair") || verb.endsWith("врачу")!=action.endsWith("doctor")
                        || verb.endsWith("стоматологу")!=action.endsWith("dentist")) return out;
                String place=(a.group(1)!=null || s.contains(" у вас ")) && !t.contains(" here") ? " here" : "";
                String rest=out.substring(b.end(1),out.length()-1).trim();
                return out.substring(0,b.end(1))+place+(rest.isEmpty() ? "" : " "+rest)
                        +" without an appointment?";
            }
        }
        if (s.contains("созревают") || s.contains("поспевают")) {
            Matcher m=FRUIT.matcher(t);
            if (m.find() && (m.start()==0 || t.charAt(m.start()-1)==' '))
                return out.substring(0,m.start(1))+out.substring(m.end(1));
        }
        if (s.contains("там меньше ") || s.contains("там больше ") || s.contains("здесь меньше ")
                || s.contains("здесь больше ")) {
            Matcher m=PLURAL.matcher(t);
            if (m.find()) {
                int at=m.start(1);
                String prefix=out.substring(0,at);
                if (prefix.endsWith(", there") && (t.startsWith("let's ") || t.startsWith("let us ")))
                    prefix=prefix.substring(0,prefix.length()-7)+". There";
                return prefix+" are"+out.substring(m.end(1));
            }
        }
        return out;
    }
}
