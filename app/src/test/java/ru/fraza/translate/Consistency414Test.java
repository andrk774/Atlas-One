package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Consistency414Test {
    private static void check(String s,String t,String expected) {
        assertEquals(s,expected,Consistency414.correct("eng_Latn","rus_Cyrl",s,t));
        assertEquals(expected,Consistency414.correct("eng_Latn","rus_Cyrl",s,expected));
        assertEquals(t,Consistency414.correct("deu_Latn","rus_Cyrl",s,t));
    }
    private static void keep(String s,String t) {check(s,t,t);}
    @Test public void viscosityInContext() {
        check("If the soup is too thick, add a little water.","Если суп слишком толстый, добавьте немного воды.",
                "Если суп слишком густой, добавьте немного воды.");
        check("This porridge is too thick for her.","Эта каша слишком толстая для неё.",
                "Эта каша слишком густая для неё.");
        check("The sauce got thick.","Соус стал толстым.","Соус стал густым.");
        check("The honey is thicker.","Мёд толще.","Мёд гуще.");
        check("The yogurt was thick.","Йогурт был толстый.","Йогурт был густой.");
        check("The batter is thick, add water.","Тесто толстое, добавьте воды.","Тесто густое, добавьте воды.");
    }
    @Test public void baking() {
        check("If the batter is too thick, add more milk.","Если аккумулятор слишком толстый, добавьте ещё молока.",
                "Если тесто слишком густое, добавьте ещё молока.");
        keep("The battery is thick.","Аккумулятор толстый.");
        keep("The batter is too thick.","Аккумулятор слишком толстый.");
    }
    @Test public void unrelatedDimensions() {
        keep("This soup bowl is too thick.","Эта миска для супа слишком толстая.");
        keep("The soup is hot, but the bread is thick.","Суп горячий, но хлеб толстый.");
        keep("The soup is thick.","Соус толстый.");
        keep("The dough is too thick.","Тесто слишком толстое.");
        keep("The dough is 3 cm thick, add milk.","Тесто толстое, добавьте молока.");
        keep("The sauce is thick and the soup is thick.","Соус толстый и суп толстый.");
        keep("This layer of cream is too thick.","Этот крем слишком толстый.");
        keep("The soup is thick.","Суп густой.");
    }
    @Test public void liquids() {
        check("This milkshake is too thick to drink through a straw.","Этот молочный коктейль слишком толстый, чтобы пить через соломинку.",
                "Этот молочный коктейль слишком густой, чтобы пить через соломинку.");
        check("If the gravy gets too thick, stir in some broth.","Если подливка слишком толстая, помажьте бульон.",
                "Если подливка слишком густая, добавьте немного бульона и перемешайте.");
        check("If the sauce is thick, stir in a little water.","Если соус толстый, намажьте воду.",
                "Если соус густой, добавьте немного воды и перемешайте.");
        check("If the soup is thick, butter the toast.","Если суп толстый, намажьте тост маслом.",
                "Если суп густой, намажьте тост маслом.");
    }
}
