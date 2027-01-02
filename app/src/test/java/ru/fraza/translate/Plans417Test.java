package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class Plans417Test {
    private static void check(String ru, String en, String expected) {
        assertEquals(expected, Plans417.fix(ru, en));
        assertEquals(expected, Plans417.fix(ru, expected));
    }

    private static void same(String ru, String en) { check(ru, en, en); }

    @Test public void ellipticChoice() {
        check("У нас ещё есть хлеб или купить по пути?", "Do we have any more bread or on the way?",
                "Do we have any more bread, or should I pick some up on the way?");
        check("У нас остались яйца, или мне взять по дороге?", "Do we still have any eggs, or on my way?",
                "Do we still have any eggs, or should I pick some up on my way?");
        same("У нас есть сыр или взять по пути?", "Do we have any cheese or should I get some on the way?");
        same("У нас есть вода или тебе взять по пути?", "Do we have any water or on the way?");
        same("У нас есть вода или взять сок по пути?", "Do we have any water or on the way?");
    }

    @Test public void lostPairMember() {
        check("Я никак не могу найти второй носок.", "There's no way I can find a second sock.",
                "I can't seem to find the other sock.");
        check("Не могу найти второй наушник в машине.", "I can't find the second earphone in the car.",
                "I can't find the other earbud in the car.");
        same("Хочу найти второй наушник.", "I want to find a second headphone.");
        same("Не могу найти вторую перчатку.", "I can't find a second shoe.");
        same("Не могу найти второй наушник.", "I can't find the other earbud.");
    }

    @Test public void businessHours() {
        check("Когда почта закрывается?", "When does the mail close?", "When does the post office close?");
        check("Скажи, во сколько сегодня открывается почта?", "Tell me what time mail opens today?",
                "Tell me what time the post office opens today?");
        same("Когда открывается почта в приложении?", "When does the mail open in the app?");
        same("Когда почта открывается?", "When does the mail close?");
        same("Скажи, когда почта открывается?", "Tell me when the post office opens?");
        same("«Когда почта открывается?»", "When does the mail open?");
        same("Когда почта открывается?", "When does the mail open ATX461ZX?");
    }
}
