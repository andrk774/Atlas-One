package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Views414Test {
    private static final String RU = "rus_Cyrl", EN = "eng_Latn";

    private static void check(String source, String output, String expected) {
        String corrected = Views414.correct(RU, EN, source, output);
        assertEquals(source, expected, corrected);
        assertEquals(source, corrected, Views414.correct(RU, EN, source, corrected));
    }

    @Test public void preserveRoomOwnerAndNumber() {
        check("У меня в спальне окно выходит во двор.",
                "I’ve got a window in the bedroom coming out of the yard.",
                "I’ve got a window in the bedroom facing the yard.");
        check("Наши окна выходят во внутренний двор.",
                "Our windows go out into the inner courtyard.",
                "Our windows face the inner courtyard.");
        check("Окно гостиной выходит во двор?",
                "Does the living room window go out into the yard?",
                "Does the living room window face the yard?");
    }

    @Test public void recoverARecognizableOmittedDestination() {
        check("У них в кабинете окно выходит на улицу.",
                "There's a window in their study coming out.",
                "There's a window in their study facing the street.");
        check("Моё окно выходит в сад.", "My window comes out into the garden.",
                "My window faces the garden.");
        check("Окно в спальне выходит на парк.", "The window in my bedroom goes to the park.",
                "The window in my bedroom faces the park.");
        String out = "There's a window in their study coming out.";
        check("У них в кабинете окно выходит на озеро.", out, out);
    }

    @Test public void nurseryAndCoordinatedViews() {
        check("Окно детской выходит в сад.", "The baby window is coming into the garden.",
                "The nursery window faces the garden.");
        check("Окна в детской выходят на реку.", "The windows in the children's room are going out to the river.",
                "The windows in the children's room face the river.");
        check("У тебя окна выходят на площадь или на реку?", "Do you have windows coming out to the square or the river?",
                "Do your windows face the square or the river?");
        check("Окна выходят на сад и во двор.", "The windows go out to the garden and the yard.",
                "The windows face the garden and the yard.");
        String out = "Do you have windows going out to the square or the river?";
        check("У вас окна выходят на площадь или на улицу?", out, out);
        check("У вас окна выходят на площадь и на реку?", out, out);
    }

    @Test public void weatherInShade() {
        check("В тени сейчас очень жарко.", "In the shadows, it's very hot now.",
                "In the shade, it's very hot now.");
        check("Сегодня жарко даже в тени.", "It’s hot even in the shadows today.",
                "It’s hot even in the shade today.");
        String t = "Even in the shadow of the building, it's hot today.";
        check("Даже в тени дома сегодня жарко.", t, t);
    }

    @Test public void leavePeopleDoorsOtherDestinationsAndValidViews() {
        String output = "The window comes out of the yard.";
        for (String source : new String[]{"Из окна видно, как он выходит во двор.",
                "Окно выходит на улицу.", "Окно не выходит во двор.",
                "Дверь выходит во двор.", "«Окно выходит во двор.»",
                "ATX462ZX окно выходит во двор.", "Окно выходит во двор. Я дома."})
            check(source, output, output);
        String source = "Окно выходит во двор.";
        for (String t : new String[]{"The window faces the yard.", "The window overlooks the courtyard.",
                "I saw a boy coming out of the yard through the window.",
                "The window comes out of the yard sale.", "The window comes out of the street."})
            check(source, t, t);
    }

    @Test public void chooseShadeToEscapeHeat() {
        check("Давайте посидим в тени, на солнце жарко.",
                "Let’s sit in the shadows, it’s hot in the sun.",
                "Let’s sit in the shade. It’s hot in the sun.");
        check("Сегодня жарко, мы сидим в тени.",
                "It's hot today, so we're sitting in the shadow.",
                "It's hot today, so we're sitting in the shade.");
        check("Сядь в тени, чтобы не обгореть на солнце!",
                "Sit in the shadows so you don't get sunburned!",
                "Sit in the shade so you don't get sunburned!");
    }

    @Test public void restAndLeisure() {
        check("Можно отдохнуть в тени?", "Can we rest in the shadows?",
                "Can we rest in the shade?");
        check("Они сидели в тени и читали газеты.", "They sat in the shadows and read newspapers.",
                "They sat in the shade and read newspapers.");
        String out = "They sat in the shadows and waited.";
        check("Они сидели в тени и ждали.", out, out);
        check("Они сидели в тени и читали газеты.", "They sat in the shade and read newspapers.",
                "They sat in the shade and read newspapers.");
    }

    @Test public void keepLiteralAndFigurativeShadows() {
        String t = "We sat in the shadows in the heat.";
        for (String s : new String[]{"Мы сидели в тени его славы, несмотря на жару.",
                "Мы сидели в тени ночью.", "Мы видели тени на солнце.",
                "Мы сидели в тени. На солнце жарко.", "«В жару мы сидели в тени.»"})
            check(s, t, t);
        String s = "В жару мы сидели в тени.";
        for (String out : new String[]{"We sat in the shade in the heat.",
                "We sat in the shadow of the tower in the heat.", "We saw the shadows in the heat.",
                "We sat in the shadows in the heat. It was noon."})
            check(s, out, out);
        assertEquals(t, Views414.correct(EN, RU, s, t));
        assertEquals(t, Views414.correct(RU, "deu_Latn", s, t));
    }
}
