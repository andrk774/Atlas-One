package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Details417Test {
    private static void check(String ru, String en, String expected) {
        String fixed = Details417.fix(ru, en);
        assertEquals(expected, fixed);
        assertEquals(fixed, Details417.fix(ru, fixed));
    }

    private static void same(String ru, String en) { check(ru, en, en); }

    @Test public void missingKeyComplement() {
        check("Ты помнишь, где запасные ключи от дачи?", "Do you know where I put my spare keys?",
                "Do you know where I put my spare keys to the cottage?");
        check("Принеси ключ от гаража!", "Bring the key!", "Bring the key to the garage!");
        check("Вы видели ключи от квартиры?", "Did you see our keys?", "Did you see our keys to the apartment?");
        same("Где ключи от дачи?", "Where are my cottage keys?");
        same("Где ключи от дачи?", "Where are the keys to the cabin?");
        same("Где ключи от дачи и ключи от квартиры?", "Where are the keys and the keys?");
        same("Где ключи от дачи показаний?", "Where are the keys?");
        same("Где мои ключи?", "Where are my keys?");
    }

    @Test public void collection() {
        check("Можешь забрать мой пиджак из химчистки?", "Can you pick up my dry cleaning jacket on the way home?",
                "Can you pick up my jacket from the dry cleaner's on the way home?");
        check("Забери её пальто из химчистки сегодня.", "Collect her dry-cleaning coat today.",
                "Collect her coat from the dry cleaner's today.");
        check("Забрали брюки из химчистки.", "They picked up the dry cleaning trousers.",
                "They picked up the trousers from the dry cleaner's.");
        same("Отнеси мой пиджак в химчистку.", "Pick up my dry cleaning jacket.");
        same("Забери мой костюм из химчистки.", "Pick up my dry cleaning shirt.");
        same("Забери мой костюм из химчистки.", "Pick up my suit from the cleaners.");
    }

    @Test public void faucetPredicate() {
        check("На кухне опять капает кран, хотя его починили.",
                "There's a faucet in the kitchen again, although it was repaired yesterday.",
                "The faucet is dripping in the kitchen again, although it was repaired yesterday.");
        check("Кран снова течёт.", "There is a bathroom tap again.", "The bathroom tap is leaking again.");
        same("Кран не капает.", "There's a faucet here.");
        same("Не капает кран.", "There is a tap.");
        same("Капает кран?", "There's a faucet in the kitchen?");
        same("Капает кран.", "There's a faucet in the kitchen that leaks.");
        same("На кухне есть кран.", "There's a faucet in the kitchen.");
    }

    @Test public void hoarseness() {
        check("Давай перенесём встречу, у меня сегодня сел голос.",
                "Let's move the call to Friday, I got a voice today.",
                "Let's move the call to Friday because I lost my voice today.");
        check("У меня голос сел вчера.", "I've got a voice yesterday.", "I lost my voice yesterday.");
        same("У меня не сел голос.", "I got a voice.");
        same("У тебя сел голос.", "I got a voice.");
        same("У меня сел голос.", "I lost my voice.");
        same("У меня есть голос.", "I've got a voice.");
    }

    @Test public void protectedOrAmbiguous() {
        same("У меня сел голос.", "I got a voice. I sang.");
        same("«У меня сел голос».", "I got a voice.");
        same("Ключи от дачи?", "ATX461ZX the keys?");
        same("Ключи от дома?", "Where are my keys and his keys?");
    }
}
