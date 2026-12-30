package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;
import static ru.fraza.translate.Quantity494.*;

public final class Quantity494Test {
    @Test public void onlyNormalizesNumericDashesUnknownToNllb(){
        assertEquals("3-5 km, 10% - 20%, ١-٣",ranges("3–5 km, 10% — 20%, ١–٣"));
        String prose="A–B — 3, цена — 4, −5 °C, 3−2";
        assertEquals(prose,ranges(prose));
        assertFalse(changed("Range 3–5 km","Диапазон 3-5 км"));
        assertTrue(changed("Range 3–5 km","Диапазон 5–3 км"));
    }
    @Test public void preservesAmbiguousDecimalsAndDates(){
        String text="1,250; 0.125; v1.234.567; 01.05.2026; 192.168.0.1; 1,250,50";
        assertEquals(text,groups(text));
        String identifiers="192.168.100.100, AX-1.234.567, +44 123 456 and +1 123 456 789";
        assertEquals(identifiers,groups(identifiers));
        assertEquals("€1250.50, 1250.50 ₽, 1250.50 USD, 1234567.89 and 2500",
                groups("€1,250.50, 1\u202f250,50 ₽, 1.250,50 USD, 1 234 567,89 and 2\u00a0500"));
        assertEquals("1234567 1234567 1234567.89",groups("1,234,567 1.234.567 1'234'567.89"));
        assertFalse(changed("Pay €1,250.50","Оплатите 1\u202f250,50 €"));
        assertTrue(changed("Pay €1,250.50","Платить €1,250,50"));
        assertTrue(changed("There are 1,250.50 items","Всего 1,250,50 шт."));
    }
    @Test public void keepsDateAndFractionOrderButAllowsReorderedQuantities(){
        assertTrue(changed("Date 2026-04-09","Дата 2026-09-04"));
        assertTrue(changed("Date 04/09/2026","Дата 09/04/2026"));
        assertTrue(changed("Use 3/4","Используйте 4/3"));
        assertFalse(changed("Date 04/09/2026","التاريخ ٠٤/٠٩/٢٠٢٦"));
        assertFalse(changed("Days 3 and 4","Дни 4 и 3"));
    }
    @Test public void checksMeridiemAndNoon(){
        assertTrue(changed("Train 9:30 PM","Поезд в 9:30 утра"));
        assertTrue(changed("Train 21:30","Поезд в 9:30 утра"));
        assertTrue(changed("Train 9:30 PM","Поезд в 9:30"));
        assertFalse(changed("Train 21:30","Train 9:30 p.m."));
        assertFalse(changed("Train 21:30","Поезд в 9:30 вечера"));
        assertFalse(changed("12:00 AM and 12:00 PM","00:00 и 12:00"));
    }
    @Test public void currencyMustFollowItsAmount(){
        assertTrue(changed("Pay $2.50","Заплатите €2,50"));
        assertTrue(changed("Price 100 USD","Цена 100 EUR"));
        assertTrue(changed("Price 100 USD","Цена 100"));
        assertTrue(changed("Price $5 or €6","Цена 6 USD или 5 евро"));
        assertFalse(changed("Price $5 or €6","Цена 6 евро или 5 долларов"));
        assertFalse(changed("Price 500 RUB","Цена 500 ₽"));
        assertFalse(changed("From $5 to $7","С 5 до 7 долларов"));
        assertFalse(changed("Pay between 5 and 10 euros.","Платить от 5 до 10 евро."));
        assertFalse(changed("Between $5 and $10","Между 5 и 10 долларов"));
        assertTrue(changed("Pay between 5 and 10 euros.","Платить от 5 до 10 долларов."));
        assertTrue(changed("Room 5 and 10 euros.","Комната 5 евро и 10 евро."));
    }
    @Test public void checksExplicitUnitsPerNumber(){
        assertTrue(changed("Volume 2 mL","Объём 2 л"));
        assertTrue(changed("Volume 2 mL","Объём 2."));
        assertFalse(changed("In 2026.","В 2026 г."));
        assertTrue(changed("Power 12 kW","Мощность 12 Вт"));
        assertTrue(changed("Speed 50 km/h","Скорость 50 км/с"));
        assertTrue(changed("Speed 12 MB/s","Скорость 12 МБ"));
        assertTrue(changed("500 mg and 3 mm","500 г и 3 миллиметра"));
        assertFalse(changed("50 km/h at 25 ° C","25 °С при 50 км / ч"));
        assertFalse(changed("500 mg and 3 mm","3 мм и 500 мг"));
        assertFalse(changed("Give 1.5 kg","Дайте 1,5 килограмма"));
    }
    @Test public void keepsOperatorsAndSpacedSigns(){
        assertTrue(changed("Below - 5 °C","Ниже 5 °С"));
        assertTrue(changed("Balance + 5%","Баланс 5%"));
        assertTrue(changed("x < 5","x > 5"));
        assertTrue(changed("x ≤ 5","x < 5"));
        assertFalse(changed("x <= - 5 °C","x ≤ −5 °С"));
        assertFalse(changed("2 + 3 = 5","2 plus 3 is equal to 5"));
        assertFalse(changed("Meet on May 6","Встреча - 6 мая"));
    }
    @Test public void protectsCompleteSpansAndLeavesOuterBoundariesFree(){
        for(String item:new String[]{"2026-04-09","09/04/2026","1 234 567,89 €","1 250,50 кг",
                "- 23 °C","25 ° C","12 km/h","5 ± 1 mm","3–5 km","$1,250.00","9:35 PM",
                "20 mg/kg","3 × 5","12 MB/s","≤ 10 кг"}){
            String text="abc "+item+" xyz";
            boolean[] inside=new boolean[text.length()+1];
            protect(text,inside);
            for(int i=0;i<inside.length;i++)assertEquals(item+" @ "+i,i>4&&i<4+item.length(),inside[i]);
        }
    }
}
