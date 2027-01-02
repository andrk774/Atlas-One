package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class EverydayContext48Test {
    private static final String EN = "eng_Latn", RU = "rus_Cyrl", DE = "deu_Latn", ES = "spa_Latn";

    private void check(String from, String to, String source, String raw, String expected) {
        assertEquals(expected, EverydayContext.fix(from, to, source, raw));
        assertEquals(expected, EverydayContext.fix(from, to, source, expected));
        assertEquals(raw, EverydayContext.fix(to, from, source, raw));
    }

    @Test public void placeNotInsideAnObject() {
        check(EN, RU, "Keep the cat inside until noon.", "Держите кошку внутри до полудня.", "Держите кошку дома до полудня.");
        check(EN, RU, "Keep the cat inside the carrier.", "Держите кошку внутри переноски.", "Держите кошку внутри переноски.");
    }
    @Test public void possessiveEllipsis() {
        check(RU, EN, "Взяли принтер, пока наш ремонтируют.", "We borrowed a printer while we're being fixed.",
                "We borrowed a printer while ours is being repaired.");
        check(RU, EN, "Одолжил принтер, пока нас чинят.", "We borrowed a printer while we're being fixed.",
                "We borrowed a printer while we're being fixed.");
    }
    @Test public void practiceWhat() {
        check(RU, EN, "Давайте сегодня отработаем подачи, у нас как раз час до обеда.",
                "Let's practice tonight, we have an hour before lunch.",
                "Let's practice our serves today. We have exactly an hour before lunch.");
        check(RU, EN, "Давай сегодня потренируем подачи воды.", "Let's practice tonight.", "Let's practice tonight.");
    }
    @Test public void concreteIntern() {
        check(RU, EN, "Кто-то уже показал стажеру, как оформить возвраты?",
                "Has someone ever shown an intern how to process returns?",
                "Has someone shown the intern how to process returns yet?");
        check(RU, EN, "Кто-нибудь когда-либо обучал стажёра?", "Has anyone ever taught an intern how to file returns?",
                "Has anyone ever taught an intern how to file returns?");
    }
    @Test public void lostObject() {
        check(RU, EN, "Куда вы дели мои ключи?", "Where are you putting my keys?", "Where did you put my keys?");
        check(RU, EN, "Куда мы ставим коробку?", "Where are we putting the box?", "Where are we putting the box?");
    }
    @Test public void musicalInstrument() {
        check(EN, RU, "He played the accordion in Paris.", "Он играл аккордеон в Париже.", "Он играл на аккордеоне в Париже.");
        check(EN, RU, "I want to play the accordion.", "Я хочу играть аккордеон.", "Я хочу играть на аккордеоне.");
        check(EN, RU, "Can you play the accordion part?", "Можешь играть аккордеон?", "Можешь играть аккордеон?");
    }
    @Test public void supplyNotWaterReturning() {
        check(EN, RU, "Tell me when the water will be back on.", "Скажите, когда вода вернётся.", "Скажите, когда снова дадут воду.");
        check(EN, RU, "Do you know when the water will be back on the shore?", "Знаешь, когда вода вернётся?", "Знаешь, когда вода вернётся?");
    }
    @Test public void fitAndConditionTogether() {
        check(EN, RU, "My shoes pinch my toes even with thin socks.",
                "Мои туфли щипают мои пальцы даже тонкими носками.", "Мои туфли жмут в пальцах даже в тонких носках.");
        check(EN, RU, "These crabs pinch my toes.", "Крабы щипают мои пальцы.", "Крабы щипают мои пальцы.");
    }
    @Test public void shoeWidthNotArrival() {
        check(EN, DE, "Do these shoes come in a wider fit?", "Kommen diese Schuhe in einer breiteren Passform?",
                "Gibt es diese Schuhe auch in einer breiteren Ausführung?");
        check(EN, DE, "Do these shoes come in a box?", "Kommen diese Schuhe in einem Karton?", "Kommen diese Schuhe in einem Karton?");
    }
    @Test public void tripAfterRide() {
        check(EN, DE, "We often take the ferry back after the bike ride.", "Wir nehmen oft die Fähre zurück nach der Fahrradfahrt.",
                "Nach der Radtour nehmen wir oft die Fähre zurück.");
        check(EN, DE, "We take the ferry back after our bike ride.", "Wir nehmen die Fähre zurück nach Hamburg.",
                "Wir nehmen die Fähre zurück nach Hamburg.");
    }
    @Test public void foodNotRepetition() {
        check(ES, EN, "Queda sopa por si quieres repetir.", "There's soup in case you want to repeat.", "There's soup in case you want some more.");
        check(ES, EN, "Queda tiempo por si quieres repetir.", "There's time if you want to repeat.", "There's time if you want to repeat.");
        check(ES, EN, "Queda sopa por si quieres repetir la receta.", "There's soup if you want to repeat the recipe.", "There's soup if you want to repeat the recipe.");
    }
    @Test public void protectsBoundaries() {
        String s = "Queda tarta por si quieres repetir.", t = "There's cake if you want to repeat.";
        for (String prefix : new String[]{"<p>", "ATX461ZX ", "«", "https://", "Note. ", "x\n", "a".repeat(241)}) {
            assertEquals(t, EverydayContext.fix(ES, EN, prefix + s, t));
            assertEquals(prefix + t, EverydayContext.fix(ES, EN, s, prefix + t));
        }
        assertEquals(t, EverydayContext.fix(ES, EN, null, t));
        assertEquals(null, EverydayContext.fix(ES, EN, s, null));
    }
    @Test public void repairStillInProgress() {
        check(RU, EN, "Мы взяли велосипед, пока наш чинят.", "We got a bicycle while ours was being repaired.",
                "We got a bicycle while ours is being repaired.");
        check(RU, EN, "Мы взяли велосипед, пока наш чинили.", "We got a bicycle while ours was being repaired.",
                "We got a bicycle while ours was being repaired.");
    }
    @Test public void sportsWithoutGuessingTheGame() {
        check(RU, EN, "Хотите перед матчем отработать подачи?", "Would you like to train before the match?",
                "Would you like to practice your serves before the match?");
        check(RU, EN, "Хочешь потренировать подачи?", "Do you want to practice your serves?", "Do you want to practice your serves?");
    }
    @Test public void holdASeatNotASavedFile() {
        check(EN, RU, "Could you save me a seat in front?", "Можешь сохранить мне место впереди?", "Можешь занять мне место впереди?");
        check(EN, RU, "Can you save me a file?", "Можешь сохранить мне файл?", "Можешь сохранить мне файл?");
    }
    @Test public void washingOutside() {
        check(EN, RU, "I left the laundry out and it's snowing.", "Я забыл мытьё, а сейчас идёт снег.",
                "Я оставил бельё на улице, а сейчас идёт снег.");
        check(EN, RU, "I left the washing out of the list.", "Я забыла мытье в списке.", "Я забыла мытье в списке.");
    }
    @Test public void footwearAndWeather() {
        check(EN, RU, "These hiking boots pinch my toes even with thin socks on.", "Эти ботинки ущипнули мои пальцы даже с тонкими носками.",
                "Эти походные ботинки жмут в пальцах даже в тонких носках.");
        check(EN, DE, "Do these boots come in a narrower fit?", "Kommen diese Stiefel in engeren Passformen?",
                "Gibt es diese Stiefel auch in einer schmaleren Ausführung?");
    }
    @Test public void transportPreservesPossessor() {
        check(EN, DE, "We take the bus back after the hike.", "Wir nehmen den Bus nach dem Wanderung zurück.",
                "Nach der Wanderung fahren wir mit dem Bus zurück.");
        check(EN, DE, "We take the bus back after our hike.", "Wir nehmen den Bus nach Hamburg zurück.",
                "Wir nehmen den Bus nach Hamburg zurück.");
    }
    @Test public void didYouRemember() {
        check(EN, ES, "Did you remember to bring the bag?", "¿Recuerdas traer la bolsa?", "¿Te acordaste de traer la bolsa?");
        check(EN, ES, "Do you remember to bring the bag?", "¿Recuerdas traer la bolsa?", "¿Recuerdas traer la bolsa?");
        check(ES, EN, "Hay arroz por si quieres repetir.", "There's rice if you want to repeat.", "There's rice if you want some more.");
    }
}
