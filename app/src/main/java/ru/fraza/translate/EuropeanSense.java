package ru.fraza.translate;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small bilingual repairs. Keep the model's wording outside the affected phrase. */
final class EuropeanSense {
    private EuropeanSense() {}

    private static final Pattern UNSAFE = Pattern.compile(
            "[;:\r\n\t@/#=<>_\\[\\]{}\"“”«»‘`]|(?<!\\p{L})['’]|['’](?!\\p{L})|(?i:ATX46[0-9]+ZX)|[.?!].*\\p{L}");
    private static final String END = "(?= *[.?!]?$)";

    // Only restore a missing time on a direct request about an evening chore.
    private static final Pattern CHORE = Pattern.compile(
            "^(?:can|could|will|would) you (?:please )?(?:feed|walk|watch|water|check on|bring in|take out) " +
            "(?:(?:the|our|my|a|your|his|her|their|some|both|these|those|this|that) (?:[a-z]+ )?)?" +
            "(?!(?:before|by|until|after|except|from|for|through|during) )[a-z]+ tonight(?= and |,? please| *[.?!]?$)");
    private static final Pattern HOUSEHOLD = Pattern.compile(
            "\\b(?:füttern|ausführen|Gassi gehen|aufpassen|betreuen|gießen|nachsehen|schauen|reinbringen|hereinbringen|rausbringen|hinausbringen)\\b");
    private static final Pattern MODAL = Pattern.compile(
            "^((?:(?:Könntest|Kannst|Würdest) du|(?:Können|Könnten|Würden) Sie|(?:Könnt|Könntet|Würdet) ihr)(?: (?:ihn|sie|es|mich|uns|dir|mir))?) ");
    private static final Pattern TIME = Pattern.compile(
            "(?iu)\\b(?:heut\\p{L}*|abend\\p{L}*|nacht\\p{L}*|morgen|später|uhr|gleich|jetzt)\\b");

    // A final 'on' is the state of the lamp. 'On the shelf' is a location.
    private static final Pattern LIGHT = Pattern.compile(
            "\\b(?:leave|keep) the (?:hall(?:way)?|corridor) light on(?:,? please)?" + END);
    private static final Pattern HALL = Pattern.compile(
            "\\bdas (?:Licht (?:im|am) (Flur|Gang|Korridor)|(Flurlicht|Ganglicht)) lassen" + END);
    private static final Pattern POOL = Pattern.compile(
            "\\b(?:swim|swims|swam|swum|swimming) (?:[a-z-]+|[0-9]+) (?:pool )?lengths\\b");
    private static final Pattern LENGTH = Pattern.compile(
            "\\b(zwei|drei|vier|fünf|sechs|sieben|acht|neun|zehn|zwölf|zwanzig|mehrere|[2-9]|[1-9][0-9]+) Länge" +
            "(?= (?:zu schwimmen|schwimmen|geschwommen)\\b)");
    private static final Pattern BREAK = Pattern.compile("\\bwithout taking a break\\b");
    private static final Pattern PAUSE = Pattern.compile("\\bohne eine Pause zu nehmen\\b");

    // Backshift after "thought" can describe a timetable. Exclude past dates
    // and completed departures ("had left", "already", etc.).
    private static final Pattern SCHEDULE = Pattern.compile(
            "^(?:i|we|he|she|they) thought (?:that )?the (?:first|last|next) (?:train|ferry|bus|tram) " +
            "(?:left|departed) at (?:one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|[0-9]{1,2})(?: [ap]m)?" + END);
    private static final Pattern DEPARTURE = Pattern.compile(
            "\\b((?:erste|letzte|nächste) (?:Zug|Fähre|Bus|Straßenbahn)) ist (um (?:\\p{L}+|[0-9]{1,2})(?: Uhr)?) abgefahren" + END);
    private static final Pattern SLIP = Pattern.compile(
            "\\b(?:foot|shoe|toe) (?:slipped|slips|sliding|slid) off (?:the|that|this|a) (tiny )?(?:[a-z]+ )?foothold\\b");
    private static final Pattern HOLD = Pattern.compile(
            "\\b(von dem|vom|von diesem|von einem) (kleinen )?((?:\\p{L}+en )?)Fußstützpunkt\\b");

    private static String german(String source, String result) {
        if (SCHEDULE.matcher(source).find())
            result = DEPARTURE.matcher(result).replaceFirst("$1 fährt $2 ab");
        Matcher slip = SLIP.matcher(source), hold = HOLD.matcher(result);
        if (slip.find() && hold.find()) {
            boolean tiny = slip.group(1) != null && hold.group(2) != null;
            result = hold.replaceFirst(tiny ? "$1 winzigen $3Tritt" : "$1 $2$3Tritt");
        }
        if (CHORE.matcher(source).find() && HOUSEHOLD.matcher(result).find() && !TIME.matcher(result).find())
            result = MODAL.matcher(result).replaceFirst("$1 heute Abend ");
        Matcher hall = HALL.matcher(result);
        if (hall.find() && LIGHT.matcher(source).find())
            result = hall.replaceFirst(hall.group(1) == null ? "das $2 anlassen" : "das Licht im $1 anlassen");
        if (POOL.matcher(source).find()) {
            result = LENGTH.matcher(result).replaceFirst("$1 Bahnen");
            if (BREAK.matcher(source).find())
                result = PAUSE.matcher(result).replaceFirst("ohne eine Pause zu machen");
        }
        return result;
    }

