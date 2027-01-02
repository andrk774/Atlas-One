package ru.fraza.translate;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class Household416Test {
    private static void check(String source, String result, String expected) {
        assertEquals(source, expected, Household416.fix(source, result));
        assertEquals(source, expected, Household416.fix(source, expected));
    }

    private static void unchanged(String source, String result) {
        check(source, result, result);
    }

    @Test public void washerCycleKeepsCaseAndTiming() {
        check("The washing machine makes a strange noise during the spin cycle.",
                "Стиральная машина издает странный шум во время вращенного цикла.",
                "Стиральная машина издает странный шум во время отжима.");
        check("Our washer didn't stop during the final spin cycle.",
                "Наша стиральная машина не остановилась во время последнего вращённого цикла.",
                "Наша стиральная машина не остановилась во время последнего цикла отжима.");
        check("The spin cycle of this washing machine lasts 12 minutes.",
                "Цикл вращения этой стиральной машины длится 12 минут.",
                "Цикл отжима этой стиральной машины длится 12 минут.");
        check("Is your washing machine still noisy after the spin cycle?",
                "После вращательного цикла ваша стиральная машинка всё ещё шумит?",
                "После цикла отжима ваша стиральная машинка всё ещё шумит?");
        check("Before the spin cycle, the washer will drain the water.",
                "Перед циклом вращения стиральная машина сольёт воду.",
                "Перед циклом отжима стиральная машина сольёт воду.");
    }

    @Test public void otherCyclesAndMachines() {
        unchanged("The spin cycle lasts five minutes.", "Цикл вращения длится пять минут.");
        unchanged("The motor has a spin cycle.", "У мотора есть цикл вращения.");
        unchanged("The washing machine has a rinse cycle.", "У стиральной машины есть цикл вращения.");
        unchanged("The washer stopped during the spin cycle.", "Мотор остановился во время вращенного цикла.");
        unchanged("The washer stopped during the spin cycle.", "Стиральная машина остановилась при отжиме.");
        unchanged("The spin cycle affects the washer drum rotation cycle.",
                "Отжим влияет на цикл вращения барабана стиральной машины.");
    }

    @Test public void hikePhotosKeepPossessivesAndTime() {
        check("Please send me the photos from yesterday's hike.",
                "Пожалуйста, отправьте мне фотографии вчерашней прогулки.",
                "Пожалуйста, отправьте мне фотографии из вчерашнего похода.");
        check("Could you share the pictures from our last hike?",
                "Не могли бы вы поделиться снимками с нашей последней прогулки?",
                "Не могли бы вы поделиться снимками из нашего последнего похода?");
        check("Don't post any photos of today’s hike!",
                "Не публикуй фото сегодняшней прогулки!",
                "Не публикуй фото из сегодняшнего похода!");
        check("I saved two videos from their long hike.",
                "Я сохранил два видео с их долгой прогулки.",
                "Я сохранил два видео из их долгого похода.");
        check("We saw a picture from the hike yesterday.",
                "Вчера мы видели фотографию с прогулки.",
                "Вчера мы видели фотографию из похода.");
        check("Show me photos from our first hike in the mountains, please.",
                "Покажи мне фото с нашей первой прогулки в горах, пожалуйста.",
                "Покажи мне фото из нашего первого похода в горах, пожалуйста.");
    }

    @Test public void walksPricesAndAmbiguity() {
        unchanged("Send photos from yesterday's walk.", "Пришли фото вчерашней прогулки.");
        unchanged("Show photos from yesterday's price hike.", "Покажи фотографии вчерашней прогулки.");
        unchanged("I saved photos of the hike in fares.", "Я сохранила фотографии прогулки.");
        unchanged("We went on a hike and saw photos from our walk.", "Мы видели фото с нашей прогулки.");
        unchanged("Show photos from the hike.", "Покажи фото с прогулки, которая была долгой.");
        unchanged("Show photos from my hike.", "Покажи фото с моей прогулки на катере.");
        unchanged("Did you take a hike?", "Ты принёс фото с прогулки?");
    }

    @Test public void utilityBillsKeepTenseAndPolarity() {
        check("The rent includes heating but doesn't cover electricity.",
                "Аренда включает в себя отопление, но не покрывает электричество.",
                "Арендная плата включает отопление, но не покрывает расходы на электричество.");
        check("Our rent covered gas but didn't cover water.",
                "Наша аренда покрывала газ, но не покрывала воду.",
                "Наша арендная плата покрывала расходы на газ, но не покрывала расходы на воду.");
        check("The monthly rent won't cover heating.",
                "Ежемесячная арендная плата не покроет отопление.",
                "Ежемесячная арендная плата не покроет расходы на отопление.");
        check("This year the rent also covers hot water.",
                "В этом году аренда также покрывает горячую воду.",
                "В этом году арендная плата также покрывает расходы на горячую воду.");
        check("Rent covers electricity and includes heating.",
                "Квартплата покрывает электричество и включает отопление.",
                "Квартплата покрывает расходы на электричество и включает отопление.");
        check("Rent won't cover cold water next month.",
                "Аренда не будет покрывать холодную воду в следующем месяце.",
                "Арендная плата не будет покрывать расходы на холодную воду в следующем месяце.");
    }

    @Test public void avoidUnrelatedChargesAndCorrectTranslations() {
        unchanged("Insurance covers electricity.", "Страховка покрывает электричество.");
        unchanged("Our rent includes gas but insurance covers electricity.",
                "Аренда включает газ, а страховка покрывает электричество.");
        unchanged("Rent covers heating.", "Аренда покрывает газ.");
        unchanged("Rent doesn't cover gas.", "Аренда покрывает газ.");
        unchanged("Rent covers gas and electricity.", "Аренда не покрывает газ.");
        unchanged("Rent covers water.", "Аренда покрывает воду в бассейне.");
        unchanged("The rent covers gas.", "Арендная плата покрывает расходы на газ.");
        unchanged("The rent doesn't cover electricity.", "Электричество не входит в арендную плату.");
        unchanged("Rent includes gas.", "Аренда включает газ.");
    }

    @Test public void literalTextAndBoundaries() {
        unchanged("Show photos from the hike. I'll wait.", "Покажи фото с прогулки.");
        unchanged("Show photos from the hike.", "Покажи фото с прогулки. Я подожду.");
        unchanged("They wrote 'rent covers heating'.", "Аренда покрывает отопление.");
        unchanged("Rent covers heating.", "«Аренда покрывает отопление».");
        unchanged("Rent covers heating.", "ATX461ZX Аренда покрывает отопление.");
        unchanged("Show photos from the hike.", "файл=фото с прогулки");
    }
}
