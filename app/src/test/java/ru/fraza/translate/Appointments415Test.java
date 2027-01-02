package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Appointments415Test {
    private static void check(String en, String ru, String expected) {
        assertEquals(expected, Appointments415.fix(en, ru));
        assertEquals(expected, Appointments415.fix(en, expected));
    }

    private static void unchanged(String en, String ru) {
        check(en, ru, ru);
    }

    @Test public void scheduledVisit() {
        check("The dentist can see you at ten on Thursday.",
                "Стоматолог может увидеть вас в десять в четверг.",
                "Стоматолог может принять вас в десять в четверг.");
        check("Our doctor can't see us tomorrow at 12:40.",
                "Наш врач не может нас увидеть завтра в 12:40.",
                "Наш врач не может нас принять завтра в 12:40.");
        check("Can the pediatrician see him on Tuesday?",
                "Может ли педиатр увидеть его во вторник?",
                "Может ли педиатр принять его во вторник?");
        check("The surgeon could see me this evening.",
                "Хирург мог бы увидеть меня сегодня вечером.",
                "Хирург мог бы принять меня сегодня вечером.");
        check("My dentist can see you on Monday at six pm.",
                "Мой дантист сможет увидеть тебя в понедельник в шесть часов вечера.",
                "Мой дантист сможет принять тебя в понедельник в шесть часов вечера.");
    }

    @Test public void appointmentTimesMustBeValidInBothLanguages() {
        String en = "The doctor can see you at ";
        String ru = "Врач может увидеть вас в ";
        String fixed = "Врач может принять вас в ";
        for (String time : new String[]{"0:00", "09:05", "14:30", "23:59"}) {
            check(en + time, ru + time, fixed + time);
        }
        check(en + "12:30 pm", ru + "12:30 дня", fixed + "12:30 дня");
        check(en + "9 am", ru + "9 утра", fixed + "9 утра");
        for (String time : new String[]{"99:99", "24:00", "12:60", "24", "1:99"}) {
            unchanged(en + time, ru + "14:30");
            unchanged(en + "14:30", ru + time);
        }
        unchanged(en + "13 pm", ru + "13");
        unchanged(en + "00:20 am", ru + "0:20");
    }

    @Test public void literalVisionAndUnrelatedSchedules() {
        unchanged("The doctor can see you.", "Врач может увидеть вас.");
        unchanged("The doctor can see you in the mirror.", "Врач может увидеть вас в зеркале.");
        unchanged("The doctor can see you through the window tomorrow.", "Врач может увидеть вас завтра.");
        unchanged("The doctor can see you tomorrow.", "Врач может увидеть вас завтра на экране.");
        unchanged("The dentist can see you on camera at ten.", "Стоматолог может увидеть вас в десять.");
        unchanged("The teacher can see you on Thursday.", "Учитель может увидеть вас в четверг.");
        unchanged("The doctor can see you at ten.", "Врач может принять вас в десять.");
        unchanged("Can you see the doctor tomorrow?", "Вы можете увидеть врача завтра?");
    }

    @Test public void consumerPurchases() {
        check("I can't find the receipt for these shoes.", "Я не могу найти квитанцию на эти туфли.",
                "Я не могу найти чек на эти туфли.");
        check("Please keep the receipt for your new laptop.", "Сохраните квитанцию на ваш новый ноутбук.",
                "Сохраните чек на ваш новый ноутбук.");
        check("She lost the receipt for the coat.", "Она потеряла квитанцию за пальто.",
                "Она потеряла чек за пальто.");
        check("Please show me the receipt for those boots!", "Покажите мне квитанцию на те сапоги!",
                "Покажите мне чек на те сапоги!");
        check("Do you have a receipt for those jeans?", "У вас есть квитанция на те джинсы?",
                "У вас есть чек на те джинсы?");
        check("I don’t have a receipt for this shirt.", "У меня нет квитанции на эту рубашку.",
                "У меня нет чека на эту рубашку.");
        check("We found the receipt for the book.", "Мы нашли квитанцию на книгу.", "Мы нашли чек на книгу.");
    }

    @Test public void servicesPaymentsAndUnrelatedItems() {
        unchanged("I lost the receipt for the transfer.", "Я потерял квитанцию на перевод.");
        unchanged("Please keep the bank receipt for these shoes.", "Сохраните квитанцию на эти туфли.");
        unchanged("I lost the receipt for these shoe repairs.", "Я потерял квитанцию на ремонт обуви.");
        unchanged("I paid for cleaning and lost the receipt for these shoes.", "Я потерял квитанцию на эти туфли.");
        unchanged("I lost the receipt for these shoes.", "Я потерял квитанцию за ремонт этих туфель.");
        unchanged("I lost the receipt for these shoes.", "Я потерял квитанцию за телефон.");
        unchanged("I found the receipt for the phone.", "Я нашла старую квитанцию на телефон.");
        unchanged("I found the receipt for the phone.", "Я нашла квитанцию на телефон, которую искала.");
        unchanged("I lost the receipt for the purchase.", "Я потерял чек на покупку.");
    }

    @Test public void skipMultipleSentencesAndLiteralText() {
        unchanged("I called. The dentist can see you at ten.", "Стоматолог может увидеть вас в десять.");
        unchanged("Keep the receipt for the jacket.", "Сохраните квитанцию на куртку. Она нужна.");
        unchanged("He wrote 'keep the receipt for these shoes'.", "Сохраните квитанцию на эти туфли.");
        unchanged("label=Keep the receipt for the jacket.", "Сохраните квитанцию на куртку.");
    }
}
