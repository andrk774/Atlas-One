package ru.paket;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ResourceDiffTest {
    @Test public void index(){
        String s=Main.resourceDiff(Map.of("a","0","b","1"),Map.of("a","1","c","2"));
        assertTrue(s.contains("Добавлено 1 · удалено 1 · изменено 1"));
        assertTrue(s.contains("≈ a"));assertTrue(s.contains("− b"));assertTrue(s.contains("+ c"));
    }
}
