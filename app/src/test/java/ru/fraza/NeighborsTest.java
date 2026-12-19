package ru.fraza;
import org.junit.Test;
import static org.junit.Assert.*;
public class NeighborsTest {
    @Test public void similarity(){
        assertEquals(1,Neighbors.similarity(Neighbors.grams("ЁЖ!"),Neighbors.grams("еж")),0);
        assertEquals(0,Neighbors.similarity(Neighbors.grams("one"),Neighbors.grams("two")),0);
    }
}