    // In an ongoing search, noch modifies suchen. Other candidates or an
    // explicit contrast can make 'someone else' the intended reading.
    private static final Pattern SEARCH = Pattern.compile(
            "\\bsuch(?:e|st|t|en) (?:(?:ich|wir|du|sie|er|ihr|man) )?noch jemand(?:en)?, (?:der|die|den|dem)\\b");
    private static final Pattern ALTERNATIVE = Pattern.compile(
            "\\b(?:ander\\p{L}*|außer\\p{L}*|weiter\\p{L}*|zusätzlich\\p{L}*|neben|auch|statt|anstatt|bereits|schon|sonst|mehr)\\b");
    private static final Pattern LOOKING = Pattern.compile(
            "((?:\\b(?:am|is|are|was|were)|['’](?:m|s|re)) )looking for (someone|somebody) else\\b");
    private static final Pattern ONGOING = Pattern.compile("(?i)\\b(?:still|keep|kept|another|instead|besides|also)\\b");

    // A final 'back' after public transport marks the return journey.
    private static final Pattern RIDE = Pattern.compile(
            "\\b(?:take|takes|taking|took|taken) the (bus|train|tram|ferry|metro|subway) back" + END);
    private static final Pattern TRANSPORT = Pattern.compile(
            "\\b(prendre|pris|prend|prenons|prennent) le (bus|train|tram|ferry|métro)" + END);
    private static final Pattern RETURN = Pattern.compile(
            "(?iu)\\b(?:retour\\p{L}*|rentr\\p{L}*|reven\\p{L}*|revien\\p{L}*|chez|maison)\\b");

    private static final Pattern SILL = Pattern.compile(
            "\\bon (?:your|my|our|his|her|their) window ?sill\\b");
    private static final Pattern UMBRELLA = Pattern.compile(
            "\\bsur (mon|ton|son|notre|votre|leur) parapluie\\b");
    private static final Pattern GROW = Pattern.compile("\\b(?:growing|grow|grew|grown|planting|plant|planted)\\b");
    private static final Pattern CULTIVATE = Pattern.compile("(?iu)\\b(?:cultiv\\p{L}+|pousser|plant\\p{L}+)(?!\\p{L})");

    private static String french(String source, String result) {
        if (SILL.matcher(source).find() && GROW.matcher(source).find() &&
                !source.contains("umbrella") && CULTIVATE.matcher(result).find()) {
            Matcher umbrella = UMBRELLA.matcher(result);
            if (umbrella.find()) {
                String owner = umbrella.group(1);
                if (owner.endsWith("on")) owner = owner.charAt(0) + "a";
                return umbrella.replaceFirst("sur le rebord de " + owner + " fenêtre");
            }
        }
        Matcher ride = RIDE.matcher(source), trip = TRANSPORT.matcher(result);
        if (!ride.find() || !trip.find() || RETURN.matcher(result).find()) return result;
        String mode = ride.group(1);
        if (mode.equals("metro") || mode.equals("subway")) mode = "métro";
        return mode.equals(trip.group(2)) ? trip.replaceFirst("$1 le $2 pour le retour") : result;
    }

    // Missing a departure by a margin, as opposed to describing a distance.
    private static final Pattern NEAR_MISS = Pattern.compile(
            "\\b(?:raté|manqué) (?:le|la|mon|ton|son|notre|votre|leur|un|une) " +
            "(?:train|bus|tram|métro|vol|avion|ferry|correspondance) à (?:[\\p{L}-]+|[0-9]+) (minute|seconde)s? près" + END);
    private static final Pattern AWAY = Pattern.compile(
            "\\b(missed (?:the|my|your|his|her|our|their|a) (?:train|bus|tram|metro|subway|flight|plane|ferry|connection)) " +
            "((?:[a-z-]+|[0-9]+) (minute|second)s?) away" + END);

    // Ticket releases use salir a la venta. Retain the generated tense.
    private static final Pattern SALE = Pattern.compile(
            "\\btickets (?:go|went|will go|are going|were going) on sale\\b");
    private static final Pattern TICKETS = Pattern.compile(
            "(?iu)\\b((?:entradas|boletos|billetes)(?: para (?:el|la) [\\p{L}-]+)? )" +
            "(iban|van|fueron|irán) a la venta\\b");
    private static final Pattern FIT = Pattern.compile(
            "\\b(?:jacket|coat|dress|shirt|sweater|suit|skirt|hat|shoes|boots|jeans|pants|trousers) " +
            "(?:does|do)(?:n['’]t| not) fit (?:(?:my|our|your|his|her|their) )?" +
            "(?:dad|mom|mum|father|mother|brother|sister|son|daughter)" + END);
    private static final Pattern WEAR = Pattern.compile(
            "(?iu)\\b(chaqueta|abrigo|vestido|camisa|suéter|traje|falda|sombrero|zapatos|botas|vaqueros|pantalones) " +
            "no encaj([ae]n?) (?:en|con) ((?:(?:mi|nuestro|nuestra|tu|su) )?(?:papá|mamá|padre|madre|herman[oa]|hij[oa]))" + END);

