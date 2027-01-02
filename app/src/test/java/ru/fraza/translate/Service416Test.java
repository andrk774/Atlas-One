package ru.fraza.translate;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class Service416Test {
    private static void check(String source, String result, String expected) {
        assertEquals(source, expected, Service416.fix(source, result));
        assertEquals(source, expected, Service416.fix(source, expected));
    }

    private static void unchanged(String source, String result) {
        check(source, result, result);
    }

    @Test public void ordersKeepPersonAndPunctuation() {
        check("Watch my coat while I order.", "Присмотри за пальто, пока я заказываю.",
                "Присмотри за пальто, пока я делаю заказ.");
        check("Can you wait while we order?", "Подождёшь, пока мы заказываем?",
                "Подождёшь, пока мы делаем заказ?");
        unchanged("Wait while I order coffee.", "Подожди, пока я заказываю кофе.");
        unchanged("Wait while I order.", "Подожди, пока мы заказываем.");
        unchanged("Wait while we order.", "Подожди, пока мы заказываем ужин.");
    }

    @Test public void changedPlanRequiresFinalAfterAllAndNegativeNeed() {
        check("They won’t need the tickets tomorrow after all.", "Завтра им не понадобятся билеты.",
                "Завтра им всё-таки не понадобятся билеты.");
        check("I will not need a car, after all!", "Не понадобится машина!",
                "Всё-таки не понадобится машина!");
        unchanged("After all, they won't need a map.", "Ведь им не понадобится карта.");
        unchanged("They won't need a map after all those trips.", "Им не понадобится карта.");
        unchanged("They won't need a map after all.", "Им понадобится карта.");
        unchanged("They won't need a map after all.", "Им все-таки не понадобится карта.");
        unchanged("They won't need a map after all.", "Оказалось, им не понадобится карта.");
        unchanged("They won't need a map after all.", "Им не понадобится карта, а нам не понадобится виза.");
    }

    @Test public void trainKeepsNumberGenderAndModifiers() {
        check("We almost missed our train to Rome.", "Мы чуть не пропустили свой поезд в Рим.",
                "Мы чуть не опоздали на свой поезд в Рим.");
        check("She nearly missed the last train!", "Она едва не пропустила последний поезд!",
                "Она едва не опоздала на последний поезд!");
        check("I nearly missed the train because of you.", "Чуть не пропустил поезд из-за тебя.",
                "Чуть не опоздал на поезд из-за тебя.");
        unchanged("I nearly missed the train station.", "Я чуть не пропустил поезд.");
        unchanged("I nearly missed the train.", "Я чуть не пропустил поездку.");
        unchanged("We missed the train.", "Мы пропустили поезд.");
    }

    @Test public void frontDeskHandover() {
        check("Leave the parcel with whoever’s at the front desk.",
                "Оставь посылку с тем, кто на стойке.",
                "Оставь посылку тому, кто будет за стойкой регистрации.");
        check("Please leave both bags with whoever is at the front desk!",
                "Пожалуйста, оставьте обе сумки с тем, кто на стойке!",
                "Пожалуйста, оставьте обе сумки тому, кто будет за стойкой регистрации!");
        unchanged("Leave the bag with whoever is at the bar.", "Оставьте сумку с тем, кто на стойке.");
        unchanged("Leave the bag with whoever is at the front desk.", "Оставьте сумку на стойке регистрации.");
    }

    @Test public void skipLiteralsAndMultipleSentences() {
        unchanged("Come here. Wait while I order.", "Подожди, пока я заказываю.");
        unchanged("Wait while I order.", "«Подожди, пока я заказываю».");
        unchanged("They won't need ATX461ZX after all.", "Им не понадобится ATX461ZX.");
        unchanged("I almost missed the train.", "Я чуть не пропустил поезд. Мы уехали.");
    }
}
