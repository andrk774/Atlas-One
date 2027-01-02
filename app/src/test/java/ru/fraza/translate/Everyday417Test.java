package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Everyday417Test {
    private static void check(String en, String ru, String expected) {
        String got = Everyday417.fix(en, ru);
        assertEquals(en, expected, got);
        assertEquals(en, got, Everyday417.fix(en, got));
    }

    private static void keep(String en, String ru) { check(en, ru, ru); }

    @Test public void movesKeepDatesGenderAndNegation() {
        check("The downstairs neighbors are moving out at the end of May.",
                "Соседи внизу уезжают в конце мая.", "Соседи снизу съезжают в конце мая.");
        check("My upstairs neighbour moved out yesterday.", "Моя соседка наверху уехала вчера.",
                "Моя соседка сверху съехала вчера.");
        check("Our neighbours won't move out before May.",
                "Наши соседи не уедут до мая.", "Наши соседи не съедут до мая.");
        check("Our neighbor has just moved out!", "Наш сосед только что уехал!", "Наш сосед только что съехал!");
    }

    @Test public void travelAndOtherKindsOfMovement() {
        String ru = "Соседи внизу уезжают завтра.";
        keep("The downstairs neighbors are going away tomorrow.", ru);
        keep("The neighbors are moving outdoors tomorrow.", ru);
        keep("The neighbors are moving out of the way tomorrow.", ru);
        keep("The neighbors are moving out furniture tomorrow.", ru);
        keep("Our neighbors say the tenants are moving out.", ru);
        keep("Our neighbor is moving out tomorrow.", ru);
        keep("Our neighbors are not moving out tomorrow.", ru);
        keep("Our neighbors are moving out tomorrow.", "Друзья уезжают завтра.");
        keep("Our neighbors are moving out tomorrow.", "Соседи завтра съезжают.");
    }

    @Test public void replyAndParticiples() {
        check("Did you ever hear back from the guy selling the bike?",
                "Ты когда-нибудь слышал от парня, продавшего велосипед?",
                "Ты в итоге получил ответ от парня, продающего велосипед?");
        check("Did you hear back from that woman selling a car?",
                "Ты слышала от той женщины, продавшей машину?",
                "Ты получила ответ от той женщины, продающей машину?");
        check("Have you already heard back from the people selling their house?",
                "Вы уже слышали от людей, продавших свой дом?",
                "Вы уже получили ответ от людей, продающих свой дом?");
        check("Did they hear back from the guy who sold the bike?",
                "Они слышали от парня, продавшего велосипед?", "Они получили ответ от парня, продавшего велосипед?");
        check("Did she hear back from the bank?",
                "Она слышала от банка?", "Она получила ответ от банка?");
    }

    @Test public void distinguishHearingFromGettingAReply() {
        String ru = "Ты когда-нибудь слышал от парня, продавшего велосипед?";
        keep("Did you ever hear from the guy selling the bike?", ru);
        keep("Did you ever hear about the guy selling the bike?", ru);
        keep("Did you hear back from the guy selling the bike?", "Ты получил ответ от парня, продающего велосипед?");
        keep("Did he hear back from the doctor?", "Он ничего не слышал от врача?");
    }

    @Test public void remainingSupplies() {
        check("We’re down to our last roll of paper towels.", "Мы дошли до последнего сбора бумажных полотенцев.",
                "У нас остался последний рулон бумажных полотенец.");
        check("Yesterday I was down to my last roll of toilet paper.",
                "Вчера я дошла до последнего рулона туалетной бумаги.",
                "Вчера у меня оставался последний рулон туалетной бумаги.");
        check("They're already down to their last roll of foil!", "Они уже дошли до последнего ролика фольги!",
                "У них уже остался последний рулон фольги!");
        check("You'll be down to your last roll of paper towels.", "Вы дошли до последнего рулона бумажных полотенец.",
                "У вас останется последний рулон бумажных полотенец.");
    }

    @Test public void stockGuards() {
        String ru = "Мы дошли до последнего сбора бумажных полотенцев.";
        keep("We're down to our last roll of toilet paper.", ru);
        keep("We got down to the last roll of paper towels.", ru);
        keep("We're down to our last two rolls of paper towels.", ru);
        keep("We're down to our last roll of the dice.", ru);
        keep("We're down to their last roll of paper towels.", ru);
        keep("They’re down to their last roll of paper towels.", ru);
        keep("We're not down to our last roll of paper towels.", ru);
        keep("We're down to our last roll of paper towels.", "У нас остался один рулон бумажных полотенец.");
    }

    @Test public void protectedSegments() {
        String ru = "Соседи внизу уезжают завтра.";
        keep("My neighbors are moving out tomorrow. Wait!", ru);
        keep("“My neighbors are moving out tomorrow.”", ru);
        keep("My neighbors are moving out tomorrow ATX462ZX.", ru);
        keep("My neighbors are moving out tomorrow.", "«" + ru + "»");
    }
}