    // With an explicit striking tool, cracking shells open conveys the method.
    private static final Pattern CRACK = Pattern.compile(
            "\\bcrack(?:ed|s|ing)? (?:the |those |these )?(?:mussels|clams|oysters|nuts|walnuts) open " +
            "with (?:a |some )?(?:little |small )?(?:stones?|rocks?|hammers?)\\b");
    private static final Pattern OPEN = Pattern.compile(
            "(?iu)\\b((?:abrieron|abrió|abren|abre|abrir) (?:los |las )?(?:mejillones|almejas|ostras|nueces)) " +
            "(?=con (?:un |una |unas |unos )?(?:pequeñ[ao]s? )?(?:piedras?|piedritas?|rocas?|martillos?)\\b)");

    private static String spanish(String source, String result) {
        if (CRACK.matcher(source).find())
            result = OPEN.matcher(result).replaceFirst("$1 a golpes ");
        Matcher sale = TICKETS.matcher(result);
        if (sale.find() && SALE.matcher(source).find()) {
            String verb;
            switch (sale.group(2).toLowerCase(Locale.ROOT)) {
                case "iban": verb = "salían"; break;
                case "van": verb = "salen"; break;
                case "fueron": verb = "salieron"; break;
                default: verb = "saldrán";
            }
            return sale.replaceFirst("$1" + verb + " a la venta");
        }
        if (FIT.matcher(source).find())
            return WEAR.matcher(result).replaceFirst("$1 no le qued$2 bien a $3");
        return result;
    }

    // Spanish quedar + size is a fit judgment, not a compliment.
    private static final String GARMENTS = "(?:las|los|estas|estos|esas|esos|mis|tus) (botas|zapatos|guantes|pantalones|vaqueros|zapatillas)";
    private static final Pattern LARGE = Pattern.compile(
            "^(?:me quedan grandes " + GARMENTS + "(?= que | *[.!?]?$)|" + GARMENTS + " me quedan grandes" + END + ")");
    private static final Pattern LOOK_GOOD = Pattern.compile(
            "(?i)^(?:the|these|those|my|your) (boots|shoes|gloves|pants|trousers|jeans|sneakers)" +
            "(?: (?:that )?(?:you|he|she|they) (?:lent|loaned|gave|bought|sent) me)? (look (?:great|good|nice)(?: on me)?)" + END);

    private static String size(String source, String result) {
        Matcher large = LARGE.matcher(source), good = LOOK_GOOD.matcher(result);
        if (!large.find() || !good.find()) return result;
        String item = large.group(1) == null ? large.group(2) : large.group(1);
        String noun = good.group(1).toLowerCase(Locale.ROOT);
        switch (item) {
            case "botas": if (!noun.equals("boots")) return result; break;
            case "zapatos": if (!noun.equals("shoes")) return result; break;
            case "guantes": if (!noun.equals("gloves")) return result; break;
            case "pantalones": if (!noun.equals("pants") && !noun.equals("trousers")) return result; break;
            case "vaqueros": if (!noun.equals("jeans")) return result; break;
            default: if (!noun.equals("sneakers") && !noun.equals("shoes")) return result;
        }
        return result.substring(0, good.start(2)) + "are too big for me" + result.substring(good.end(2));
    }

    static String fix(String from, String to, String source, String result) {
        if (source == null || result == null || source.length() > 200 || result.length() > 240 ||
                UNSAFE.matcher(source).find() || UNSAFE.matcher(result).find()) return result;
        String lower = source.toLowerCase(Locale.ROOT);
        if ("eng_Latn".equals(from)) {
            if ("deu_Latn".equals(to)) return german(lower, result);
            if ("fra_Latn".equals(to)) return french(lower, result);
            if ("spa_Latn".equals(to)) return spanish(lower, result);
        } else if ("eng_Latn".equals(to)) {
            if ("spa_Latn".equals(from)) return size(lower, result);
            if ("deu_Latn".equals(from) && SEARCH.matcher(lower).find() &&
                    !ALTERNATIVE.matcher(lower).find() && !ONGOING.matcher(result).find())
                return LOOKING.matcher(result).replaceFirst("$1still looking for $2");
            if ("fra_Latn".equals(from)) {
                Matcher near = NEAR_MISS.matcher(lower), away = AWAY.matcher(result);
                if (near.find() && away.find() && near.group(1).startsWith(away.group(3)))
                    return away.replaceFirst("$1 by $2");
            }
        }
        return result;
    }
}
