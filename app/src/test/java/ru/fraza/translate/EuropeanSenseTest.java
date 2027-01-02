package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class EuropeanSenseTest {
    private static final String EN = "eng_Latn", DE = "deu_Latn", FR = "fra_Latn", ES = "spa_Latn";

    private static void check(String from, String to, String source, String raw, String expected) {
        String fixed = EuropeanSense.fix(from, to, source, raw);
        assertEquals(expected, fixed);
        assertEquals(fixed, EuropeanSense.fix(from, to, source, fixed));
    }

    private static void same(String from, String to, String source, String raw) {
        check(from, to, source, raw, raw);
    }

    @Test public void eveningAndLampAreIndependent() {
        check(EN, DE, "Can you walk our dog tonight and keep the hallway light on?",
                "Kannst du unseren Hund ausführen und das Licht am Flur lassen?",
                "Kannst du heute Abend unseren Hund ausführen und das Licht im Flur anlassen?");
        check(EN, DE, "Could you please water my plants tonight?",
                "Könnten Sie bitte meine Pflanzen gießen?", "Könnten Sie heute Abend bitte meine Pflanzen gießen?");
        check(EN, DE, "Can you leave the hall light on?",
                "Kannst du das Flurlicht lassen?", "Kannst du das Flurlicht anlassen?");
        check(EN, DE, "Could you feed him tonight?", "Könnten Sie ihn füttern?", "Könnten Sie ihn heute Abend füttern?");
        same(EN, DE, "Can you feed our dog before tonight?", "Kannst du unseren Hund füttern?");
        same(EN, DE, "Can you watch the game tonight?", "Kannst du dir das Spiel ansehen?");
        same(EN, DE, "Can you feed our dog tonight?", "Kannst du unseren Hund heute Abend füttern?");
        same(EN, DE, "Can you leave the hall light on the shelf?", "Kannst du das Licht im Flur lassen?");
        same(EN, DE, "Can you feed our dog tomorrow?", "Kannst du unseren Hund füttern?");
    }

    @Test public void poolLengths() {
        check(EN, DE, "We can swim four lengths without taking a break.",
                "Wir können vier Länge schwimmen, ohne eine Pause zu nehmen.",
                "Wir können vier Bahnen schwimmen, ohne eine Pause zu machen.");
        check(EN, DE, "Anna swam 30 lengths.", "Anna ist 30 Länge geschwommen.", "Anna ist 30 Bahnen geschwommen.");
        same(EN, DE, "Anna swam one length.", "Anna ist eine Länge geschwommen.");
        same(EN, DE, "We measured three lengths of rope.", "Wir haben drei Längen Seil gemessen.");
        same(EN, DE, "We can swim four lengths.", "Wir können vier Bahnen schwimmen.");
    }

    @Test public void searchContinues() {
        check(DE, EN, "Ich suche noch jemanden, der Englisch spricht.",
                "I’m looking for somebody else who speaks English.", "I’m still looking for somebody who speaks English.");
        check(DE, EN, "Für den Verein suchen wir noch jemanden, der uns hilft.",
                "We're looking for someone else to help us.", "We're still looking for someone to help us.");
        same(DE, EN, "Wir suchen noch jemanden anderen, der mitkommt.", "We're looking for someone else to come along.");
        same(DE, EN, "Neben Max suchen wir noch jemanden, der uns hilft.", "In addition to Max, we're looking for someone else to help.");
        same(DE, EN, "Außer Tom suchen wir noch jemanden, der uns hilft.", "Besides Tom, we're looking for someone else to help.");
        same(DE, EN, "Wir suchen noch jemanden, der Zeit hat.", "We're still looking for someone who has time.");
    }

    @Test public void returnTrip() {
        check(EN, FR, "Should we take the train back?", "On va prendre le train ?", "On va prendre le train pour le retour ?");
        check(EN, FR, "They took the subway back.", "Ils ont pris le métro.", "Ils ont pris le métro pour le retour.");
        same(EN, FR, "Shall we take the bus back?", "Pour le retour, on va prendre le bus ?");
        same(EN, FR, "Shall we take the bus?", "On va prendre le bus ?");
        same(EN, FR, "Did they take the ferry back?", "Ils ont pris le train ?");
        same(EN, FR, "Take the train back to Lyon.", "Il faut prendre le train.");
    }

    @Test public void missedByAMargin() {
        check(FR, EN, "Luc a manqué le bus à une minute près.", "Luc missed the bus a minute away.", "Luc missed the bus by a minute.");
        check(FR, EN, "On a raté notre vol à 30 secondes près.", "We missed our flight 30 seconds away.", "We missed our flight by 30 seconds.");
        same(FR, EN, "J'ai raté le bus à deux minutes de chez moi.", "I missed the bus two minutes away.");
        same(FR, EN, "J'ai manqué mon train à dix minutes près.", "I missed my train by ten minutes.");
        same(FR, EN, "Elle a raté son train à une minute près.", "She missed her train one second away.");
    }

    @Test public void ticketsKeepTheirTense() {
        check(EN, ES, "I heard tickets went on sale Monday.", "Oí que los boletos iban a la venta el lunes.",
                "Oí que los boletos salían a la venta el lunes.");
        check(EN, ES, "Tickets will go on sale tomorrow.", "Las entradas irán a la venta mañana.",
                "Las entradas saldrán a la venta mañana.");
        same(EN, ES, "Tickets went on sale yesterday.", "Las entradas salieron a la venta ayer.");
        same(EN, ES, "They took tickets to the sale.", "Los boletos iban a la venta.");
    }

    @Test public void fitOnPerson() {
        check(EN, ES, "Keep the box in case the shoes don’t fit Mom.",
                "Guarda la caja en caso de que los zapatos no encajen en mamá.",
                "Guarda la caja en caso de que los zapatos no le queden bien a mamá.");
        check(EN, ES, "This coat does not fit my brother.", "Este abrigo no encaja en mi hermano.",
                "Este abrigo no le queda bien a mi hermano.");
        same(EN, ES, "The coat doesn't fit Dad's bag.", "El abrigo no encaja en la bolsa de papá.");
        same(EN, ES, "The dress doesn't fit my sister.", "El vestido no le queda bien a mi hermana.");
    }

    @Test public void noEditsAcrossBoundaries() {
        same(EN, FR, "Can you walk the dog tonight?", "Kannst du den Hund ausführen?");
        same(EN, DE, "Can you walk the dog tonight? Call me.", "Kannst du den Hund ausführen?");
        same(EN, FR, "Can ATX461ZX take the bus back?", "ATX461ZX peut prendre le bus ?");
        same(EN, FR, "Should they take the bus back?", "Le guide dit « prendre le bus ».");
    }

    @Test public void scheduleAndPastDeparture() {
        check(EN, DE, "We thought the first bus left at seven.", "Wir dachten, der erste Bus ist um sieben abgefahren.",
                "Wir dachten, der erste Bus fährt um sieben ab.");
        same(EN, DE, "I thought the last train had left at six.", "Ich dachte, der letzte Zug ist um sechs Uhr abgefahren.");
        same(EN, DE, "She thought the first train left at six yesterday.", "Sie dachte, der erste Zug ist um sechs Uhr abgefahren.");
    }

    @Test public void physicalFoothold() {
        check(EN, DE, "His foot slipped off the tiny red foothold.",
                "Sein Fuß rutschte vom kleinen roten Fußstützpunkt ab.", "Sein Fuß rutschte vom winzigen roten Tritt ab.");
        check(EN, DE, "Her shoe slid off a foothold.", "Ihr Schuh rutschte von einem Fußstützpunkt ab.",
                "Ihr Schuh rutschte von einem Tritt ab.");
        same(EN, DE, "She gained a foothold in sales.", "Sie sprach von einem Fußstützpunkt.");
    }

    @Test public void plantingOnSill() {
        check(EN, FR, "I grow herbs on my windowsill.", "Je cultive des herbes sur mon parapluie.",
                "Je cultive des herbes sur le rebord de ma fenêtre.");
        check(EN, FR, "We planted mint on our window sill.", "On a planté de la menthe sur notre parapluie.",
                "On a planté de la menthe sur le rebord de notre fenêtre.");
        same(EN, FR, "Can moss grow on your umbrella?", "La mousse peut-elle pousser sur ton parapluie ?");
        same(EN, FR, "She left it on her windowsill.", "Elle a laissé ça sur son parapluie.");
    }

    @Test public void crackingWithTools() {
        check(EN, ES, "She cracked the walnuts open with a hammer.", "Abrió las nueces con un martillo.",
                "Abrió las nueces a golpes con un martillo.");
        check(EN, ES, "Leo cracked the clams open with a rock.", "Leo abrió las almejas con una roca.",
                "Leo abrió las almejas a golpes con una roca.");
        same(EN, ES, "They opened the oysters with stones.", "Ellos abrieron las ostras con piedras.");
        same(EN, ES, "They cracked the mussels open with stones.", "Las abrieron a golpes con piedras.");
    }

    @Test public void clothingSizeAndAppearance() {
        check(ES, EN, "Estos guantes me quedan grandes.", "These gloves look great on me.", "These gloves are too big for me.");
        check(ES, EN, "Me quedan grandes los zapatos que me diste.", "The shoes you gave me look good.",
                "The shoes you gave me are too big for me.");
        same(ES, EN, "Las botas me quedan bien.", "The boots look great.");
        same(ES, EN, "No me quedan grandes las botas.", "The boots look great.");
        same(ES, EN, "Mis zapatos me quedan grandes.", "My boots look great.");
        check(EN, ES, "This shirt doesn't fit Mum.", "Esta camisa no encaja con mamá.", "Esta camisa no le queda bien a mamá.");
    }
}
