package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class DomesticSenseTest {
    private static final String EN = "eng_Latn", RU = "rus_Cyrl";

    private static void check(String from, String source, String raw, String expected) {
        String to = RU.equals(from) ? EN : RU;
        String fixed = DomesticSense.fix(from, to, source, raw);
        assertEquals(expected, fixed);
        assertEquals(fixed, DomesticSense.fix(from, to, source, fixed));
    }

    private static void same(String from, String source, String raw) {
        check(from, source, raw, raw);
    }

    @Test public void kilnAndExpectedColour() {
        check(RU, "После обжига ваза стала красной, а я ждал синюю.",
                "After the burn, the vase got red, and I was waiting for a blue one.",
                "After firing, the vase turned red, and I was expecting it to be blue.");
        check(RU, "До обжига чашка была розовой.", "Before the burn, the cup was pink.",
                "Before firing, the cup was pink.");
        same(RU, "После ожога я ждала другую чашку.", "After the burn I was waiting for the green one.");
        same(RU, "После обжига чашка стала белой, а я ждала другую.",
                "After firing, the cup turned white, and I was waiting for the green one.");
    }

    @Test public void fruitAndFlower() {
        check(RU, "Зацвел апельсин в саду!", "An orange sank in the garden!", "The orange tree bloomed in the garden!");
        check(RU, "Моя яблоня наконец зацвела.", "My apple’s sunk.", "My apple tree has bloomed.");
        check(RU, "В июне зацвела вишня.", "In June, a cherry was sunk.", "In June, the cherry tree bloomed.");
        same(RU, "Лимон погрузили в воду.", "A lemon was sunk in water.");
        same(RU, "В воде утонул лимон.", "A lemon sank in the water.");
        same(RU, "Зацвела слива.", "The pear has sunk.");
        same(RU, "У нас зацвёл лимон.", "Our lemon tree has bloomed.");
    }

    @Test public void estimateDirection() {
        check(RU, "Отправим смету к пятнице.", "We'll send a budget back by Friday.", "We'll send an estimate by Friday.");
        check(RU, "Смету пришлём обратно в среду.", "We'll send the budget back on Wednesday.",
                "We'll send the estimate back on Wednesday.");
        same(RU, "Бюджет отправим обратно.", "We'll send the budget back.");
        same(RU, "Отправь бюджет и смету.", "Send the budget and the estimate.");
    }

    @Test public void readerAsSubject() {
        check(RU, "Дедушке труднее читать с телефона, чем с бумаги.",
                "Grandpa's reading from a phone is harder than from paper.",
                "Grandpa finds it harder to read on a phone than on paper.");
        check(RU, "Маме теперь легче читать с экрана, чем с бумаги.",
                "Mom’s reading on the screen is easier now than on paper.",
                "Mom now finds it easier to read on the screen than on paper.");
        check(RU, "Брату теперь легче читать с ноутбука, чем с бумаги.",
                "My brother is easier to read from a laptop than from a paper.",
                "My brother now finds it easier to read on a laptop than on paper.");
        check(RU, "Маме намного сложнее читать с планшета, чем с бумаги.",
                "Mom is much harder to read on her tablet than on paper.",
                "Mom finds it much harder to read on her tablet than on paper.");
        same(RU, "Папе проще читать с телефона, чем с газеты.", "Dad is easier to read from a phone than from a paper.");
        same(RU, "Моя мама читает с телефона.", "My mother's reading from a phone.");
    }

    @Test public void recordsRequireEvidence() {
        check(RU, "Мы купили коробку виниловых пластинок за 470 рублей.",
                "We bought a box of plates for 470 rubles.", "We bought a box of records for 470 rubles.");
        check(RU, "На блошином рынке нашлась стопка пластинок.", "We found a stack of plates at the flea market.",
                "We found a stack of records at the flea market.");
        same(RU, "На блошином рынке я купил ящик тарелок за 35 рублей.", "I bought a box of plates for 35 rubles.");
        same(RU, "На блошином рынке лежал ящик металлических пластинок.", "There was a box of plates at the flea market.");
        same(RU, "В лаборатории есть набор пластинок.", "There is a set of plates in the lab.");
    }

    @Test public void signalAndPhysicalCuts() {
        check(EN, "My right earphone cuts out whenever I move.", "Мой правый наушник отрезается, когда я двигаюсь.",
                "В моём правом наушнике каждый раз пропадает звук, когда я двигаюсь.");
        check(EN, "My earbuds keep cutting out on the train.", "Мои наушники обрезаются в поезде.",
                "В моих наушниках периодически пропадает звук в поезде.");
        check(EN, "My left earphone cuts out whenever I nod.", "Мой левый наушник отрезается, когда я кивну.",
                "В моём левом наушнике каждый раз пропадает звук, когда я киваю.");
        same(EN, "Cut the cable when I nod.", "Перережь кабель, когда я кивну.");
        same(EN, "The headphones cut out background noise.", "Наушники отрезаются от шума.");
        same(EN, "My left earbud cuts out.", "Мой правый наушник отрезается.");
        same(EN, "My earbud cuts out.", "В наушнике пропадает звук.");
    }

    @Test public void alternativeLodging() {
        check(EN, "She planned to camp, but I preferred a hotel.", "Она планировала поехать в лагерь, но я предпочла отель.",
                "Она планировала ночевать в палатке, но я предпочла отель.");
        same(EN, "We were going to summer camp, but the bus broke down.", "Мы собирались в лагерь, но автобус сломался.");
        same(EN, "We were going to camp, but the bus broke down.", "Мы собирались в лагерь, но автобус сломался.");
        same(EN, "We were going to camp in July.", "Мы собирались в лагерь в июле.");
    }

    @Test public void discountsAndPay() {
        check(EN, "With the discount it cost 390 rubles.", "С скидкой это стоило 390 рублей.", "Со скидкой это стоило 390 рублей.");
        check(EN, "The trip cost nearly a month’s salary.", "Поездка стоила почти месячной зарплаты.",
                "Поездка стоила почти месячную зарплату.");
        same(EN, "I lost a week's pay.", "Я лишился недельной зарплаты.");
    }

    @Test public void cookingMeasuresAndVerbs() {
        check(EN, "Add a pinch of sugar and whip the cream.", "Добавьте щипцы сахара и бейте сливки.",
                "Добавьте щепотку сахара и взбейте сливки.");
        check(EN, "Try to beat the eggs for 3 minutes.", "Попробуй бить яйца 3 минуты.", "Попробуй взбивать яйца 3 минуты.");
        check(EN, "Don't forget to whip the egg whites.", "Не забудь побить белки.", "Не забудь взбить белки.");
        check(EN, "Beat the eggs!", "Побей яйца!", "Взбей яйца!");
        same(EN, "Don't break the eggs.", "Не побей яйца.");
        check(EN, "Add a pinch of pepper.", "Добавь щипцы перца.", "Добавь щепотку перца.");
        same(EN, "Put the tongs in the drawer.", "Положи щипцы в ящик.");
        same(EN, "Beat the dust out of the rug.", "Бей ковёр.");
    }

    @Test public void boundaries() {
        same(EN, "With a discount. Please.", "С скидкой.");
        same(EN, "With a discount ATX4699ZX", "С скидкой.");
        same(EN, "With a discount", "«С скидкой»");
        assertEquals("С скидкой", DomesticSense.fix(EN, "ukr_Cyrl", "With a discount", "С скидкой"));
        assertEquals(null, DomesticSense.fix(EN, RU, "With a discount", null));
    }
}
